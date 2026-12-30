package com.tideisle.feature.sound

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.data.model.MixEq
import ui.feice.mochi.basic.MochiButton
import com.tideisle.core.design.TideisleBarIds
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.basic.MochiHeroIconButton
import ui.feice.mochi.basic.MochiIconButton
import ui.feice.mochi.basic.MochiSlider
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme
import kotlin.math.roundToInt

/** EQ 三段的最大增益，单位 dB。 */
private const val EQ_RANGE: Float = 12f

/** EQ 三段的离散档数：25 档，即每档 1dB。 */
private const val EQ_STEPS: Int = 23

/** 混响的离散档数：21 档，即每档 5%。 */
private const val REVERB_STEPS: Int = 20

/**
 * 混音台页面。
 *
 * 组合里每条氛围各占一格：先调这条氛围自己的总音量，再逐层调。
 * 不同氛围之间互不影响，图书馆压着小雨也可以各调各的。
 *
 * 试听用 [onPreview] 触发，实际播放由上层交给 AudioMixer。
 *
 * @param state 页面状态，由 ViewModel 持有。
 * @param onAmbienceVolume 调整某条氛围的总音量，参数是氛围标识与音量。
 * @param onAmbienceRemove 把某条氛围移出组合。
 * @param onLayerVolume 调整某层音量，参数是氛围标识、层标识与音量。
 * @param onLayerToggle 开关某层，参数是氛围标识与层标识。
 * @param onEqChange 均衡或混响变化，参数是累计后的完整设置。
 * @param onPresetNameChange 预设名称输入。
 * @param onSavePreset 保存当前混音为预设。
 * @param onPreview 开始或停止试听。
 */
@Composable
fun MixerScreen(
    state: MixerUiState,
    onAmbienceVolume: (String, Float) -> Unit,
    onAmbienceRemove: (String) -> Unit,
    onLayerVolume: (String, String, Float) -> Unit,
    onLayerToggle: (String, String) -> Unit,
    onEqChange: (MixEq) -> Unit,
    onPresetNameChange: (String) -> Unit,
    onSavePreset: () -> Unit,
    onPreview: () -> Unit,
    modifier: Modifier = Modifier,
) {
    // 额度用完就不能再存新的了，用一行字说清楚，不用弹窗打断创作。
    val quotaReached = state.savedPresets.size >= state.freePresetQuota

    MochiLazyCompactTitleScaffold(
        title = "混音台",
        subtitle = "${state.ambiences.size} 条氛围同时在响",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
        actions = {
            // 从氛围库推开过来时，顶栏的混音台图标会连续变形成这里的「试听」。
            MochiBarButton(
                text = "试听",
                onClick = onPreview,
                navId = TideisleBarIds.PRIMARY,
            )
        },
    ) {
        item(key = "preview") {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(vertical = MochiDefaults.SectionSpacing),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                MochiHeroIconButton(onClick = onPreview) {
                    MochiLucideIcon(
                        name = if (state.playing) "pause" else "play",
                        contentDescription = if (state.playing) "停止试听" else "试听",
                    )
                }
                Spacer(Modifier.height(12.dp))
                Text(
                    text = if (state.playing) "正在试听" else "点按试听当前组合",
                    style = MochiTheme.textStyles.footnote,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // 组合里的氛围装在一张卡片里，氛围与氛围之间不再套卡片。
        item(key = "ambiences") {
            MochiListCard {
                state.ambiences.forEach { ambience ->
                    AmbienceBlock(
                        ambience = ambience,
                        onVolume = { onAmbienceVolume(ambience.id, it) },
                        onRemove = { onAmbienceRemove(ambience.id) },
                        onLayerVolume = { layerId, volume ->
                            onLayerVolume(ambience.id, layerId, volume)
                        },
                        onLayerToggle = { layerId -> onLayerToggle(ambience.id, layerId) },
                    )
                }
            }
        }

        item(key = "eq") {
            MochiListCard {
                EqRow(
                    label = "低频",
                    valueText = formatDecibel(state.eq.lowHz),
                    value = state.eq.lowHz,
                    onValueChange = { onEqChange(state.eq.copy(lowHz = it)) },
                )
                EqRow(
                    label = "中频",
                    valueText = formatDecibel(state.eq.midHz),
                    value = state.eq.midHz,
                    onValueChange = { onEqChange(state.eq.copy(midHz = it)) },
                )
                EqRow(
                    label = "高频",
                    valueText = formatDecibel(state.eq.highHz),
                    value = state.eq.highHz,
                    onValueChange = { onEqChange(state.eq.copy(highHz = it)) },
                )
                EqRow(
                    label = "混响",
                    valueText = "${(state.eq.reverb * 100).roundToInt()}%",
                    value = state.eq.reverb,
                    valueRange = 0f..1f,
                    steps = REVERB_STEPS,
                    onValueChange = { onEqChange(state.eq.copy(reverb = it)) },
                )
            }
        }

        item(key = "preset") {
            MochiListCard {
                Column(
                    modifier = Modifier.padding(
                        horizontal = MochiListDefaults.RowPadding,
                        vertical = 12.dp,
                    ),
                ) {
                    MochiTextField(
                        value = state.presetName,
                        onValueChange = onPresetNameChange,
                        placeholder = "预设名称",
                    )
                    Spacer(Modifier.height(12.dp))
                    MochiButton(
                        onClick = onSavePreset,
                        enabled = !quotaReached,
                    ) {
                        Text(text = "保存预设")
                    }
                    if (quotaReached) {
                        Spacer(Modifier.height(8.dp))
                        Text(
                            text = "免费预设已用满（${state.savedPresets.size}/${state.freePresetQuota}），" +
                                "删掉一个才能保存新的。",
                            style = MochiTheme.textStyles.footnote,
                            color = MochiTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
    }
}

/**
 * 一条氛围在混音台里的那一格。
 *
 * 先是这条氛围自己的总音量，往下才是它内部的层。
 */
@Composable
private fun AmbienceBlock(
    ambience: MixerAmbienceUi,
    onVolume: (Float) -> Unit,
    onRemove: () -> Unit,
    onLayerVolume: (String, Float) -> Unit,
    onLayerToggle: (String) -> Unit,
) {
    Column(
        modifier = Modifier.padding(
            horizontal = MochiListDefaults.RowPadding,
            vertical = 12.dp,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(text = ambience.title, style = MochiTheme.textStyles.body)
                Text(
                    text = ambience.description,
                    style = MochiTheme.textStyles.footnote,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = "${(ambience.volume * 100).roundToInt()}%",
                style = MochiTheme.textStyles.subhead,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.width(8.dp))
            MochiIconButton(onClick = onRemove) {
                MochiLucideIcon(name = "x", contentDescription = "移出组合")
            }
        }
        MochiSlider(
            value = ambience.volume,
            onValueChange = onVolume,
            valueRange = 0f..1f,
        )

        ambience.layers.forEach { layer ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = layer.label,
                    style = MochiTheme.textStyles.body,
                    modifier = Modifier.weight(1f),
                )
                Text(
                    text = "${(layer.volume * 100).roundToInt()}%",
                    style = MochiTheme.textStyles.subhead,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
                Spacer(Modifier.width(12.dp))
                MochiSwitch(
                    checked = layer.enabled,
                    onCheckedChange = { onLayerToggle(layer.layerId.name) },
                )
            }
            MochiSlider(
                value = layer.volume,
                onValueChange = { onLayerVolume(layer.layerId.name, it) },
                valueRange = 0f..1f,
            )
        }
    }
}

/**
 * 一行均衡滑块。
 *
 * 每次改动都基于当前 EQ 累计出新的设置再回调，
 * 这样四个滑块互不覆盖，父层拿到的始终是完整状态。
 */
@Composable
private fun EqRow(
    label: String,
    valueText: String,
    value: Float,
    onValueChange: (Float) -> Unit,
    valueRange: ClosedFloatingPointRange<Float> = -EQ_RANGE..EQ_RANGE,
    steps: Int = EQ_STEPS,
) {
    Column(
        modifier = Modifier.padding(
            horizontal = MochiListDefaults.RowPadding,
            vertical = 12.dp,
        ),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(text = label, style = MochiTheme.textStyles.body)
            Spacer(Modifier.weight(1f))
            Text(
                text = valueText,
                style = MochiTheme.textStyles.subhead,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        }
        MochiSlider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            origin = if (valueRange.start < 0f) 0f else null,
        )
    }
}

/** 把 dB 值写成带正负号的整数，方便一眼看出是加还是减。 */
private fun formatDecibel(value: Float): String {
    val rounded = value.roundToInt()
    return if (rounded > 0) "+$rounded dB" else "$rounded dB"
}
