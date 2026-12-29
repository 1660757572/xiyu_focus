package com.tideisle.focus.focus

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import androidx.core.app.NotificationCompat
import com.tideisle.core.data.settings.DistractionSettings
import com.tideisle.feature.focus.DistractionGuard
import com.tideisle.feature.focus.DistractionGuardInput
import com.tideisle.feature.focus.DistractionGuardLimits
import com.tideisle.feature.focus.DistractionGuardSession
import com.tideisle.feature.focus.DistractionVerdict
import com.tideisle.feature.focus.FocusEngine
import com.tideisle.feature.focus.FocusPhase
import com.tideisle.focus.MainActivity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * 「不要分心」的运行时。
 *
 * 这里做三件事，都是 feature 层做不了的：
 *
 * 1. 用 UsageStatsManager 查前台是哪个应用；
 * 2. 判定交给 [DistractionGuard]，它只管「继续、提醒、终止」三种结论；
 * 3. 提醒发通知，终止则结束这一轮专注并记下原因。
 *
 * 没有用量访问权限时查不到前台应用，这时不做任何判定：
 * 拿不到证据不能反过来处罚用户。
 */
class DistractionMonitor(
    private val context: Context,
    private val engine: FocusEngine,
    private val scope: CoroutineScope,
    private val onTerminate: (String) -> Unit,
) {

    private var job: Job? = null

    /** 这一轮的离开记录。 */
    private var session = DistractionGuardSession()

    /** 当前这次离开从什么时候开始。 */
    private var awaySince = 0L

    /** 上一次看到的应用，用来判断用户是不是刚回来。 */
    private var lastForeground: String? = null

    /**
     * 最近一次前台切换事件的时间。
     *
     * 下一次查询从这条事件往后查，这样人一直待在同一个应用里时也能一直查到。
     */
    private var lastEventAt = 0L

    /** 这一次的离开有没有提醒过。 */
    private var warned = false

    /**
     * 开始盯着。
     *
     * @param settings 设置。开关关着时只记录状态，不做任何判定。
     */
    fun start(settings: Flow<DistractionSettings>) {
        if (job != null) return
        job = scope.launch {
            // 设置单独一条协程收：收集本身不会结束，
            // 放在轮询前面会把后面的循环整个挡住。
            val current = MutableStateFlow(DistractionSettings())
            launch {
                settings.collect { current.value = it }
            }
            while (isActive) {
                val state = engine.uiState.value
                if (state.phase != FocusPhase.Running) {
                    // 没有在计时就清空记录，下一轮从零开始算。
                    session = DistractionGuardSession()
                    awaySince = 0L
                    lastForeground = null
                    lastEventAt = 0L
                    warned = false
                    delay(1000L)
                    continue
                }
                if (!current.value.enabled) {
                    delay(2000L)
                    continue
                }
                tick(current.value)
                delay(2000L)
            }
        }
    }

    /** 停止盯着。 */
    fun stop() {
        job?.cancel()
        job = null
        session = DistractionGuardSession()
        awaySince = 0L
        lastForeground = null
        lastEventAt = 0L
        warned = false
    }

    /** 走一轮判定。 */
    private fun tick(settings: DistractionSettings) {
        val foreground = currentForegroundPackage()
        val now = System.currentTimeMillis()

        if (foreground == null) {
            // 查不到前台：没有证据，不判定，也不记离开。
            return
        }

        if (foreground == context.packageName) {
            // 人回到应用里了：刚才那次离开算完成。
            if (awaySince != 0L) {
                val away = lastForeground
                if (away != null && away !in settings.whitelist) {
                    session = session.copy(leaveCount = session.leaveCount + 1)
                }
                awaySince = 0L
                warned = false
            }
            lastForeground = foreground
            return
        }

        if (awaySince == 0L) {
            // 第一次发现人在别的应用里，记下离开的时刻。
            awaySince = now
        }
        lastForeground = foreground

        val result = DistractionGuard.evaluate(
            DistractionGuardInput(
                foregroundPackage = foreground,
                lastLeaveAtMillis = awaySince,
                leaveCount = session.leaveCount,
                whitelist = settings.whitelist,
                limits = DistractionGuardLimits(
                    graceSec = settings.graceSec,
                    maxLeaveCount = settings.maxLeaves,
                    singleLeaveLimitSec = 180,
                ),
                nowMillis = now,
            ),
        )

        when (result.verdict) {
            DistractionVerdict.Continue -> Unit

            DistractionVerdict.Warn -> {
                if (!warned) {
                    warned = true
                    notify(result.reason)
                }
            }

            DistractionVerdict.Terminate -> {
                onTerminate(result.reason)
                engine.abandon()
            }
        }
    }

    /**
     * 当前前台是哪个应用。
     *
     * 查不到就返回 `null`，调用方据此放弃判定。
     */
    private fun currentForegroundPackage(): String? {
        val manager = context.getSystemService(Context.USAGE_STATS_SERVICE) as? UsageStatsManager
            ?: return null
        val now = System.currentTimeMillis()
        // 从上次看到的那条事件往后查：
        // 人待在同一个应用里时不会再有新的 RESUMED 事件，
        // 只查最近几秒的话，离开超过几秒后就查不到任何事件，
        // 「已经离开很久」这件事反而永远判定不出来。
        val from = if (lastEventAt > 0L) lastEventAt - EVENT_OVERLAP_MS else now - EVENT_WINDOW_MS
        var foreground: String? = null
        var eventAt = 0L
        try {
            val events = manager.queryEvents(from, now)
            val event = UsageEvents.Event()
            // 公开 SDK 里是这个方法名：hasMoreEvents 是隐藏接口，不能用。
            while (events.hasNextEvent()) {
                if (!events.getNextEvent(event)) break
                if (event.eventType == UsageEvents.Event.ACTIVITY_RESUMED) {
                    // 取最后一条：最近一次恢复前台的应用就是现在的前台。
                    foreground = event.packageName
                    eventAt = event.timeStamp
                }
            }
        } catch (_: SecurityException) {
            // 没有用量访问权限：查不到就当查不到。
            return null
        }
        if (eventAt > 0L) lastEventAt = eventAt
        return foreground
    }

    /** 提醒用户。 */
    private fun notify(reason: String) {
        val manager = context.getSystemService(Context.NOTIFICATION_SERVICE) as? NotificationManager ?: return
        createChannel(manager)
        val open = PendingIntent.getActivity(
            context,
            0,
            android.content.Intent(context, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle("已经离开应用了")
            .setContentText(reason)
            .setAutoCancel(true)
            .setContentIntent(open)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .build()
        manager.notify(NOTIFICATION_ID, notification)
    }

    private fun createChannel(manager: NotificationManager) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "不要分心",
            NotificationManager.IMPORTANCE_HIGH,
        ).apply {
            description = "专注期间跑到别的应用时的提醒"
        }
        manager.createNotificationChannel(channel)
    }

    companion object {
        private const val CHANNEL_ID = "tideisle.distraction"
        private const val NOTIFICATION_ID = 4102

        /** 第一次查询时看最近这段时间的事件，窗口太窄会漏掉刚刚的切换。 */
        private const val EVENT_WINDOW_MS = 5_000L

        /** 后续查询往前多留一点，避免边界上漏掉同一条事件。 */
        private const val EVENT_OVERLAP_MS = 1_000L
    }
}
