package com.tideisle.feature.stats

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.collections.immutable.toImmutableList
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.Text
import ui.feice.mochi.chart.MochiBarChart
import ui.feice.mochi.chart.MochiChartPoint
import ui.feice.mochi.chart.MochiLineChart
import ui.feice.mochi.chart.MochiSectorChart
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.shape.MochiRoundedRectangle
import ui.feice.mochi.theme.MochiTheme
import com.tideisle.core.design.TideisleBarIds
import kotlin.math.roundToInt

/** 指标行与行之间的留白。 */
private val MetricRowSpacing = 20.dp

/** 指标列与列之间的留白。 */
private val MetricColumnSpacing = 16.dp

/** 热力图左侧星期标签的宽度。 */
private val HeatmapGutter = 18.dp

/** 热力图格子之间的留白。 */
private val HeatmapGap = 2.dp

/** 热力图横轴刻度占的高度。 */
private val HeatmapTickHeight = 16.dp
private val HeatmapCorner = 2.dp

/** 热力图每一行的星期标签，0 是周一。 */
private val WeekdayLabels = listOf("一", "二", "三", "四", "五", "六", "日")

/**
 * 统计页。
 *
 * 首屏只放四个数字，图表全部放在后面的 item 里，避免一进来就被图形占满。
 */
@Composable
fun StatsScreen(
    state: StatsUiState,
    onOpenTasks: () -> Unit,
    onOpenReport: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyLargeTitleScaffold(
        title = "数据",
        modifier = modifier,
        actions = {
            // 顶栏的主要动作：周报。推开周报后，这个圆形按钮会原地变成「导出」文字胶囊。
            MochiBarIconButton(
                onClick = onOpenReport,
                navId = TideisleBarIds.PRIMARY,
                contentKey = "weekly-report",
            ) {
                MochiLucideIcon(name = "file-text", contentDescription = "周报")
            }
        },
    ) {
        item(key = "stats-hero") {
            StatsHero(state)
        }
        item(key = "stats-entries") {
            StatsEntries(onOpenTasks = onOpenTasks, onOpenReport = onOpenReport)
        }
        item(key = "stats-week") {
            WeekBarCard(state)
        }
        item(key = "stats-heat") {
            HeatAndTaskCard(state)
        }
        item(key = "stats-purity") {
            PurityTrendCard(state)
        }
    }
}

/**
 * 首屏的四个数字。
 *
 * 数字直接放在页面上，不套卡片：它们是这一屏唯一的焦点，套一层反而把注意力分散到边框上。
 */
@Composable
private fun StatsHero(state: StatsUiState) {
    Column(verticalArrangement = Arrangement.spacedBy(MetricRowSpacing)) {
        Row(horizontalArrangement = Arrangement.spacedBy(MetricColumnSpacing)) {
            DurationMetric(label = "今日时长", seconds = state.todaySec, modifier = Modifier.weight(1f))
            DurationMetric(label = "本周时长", seconds = state.weekSec, modifier = Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(MetricColumnSpacing)) {
            NumberMetric(label = "连续天数", value = state.streakDays.toLong(), unit = "天", modifier = Modifier.weight(1f))
            NumberMetric(
                label = "纯净专注率",
                value = (state.purity * 100f).roundToInt().toLong(),
                unit = "%",
                modifier = Modifier.weight(1f),
            )
        }
    }
}

/** 时长读数：大字是数字，小字是单位，拼起来就是完整的时长。 */
@Composable
private fun DurationMetric(label: String, seconds: Int, modifier: Modifier = Modifier) {
    val parts = splitDuration(seconds)
    MetricCell(label = label, modifier = modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            MochiCounterText(
                value = parts.number,
                style = MochiTheme.textStyles.displayMedium,
                format = { it.toString() },
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = parts.unit,
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 纯数字读数，例如连续天数与百分比。 */
@Composable
private fun NumberMetric(label: String, value: Long, unit: String, modifier: Modifier = Modifier) {
    MetricCell(label = label, modifier = modifier) {
        Row(verticalAlignment = Alignment.Bottom) {
            MochiCounterText(
                value = value,
                style = MochiTheme.textStyles.displayMedium,
                format = { it.toString() },
            )
            Spacer(Modifier.width(4.dp))
            Text(
                text = unit,
                style = MochiTheme.textStyles.titleMedium,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** 一个指标格：上面是说明，下面是读数。 */
@Composable
private fun MetricCell(label: String, modifier: Modifier = Modifier, value: @Composable () -> Unit) {
    Column(modifier) {
        Text(
            text = label,
            style = MochiTheme.textStyles.subhead,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        value()
    }
}

/** 四个数字下面的两个入口。 */
@Composable
private fun StatsEntries(onOpenTasks: () -> Unit, onOpenReport: () -> Unit) {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        MochiButton(onClick = onOpenTasks, modifier = Modifier.weight(1f)) {
            Text("本周任务")
        }
        MochiButton(
            onClick = onOpenReport,
            modifier = Modifier.weight(1f),
            style = MochiButtonStyle.Tonal,
        ) {
            Text("查看周报")
        }
    }
}

/** 最近 7 天的柱状图。 */
@Composable
private fun WeekBarCard(state: StatsUiState) {
    val points = remember(state.daily) {
        // 日期是「年-月-日」，按字符串排序就是时间顺序，横轴从左往右看
        state.daily.sortedBy { it.date }.map { stat ->
            MochiChartPoint(label = shortDate(stat.date), value = stat.effectiveSec / 60f)
        }.toImmutableList()
    }
    MochiListCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "最近 7 天",
                style = MochiTheme.textStyles.navTitle,
                color = MochiTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            if (points.all { it.value <= 0f }) {
                EmptyChartHint("这 7 天还没有有效专注")
            } else {
                MochiBarChart(
                    points = points,
                    modifier = Modifier.fillMaxWidth(),
                    valueFormatter = ::formatChartMinutes,
                )
            }
        }
    }
}

/** 热力图与任务分布放在同一张卡片里，避免卡片套卡片。 */
@Composable
private fun HeatAndTaskCard(state: StatsUiState) {
    MochiListCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "24 × 7 时段热力",
                style = MochiTheme.textStyles.navTitle,
                color = MochiTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            HeatMap(cells = state.heatmap)
            Spacer(Modifier.height(24.dp))
            Text(
                text = "任务分布",
                style = MochiTheme.textStyles.navTitle,
                color = MochiTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            val slices = remember(state.taskSlices) {
                state.taskSlices.map { slice ->
                    MochiChartPoint(label = slice.label, value = slice.value, color = slice.color)
                }.toImmutableList()
            }
            if (slices.isEmpty()) {
                EmptyChartHint("还没有绑定任务的专注")
            } else {
                MochiSectorChart(
                    points = slices,
                    modifier = Modifier.fillMaxWidth(),
                    valueFormatter = ::formatChartMinutes,
                )
            }
        }
    }
}

/** 纯度趋势。 */
@Composable
private fun PurityTrendCard(state: StatsUiState) {
    val points = remember(state.purityTrend) { state.purityTrend.toImmutableList() }
    MochiListCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "纯净专注率",
                style = MochiTheme.textStyles.navTitle,
                color = MochiTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            if (points.isEmpty()) {
                EmptyChartHint("还没有足够的专注记录")
            } else {
                MochiLineChart(
                    points = points,
                    modifier = Modifier.fillMaxWidth(),
                    smooth = true,
                    showArea = true,
                    valueFormatter = { "${it.roundToInt()}%" },
                )
            }
        }
    }
}

/**
 * 24×7 热力图。
 *
 * 深浅按同一格里的分钟数映射到主题色，不引入彩虹色，避免和页面其它颜色打架。
 */
@Composable
private fun HeatMap(cells: List<HeatCell>, modifier: Modifier = Modifier) {
    val primary = MochiTheme.colorScheme.primary
    val labelColor = MochiTheme.colorScheme.onSurfaceVariant
    val labelStyle = MochiTheme.textStyles.labelSmall
    val measurer = rememberTextMeasurer()
    val byKey = remember(cells) { cells.associateBy { it.dayOfWeek * 24 + it.hour } }
    val maxMinutes = remember(cells) { cells.maxOfOrNull { it.minutes } ?: 0 }

    BoxWithConstraints(modifier) {
        val cell = ((maxWidth - HeatmapGutter - HeatmapGap * 23) / 24).coerceAtLeast(4.dp)
        val gridHeight = cell * 7 + HeatmapGap * 6
        // 格子用库里统一的 G2 连续曲率圆角，和页面里其它形状放在一起才不突兀。
        val density = LocalDensity.current
        val cellOutline = remember(cell, density) {
            val cellPx = with(density) { cell.toPx() }
            MochiRoundedRectangle(HeatmapCorner).createOutline(
                Size(cellPx, cellPx),
                LayoutDirection.Ltr,
                density,
            ) as Outline.Generic
        }
        Canvas(
            Modifier
                .fillMaxWidth()
                .height(gridHeight + HeatmapTickHeight),
        ) {
            val gapPx = HeatmapGap.toPx()
            val cellPx = cell.toPx()
            val gutterPx = HeatmapGutter.toPx()
            for (day in 0 until 7) {
                val top = day * (cellPx + gapPx)
                val label = measurer.measure(WeekdayLabels[day], labelStyle)
                drawText(label, labelColor, Offset(0f, top + (cellPx - label.size.height) / 2f))
                for (hour in 0 until 24) {
                    val minutes = byKey[day * 24 + hour]?.minutes ?: 0
                    val ratio = if (maxMinutes <= 0) 0f else minutes.toFloat() / maxMinutes
                    val alpha = if (minutes <= 0) 0.06f else 0.16f + ratio * 0.84f
                    translate(gutterPx + hour * (cellPx + gapPx), top) {
                        drawPath(cellOutline.path, primary.copy(alpha = alpha))
                    }
                }
            }
            for (hour in listOf(0, 6, 12, 18, 23)) {
                val label = measurer.measure(hour.toString(), labelStyle)
                val center = gutterPx + hour * (cellPx + gapPx) + cellPx / 2f
                drawText(
                    label,
                    labelColor,
                    Offset(center - label.size.width / 2f, gridHeight.toPx() + 2.dp.toPx()),
                )
            }
        }
    }
}

/** 图表没有数据时的提示。 */
@Composable
private fun EmptyChartHint(text: String) {
    Text(
        text = text,
        style = MochiTheme.textStyles.subhead,
        color = MochiTheme.colorScheme.onSurfaceVariant,
    )
}

/** 图表的数值文案：分钟数换算成「X 小时」或「Y 分钟」。 */
private fun formatChartMinutes(minutes: Float): String {
    if (minutes >= 60f) return "${(minutes / 60f).roundToInt()} 小时"
    return "${minutes.roundToInt()} 分钟"
}
