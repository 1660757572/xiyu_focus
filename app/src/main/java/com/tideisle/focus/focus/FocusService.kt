package com.tideisle.focus.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.tideisle.focus.MainActivity
import com.tideisle.feature.focus.FocusPhase

/**
 * 专注保活服务。
 *
 * 锁屏持续播放：前台服务加音频焦点，通知常驻。
 * 通知上只有暂停与结束两个动作，专注期间不发任何其它推送。
 *
 * 这两个动作直接作用在计时状态机上，不只是把应用拉到前台。
 */
class FocusService : Service() {

    override fun onCreate() {
        super.onCreate()
        createChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE -> engine()?.pause()
            ACTION_RESUME -> engine()?.resume()
            ACTION_STOP -> {
                engine()?.abandon()
                stopSelf()
            }
        }
        startForeground(NOTIFICATION_ID, buildNotification())
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onDestroy() {
        stopForeground(STOP_FOREGROUND_REMOVE)
        super.onDestroy()
    }

    /** 当前状态决定通知上写什么、放哪个动作。 */
    private fun buildNotification(): Notification {
        val paused = engine()?.uiState?.value?.phase == FocusPhase.Paused
        val open = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val toggle = PendingIntent.getService(
            this,
            1,
            Intent(this, FocusService::class.java).setAction(if (paused) ACTION_RESUME else ACTION_PAUSE),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stop = PendingIntent.getService(
            this,
            2,
            Intent(this, FocusService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(android.R.drawable.ic_media_play)
            .setContentTitle(if (paused) "专注已暂停" else "专注进行中")
            .setContentText(if (paused) "点开继续这一轮" else "保持当前节奏")
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            .addAction(0, if (paused) "继续" else "暂停", toggle)
            .addAction(0, "结束", stop)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .build()
    }

    private fun createChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "专注",
            NotificationManager.IMPORTANCE_LOW,
        ).apply {
            description = "专注期间的播放与计时通知"
            setShowBadge(false)
        }
        manager.createNotificationChannel(channel)
    }

    /** 拿到计时状态机；服务可能早于应用容器创建。 */
    private fun engine() = (application as? com.tideisle.focus.TideisleApplication)?.container?.focusEngine

    companion object {
        private const val CHANNEL_ID = "tideisle.focus"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_PAUSE = "com.tideisle.focus.action.PAUSE"
        private const val ACTION_RESUME = "com.tideisle.focus.action.RESUME"
        private const val ACTION_STOP = "com.tideisle.focus.action.STOP"
    }
}
