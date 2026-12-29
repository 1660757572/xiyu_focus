package com.tideisle.focus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.data.model.FocusIntensity
import com.tideisle.core.data.settings.NotificationSettings
import com.tideisle.core.design.TideisleAppearance
import com.tideisle.feature.focus.FocusDefaultsSection
import com.tideisle.feature.focus.FocusDefaultsUiState
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiStepper
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiDefaults

/**
 * 「我的」页的状态。
 *
 * @property appearance 当前整套外观设置。外观页改的就是这一份。
 * @property notifications 各类通知的开关。
 * @property defaultDurationMin 默认时长（分钟）。
 * @property defaultIntensity 默认强度档位。
 * @property audioOnLaunch 进入应用就播放音景。
 * @property audioDuringFocus 专注过程中播放音景。
 * @property distractionGuard 「不要分心」是否开启。
 * @property distractionGraceSec 「不要分心」的宽限期（秒）。
 * @property distractionMaxLeaves 允许的离开次数。
 * @property whitelistCount 白名单里的应用数量。
 * @property fontScale 字号档位，0 小、1 中、2 大。
 * @property socialEnabled 社交功能开关。
 */
data class SettingsUiState(
    val appearance: TideisleAppearance = TideisleAppearance.Default,
    val notifications: NotificationSettings = NotificationSettings(
        start = true,
        breakEnd = true,
        report = true,
        visit = false,
        streak = false,
    ),
    val defaultDurationMin: Int = 25,
    val defaultIntensity: FocusIntensity = FocusIntensity.Standard,
    val audioOnLaunch: Boolean = false,
    val audioDuringFocus: Boolean = true,
    val distractionGuard: Boolean = false,
    val distractionGraceSec: Int = 45,
    val distractionMaxLeaves: Int = 4,
    val whitelistCount: Int = 0,
    val fontScale: Int = 1,
    val socialEnabled: Boolean = true,
)

/**
 * 「我的」页。
 *
 * 外观与权限收进二级页，这一页只留入口。
 * 账号相关的设置暂时拿掉，社交只留一个总开关。
 *
 * 每一段都是一张卡片，但每张卡片各自是一个函数，
 * 单屏里不会堆出一长串等重的卡片。
 *
 * @param state 页面状态。
 * @param onOpenAppearance 打开外观页。
 * @param onOpenPermissions 打开权限页。
 * @param onOpenWhitelist 打开白名单页。
 * @param onAppearanceChange 改了一项外观设置。
 * @param onNotificationChange 通知开关变了。
 * @param onDefaultDurationChange 默认时长变了，单位分钟。
 * @param onDefaultIntensityChange 默认强度变了。
 * @param onAudioOnLaunchChange 进入应用即播放的开关变了。
 * @param onAudioDuringFocusChange 专注时播放的开关变了。
 * @param onDistractionGuardChange 「不要分心」的开关变了。
 * @param onDistractionGraceChange 宽限期变了，单位秒。
 * @param onDistractionMaxLeavesChange 允许的离开次数变了。
 * @param onFontScaleChange 字号档位变了。
 * @param onSocialEnabledChange 社交开关变了。
 * @param modifier 作用在整页上。
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onOpenAppearance: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenWhitelist: () -> Unit,
    onAppearanceChange: (TideisleAppearance) -> Unit,
    onNotificationChange: (NotificationSettings) -> Unit,
    onDefaultDurationChange: (Int) -> Unit,
    onDefaultIntensityChange: (FocusIntensity) -> Unit,
    onAudioOnLaunchChange: (Boolean) -> Unit,
    onAudioDuringFocusChange: (Boolean) -> Unit,
    onDistractionGuardChange: (Boolean) -> Unit,
    onDistractionGraceChange: (Int) -> Unit,
    onDistractionMaxLeavesChange: (Int) -> Unit,
    onFontScaleChange: (Int) -> Unit,
    onSocialEnabledChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyLargeTitleScaffold(
        title = "我的",
        subtitle = "汐屿 Tideisle",
        modifier = modifier,
    ) {
        item(key = "settings-entry") {
            SettingsEntrySection(
                appearanceName = state.appearance.theme.displayName,
                onOpenAppearance = onOpenAppearance,
                onOpenPermissions = onOpenPermissions,
            )
        }
        item(key = "settings-notification") {
            SettingsNotificationSection(
                state = state.notifications,
                onChange = onNotificationChange,
            )
        }
        item(key = "settings-focus") {
            FocusDefaultsSection(
                state = FocusDefaultsUiState(
                    defaultDurationMin = state.defaultDurationMin,
                    defaultIntensity = state.defaultIntensity,
                ),
                onDefaultDurationChange = onDefaultDurationChange,
                onDefaultIntensityChange = onDefaultIntensityChange,
            )
        }
        item(key = "settings-audio") {
            SettingsAudioSection(
                onLaunch = state.audioOnLaunch,
                duringFocus = state.audioDuringFocus,
                onLaunchChange = onAudioOnLaunchChange,
                onDuringFocusChange = onAudioDuringFocusChange,
            )
        }
        item(key = "settings-distraction") {
            SettingsDistractionSection(
                enabled = state.distractionGuard,
                graceSec = state.distractionGraceSec,
                maxLeaves = state.distractionMaxLeaves,
                whitelistCount = state.whitelistCount,
                onEnabledChange = onDistractionGuardChange,
                onGraceChange = onDistractionGraceChange,
                onMaxLeavesChange = onDistractionMaxLeavesChange,
                onOpenWhitelist = onOpenWhitelist,
            )
        }
        item(key = "settings-accessibility") {
            SettingsAccessibilitySection(
                fontScale = state.fontScale,
                highContrast = state.appearance.highContrast,
                onFontScaleChange = onFontScaleChange,
                onHighContrastChange = { onAppearanceChange(state.appearance.copy(highContrast = it)) },
            )
        }
        item(key = "settings-social") {
            SettingsSocialSection(
                enabled = state.socialEnabled,
                onChange = onSocialEnabledChange,
            )
        }
    }
}

/**
 * 外观与权限的入口。
 *
 * 这两件事都要进二级页才放得下，放在一级页会把整页撑成一串目录。
 */
@Composable
private fun SettingsEntrySection(
    appearanceName: String,
    onOpenAppearance: () -> Unit,
    onOpenPermissions: () -> Unit,
) {
    MochiListSection {
        MochiListRow(
            title = "外观",
            subtitle = "配色、玻璃、顶栏样式与深浅色",
            value = appearanceName,
            onClick = onOpenAppearance,
            chevron = true,
        )
        MochiListRow(
            title = "权限",
            subtitle = "每一项权限的用途与获取方式",
            onClick = onOpenPermissions,
            chevron = true,
        )
    }
}

/** 通知开关。 */
@Composable
private fun SettingsNotificationSection(
    state: NotificationSettings,
    onChange: (NotificationSettings) -> Unit,
) {
    MochiListSection(header = "通知", footer = "专注期间不推送任何通知") {
        MochiListRow(
            title = "开始提醒",
            trailing = {
                MochiSwitch(
                    checked = state.start,
                    onCheckedChange = { onChange(state.copy(start = it)) },
                )
            },
        )
        MochiListRow(
            title = "休息结束",
            trailing = {
                MochiSwitch(
                    checked = state.breakEnd,
                    onCheckedChange = { onChange(state.copy(breakEnd = it)) },
                )
            },
        )
        MochiListRow(
            title = "周报",
            trailing = {
                MochiSwitch(
                    checked = state.report,
                    onCheckedChange = { onChange(state.copy(report = it)) },
                )
            },
        )
        MochiListRow(
            title = "好友参观",
            trailing = {
                MochiSwitch(
                    checked = state.visit,
                    onCheckedChange = { onChange(state.copy(visit = it)) },
                )
            },
        )
        MochiListRow(
            title = "连续天数将断",
            trailing = {
                MochiSwitch(
                    checked = state.streak,
                    onCheckedChange = { onChange(state.copy(streak = it)) },
                )
            },
        )
    }
}

/**
 * 音景播放。
 *
 * 之前音景一进应用就自己响起来，用户找不到关掉的地方。
 * 现在有两个开关：一个管进应用时，一个管专注时，都摆在明面上。
 */
@Composable
private fun SettingsAudioSection(
    onLaunch: Boolean,
    duringFocus: Boolean,
    onLaunchChange: (Boolean) -> Unit,
    onDuringFocusChange: (Boolean) -> Unit,
) {
    MochiListSection(header = "音景", footer = "两个开关都关掉时，应用不会发出任何声音") {
        MochiListRow(
            title = "进入应用即播放",
            subtitle = "打开后一进来就响起来",
            trailing = {
                MochiSwitch(
                    checked = onLaunch,
                    onCheckedChange = onLaunchChange,
                )
            },
        )
        MochiListRow(
            title = "专注时播放",
            subtitle = "专注计时期间播放选中的音景",
            trailing = {
                MochiSwitch(
                    checked = duringFocus,
                    onCheckedChange = onDuringFocusChange,
                )
            },
        )
    }
}

/**
 * 「不要分心」。
 *
 * 阈值分两档：宽限期决定多久算离开，允许次数决定离开几次就作废这一轮。
 */
@Composable
private fun SettingsDistractionSection(
    enabled: Boolean,
    graceSec: Int,
    maxLeaves: Int,
    whitelistCount: Int,
    onEnabledChange: (Boolean) -> Unit,
    onGraceChange: (Int) -> Unit,
    onMaxLeavesChange: (Int) -> Unit,
    onOpenWhitelist: () -> Unit,
) {
    MochiListSection(
        header = "不要分心",
        footer = "需要系统授予使用情况访问权限才有效",
    ) {
        MochiListRow(
            title = "离开时提醒并终止",
            subtitle = "跑到别的应用就提醒，超限就结束这一轮",
            trailing = {
                MochiSwitch(
                    checked = enabled,
                    onCheckedChange = onEnabledChange,
                )
            },
        )
        MochiListRow(
            title = "宽限期",
            subtitle = "离开不超过这么久还算在宽限内",
            value = "$graceSec 秒",
        )
        Column(Modifier.padding(horizontal = MochiListDefaults.TextRowPadding)) {
            Spacer(Modifier.height(MochiDefaults.SectionSpacing))
            MochiSegmentedControl(
                selectedIndex = graceIndex(graceSec),
                onSelect = { onGraceChange(graceOptions[it]) },
                items = persistentListOf("宽松", "标准", "严格"),
                modifier = Modifier.fillMaxWidth(),
            )
            Spacer(Modifier.height(MochiListDefaults.RowVerticalPadding))
        }
        MochiListRow(
            title = "允许的离开次数",
            subtitle = "超过这个次数就作废这一轮",
            trailing = {
                MochiStepper(
                    value = maxLeaves,
                    onValueChange = onMaxLeavesChange,
                    range = 1..20,
                    step = 1,
                )
            },
        )
        MochiListRow(
            title = "白名单",
            subtitle = if (whitelistCount == 0) {
                "还没有放行任何应用"
            } else {
                "已放行 $whitelistCount 个应用"
            },
            onClick = onOpenWhitelist,
            chevron = true,
        )
    }
}

/**
 * 无障碍。
 *
 * 字号与高对比度都要真的生效：字号改的是文字缩放，
 * 高对比度改的是配色本身，不是只换一个开关。
 */
@Composable
private fun SettingsAccessibilitySection(
    fontScale: Int,
    highContrast: Boolean,
    onFontScaleChange: (Int) -> Unit,
    onHighContrastChange: (Boolean) -> Unit,
) {
    MochiListSection(header = "无障碍") {
        MochiListRow(
            title = "字号",
            titleTrailing = {
                MochiSegmentedControl(
                    selectedIndex = fontScale,
                    onSelect = onFontScaleChange,
                    items = persistentListOf("小", "中", "大"),
                )
            },
        )
        MochiListRow(
            title = "高对比度",
            subtitle = "同时用形状与图标区分状态，不只靠颜色",
            trailing = {
                MochiSwitch(
                    checked = highContrast,
                    onCheckedChange = onHighContrastChange,
                )
            },
        )
    }
}

/** 社交开关。 */
@Composable
private fun SettingsSocialSection(
    enabled: Boolean,
    onChange: (Boolean) -> Unit,
) {
    MochiListSection(header = "社交") {
        MochiListRow(
            title = "允许社交功能",
            subtitle = "自习室、岛屿参观与组队挑战都可以单独关闭",
            trailing = {
                MochiSwitch(
                    checked = enabled,
                    onCheckedChange = onChange,
                )
            },
        )
    }
}

/** 宽限期的三档。 */
private val graceOptions: List<Int> = listOf(90, 45, 15)

/** 宽限期落在哪一档。 */
private fun graceIndex(sec: Int): Int = graceOptions.indexOfFirst { it == sec }.coerceAtLeast(0)
