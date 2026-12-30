package com.tideisle.focus.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import com.tideisle.core.audio.Soundscape
import com.tideisle.core.audio.SoundscapeCatalog
import com.tideisle.core.data.model.FocusTask
import com.tideisle.core.data.model.MixEq
import com.tideisle.core.data.model.SoundLayerConfig
import com.tideisle.core.data.model.SoundPreset
import com.tideisle.core.data.model.TaskPriority
import com.tideisle.core.data.model.TaskStatus
import com.tideisle.core.data.util.TideisleClock
import com.tideisle.feature.sound.MixerAmbienceUi
import com.tideisle.feature.sound.MixerLayerUi
import com.tideisle.feature.sound.MixerScreen
import com.tideisle.feature.sound.MixerUiState
import com.tideisle.feature.sound.SoundscapeItemUi
import com.tideisle.feature.sound.SoundscapeLibraryScreen
import com.tideisle.feature.sound.SoundLibraryUiState
import com.tideisle.feature.stats.HeatCell
import com.tideisle.feature.stats.IslandLogCatalog
import com.tideisle.feature.stats.IslandLogEntry
import com.tideisle.feature.stats.IslandLogScreen
import com.tideisle.feature.stats.ReportScreen
import com.tideisle.feature.stats.ReportUiState
import com.tideisle.feature.stats.StatsScreen
import com.tideisle.feature.stats.StatsUiState
import com.tideisle.feature.stats.TaskSlice
import com.tideisle.feature.stats.TasksScreen
import com.tideisle.feature.stats.TasksUiState
import com.tideisle.focus.AppContainer
import kotlinx.coroutines.launch
import ui.feice.mochi.chart.MochiChartPoint

/**
 * 「数据」标签页。
 *
 * 首屏只放四个数字，图表放第二屏。
 */
@Composable
fun StatsTab(
    container: AppContainer,
    onOpenTasks: () -> Unit,
    onOpenReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val userId = rememberUserId(container)
    val today by container.focusRepository.observeToday(userId).collectAsState(initial = null)
    val dailyStats by container.focusRepository.observeDailyStats(userId)
        .collectAsState(initial = emptyList())
    val streak by container.focusRepository.observeStreakDays(userId).collectAsState(initial = 0)
    val sessions by container.focusRepository.observeSessions(userId).collectAsState(initial = emptyList())
    val tasks by container.taskRepository.observeTasks(userId).collectAsState(initial = emptyList())

    val state = remember(today, dailyStats, streak, sessions, tasks) {
        val recent = dailyStats.takeLast(7).reversed()
        val weekDates = rememberWeekDates()
        StatsUiState(
            todaySec = today?.effectiveSec ?: 0,
            weekSec = dailyStats.filter { it.date in weekDates }.sumOf { it.effectiveSec },
            streakDays = streak,
            purity = today?.purityAvg ?: 0f,
            daily = recent,
            heatmap = buildHeatmap(sessions.map { it.startedAt to it.actualSec }),
            taskSlices = buildTaskSlices(tasks, sessions.map { it.taskId to it.actualSec }),
            purityTrend = recent.map { stat ->
                MochiChartPoint(label = stat.date.takeLast(5), value = stat.purityAvg * 100f)
            },
            bestHour = buildBestHour(sessions.map { it.startedAt }),
            loading = false,
        )
    }

    StatsScreen(
        state = state,
        onOpenTasks = onOpenTasks,
        onOpenReport = onOpenReport,
        modifier = modifier,
    )
}

/**
 * 任务页。
 */
@Composable
fun TasksRoute(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val userId = rememberUserId(container)
    val tasks by container.taskRepository.observeTasks(userId).collectAsState(initial = emptyList())

    TasksScreen(
        state = TasksUiState(tasks = tasks, loading = false),
        onAddTask = { title ->
            container.applicationScope.launch {
                container.taskRepository.save(
                    userId,
                    FocusTask(
                        id = "task_${System.currentTimeMillis()}",
                        title = title,
                        estimatePomo = 1,
                        actualSec = 0,
                        priority = TaskPriority.Normal,
                        dueAt = null,
                        status = TaskStatus.Open,
                        tags = emptyList(),
                    ),
                )
            }
        },
        onToggleDone = { id ->
            container.applicationScope.launch {
                val task = container.taskRepository.find(id) ?: return@launch
                container.taskRepository.accumulate(id, 0, task.status != TaskStatus.Done)
            }
        },
        onDeleteTask = { id ->
            container.applicationScope.launch { container.taskRepository.delete(id) }
        },
        onChangeEstimate = { id, estimate ->
            container.applicationScope.launch {
                val task = container.taskRepository.find(id) ?: return@launch
                container.taskRepository.save(userId, task.copy(estimatePomo = estimate))
            }
        },
        modifier = modifier,
    )
}

/**
 * 周报页。
 */
@Composable
fun ReportRoute(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val userId = rememberUserId(container)
    val dailyStats by container.focusRepository.observeDailyStats(userId)
        .collectAsState(initial = emptyList())

    val state = remember(dailyStats) {
        val recent = dailyStats.takeLast(7)
        ReportUiState(
            weekLabel = "",
            currentSec = recent.sumOf { it.effectiveSec },
            previousSec = dailyStats.dropLast(7).takeLast(7).sumOf { it.effectiveSec },
            bestHour = null,
            islandChange = "",
            daily = recent,
        )
    }

    ReportScreen(state = state, onExportCsv = {}, modifier = modifier)
}

/**
 * 岛志页。
 */
@Composable
fun IslandLogRoute(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val userId = rememberUserId(container)
    val achievements by container.achievementRepository.observeAchievements(userId)
        .collectAsState(initial = emptyList())

    val entries = remember(achievements) {
        IslandLogCatalog.all.map { definition ->
            val unlocked = achievements.firstOrNull { it.key == definition.key }
            IslandLogEntry(
                key = definition.key,
                title = definition.title,
                description = definition.description,
                unlockedAt = unlocked?.unlockedAt ?: 0L,
                unlocked = unlocked != null,
            )
        }
    }

    IslandLogScreen(entries = entries, modifier = modifier)
}

/**
 * 氛围库。
 */
@Composable
fun SoundLibraryRoute(
    container: AppContainer,
    onBack: () -> Unit,
    onOpenMixer: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val userId = rememberUserId(container)
    val presets by container.presetRepository.observePresets(userId)
        .collectAsState(initial = emptyList())
    val selectedId by container.currentSoundscapeId.collectAsState()
    val activeIds by container.activeAmbiences.collectAsState()
    var category by remember { mutableStateOf(SoundscapeCatalog.CATEGORY_ALL) }

    val state = remember(category, presets, selectedId, activeIds) {
        SoundLibraryUiState(
            items = SoundscapeCatalog.byCategory(category).map { scene ->
                SoundscapeItemUi(
                    id = scene.id,
                    title = scene.title,
                    category = scene.category,
                    weather = scene.weather,
                    description = scene.description,
                    offline = scene.offline,
                    unlocked = true,
                    recommended = scene.id in recommendedIds,
                    active = scene.id in activeIds,
                )
            },
            category = category,
            selectedId = selectedId,
            activeIds = activeIds,
            presets = presets,
        )
    }

    SoundscapeLibraryScreen(
        state = state,
        onCategoryChange = { category = it },
        onToggle = { scene -> container.toggleAmbience(scene.id) },
        onPreview = { scene -> container.togglePreview(scene.id) },
        onOpenMixer = onOpenMixer,
        onDeletePreset = { id -> container.applicationScope.launch { container.presetRepository.delete(id) } },
        modifier = modifier,
    )
}

/**
 * 混音台。
 */
@Composable
fun MixerRoute(
    container: AppContainer,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val userId = rememberUserId(container)
    val presets by container.presetRepository.observePresets(userId)
        .collectAsState(initial = emptyList())
    val mixLayers by container.mixLayers.collectAsState()
    val activeIds by container.activeAmbiences.collectAsState()
    val ambienceVolumes by container.ambienceVolumes.collectAsState()
    val mixerState by container.audioMixer.state.collectAsState()
    var presetName by remember { mutableStateOf("") }
    var eq by remember { mutableStateOf(MixEq.Flat) }

    val state = remember(activeIds, mixLayers, ambienceVolumes, presets, presetName, eq, mixerState) {
        MixerUiState(
            // 组合里的每条氛围各占一格：它自己的总音量，加上它内部的层。
            ambiences = activeIds.mapNotNull { id ->
                val scene = SoundscapeCatalog.byId(id) ?: return@mapNotNull null
                MixerAmbienceUi(
                    id = id,
                    title = scene.title,
                    description = scene.description,
                    volume = ambienceVolumes[id] ?: 1f,
                    layers = scene.layers.map { spec ->
                        val current = mixLayers.firstOrNull {
                            it.soundscapeId == id && it.layerId == spec.layerId
                        }
                        MixerLayerUi(
                            soundscapeId = id,
                            layerId = spec.layerId,
                            label = spec.layerId.label,
                            volume = current?.volume ?: spec.layerId.defaultVolume,
                            enabled = current?.enabled ?: spec.enabled,
                            defaultVolume = spec.layerId.defaultVolume,
                        )
                    },
                )
            },
            eq = eq,
            presetName = presetName,
            savedPresets = presets,
            playing = mixerState.playing,
        )
    }

    MixerScreen(
        state = state,
        onAmbienceVolume = { id, volume -> container.setAmbienceVolume(id, volume) },
        onAmbienceRemove = { id -> container.toggleAmbience(id) },
        onLayerVolume = { id, layerId, volume -> container.updateLayerVolume(id, layerId, volume) },
        onLayerToggle = { id, layerId -> container.toggleLayer(id, layerId) },
        onEqChange = { value -> eq = value },
        onPresetNameChange = { presetName = it },
        onSavePreset = {
            val layers = mixLayers
            if (layers.isNotEmpty()) {
                container.applicationScope.launch {
                    container.presetRepository.save(
                        userId,
                        SoundPreset(
                            id = "preset_${System.currentTimeMillis()}",
                            userId = userId,
                            name = presetName.ifBlank { "我的组合" },
                            layers = layers.map {
                                SoundLayerConfig(
                                    soundscapeId = it.soundscapeId,
                                    layerId = it.layerId.name,
                                    volume = it.volume,
                                    enabled = it.enabled,
                                )
                            },
                            eq = eq,
                            shared = false,
                        ),
                    )
                }
            }
        },
        onPreview = {
            if (mixerState.playing) container.pauseMix() else container.playMix()
        },
        modifier = modifier,
    )
}

// ---- 统计数据的派生 ----

/** 本周七天的日期字符串。 */
private fun rememberWeekDates(): Set<String> {
    val start = TideisleClock.startOfLocalWeek()
    return (0..6).map { TideisleClock.localDate(start + it * 24L * 3600L * 1000L) }.toSet()
}

/** 24×7 热力图。 */
private fun buildHeatmap(sessions: List<Pair<Long, Int>>): List<HeatCell> {
    val cells = mutableMapOf<Pair<Int, Int>, Int>()
    sessions.forEach { (startedAt, seconds) ->
        val calendar = java.util.Calendar.getInstance().apply { timeInMillis = startedAt }
        val day = (calendar.get(java.util.Calendar.DAY_OF_WEEK) + 5) % 7
        val hour = calendar.get(java.util.Calendar.HOUR_OF_DAY)
        val key = day to hour
        cells[key] = (cells[key] ?: 0) + seconds / 60
    }
    return cells.map { (key, minutes) -> HeatCell(key.first, key.second, minutes) }
}

/** 任务分布。 */
private fun buildTaskSlices(
    tasks: List<FocusTask>,
    sessions: List<Pair<String?, Int>>,
): List<TaskSlice> {
    val byTask = sessions.groupBy { it.first }.mapValues { entry -> entry.value.sumOf { it.second } }
    return tasks.mapNotNull { task ->
        val seconds = byTask[task.id] ?: 0
        if (seconds <= 0) null else TaskSlice(label = task.title, value = seconds / 60f)
    }
}

/** 效率最高的时段。 */
private fun buildBestHour(sessions: List<Long>): Int? {
    if (sessions.isEmpty()) return null
    val byHour = sessions.groupingBy { startedAt ->
        java.util.Calendar.getInstance().apply { timeInMillis = startedAt }
            .get(java.util.Calendar.HOUR_OF_DAY)
    }.eachCount()
    return byHour.maxByOrNull { it.value }?.key
}

/** 推荐氛围的标识。 */
private val recommendedIds: Set<String> = SoundscapeCatalog.recommend(hour = 12, weather = "晴")
    .map { it.id }
    .toSet()
