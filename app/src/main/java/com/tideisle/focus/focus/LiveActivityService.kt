package com.tideisle.focus.focus

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.core.app.NotificationCompat
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.lifecycleScope
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import androidx.media3.session.MediaStyleNotificationHelper
import com.tideisle.feature.focus.FocusPhase
import com.tideisle.feature.focus.FocusUiState
import com.tideisle.focus.AppContainer
import com.tideisle.focus.MainActivity
import com.tideisle.focus.R
import kotlinx.coroutines.launch

/**
 * 实时活动服务。
 *
 * 这条常驻通知有两副面孔：
 *
 * · 有专注在跑时，显示这一轮的计时：倒计时显示剩余时间，正计时显示已专注时长，
 *   通知上的计时器自己走，不用每秒重画。
 * · 没有专注时，显示氛围控制：正在响的是哪几条氛围，通知栏里直接能暂停。
 *
 * 服务同时托管一个媒体会话，白噪音因此进了安卓的媒体通道：
 * 锁屏、耳机与通知栏的媒体卡片都能控制它。
 *
 * 会话上挂的播放器放的是无声素材，只为了让系统肯接管播放控制；
 * 真正发声的是混音引擎里的那些层。播放器的开关跟着氛围走，
 * 用户在媒体卡片上按暂停，混音引擎就跟着停。
 *
 * 通知与前台状态都自己管，不走库里的默认实现：
 * 库那条路要求有控制器连着会话，我们没有控制器，通知就永远发不出去，
 * 服务会被系统判定为「没进前台」而直接杀掉应用（前台服务十秒超时）。
 */
@androidx.annotation.OptIn(markerClass = [UnstableApi::class])
class LiveActivityService : MediaSessionService() {

    /** 媒体会话。 */
    private var mediaSession: MediaSession? = null

    /** 挂在会话上的播放器。它放的是无声素材，只为了让系统肯接管播放控制。 */
    private var transportPlayer: ExoPlayer? = null

    /** 服务是否已经进了前台。 */
    private var inForeground = false

    /** 上一次发出去的通知长什么样。没变就不重发，省得每秒刷一次通知栏。 */
    private var lastNotificationKey: String? = null

    /** 通知管理器。 */
    private val notificationManager: NotificationManager by lazy {
        getSystemService(NotificationManager::class.java)
    }

    override fun onCreate() {
        super.onCreate()
        // 通知渠道自己建：通知是自己画的，库那条建渠道的路我们没走。
        // 渠道不存在时系统不认这张通知，进前台会直接报错。
        ensureChannel()
        val container = container() ?: return

        val player = ExoPlayer.Builder(this).build().apply {
            volume = 0f
            setMediaItem(MediaItem.fromUri(Uri.fromFile(container.audioMixer.silenceAsset())))
            repeatMode = Player.REPEAT_MODE_ONE
            playWhenReady = false
            prepare()
            addListener(transportListener)
        }
        transportPlayer = player

        mediaSession = MediaSession.Builder(this, player)
            .setCallback(callback)
            .setSessionActivity(openAppIntent())
            .build()

        // 计时与播放状态一变，通知就要跟着重画。
        lifecycleScope.launch {
            container.focusEngine.uiState.collect { refresh() }
        }
        lifecycleScope.launch {
            container.audioMixer.state.collect { refresh() }
        }
        refresh()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = mediaSession

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_PAUSE_FOCUS -> {
                container()?.focusEngine?.pause()
                refresh()
                return START_STICKY
            }

            ACTION_RESUME_FOCUS -> {
                container()?.focusEngine?.resume()
                refresh()
                return START_STICKY
            }

            ACTION_STOP_FOCUS -> {
                container()?.focusEngine?.abandon()
                stopSelf()
                return START_NOT_STICKY
            }

            ACTION_TOGGLE_AUDIO -> {
                toggleAudio()
                refresh()
                return START_STICKY
            }
        }
        // 媒体按键的意图交给基类，它会转成会话命令。
        return super.onStartCommand(intent, flags, startId)
    }

    override fun onDestroy() {
        mediaSession?.release()
        mediaSession = null
        transportPlayer?.release()
        transportPlayer = null
        super.onDestroy()
    }

    /**
     * 通知整张由我们自己发。
     *
     * 库里的默认实现要求有控制器连着会话才发通知，而我们是应用自己画通知；
     * 重写这里就把整条通知与前台状态都接到自己手上。
     */
    override fun onUpdateNotification(session: MediaSession, startInForegroundRequired: Boolean) {
        updateLiveNotification()
    }

    /**
     * 播放器的监听。
     *
     * 用户在媒体卡片上按了播放或暂停：播放器的开关跟着氛围走，
     * 这里把同样的动作交给混音引擎，让声音与卡片始终一致。
     */
    private val transportListener = object : Player.Listener {
        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (suppressTransport) return
            val fromUser = reason == Player.PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST ||
                reason == Player.PLAY_WHEN_READY_CHANGE_REASON_REMOTE
            if (!fromUser) return
            val container = container() ?: return
            if (playWhenReady) {
                container.playMix()
            } else {
                container.pauseMix()
            }
            refresh()
        }
    }

    /**
     * 会话回调。
     *
     * 播放与暂停由会话上那个无声播放器接管，这里只处理自定义命令。
     */
    private val callback = object : MediaSession.Callback {
        override fun onCustomCommand(
            session: MediaSession,
            controller: MediaSession.ControllerInfo,
            customCommand: androidx.media3.session.SessionCommand,
            args: Bundle,
        ): com.google.common.util.concurrent.ListenableFuture<androidx.media3.session.SessionResult> {
            if (customCommand.customAction == ACTION_TOGGLE_AUDIO) {
                toggleAudio()
                refresh()
            }
            return super.onCustomCommand(session, controller, customCommand, args)
        }
    }

    /** 自己改播放状态时置位：监听器看到它就不再当成用户的操作。 */
    private var suppressTransport = false

    /**
     * 重画通知。
     *
     * 没有可展示的东西时就把服务放下：常驻通知不该空挂着。
     */
    private fun refresh() {
        val container = container() ?: return
        val focus = container.focusEngine.uiState.value
        val focusActive = focus.phase == FocusPhase.Running || focus.phase == FocusPhase.Paused
        val ambientPlaying = container.audioMixer.state.value.playing
        val showFocus = focusActive && container.liveActivityFocus.value
        val showAmbient = ambientPlaying && container.liveActivityAmbient.value
        if (!showFocus && !showAmbient) {
            updateLiveNotification()
            return
        }

        // 播放器的开关跟着氛围走：媒体卡片上按暂停，声音就停。
        setTransportPlaying(ambientPlaying)
        // 元数据让系统媒体界面显示当前在响的氛围。
        transportPlayer?.setPlaylistMetadata(
            MediaMetadata.Builder()
                .setTitle(container.ambienceTitle())
                .setArtist("汐屿 Tideisle")
                .build(),
        )

        updateLiveNotification()
    }

    /**
     * 发通知，顺带把服务送进前台。
     *
     * 第一次必须用 [startForeground]：系统要求前台服务在十秒内报到，
     * 报到晚了自己会被判定为「没进前台」而杀掉应用。
     */
    private fun updateLiveNotification() {
        val session = mediaSession ?: return
        val container = container() ?: return
        val focus = container.focusEngine.uiState.value
        val focusActive = focus.phase == FocusPhase.Running || focus.phase == FocusPhase.Paused
        val ambientPlaying = container.audioMixer.state.value.playing
        val showFocus = focusActive && container.liveActivityFocus.value
        val showAmbient = ambientPlaying && container.liveActivityAmbient.value

        if (!showFocus && !showAmbient) {
            // 没有可展示的东西：撤下通知，退出前台，服务停下。
            if (inForeground) {
                stopForeground(STOP_FOREGROUND_REMOVE)
                inForeground = false
            }
            notificationManager.cancel(NOTIFICATION_ID)
            lastNotificationKey = null
            stopSelf()
            return
        }

        val title = when {
            showFocus && focus.phase == FocusPhase.Paused -> "专注已暂停"
            showFocus -> "专注进行中"
            else -> "氛围 · ${container.ambienceTitle()}"
        }
        val body = when {
            showFocus && focus.phase == FocusPhase.Paused -> "计时停住了"
            showFocus -> if (focus.isCountdown) "剩余" else "已专注"
            else -> "正在播放"
        }
        val key = "$title|$body|$showFocus|$showAmbient"
        if (key == lastNotificationKey) return
        lastNotificationKey = key

        val notification = buildLiveNotification(session, focus, showFocus, title, body)
        if (inForeground) {
            notificationManager.notify(NOTIFICATION_ID, notification)
            return
        }
        try {
            startForeground(NOTIFICATION_ID, notification)
            inForeground = true
        } catch (error: Exception) {
            // 系统不认这个前台类型时退一步：通知照发，服务不再算前台。
            notificationManager.notify(NOTIFICATION_ID, notification)
        }
    }

    /**
     * 画这一张通知。
     */
    private fun buildLiveNotification(
        session: MediaSession,
        focus: FocusUiState,
        showFocus: Boolean,
        title: String,
        body: String,
    ): Notification {
        val paused = focus.phase == FocusPhase.Paused

        val builder = NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher_monochrome)
            .setContentIntent(openAppIntent())
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setCategory(NotificationCompat.CATEGORY_SERVICE)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            // 媒体样式套在外层：系统媒体卡片与锁屏控制都靠它。
            .setStyle(MediaStyleNotificationHelper.MediaStyle(session))
            .setContentTitle(title)
            .setContentText(body)

        if (showFocus) {
            // 计时器自己走：倒计时数到零，正计时往上加。暂停时不走。
            if (!paused) {
                builder.setUsesChronometer(true)
                builder.setChronometerCountDown(focus.isCountdown)
                builder.setWhen(
                    if (focus.isCountdown) {
                        System.currentTimeMillis() + focus.remainingSec * 1000L
                    } else {
                        System.currentTimeMillis() - focus.elapsedSec * 1000L
                    },
                )
            }
            builder.addAction(
                NotificationCompat.Action(
                    IconCompat.createWithResource(this, android.R.drawable.ic_media_pause),
                    if (paused) "继续" else "暂停",
                    serviceAction(if (paused) ACTION_RESUME_FOCUS else ACTION_PAUSE_FOCUS, 1),
                ),
            )
            builder.addAction(
                NotificationCompat.Action(
                    IconCompat.createWithResource(this, android.R.drawable.ic_menu_close_clear_cancel),
                    "结束",
                    serviceAction(ACTION_STOP_FOCUS, 2),
                ),
            )
        } else {
            builder.addAction(
                NotificationCompat.Action(
                    IconCompat.createWithResource(this, android.R.drawable.ic_media_pause),
                    "暂停",
                    serviceAction(ACTION_TOGGLE_AUDIO, 3),
                ),
            )
        }
        return builder.build()
    }

    /** 通知渠道。渠道是 API 26 才有的东西，早于它的系统走旧的通知接口，不用渠道。 */
    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        if (notificationManager.getNotificationChannel(CHANNEL_ID) != null) return
        val channel = NotificationChannel(
            CHANNEL_ID,
            "实时活动",
            NotificationManager.IMPORTANCE_LOW,
        )
        channel.setShowBadge(false)
        channel.setSound(null, null)
        channel.enableVibration(false)
        notificationManager.createNotificationChannel(channel)
    }

    /** 改播放器的播放状态；自己改的时候不让监听器当成用户的操作。 */
    private fun setTransportPlaying(playing: Boolean) {
        val player = transportPlayer ?: return
        if (player.playWhenReady == playing) return
        suppressTransport = true
        player.playWhenReady = playing
        suppressTransport = false
    }

    /** 氛围的播放与暂停。 */
    private fun toggleAudio() {
        val container = container() ?: return
        if (container.audioMixer.state.value.playing) {
            container.pauseMix()
        } else {
            container.playMix()
        }
    }

    /** 打开应用的意图。 */
    private fun openAppIntent(): PendingIntent = PendingIntent.getActivity(
        this,
        0,
        Intent(this, MainActivity::class.java),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** 通知动作用的服务意图。 */
    private fun serviceAction(action: String, requestCode: Int): PendingIntent = PendingIntent.getService(
        this,
        requestCode,
        Intent(this, LiveActivityService::class.java).setAction(action),
        PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /** 拿到应用容器；服务可能早于应用容器创建。 */
    private fun container(): AppContainer? =
        (application as? com.tideisle.focus.TideisleApplication)?.container

    companion object {
        private const val CHANNEL_ID = "tideisle.live"
        private const val NOTIFICATION_ID = 4101
        private const val ACTION_PAUSE_FOCUS = "com.tideisle.focus.action.PAUSE_FOCUS"
        private const val ACTION_RESUME_FOCUS = "com.tideisle.focus.action.RESUME_FOCUS"
        private const val ACTION_STOP_FOCUS = "com.tideisle.focus.action.STOP_FOCUS"
        private const val ACTION_TOGGLE_AUDIO = "com.tideisle.focus.action.TOGGLE_AUDIO"
    }
}
