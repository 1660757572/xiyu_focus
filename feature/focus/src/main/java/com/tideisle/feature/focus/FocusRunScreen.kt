package com.tideisle.feature.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.design.TideisleBarIds
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiDialog
import ui.feice.mochi.basic.MochiDialogAction
import ui.feice.mochi.basic.MochiDialogActionRole
import ui.feice.mochi.basic.MochiHeroIconButton
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.MochiSlider
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiCompactTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 专注中的一层音量控制。
 *
 * @property layerId 层标识。
 * @property label 层名。
 * @property volume 当前音量。
 * @property enabled 是否开启。
 */
data class FocusLayerControl(
    val layerId: String,
    val label: String,
    val volume: Float,
    val enabled: Boolean,
)

/**
 * 专注进行页。
 *
 * 专注中不打断：除了用户自己设定的结束提示与系统来电，
 * 任何运营推送、版本升级提醒、付费引导都不会出现在专注过程中。
 *
 * @param navigationIcon 顶栏左侧的返回按钮。上层传了才显示，说明按钮排在它后面。
 */
@Composable
fun FocusRunScreen(
    state: FocusUiState,
    modifier: Modifier = Modifier,
    layers: List<FocusLayerControl> = emptyList(),
    navigationIcon: (@Composable () -> Unit)? = null,
    onPause: () -> Unit,
    onResume: () -> Unit,
    onAbandon: () -> Unit,
    onContinue: () -> Unit,
    onLayerVolume: (String, Float) -> Unit,
    onLayerToggle: (String) -> Unit,
) {
    var showLayers by remember { mutableStateOf(false) }
    val running = state.phase == FocusPhase.Running
    val paused = state.phase == FocusPhase.Paused
    val guideSheet = rememberMochiSheetState()

    MochiCompactTitleScaffold(
        title = state.taskId?.let { "专注中" } ?: "专注中",
        subtitle = state.soundscapeId,
        modifier = modifier,
        navigationIcon = {
            // 说明按钮排在返回按钮后面，样式压到最轻，不跟顶栏的主操作抢注意力。
            Row(verticalAlignment = Alignment.CenterVertically) {
                navigationIcon?.invoke()
                MochiIconButton(
                    onClick = { guideSheet.show() },
                    style = MochiButtonStyle.Text,
                ) {
                    MochiLucideIcon(name = "info", contentDescription = "专注说明")
                }
            }
        },
        actions = {
            // 顶栏的主要动作。从「专注」页推开时，圆形按钮会连续变形成一个文字胶囊。
            MochiBarButton(
                text = "结束",
                onClick = onAbandon,
                navId = TideisleBarIds.PRIMARY,
            )
        },
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(1f))

            Text(
                text = state.clockText(),
                style = MochiTheme.textStyles.displayLarge.copy(fontFeatureSettings = "tnum"),
            )

            Text(
                text = if (state.isCountdown) "剩余" else "已专注",
                style = MochiTheme.textStyles.subhead,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )

            Spacer(Modifier.weight(1f))

            Row(
                horizontalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiHeroIconButton(
                    onClick = { if (running) onPause() else onResume() },
                    style = if (running) MochiButtonStyle.Tonal else MochiButtonStyle.Filled,
                ) {
                    MochiLucideIcon(
                        name = if (running) "pause" else "play",
                        contentDescription = if (running) "暂停" else "继续",
                        size = 30.dp,
                    )
                }
            }

            Spacer(Modifier.weight(1f))

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MochiDefaults.PageHorizontalPadding),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("纯度 ${formatPurity(state.purity)}", style = MochiTheme.textStyles.footnote)
                Text("离场 ${state.leaveCount} 次", style = MochiTheme.textStyles.footnote)
            }

            if (layers.isNotEmpty()) {
                MochiListSection(
                    modifier = Modifier.padding(top = MochiDefaults.SectionSpacing),
                    header = "音景",
                    footer = if (showLayers) "各层音量独立可调" else null,
                ) {
                    MochiListRow(
                        title = "分层音量",
                        subtitle = if (showLayers) null else "${layers.count { it.enabled }} 层在播放",
                        value = if (showLayers) "收起" else "展开",
                        onClick = { showLayers = !showLayers },
                    )
                    if (showLayers) {
                        layers.forEach { layer ->
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(horizontal = 22.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text(
                                    text = layer.label,
                                    style = MochiTheme.textStyles.bodyMedium,
                                    modifier = Modifier.size(width = 56.dp, height = 20.dp),
                                )
                                MochiSlider(
                                    value = layer.volume,
                                    onValueChange = { onLayerVolume(layer.layerId, it) },
                                    modifier = Modifier.weight(1f),
                                    enabled = layer.enabled,
                                )
                                MochiSwitch(
                                    checked = layer.enabled,
                                    onCheckedChange = { onLayerToggle(layer.layerId) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (state.phase == FocusPhase.Interrupted && !state.autoSettle) {
        MochiDialog(
            visible = true,
            onDismissRequest = { onContinue() },
            title = "潮水正在退去",
            message = "这次专注离开过久。继续会按中断结算，纯度系数降到 0.8。",
            actions = persistentListOf(
                MochiDialogAction("放弃", MochiDialogActionRole.Destructive) { onAbandon() },
                MochiDialogAction("继续", MochiDialogActionRole.Cancel) { onContinue() },
            ),
        )
    }

    // 说明面板用库自带的面板状态控制开关，展开与收起都由面板自己跑动画。
    MochiSheet(state = guideSheet) {
        MochiSheetHeader("专注说明")
        MochiSheetContent {
            GuideBlock(
                title = "纯度",
                body = "纯度是这一轮里真正待在本应用里的时间占比。切到别的应用时那段时间不计入纯度，" +
                    "页面上会实时显示当前纯度。",
            )
            GuideBlock(
                title = "离场",
                body = "切到别的应用算一次离场。离开不足 10 秒不记录，熄屏不算离场，来电期间也不计时。",
            )
            GuideBlock(
                title = "强度",
                body = "温和只做记录，不打断你。标准会弹全屏提示，五秒后可以回来。" +
                    "严格会申请勿扰权限，离开立刻遮挡，需要手动确认。极限需要屏幕使用时间权限，可以直接限制指定应用。",
            )
            GuideBlock(
                title = "生长值",
                body = "结算按专注分钟数算。纯度 95% 以上按 1.15 倍，80% 以上按 1 倍，更低按 0.85 倍，" +
                    "中断按 0.8 倍。连续专注每多一天加 2%，最多加 20%。主动放弃没有生长值，只留下潮痕。" +
                    "每天上限 480 点，超出的部分折成贝壳。",
            )
            GuideBlock(
                title = "中断",
                body = "单次离开超过 1 分钟，累计离开超过 90 秒，或者离开达到 4 次，这轮专注判为中断。" +
                    "中断后可以继续也可以放弃，按 0.8 的纯度系数结算。",
            )
        }
    }

    if (paused) {
        Text(
            text = "已暂停",
            style = MochiTheme.textStyles.footnote,
            color = MochiTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(bottom = 12.dp),
        )
    }
}

/**
 * 说明面板里的一段话：一个小标题加一段正文。
 */
@Composable
private fun GuideBlock(title: String, body: String) {
    Column(verticalArrangement = Arrangement.spacedBy(MochiListDefaults.SupportingTextGap)) {
        Text(title, style = MochiTheme.textStyles.titleMedium)
        Text(
            text = body,
            style = MochiTheme.textStyles.bodyMedium,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
}
