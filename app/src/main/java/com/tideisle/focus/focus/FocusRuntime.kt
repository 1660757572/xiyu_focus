package com.tideisle.focus.focus

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import androidx.core.content.ContextCompat
import com.tideisle.feature.focus.FocusEngine
import com.tideisle.feature.focus.FocusPhase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.launch

/**
 * 专注期间的运行时接线。
 *
 * 把三个外部信号接进计时状态机：应用前后台、屏幕熄灭、音频焦点被抢。
 * 同时管住前台服务：会话开始时拉起，会话结束就放下。
 *
 * @param context 应用上下文。
 * @param engine 计时状态机。
 * @param scope 用来做延时判断的作用域。
 */
class FocusRuntime(
    private val context: Context,
    private val engine: FocusEngine,
    private val scope: CoroutineScope,
) {
    /**
     * 熄屏广播的接收器。
     *
     * 熄屏期间不算离场：状态机记住「刚才熄了屏」，下次回到前台时把这一段放过。
     */
    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            when (intent?.action) {
                Intent.ACTION_SCREEN_OFF -> engine.onScreenOff()
                Intent.ACTION_SCREEN_ON -> Unit
            }
        }
    }

    /** 挂起中的离场判断，切换前后台时取消旧的。 */
    private var pendingForegroundJob: Job? = null

    /** 前台服务是否已经拉起。 */
    private var serviceRunning = false

    init {
        // 熄屏广播：Android 8 之后只能在运行时注册。
        ContextCompat.registerReceiver(
            context,
            screenReceiver,
            IntentFilter(Intent.ACTION_SCREEN_OFF),
            ContextCompat.RECEIVER_NOT_EXPORTED,
        )

        // 前台服务跟随会话：有会话在跑就保活，没有就放下。
        scope.launch {
            engine.uiState.collect { state ->
                val active = state.phase == FocusPhase.Running || state.phase == FocusPhase.Paused
                if (active) startService() else stopService()
            }
        }
    }

    /**
     * 应用回到前台。
     *
     * 离场判断往后挪一点：来电时系统先抢音频焦点再切界面，
     * 立刻判断会把整通电话算成一次长时间离场。
     */
    fun onForeground() {
        engine.setForeground(true)
        pendingForegroundJob?.cancel()
        pendingForegroundJob = scope.launch {
            delay(FOREGROUND_SETTLE_DELAY_MS)
            engine.onForegrounded()
        }
    }

    /** 应用退到后台。 */
    fun onBackground() {
        engine.setForeground(false)
        engine.onBackgrounded()
    }

    /**
     * 音频焦点被抢走：来电、闹钟、别的应用在放声音。
     *
     * 这段时间是被打断，不算用户离开了。
     */
    fun onInterrupted() {
        engine.onCallStarted()
    }

    /** 拉起前台服务。 */
    private fun startService() {
        if (serviceRunning) return
        serviceRunning = true
        val intent = Intent(context, FocusService::class.java)
        runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                // Android 8 之后前台服务要用专用接口，普通 startService 会被拦。
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }
    }

    /** 放下前台服务。 */
    private fun stopService() {
        if (!serviceRunning) return
        serviceRunning = false
        runCatching { context.stopService(Intent(context, FocusService::class.java)) }
    }

    companion object {
        /** 回到前台后延迟多久再判断离场，够系统把来电的音频焦点抢走。 */
        const val FOREGROUND_SETTLE_DELAY_MS: Long = 2000L
    }
}
