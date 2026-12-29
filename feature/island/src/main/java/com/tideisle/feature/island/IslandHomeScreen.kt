package com.tideisle.feature.island

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.tideisle.core.design.TideisleBarIds
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiProgressBar
import ui.feice.mochi.basic.MochiProgressRing
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 岛屿首页的状态。
 *
 * @property scene 画面快照。
 * @property stageLabel 屿龄阶段名。
 * @property stageProgress 当前阶段内的进度。
 * @property nextStageLabel 距离下一阶段的说明。
 * @property todaySec 今日专注时长（秒）。
 * @property streakDays 连续专注天数。
 * @property gpTotal 累计生长值。
 * @property weatherLabel 当前天气。
 * @property tideMarkLabel 潮痕说明，没有潮痕时为 null。
 */
data class IslandHomeUiState(
    val scene: IslandScene = IslandScene(),
    val stageLabel: String = "礁核",
    val stageProgress: Float = 0f,
    val nextStageLabel: String? = null,
    val todaySec: Int = 0,
    val streakDays: Int = 0,
    val gpTotal: Int = 0,
    val weatherLabel: String = "晴",
    val tideMarkLabel: String? = null,
)

/**
 * 岛屿首页。
 *
 * 岛屿是首页，因为它是用户每天想看的东西。页面不堆卡片：
 * 岛是画布，进度与开始按钮直接落在画布上。
 */
@Composable
fun IslandHomeScreen(
    state: IslandHomeUiState,
    onStartFocus: () -> Unit,
    onOpenStageDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiCompactTitleScaffold(
        title = "汐屿",
        subtitle = state.weatherLabel,
        modifier = modifier,
        actions = {
            // 顶栏的主要动作。推开子页时，同一 navId 的控件会连续变形过去。
            MochiBarIconButton(
                onClick = onOpenStageDetail,
                navId = TideisleBarIds.PRIMARY,
                contentKey = "island-log",
            ) {
                MochiLucideIcon(name = "book-open", contentDescription = "屿龄记录")
            }
        },
    ) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            IslandCanvas(
                scene = state.scene,
                modifier = Modifier
                    .fillMaxSize()
                    // 画布是页面主角，用主题统一的 G2 圆角收边，和其它形状放在一起才不突兀。
                    .clip(MochiTheme.shapes.extraLarge),
            )

            Column(
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(MochiDefaults.PageHorizontalPadding)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(state.stageLabel, style = MochiTheme.textStyles.titleMedium)
                    Text(
                        text = "${state.gpTotal} 生长值",
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
                MochiProgressBar(
                    progress = state.stageProgress,
                    modifier = Modifier.fillMaxWidth(),
                )
                if (state.nextStageLabel != null) {
                    Text(
                        text = state.nextStageLabel,
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            if (state.tideMarkLabel != null) {
                Row(
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(MochiDefaults.PageHorizontalPadding),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = state.tideMarkLabel,
                        style = MochiTheme.textStyles.footnote,
                        color = MochiTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(
                    horizontal = MochiDefaults.PageHorizontalPadding,
                    vertical = MochiDefaults.SectionSpacing,
                ),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
            ) {
                Metric(
                    label = "今日",
                    value = formatMinutes(state.todaySec),
                    modifier = Modifier.weight(1f),
                )
                Metric(
                    label = "连续",
                    value = "${state.streakDays} 天",
                    modifier = Modifier.weight(1f),
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiButton(onClick = onStartFocus, style = MochiButtonStyle.Filled) {
                    Text("开始专注", style = MochiTheme.textStyles.labelLarge)
                }
            }
        }
    }
}

/** 一个指标读数。 */
@Composable
private fun Metric(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(
            text = value,
            style = MochiTheme.textStyles.headlineSmall,
        )
        Text(
            text = label,
            style = MochiTheme.textStyles.footnote,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 把秒数格式化成分钟文本。 */
private fun formatMinutes(seconds: Int): String {
    val minutes = seconds / 60
    return if (minutes <= 0) "0 分钟" else "$minutes 分钟"
}

/**
 * 屿龄徽标：阶段名加一圈进度环。
 */
@Composable
fun IslandStageBadge(
    label: String,
    progress: Float,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        MochiProgressRing(progress = progress, size = 44.dp)
        Text(label, style = MochiTheme.textStyles.titleMedium)
    }
}
