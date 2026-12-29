package com.tideisle.focus.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tideisle.core.data.model.FocusMode
import com.tideisle.core.data.model.IslandStage
import com.tideisle.core.data.model.SeasonKind
import com.tideisle.core.data.model.TideMarkLevel
import com.tideisle.core.data.model.WeatherKind
import com.tideisle.core.data.util.TideisleClock
import com.tideisle.feature.focus.FocusPlan
import com.tideisle.feature.focus.FocusSetupScreen
import com.tideisle.feature.focus.FocusSetupUiState
import com.tideisle.feature.island.IslandHomeScreen
import com.tideisle.feature.island.IslandHomeUiState
import com.tideisle.feature.island.IslandScene
import com.tideisle.focus.AppContainer
import kotlinx.coroutines.delay

/**
 * 读取本机的用户标识。
 *
 * 未注册时用设备标识占位，数据仍然完全保存在本机。
 */
@Composable
fun rememberUserId(container: AppContainer): String {
    var id by remember { mutableStateOf("local") }
    LaunchedEffect(Unit) {
        id = container.userId()
    }
    return id
}

/**
 * 当前小时。每分钟刷新一次，用来切换昼夜与灯带。
 */
@Composable
private fun rememberCurrentHour(): Int {
    var hour by remember { mutableIntStateOf(TideisleClock.currentHour()) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(60_000L)
            hour = TideisleClock.currentHour()
        }
    }
    return hour
}

/**
 * 「岛」标签页。
 */
@Composable
fun IslandTab(
    container: AppContainer,
    onStartFocus: () -> Unit,
    onOpenStageDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val userId = rememberUserId(container)
    val island by container.islandRepository.observeIsland(userId)
        .collectAsState(initial = null)
    val today by container.focusRepository.observeToday(userId).collectAsState(initial = null)
    val streak by container.focusRepository.observeStreakDays(userId).collectAsState(initial = 0)
    val hour = rememberCurrentHour()

    val state = island?.let { snapshot ->
        IslandHomeUiState(
            scene = IslandScene(
                stage = snapshot.stage,
                stageProgress = snapshot.stageProgress,
                weather = snapshot.weather,
                season = snapshot.season,
                hour = hour,
                tideMark = snapshot.tideMark,
                drought = snapshot.drought,
                streakDays = snapshot.streakDays,
            ),
            stageLabel = snapshot.stage.label,
            stageProgress = snapshot.stageProgress,
            nextStageLabel = snapshot.stage.next?.let { next ->
                "再攒 ${(next.threshold - snapshot.gpTotal).coerceAtLeast(0)} 生长值进入「${next.label}」"
            },
            todaySec = today?.effectiveSec ?: 0,
            streakDays = streak,
            gpTotal = snapshot.gpTotal,
            weatherLabel = snapshot.weather.label,
            tideMarkLabel = if (snapshot.tideMark == TideMarkLevel.None) {
                null
            } else {
                "潮痕 · ${snapshot.tideMark.label}"
            },
        )
    } ?: IslandHomeUiState()

    IslandHomeScreen(
        state = state,
        onStartFocus = onStartFocus,
        onOpenStageDetail = onOpenStageDetail,
        modifier = modifier,
    )
}

private fun defaultDurationFor(mode: FocusMode): Int = when (mode) {
    FocusMode.Pomodoro -> 25 * 60
    FocusMode.Deep -> 50 * 60
    FocusMode.Forward -> 0
    else -> 25 * 60
}
