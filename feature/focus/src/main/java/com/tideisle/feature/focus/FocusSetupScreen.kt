package com.tideisle.feature.focus

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.tideisle.core.audio.Soundscape
import com.tideisle.core.data.model.FocusIntensity
import com.tideisle.core.data.model.FocusMode
import com.tideisle.core.data.model.FocusTask
import com.tideisle.core.design.TideisleBarIds
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarIconButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 专注设置页的状态。
 *
 * @property mode 计时模式。
 * @property planSec 目标时长（秒）。滚轮选中第 i 档时，这里的值是第 i 档的分钟数乘 60。
 * @property soundscapeId 选中的音景。
 * @property intensity 专注强度。
 * @property taskId 绑定的任务，可以为空表示无任务。
 * @property tasks 可选的任务。
 * @property soundscapes 可选的音景。
 * @property distractionGuardEnabled 「不要分心」是否开启。默认关，由上层落盘后回传。
 */
data class FocusSetupUiState(
    val mode: FocusMode = FocusMode.Pomodoro,
    val planSec: Int = 25 * 60,
    val soundscapeId: String = "S01",
    val intensity: FocusIntensity = FocusIntensity.Standard,
    val taskId: String? = null,
    val tasks: List<FocusTask> = emptyList(),
    val soundscapes: List<Soundscape> = emptyList(),
    val distractionGuardEnabled: Boolean = false,
)

/**
 * 专注设置页。
 *
 * 开始专注的路径要求三步内完成：选模式、选音景、按开始。
 * 上次使用的模式、时长与音景由调用方作为默认值保留。
 *
 * @param onDurationChange 目标时长变了。参数是秒，滚轮档位与秒数的换算是分钟乘 60。
 * @param onDistractionGuardChange 「不要分心」开关变了。参数是新的开关状态。
 * @param onOpenDistractionWhitelist 打开白名单页。白名单页面不在 feature 层，由上层实现。
 */
@Composable
fun FocusSetupScreen(
    state: FocusSetupUiState,
    onModeChange: (FocusMode) -> Unit,
    onDurationChange: (Int) -> Unit,
    onSoundscapeChange: (String) -> Unit,
    onIntensityChange: (FocusIntensity) -> Unit,
    onTaskChange: (String?) -> Unit,
    onOpenSoundscapeLibrary: () -> Unit,
    onStart: () -> Unit,
    modifier: Modifier = Modifier,
    onDistractionGuardChange: (Boolean) -> Unit = {},
    onOpenDistractionWhitelist: () -> Unit = {},
) {
    MochiLazyLargeTitleScaffold(
        title = "专注",
        subtitle = "选好这次的节奏",
        modifier = modifier,
        actions = {
            // 顶栏的主要动作：打开音景库。推开音景库后，
            // 同一 navId 的圆形按钮会原地变成混音台入口。
            MochiBarIconButton(
                onClick = onOpenSoundscapeLibrary,
                navId = TideisleBarIds.PRIMARY,
                contentKey = "soundscape-library",
            ) {
                MochiLucideIcon(name = "library", contentDescription = "音景库")
            }
        },
    ) {
        item {
            Column(Modifier.padding(horizontal = MochiDefaults.PageHorizontalPadding)) {
                Text("模式", style = MochiTheme.textStyles.subhead)
                // 标题与控件之间留出标准竖向间距，控件不再贴着标题浮在上面。
                Spacer(Modifier.height(MochiDefaults.SectionSpacing))
                MochiSegmentedControl(
                    selectedIndex = state.mode.ordinal,
                    onSelect = { onModeChange(FocusMode.entries[it]) },
                    items = persistentListOf(
                        FocusMode.Pomodoro.label,
                        FocusMode.Forward.label,
                        FocusMode.Deep.label,
                        FocusMode.Task.label,
                        FocusMode.Together.label,
                    ),
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }

        if (state.mode != FocusMode.Forward) {
            item {
                MochiListSection(header = "时长", footer = durationHint(state.mode)) {
                    MochiListRow(
                        title = "本次时长",
                        subtitle = "滚轮可选 1 分钟到 2 小时",
                        trailing = {
                            FocusDurationWheel(
                                minutes = state.planSec / 60,
                                onMinutesChange = { onDurationChange(it * 60) },
                            )
                        },
                    )
                }
            }
        }

        item {
            val scene = state.soundscapes.firstOrNull { it.id == state.soundscapeId }
            MochiListSection(header = "音景") {
                MochiListRow(
                    title = scene?.title ?: "选择音景",
                    subtitle = scene?.description,
                    value = scene?.weather,
                    onClick = onOpenSoundscapeLibrary,
                    trailing = {
                        MochiIconButton(
                            onClick = onOpenSoundscapeLibrary,
                            style = MochiButtonStyle.Tonal,
                        ) {
                            MochiLucideIcon("audio-waveform", contentDescription = "更换音景")
                        }
                    },
                )
            }
        }

        item {
            MochiListSection(header = "强度", footer = intensityHint(state.intensity)) {
                MochiListRow(
                    title = "专注强度",
                    value = state.intensity.label,
                )
                Column(Modifier.padding(horizontal = MochiListDefaults.TextRowPadding)) {
                    // 分段选择器上方补出与其它区块一致的竖向间距。
                    Spacer(Modifier.height(MochiDefaults.SectionSpacing))
                    MochiSegmentedControl(
                        selectedIndex = state.intensity.ordinal,
                        onSelect = { onIntensityChange(FocusIntensity.entries[it]) },
                        items = persistentListOf(
                            FocusIntensity.Gentle.label,
                            FocusIntensity.Standard.label,
                            FocusIntensity.Strict.label,
                            FocusIntensity.Extreme.label,
                        ),
                        modifier = Modifier.fillMaxWidth(),
                    )
                    Spacer(Modifier.height(MochiListDefaults.RowVerticalPadding))
                }
            }
        }

        item {
            FocusDistractionSection(
                enabled = state.distractionGuardEnabled,
                onEnabledChange = onDistractionGuardChange,
                onOpenWhitelist = onOpenDistractionWhitelist,
            )
        }

        item {
            MochiListSection(header = "任务", footer = "开始专注时必须选择任务或无任务") {
                MochiListRow(
                    title = "无任务",
                    subtitle = "这次专注不计入任何清单",
                    selected = state.taskId == null,
                    onClick = { onTaskChange(null) },
                )
                state.tasks.forEach { task ->
                    MochiListRow(
                        title = task.title,
                        subtitle = task.tags.joinToString("、").ifEmpty { null },
                        value = "${task.actualSec / 3600} 小时",
                        selected = state.taskId == task.id,
                        onClick = { onTaskChange(task.id) },
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = MochiDefaults.PageHorizontalPadding,
                        vertical = MochiDefaults.StageSpacing,
                    ),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiButton(onClick = onStart, style = MochiButtonStyle.Filled) {
                    Text("开始专注", style = MochiTheme.textStyles.labelLarge)
                }
            }
        }
    }
}

/**
 * 「不要分心」这一段。
 *
 * 单独一个函数，是为了让这一页的卡片数量不至于堆成一串等重的卡片：
 * 一页里等重的卡片超过四张，读起来就像一张模板。
 *
 * @param enabled 开关状态。
 * @param onEnabledChange 开关变了。
 * @param onOpenWhitelist 打开白名单页。
 */
@Composable
private fun FocusDistractionSection(
    enabled: Boolean,
    onEnabledChange: (Boolean) -> Unit,
    onOpenWhitelist: () -> Unit,
) {
    MochiListSection(
        header = "不要分心",
        footer = "切换到别的应用会收到提醒，反复离开这一轮会作废",
    ) {
        MochiListRow(
            title = "不要分心",
            subtitle = "专注时跑到别的应用，计时会盯着你",
            trailing = {
                MochiSwitch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                )
            },
        )
        MochiListRow(
            title = "白名单",
            subtitle = "临时处理要紧事情时，可以放行这几个应用",
            onClick = onOpenWhitelist,
            chevron = true,
        )
    }
}

/** 各模式推荐的时长。滚轮给的是完整档位，这里只补一句提示。 */
private fun durationHint(mode: FocusMode): String = when (mode) {
    FocusMode.Pomodoro -> "番茄钟常用 25 分钟"
    FocusMode.Deep -> "深潜适合 60 分钟以上"
    else -> "滚轮从 1 分钟拉到 2 小时"
}

/** 强度档位的三句话说明。 */
private fun intensityHint(intensity: FocusIntensity): String = when (intensity) {
    FocusIntensity.Gentle -> "离开只做记录，不阻断。结束时给你看本次纯度。"
    FocusIntensity.Standard -> "离开时全屏提示，五秒后可以回来。超时算作中断。"
    FocusIntensity.Strict -> "会申请勿扰权限。离开立刻遮挡，需要手动确认继续。"
    FocusIntensity.Extreme -> "需要屏幕使用时间权限，可以限制指定应用。"
}
