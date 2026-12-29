package com.tideisle.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.data.model.DailyStat
import kotlinx.collections.immutable.toImmutableList
import com.tideisle.core.design.TideisleBarIds
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.chart.MochiBarChart
import ui.feice.mochi.chart.MochiChartPoint
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.roundToInt

/**
 * 周报页。
 *
 * 三格内容直接放在页面上，不套卡片：它们是这一页的骨架，卡片会把它们割裂开。
 */
@Composable
fun ReportScreen(
    state: ReportUiState,
    onExportCsv: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyCompactTitleScaffold(
        title = "周报",
        subtitle = state.weekLabel.ifBlank { null },
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
        actions = {
            // 从「数据」页推开过来时，顶栏的周报图标会连续变形成这里的「导出」。
            MochiBarButton(
                text = "导出",
                onClick = onExportCsv,
                navId = TideisleBarIds.PRIMARY,
            )
        },
    ) {
        item(key = "report-duration") {
            DurationCompareCell(state)
        }
        item(key = "report-detail") {
            Row(
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                modifier = Modifier.padding(top = 20.dp),
            ) {
                BestHourCell(state.bestHour, Modifier.weight(1f))
                IslandChangeCell(state.islandChange, Modifier.weight(1f))
            }
        }
        item(key = "report-chart") {
            ReportWeekChart(state.daily)
        }
        // 导出只在顶栏出现一次：推开本页时顶栏的周报图标连续变形成「导出」，
        // 正文里不再摆一条通栏按钮，避免同一件事有两个入口。
    }
}

/** 第一格：本周时长与上周时长的对比。 */
@Composable
private fun DurationCompareCell(state: ReportUiState) {
    Column {
        Text(
            text = "本周时长",
            style = MochiTheme.textStyles.subhead,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        MochiCounterText(
            value = state.currentSec.toLong(),
            style = MochiTheme.textStyles.headlineMedium,
            format = { formatDuration(it.toInt()) },
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "上周 ${formatDuration(state.previousSec)}",
            style = MochiTheme.textStyles.subhead,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 第二格：效率最高的时段。 */
@Composable
private fun BestHourCell(bestHour: Int?, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = "最佳时段",
            style = MochiTheme.textStyles.subhead,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = bestHour?.let { formatHourLabel(it) } ?: "还没有记录",
            style = MochiTheme.textStyles.headlineSmall,
            color = MochiTheme.colorScheme.onSurface,
        )
    }
}

/** 第三格：这一周岛屿的变化。 */
@Composable
private fun IslandChangeCell(islandChange: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(
            text = "岛屿变化",
            style = MochiTheme.textStyles.subhead,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = islandChange.ifBlank { "本周没有变化" },
            style = MochiTheme.textStyles.headlineSmall,
            color = MochiTheme.colorScheme.onSurface,
        )
    }
}

/** 本周的柱状图。 */
@Composable
private fun ReportWeekChart(daily: List<DailyStat>) {
    val points = remember(daily) {
        // 日期是「年-月-日」，按字符串排序就是时间顺序，横轴从左往右看
        daily.sortedBy { it.date }.map { stat ->
            MochiChartPoint(label = shortDate(stat.date), value = stat.effectiveSec / 60f)
        }.toImmutableList()
    }
    MochiListCard {
        Column(Modifier.padding(16.dp)) {
            Text(
                text = "每日时长",
                style = MochiTheme.textStyles.navTitle,
                color = MochiTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(12.dp))
            if (points.isEmpty()) {
                Text(
                    text = "本周还没有有效专注",
                    style = MochiTheme.textStyles.subhead,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                MochiBarChart(
                    points = points,
                    modifier = Modifier.fillMaxWidth(),
                    valueFormatter = { minutes ->
                        if (minutes >= 60f) "${(minutes / 60f).roundToInt()} 小时" else "${minutes.roundToInt()} 分钟"
                    },
                )
            }
        }
    }
}
