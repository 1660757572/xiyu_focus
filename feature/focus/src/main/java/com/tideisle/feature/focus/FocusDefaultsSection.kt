package com.tideisle.feature.focus

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.tideisle.core.data.model.FocusIntensity
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiDropdown
import ui.feice.mochi.basic.MochiItem
import ui.feice.mochi.basic.MochiSheet
import ui.feice.mochi.basic.MochiSheetContent
import ui.feice.mochi.basic.MochiSheetDetent
import ui.feice.mochi.basic.MochiSheetHeader
import ui.feice.mochi.basic.Text
import ui.feice.mochi.basic.rememberMochiSheetState
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection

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
 * 现在默认时长用滚轮改，默认强度用弹出菜单改，改动通过回调抛给上层落盘，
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
    // 面板只有半屏一档：滚轮本身不高，摊开成全屏反而空。
    val durationSheet = rememberMochiSheetState(
        detents = listOf(MochiSheetDetent.Medium),
        initial = MochiSheetDetent.Medium,
    )
    var intensityMenuOpen by remember { mutableStateOf(false) }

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
            subtitle = "离开时怎么提醒你",
            trailing = {
                // 强度只有四档，弹出菜单比分段选择器省地方，也不占满整行。
                MochiDropdown(
                    expanded = intensityMenuOpen,
                    onExpandedChange = { intensityMenuOpen = it },
                    items = persistentListOf(
                        MochiItem(label = FocusIntensity.Gentle.label),
                        MochiItem(label = FocusIntensity.Standard.label),
                        MochiItem(label = FocusIntensity.Strict.label),
                        MochiItem(label = FocusIntensity.Extreme.label),
                    ),
                    onItemClick = { index ->
                        onDefaultIntensityChange(FocusIntensity.entries[index])
                        intensityMenuOpen = false
                    },
                    selectedIndex = state.defaultIntensity.ordinal,
                    buttonContent = {
                        Text(state.defaultIntensity.label)
                    },
                )
            },
        )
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
