package com.tideisle.feature.stats

import androidx.compose.ui.graphics.Color
import com.tideisle.core.data.model.DailyStat
import com.tideisle.core.data.model.FocusTask
import ui.feice.mochi.chart.MochiChartPoint

/**
 * 任务分布的一格。
 *
 * 颜色留空时由图表自己按主题调色板取色，避免在页面里写死颜色。
 */
data class TaskSlice(
    val label: String,
    val value: Float,
    val color: Color = Color.Unspecified,
)

/**
 * 24×7 时段热力图的一格。
 *
 * @property dayOfWeek 0 表示周一，6 表示周日。
 * @property hour 0 到 23。
 * @property minutes 该时段累计的专注分钟数。
 */
data class HeatCell(
    val dayOfWeek: Int,
    val hour: Int,
    val minutes: Int,
)

/**
 * 统计页的状态。
 *
 * 首屏只读四个数字：今日时长、本周时长、连续天数、纯净专注率。
 * 图表数据都放在第二屏的 item 里，避免首屏被图形占满。
 *
 * @property daily 最近 7 天的按日聚合，最新在前。
 * @property heatmap 24×7 的时段热力。
 * @property taskSlices 任务分布。
 * @property purityTrend 纯度趋势，从早到晚，折线从左往右看。
 */
data class StatsUiState(
    val todaySec: Int = 0,
    val weekSec: Int = 0,
    val streakDays: Int = 0,
    val purity: Float = 0f,
    val daily: List<DailyStat> = emptyList(),
    val heatmap: List<HeatCell> = emptyList(),
    val taskSlices: List<TaskSlice> = emptyList(),
    val purityTrend: List<MochiChartPoint> = emptyList(),
    val bestHour: Int? = null,
    val loading: Boolean = true,
)

/**
 * 任务页的状态。
 *
 * @property newTaskTitle 外部预置的新任务标题。页面用它作为输入框的初值，
 * 例如从「待专注」建议跳转过来时直接带上标题。
 */
data class TasksUiState(
    val tasks: List<FocusTask> = emptyList(),
    val newTaskTitle: String = "",
    val loading: Boolean = true,
)

/**
 * 岛志里的一条成就。
 *
 * @property unlockedAt 达成时间（UTC 毫秒），未解锁时为 0。
 * @property unlocked 是否已解锁。
 */
data class IslandLogEntry(
    val key: String,
    val title: String,
    val description: String,
    val unlockedAt: Long,
    val unlocked: Boolean,
)

/**
 * 周报的状态。
 *
 * @property weekLabel 周标签，例如「12 月 22 日 – 12 月 28 日」。
 * @property currentSec 本周有效专注时长（秒）。
 * @property previousSec 上周有效专注时长（秒）。
 * @property bestHour 效率最高的时段，0 到 23。
 * @property islandChange 岛屿变化的一句话说明。
 */
data class ReportUiState(
    val weekLabel: String = "",
    val currentSec: Int = 0,
    val previousSec: Int = 0,
    val bestHour: Int? = null,
    val islandChange: String = "",
    val daily: List<DailyStat> = emptyList(),
)
