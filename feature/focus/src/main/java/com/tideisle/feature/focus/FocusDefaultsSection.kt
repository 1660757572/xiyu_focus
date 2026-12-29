package com.tideisle.feature.focus

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.tideisle.core.data.model.FocusIntensity
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiDefaults

/**
 * 设置页「专注」分组的状态。
 *
 * @property defaultDurationMin 默认时长（分钟）。新建专注时带出这个时长。
 * @property defaultIntensity 默认强度档位。新建专注时带出这个档位。
 */
data class FocusDefaultsUiState(
    val defaultDurationMin: Int = 25,
    val defaultIntensity: FocusIntensity = FocusIntensity.Standard,
)

/**
 * 设置页的「专注」分组。
 *
 * 原来这两行是只读的：默认强度写着「标准」，默认时长写着「25 分钟」，用户改不了。
 * 现在默认时长用滚轮改，默认强度用分段选择器改，改动通过回调抛给上层落盘，
 * feature 层不碰存储。
 *
 * @param state 分组的状态。
 * @param onDefaultDurationChange 默认时长变了。参数是分钟。
 * @param onDefaultIntensityChange 默认强度变了。参数是新的档位。
 * @param modifier 作用在这一组上。
 */
@Composable
fun FocusDefaultsSection(
    state: FocusDefaultsUiState,
    onDefaultDurationChange: (Int) -> Unit,
    onDefaultIntensityChange: (FocusIntensity) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 滚轮放在面板里：一行的高度放不下滚轮，行内滚动会挤掉标题。
    val durationSheet = rememberMochiSheetState()

    MochiListSection(
        modifier = modifier,
        header = "专注",
        footer = "新建专注时会带出这里的时长和强度",
    ) {
        MochiListRow(
            title = "默认时长",
            subtitle = "新建专注时带出这个时长",
            value = "${state.defaultDurationMin} 分钟",
            onClick = { durationSheet.show() },
            chevron = true,
        )
        MochiListRow(
            title = "默认强度",
            value = state.defaultIntensity.label,
        )
        Column(Modifier.padding(horizontal = MochiListDefaults.TextRowPadding)) {
            // 分段选择器上方补出与其它区块一致的竖向间距。
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            MochiSegmentedControl(
                selectedIndex = state.defaultIntensity.ordinal,
                onSelect = { onDefaultIntensityChange(FocusIntensity.entries[it]) },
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

    MochiSheet(state = durationSheet) {
        MochiSheetHeader(
            title = "默认时长",
            actions = {
                // 面板顶栏右侧按规范放文字按钮，和「关闭」这类图标按钮同一套外观。
                MochiBarButton(text = "完成", onClick = { durationSheet.hide() })
            },
        )
        MochiSheetContent {
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                FocusDurationWheel(
                    minutes = state.defaultDurationMin,
                    onMinutesChange = onDefaultDurationChange,
                )
            }
        }
    }
}
