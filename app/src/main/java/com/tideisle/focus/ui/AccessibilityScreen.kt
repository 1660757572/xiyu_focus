package com.tideisle.focus.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tideisle.core.design.TideisleAppearance
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold

/**
 * 「无障碍」二级页。
 *
 * 字号与高对比度都要真的生效：字号改的是整页文字缩放，
 * 高对比度改的是配色本身，不是只换一个开关。
 *
 * @param fontScale 字号档位，0 小、1 中、2 大。
 * @param highContrast 高对比度是否开着。
 * @param onFontScaleChange 字号档位变了。
 * @param onHighContrastChange 高对比度开关变了。
 * @param onBack 返回键。
 * @param modifier 作用在整页上。
 */
@Composable
fun AccessibilityScreen(
    fontScale: Int,
    highContrast: Boolean,
    onFontScaleChange: (Int) -> Unit,
    onHighContrastChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyLargeTitleScaffold(
        title = "无障碍",
        subtitle = "字号与对比度",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        item(key = "accessibility-text") {
            MochiListSection(
                header = "文字",
                footer = "字号改的是整页文字缩放，版式不会散",
            ) {
                MochiListRow(
                    title = "字号",
                    // 分段选择器放在行尾：跟在标题后面会挤在左边，右对齐才看得出是三档。
                    trailing = {
                        MochiSegmentedControl(
                            selectedIndex = fontScale.coerceIn(0, 2),
                            onSelect = onFontScaleChange,
                            items = persistentListOf("小", "中", "大"),
                        )
                    },
                )
            }
        }
        item(key = "accessibility-contrast") {
            MochiListSection(header = "视觉", footer = "高对比度同时用形状与图标区分状态，不只靠颜色") {
                MochiListRow(
                    title = "高对比度",
                    subtitle = "配色换成高对比度那套",
                    trailing = {
                        MochiSwitch(
                            checked = highContrast,
                            onCheckedChange = onHighContrastChange,
                        )
                    },
                )
            }
        }
    }
}

/**
 * 无障碍页里的高对比度开关要改的是外观里那一份。
 *
 * 单独写出来是为了让调用方少写一次 copy：
 * 外观是整套设置，无障碍页改的只是其中一项。
 */
fun TideisleAppearance.withHighContrast(value: Boolean): TideisleAppearance =
    copy(highContrast = value)
