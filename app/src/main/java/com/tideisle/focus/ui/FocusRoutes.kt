package com.tideisle.focus.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tideisle.core.audio.MixLayer
import com.tideisle.core.audio.SoundscapeCatalog
import com.tideisle.core.data.model.FocusSession
import com.tideisle.core.data.model.SessionStatus
import com.tideisle.core.data.model.WeatherKind
import com.tideisle.core.data.util.TideisleClock
import com.tideisle.feature.focus.FocusEngine
import com.tideisle.feature.focus.FocusLayerControl
import com.tideisle.feature.focus.FocusPhase
import com.tideisle.feature.focus.FocusRunScreen
import com.tideisle.feature.focus.FocusSettler
import com.tideisle.feature.focus.SettlementScreen
import com.tideisle.feature.focus.SettlementUiState
import com.tideisle.focus.AppContainer
import kotlinx.coroutines.launch

/**
 * 专注进行页。
 *
 * 专注期间不打断：除了用户自己设定的结束提示与系统来电，页面不做任何跳转。
 */
@Composable
fun FocusRunRoute(
    container: AppContainer,
    onSettled: () -> Unit,
    modifier: Modifier = Modifier,
    onFinished: () -> Unit = {},
) {
    val engine = container.focusEngine
    val state by engine.uiState.collectAsState()
    val mixLayers by container.mixLayers.collectAsState()

    // 组合里的每条氛围各有几层，层名会重复，所以带上氛围标识与名称。
    val layers = remember(mixLayers) {
        mixLayers.map { layer ->
            FocusLayerControl(
                soundscapeId = layer.soundscapeId,
                layerId = layer.layerId.name,
                ambienceTitle = com.tideisle.core.audio.SoundscapeCatalog.byId(layer.soundscapeId)?.title
                    ?: layer.soundscapeId,
                label = layer.layerId.label,
                volume = layer.volume,
                enabled = layer.enabled,
            )
        }
    }

    // 进入页面即把当前氛围铺到混音引擎上。
    // 键只取选中的氛围：混音层一变就重铺会绕成死循环。
    LaunchedEffect(state.soundscapeId) {
        container.applyMix(state.soundscapeId)
    }

    // 结算完成时进入结算页。
    LaunchedEffect(state.phase) {
        if (state.phase != FocusPhase.Settling) return@LaunchedEffect
        val session = state.toSession()
        // 同一次会话只结算一次：从结算页返回又回到这一页时，
        // 结果已经写进库了，再结算一次会把时长和生长值记两遍。
        if (container.settlementState.value?.sessionId == session.id) {
            engine.resetAfterSettlement()
            onFinished()
            return@LaunchedEffect
        }
        val userId = container.userId()
        val settler = FocusSettler(
            focusRepository = container.focusRepository,
            islandRepository = container.islandRepository,
            taskRepository = container.taskRepository,
            userId = userId,
        )
        val island = container.islandRepository.findIsland(userId)
        // 结算写库可能失败。失败也不能把用户卡在这一轮里：
        // 退回到一份没有生长值的结算单，人还在终点线上。
        val result = runCatching {
            settler.settle(
                session = session,
                taskCompleted = false,
                weather = island?.weather ?: WeatherKind.Clear,
                season = island?.season ?: com.tideisle.core.data.model.SeasonKind.ofMonth(TideisleClock.currentMonth()),
            )
        }.getOrNull()
        // 「不要分心」判定超限时会把原因写进来，这里把它带到结算页上。
        val termination = container.terminationNotice.value
        container.terminationNotice.value = null
        container.settlementState.value = (result ?: SettlementUiState(
            sessionId = session.id,
            durationSec = session.actualSec,
            purity = session.purity,
            status = session.status,
        )).copy(notice = termination ?: state.notice)
        // 专注结束，氛围淡出：不该在结算页上继续响。
        runCatching { container.audioMixer.fadeOut(1200L) }
        engine.clearDraft()
        // 这一轮到此为止，运行页不该再留着旧倒计时。
        engine.resetAfterSettlement()
        onSettled()
    }

    FocusRunScreen(
        state = state,
        layers = layers,
        onPause = engine::pause,
        onResume = engine::resume,
        onAbandon = engine::abandon,
        onContinue = engine::continueAfterInterrupt,
        onLayerVolume = { soundscapeId, layerId, volume ->
            container.updateLayerVolume(soundscapeId, layerId, volume)
        },
        onLayerToggle = { soundscapeId, layerId ->
            container.toggleLayer(soundscapeId, layerId)
        },
        modifier = modifier,
    )
}

/**
 * 结算页。
 */
@Composable
fun SettlementRoute(
    container: AppContainer,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    val settlement by container.settlementState.collectAsState()
    val state = settlement ?: SettlementUiState()
    var note by remember { mutableStateOf("") }

    SettlementScreen(
        state = state,
        onRest = onClose,
        onContinue = onClose,
        onWriteNote = { text ->
            note = text
            onClose()
        },
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * 「我的」标签页。
 */
@Composable
fun MeTab(
    container: AppContainer,
    appearance: com.tideisle.core.design.TideisleAppearance,
    updateAppearance: (com.tideisle.core.design.TideisleAppearance) -> Unit,
    onOpenAppearance: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenWhitelist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val notifications by container.settings.notifications.collectAsState(
        initial = com.tideisle.core.data.settings.NotificationSettings(
            start = true,
            breakEnd = true,
            report = true,
            streak = false,
        ),
    )
    val defaultDuration by container.settings.defaultDuration.collectAsState(initial = 25)
    val defaultIntensity by container.settings.defaultIntensity.collectAsState(initial = "Standard")
    val audioOnLaunch by container.settings.audioOnLaunch.collectAsState(initial = false)
    val audioDuringFocus by container.settings.audioDuringFocus.collectAsState(initial = true)
    val distraction by container.settings.distraction.collectAsState(
        initial = com.tideisle.core.data.settings.DistractionSettings(),
    )

    SettingsScreen(
        state = SettingsUiState(
            appearance = appearance,
            notifications = notifications,
            defaultDurationMin = defaultDuration,
            defaultIntensity = com.tideisle.core.data.model.FocusIntensity.fromStorage(defaultIntensity),
            audioOnLaunch = audioOnLaunch,
            audioDuringFocus = audioDuringFocus,
            distractionGuard = distraction.enabled,
            distractionGraceSec = distraction.graceSec,
            distractionMaxLeaves = distraction.maxLeaves,
            whitelistCount = distraction.whitelist.size,
        ),
        onOpenAppearance = onOpenAppearance,
        onOpenAccessibility = onOpenAccessibility,
        onOpenNotifications = onOpenNotifications,
        onOpenPermissions = onOpenPermissions,
        onOpenAbout = onOpenAbout,
        onOpenWhitelist = onOpenWhitelist,
        onDefaultDurationChange = { value ->
            container.applicationScope.launch { container.settings.setDefaultDuration(value) }
        },
        onDefaultIntensityChange = { value ->
            container.applicationScope.launch { container.settings.setDefaultIntensity(value.name) }
        },
        onAudioOnLaunchChange = { value ->
            container.applicationScope.launch { container.settings.setAudioOnLaunch(value) }
            // 关掉的时候正在响的话要立刻停：用户找的就是这个开关。
            if (!value) container.pauseMix()
        },
        onAudioDuringFocusChange = { value ->
            container.applicationScope.launch { container.settings.setAudioDuringFocus(value) }
        },
        onDistractionGuardChange = { value ->
            container.applicationScope.launch { container.settings.setDistractionGuard(value) }
        },
        onDistractionGraceChange = { value ->
            container.applicationScope.launch { container.settings.setDistractionGraceSec(value) }
        },
        onDistractionMaxLeavesChange = { value ->
            container.applicationScope.launch { container.settings.setDistractionMaxLeaves(value) }
        },
        modifier = modifier,
    )
}

/**
 * 「无障碍」二级页。
 *
 * 字号改的是整页文字缩放，写进设置后由应用根订阅，
 * 这里的开关只是把新档位写回去。
 */
@Composable
fun AccessibilityRoute(
    container: AppContainer,
    appearance: com.tideisle.core.design.TideisleAppearance,
    updateAppearance: (com.tideisle.core.design.TideisleAppearance) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val fontScale by container.settings.fontScale.collectAsState(initial = 1)

    AccessibilityScreen(
        fontScale = fontScale,
        highContrast = appearance.highContrast,
        onFontScaleChange = { value ->
            container.applicationScope.launch { container.settings.setFontScale(value) }
        },
        onHighContrastChange = { value ->
            updateAppearance(appearance.copy(highContrast = value))
        },
        onBack = onBack,
        modifier = modifier,
    )
}

/**
 * 「通知与实时活动」二级页。
 */
@Composable
fun NotificationsRoute(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val notifications by container.settings.notifications.collectAsState(
        initial = com.tideisle.core.data.settings.NotificationSettings(
            start = true,
            breakEnd = true,
            report = true,
            streak = false,
        ),
    )
    val liveActivityFocus by container.settings.liveActivityFocus.collectAsState(initial = true)
    val liveActivityAmbient by container.settings.liveActivityAmbient.collectAsState(initial = true)

    NotificationsScreen(
        notifications = notifications,
        liveActivityFocus = liveActivityFocus,
        liveActivityAmbient = liveActivityAmbient,
        onNotificationChange = { value ->
            container.applicationScope.launch { container.settings.setNotifications(value) }
        },
        onLiveActivityFocusChange = { value ->
            container.applicationScope.launch { container.settings.setLiveActivityFocus(value) }
        },
        onLiveActivityAmbientChange = { value ->
            container.applicationScope.launch { container.settings.setLiveActivityAmbient(value) }
        },
        onBack = onBack,
        modifier = modifier,
    )
}

/** 把当前计时状态转成一条会话记录。 */
private fun com.tideisle.feature.focus.FocusUiState.toSession(): FocusSession {
    val status = if (interrupted) SessionStatus.Interrupted else SessionStatus.Completed
    return FocusSession(
        id = sessionId,
        taskId = taskId,
        mode = mode,
        planSec = planSec,
        actualSec = elapsedSec,
        purity = purity,
        status = status,
        startedAt = System.currentTimeMillis() - elapsedSec * 1000L,
        endedAt = System.currentTimeMillis(),
        soundscapeId = soundscapeId,
        deviceId = "local",
        leaveCount = leaveCount,
        leaveSec = leaveSec,
        zoneOffsetMillis = TideisleClock.zoneOffsetMillis(),
    )
}
