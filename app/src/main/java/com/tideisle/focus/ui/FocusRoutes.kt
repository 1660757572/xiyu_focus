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

    val layers = remember(state.soundscapeId, mixLayers) {
        val scene = SoundscapeCatalog.byId(state.soundscapeId)
        scene?.layers?.map { spec ->
            val current = mixLayers.firstOrNull { it.layerId == spec.layerId }
            FocusLayerControl(
                layerId = spec.layerId.name,
                label = spec.layerId.label,
                volume = current?.volume ?: spec.layerId.defaultVolume,
                enabled = current?.enabled ?: spec.enabled,
            )
        }.orEmpty()
    }

    // 进入页面即把当前音景铺到混音引擎上。
    LaunchedEffect(state.soundscapeId, mixLayers) {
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
        val result = settler.settle(
            session = session,
            taskCompleted = false,
            weather = island?.weather ?: WeatherKind.Clear,
            season = island?.season ?: com.tideisle.core.data.model.SeasonKind.ofMonth(TideisleClock.currentMonth()),
        )
        // 「不要分心」判定超限时会把原因写进来，这里把它带到结算页上。
        val termination = container.terminationNotice.value
        container.terminationNotice.value = null
        container.settlementState.value = result.copy(notice = termination ?: state.notice)
        // 专注结束，音景淡出：不该在结算页上继续响。
        container.audioMixer.fadeOut(1200L)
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
        onLayerVolume = { layerId, volume ->
            container.updateLayerVolume(layerId, volume)
        },
        onLayerToggle = { layerId ->
            container.toggleLayer(layerId)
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
    onOpenPermissions: () -> Unit,
    onOpenWhitelist: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val notifications by container.settings.notifications.collectAsState(
        initial = com.tideisle.core.data.settings.NotificationSettings(
            start = true,
            breakEnd = true,
            report = true,
            visit = false,
            streak = false,
        ),
    )
    val fontScale by container.settings.fontScale.collectAsState(initial = 1)
    val socialEnabled by container.settings.socialEnabled.collectAsState(initial = true)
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
            fontScale = fontScale,
            socialEnabled = socialEnabled,
        ),
        onOpenAppearance = onOpenAppearance,
        onOpenPermissions = onOpenPermissions,
        onOpenWhitelist = onOpenWhitelist,
        onAppearanceChange = updateAppearance,
        onNotificationChange = { value ->
            container.applicationScope.launch { container.settings.setNotifications(value) }
        },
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
        onFontScaleChange = { value ->
            container.applicationScope.launch { container.settings.setFontScale(value) }
        },
        onSocialEnabledChange = { value ->
            container.applicationScope.launch { container.settings.setSocialEnabled(value) }
        },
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
