package com.tideisle.focus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.design.TideisleAppearance
import com.tideisle.core.design.TideisleColorSource
import com.tideisle.core.design.TideisleDarkMode
import com.tideisle.core.design.TideisleGlass
import com.tideisle.core.design.TideisleListStyle
import com.tideisle.core.design.TideisleTabLabelPosition
import com.tideisle.core.design.TideisleTabLabels
import com.tideisle.core.design.TideisleTheme
import com.tideisle.core.design.TideisleTopBar
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSlider
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiLookScope
import ui.feice.mochi.theme.MochiTheme

/**
 * 「外观」二级页。
 *
 * mochi 的外观能力在这里全部开放：三套配色、液态玻璃、顶栏样式、莫奈取色、
 * 对比度、深浅色、纯黑深色与列表样式。
 *
 * 每一段都是一张卡片，但每张卡片各自是一个函数，
 * 这样单屏里不会出现一长串等重的卡片。
 *
 * @param appearance 当前外观设置。
 * @param onAppearanceChange 改了一项设置。参数是新的整份设置。
 * @param onBack 返回键。
 * @param modifier 作用在整页上。
 */
@Composable
fun AppearanceScreen(
    appearance: TideisleAppearance,
    onAppearanceChange: (TideisleAppearance) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyLargeTitleScaffold(
        title = "外观",
        subtitle = "改完立即生效",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        item(key = "appearance-theme") {
            AppearanceThemeSection(
                selected = appearance.theme,
                onSelect = { onAppearanceChange(appearance.copy(theme = it)) },
            )
        }
        item(key = "appearance-glass") {
            AppearanceGlassSection(
                selected = appearance.glass,
                onSelect = { onAppearanceChange(appearance.copy(glass = it)) },
            )
        }
        item(key = "appearance-topbar") {
            AppearanceTopBarSection(
                selected = appearance.topBar,
                onSelect = { onAppearanceChange(appearance.copy(topBar = it)) },
            )
        }
        item(key = "appearance-color") {
            AppearanceColorSection(
                source = appearance.colorSource,
                contrast = appearance.contrast,
                onSourceChange = { onAppearanceChange(appearance.copy(colorSource = it)) },
                onContrastChange = { onAppearanceChange(appearance.copy(contrast = it)) },
            )
        }
        item(key = "appearance-shade") {
            AppearanceShadeSection(
                darkMode = appearance.darkMode,
                pureBlackDark = appearance.pureBlackDark,
                onDarkModeChange = { onAppearanceChange(appearance.copy(darkMode = it)) },
                onPureBlackChange = { onAppearanceChange(appearance.copy(pureBlackDark = it)) },
            )
        }
        item(key = "appearance-list") {
            AppearanceListSection(
                selected = appearance.listStyle,
                onSelect = { onAppearanceChange(appearance.copy(listStyle = it)) },
            )
        }
        item(key = "appearance-tab") {
            AppearanceTabSection(
                labels = appearance.tabLabels,
                position = appearance.tabLabelPosition,
                collapseOnScroll = appearance.tabCollapseOnScroll,
                onLabelsChange = { onAppearanceChange(appearance.copy(tabLabels = it)) },
                onPositionChange = { onAppearanceChange(appearance.copy(tabLabelPosition = it)) },
                onCollapseChange = { onAppearanceChange(appearance.copy(tabCollapseOnScroll = it)) },
            )
        }
    }
}

/**
 * 三套配色。
 *
 * 每套用自己的作用域预览图标，预览不影响外层正在使用的主题。
 */
@Composable
private fun AppearanceThemeSection(
    selected: TideisleTheme,
    onSelect: (TideisleTheme) -> Unit,
) {
    MochiListSection(header = "配色", footer = "三套都是 mochi 自带的完整外观") {
        TideisleTheme.entries.forEach { option ->
            MochiListRow(
                title = option.displayName,
                subtitle = option.description,
                // 单选列表要在行尾画出对勾：
                // 只给 selected 的话读屏能读到，界面上却看不出当前用的是哪一套。
                checked = selected == option,
                selected = selected == option,
                onClick = { onSelect(option) },
                leading = {
                    MochiLookScope(option.look) {
                        MochiLucideIcon(
                            name = when (option) {
                                TideisleTheme.Mochi -> "waves-horizontal"
                                TideisleTheme.Ios -> "circle"
                                TideisleTheme.Nothing -> "square"
                            },
                            contentDescription = null,
                        )
                    }
                },
            )
        }
    }
}

/** 液态玻璃。 */
@Composable
private fun AppearanceGlassSection(
    selected: TideisleGlass,
    onSelect: (TideisleGlass) -> Unit,
) {
    MochiListSection(header = "玻璃效果", footer = "关掉后栏与面板改用纯色") {
        Column(Modifier.padding(horizontal = MochiListDefaults.TextRowPadding)) {
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            MochiSegmentedControl(
                selectedIndex = TideisleGlass.entries.indexOf(selected),
                onSelect = { onSelect(TideisleGlass.entries[it]) },
                items = persistentListOf("无", "标准", "厚实", "蓝染"),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MochiListDefaults.RowVerticalPadding))
        }
    }
}

/**
 * 顶栏样式。
 *
 * 选项有五个，横排放不下，改成一列勾选。
 */
@Composable
private fun AppearanceTopBarSection(
    selected: TideisleTopBar,
    onSelect: (TideisleTopBar) -> Unit,
) {
    MochiListSection(header = "顶栏样式", footer = "内容滚到顶栏后面时的表现") {
        TideisleTopBar.entries.forEach { option ->
            MochiListRow(
                title = topBarLabel(option),
                checked = selected == option,
                selected = selected == option,
                onClick = { onSelect(option) },
            )
        }
    }
}

/** 配色来源与对比度。 */
@Composable
private fun AppearanceColorSection(
    source: TideisleColorSource,
    contrast: Float,
    onSourceChange: (TideisleColorSource) -> Unit,
    onContrastChange: (Float) -> Unit,
) {
    MochiListSection(
        header = "颜色",
        footer = "壁纸取色在 Android 12 以下取不到，会回落到品牌色",
    ) {
        Column(Modifier.padding(horizontal = MochiListDefaults.TextRowPadding)) {
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            MochiSegmentedControl(
                selectedIndex = TideisleColorSource.entries.indexOf(source),
                onSelect = { onSourceChange(TideisleColorSource.entries[it]) },
                items = persistentListOf("品牌色", "壁纸取色"),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            Text(
                text = "对比度 ${(contrast * 100).toInt()}%",
                style = ui.feice.mochi.theme.MochiTheme.textStyles.subhead,
            )
            Spacer(Modifier.height(8.dp))
            MochiSlider(
                value = contrast,
                onValueChange = onContrastChange,
                valueRange = 0f..1f,
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MochiListDefaults.RowVerticalPadding))
        }
    }
}

/** 深浅模式与纯黑深色。 */
@Composable
private fun AppearanceShadeSection(
    darkMode: TideisleDarkMode,
    pureBlackDark: Boolean?,
    onDarkModeChange: (TideisleDarkMode) -> Unit,
    onPureBlackChange: (Boolean?) -> Unit,
) {
    MochiListSection(
        header = "深浅色",
        footer = "切换深浅色会从手指处揭开新的一层",
    ) {
        Column(Modifier.padding(horizontal = MochiListDefaults.TextRowPadding)) {
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            MochiSegmentedControl(
                selectedIndex = TideisleDarkMode.entries.indexOf(darkMode),
                onSelect = { onDarkModeChange(TideisleDarkMode.entries[it]) },
                items = persistentListOf("跟随系统", "浅色", "深色"),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            Text(
                text = "深色背景",
                style = ui.feice.mochi.theme.MochiTheme.textStyles.subhead,
            )
            Spacer(Modifier.height(8.dp))
            MochiSegmentedControl(
                selectedIndex = when (pureBlackDark) {
                    null -> 0
                    true -> 1
                    false -> 2
                },
                onSelect = {
                    onPureBlackChange(
                        when (it) {
                            0 -> null
                            1 -> true
                            else -> false
                        },
                    )
                },
                items = persistentListOf("自动", "纯黑", "不用纯黑"),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MochiListDefaults.RowVerticalPadding))
        }
    }
}

/** 列表样式。 */
@Composable
private fun AppearanceListSection(
    selected: TideisleListStyle,
    onSelect: (TideisleListStyle) -> Unit,
) {
    MochiListSection(header = "列表样式") {
        Column(Modifier.padding(horizontal = MochiListDefaults.TextRowPadding)) {
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            MochiSegmentedControl(
                selectedIndex = TideisleListStyle.entries.indexOf(selected),
                onSelect = { onSelect(TideisleListStyle.entries[it]) },
                items = persistentListOf("整张卡片", "每行分开"),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MochiListDefaults.RowVerticalPadding))
        }
    }
}

/** 顶栏样式的显示名。 */
private fun topBarLabel(option: TideisleTopBar): String = when (option) {
    TideisleTopBar.None -> "无效果"
    TideisleTopBar.Frosted -> "均匀磨砂"
    TideisleTopBar.GradientBlur -> "渐进式模糊"
    TideisleTopBar.SolidFade -> "纯色渐隐"
    TideisleTopBar.TranslucentFade -> "半透明渐隐"
}

/**
 * 标签栏。
 *
 * 标签栏的文字有三种显示方式，位置有两种排法，
 * 外加一个「滚动时收起」的开关，三样都交给库里的标签栏行为去执行。
 */
@Composable
private fun AppearanceTabSection(
    labels: TideisleTabLabels,
    position: TideisleTabLabelPosition,
    collapseOnScroll: Boolean,
    onLabelsChange: (TideisleTabLabels) -> Unit,
    onPositionChange: (TideisleTabLabelPosition) -> Unit,
    onCollapseChange: (Boolean) -> Unit,
) {
    MochiListSection(header = "标签栏", footer = "文字放在图标右边时，只有选中的那一项会展开文字") {
        TideisleTabLabels.entries.forEach { option ->
            MochiListRow(
                title = option.label,
                checked = labels == option,
                selected = labels == option,
                onClick = { onLabelsChange(option) },
            )
        }
        Column(Modifier.padding(horizontal = MochiListDefaults.TextRowPadding)) {
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            Text(
                text = "文字位置",
                style = MochiTheme.textStyles.subhead,
            )
            Spacer(Modifier.height(8.dp))
            MochiSegmentedControl(
                selectedIndex = TideisleTabLabelPosition.entries.indexOf(position),
                onSelect = { onPositionChange(TideisleTabLabelPosition.entries[it]) },
                items = persistentListOf(
                    TideisleTabLabelPosition.Below.label,
                    TideisleTabLabelPosition.Beside.label,
                ),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
        }
        MochiListRow(
            title = "滚动时收起标签栏",
            subtitle = "往下翻内容时标签栏缩起来，往上翻时回来",
            trailing = {
                MochiSwitch(
                    checked = collapseOnScroll,
                    onCheckedChange = onCollapseChange,
                )
            },
        )
    }
}
