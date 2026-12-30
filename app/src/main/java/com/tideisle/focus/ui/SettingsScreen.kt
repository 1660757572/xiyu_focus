package com.tideisle.focus.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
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
 * @property audioOnLaunch 进入应用就播放氛围。
 * @property audioDuringFocus 专注过程中播放氛围。
 * @property distractionGuard 「不要分心」是否开启。
 * @property distractionGraceSec 「不要分心」的宽限期（秒）。
 * @property distractionMaxLeaves 允许的离开次数。
 * @property whitelistCount 白名单里的应用数量。
 */
data class SettingsUiState(
    val appearance: TideisleAppearance = TideisleAppearance.Default,
    val notifications: NotificationSettings = NotificationSettings(
        start = true,
        breakEnd = true,
        report = true,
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
)

/**
 * 「我的」页。
 *
 * 外观、无障碍、通知、权限与关于都收进二级页，这一页只留入口；
 * 真正要反复调的专注默认值、氛围开关与「不要分心」留在一级页。
 *
 * 每一段都是一张卡片，但每张卡片各自是一个函数，
 * 单屏里不会堆出一长串等重的卡片。
 *
 * @param state 页面状态。
 * @param onOpenAppearance 打开外观页。
 * @param onOpenAccessibility 打开无障碍页。
 * @param onOpenNotifications 打开通知与实时活动页。
 * @param onOpenPermissions 打开权限页。
 * @param onOpenAbout 打开关于页。
 * @param onOpenWhitelist 打开白名单页。
 * @param onDefaultDurationChange 默认时长变了，单位分钟。
 * @param onDefaultIntensityChange 默认强度变了。
 * @param onAudioOnLaunchChange 进入应用即播放的开关变了。
 * @param onAudioDuringFocusChange 专注时播放的开关变了。
 * @param onDistractionGuardChange 「不要分心」的开关变了。
 * @param onDistractionGraceChange 宽限期变了，单位秒。
 * @param onDistractionMaxLeavesChange 允许的离开次数变了。
 * @param modifier 作用在整页上。
 */
@Composable
fun SettingsScreen(
    state: SettingsUiState,
    onOpenAppearance: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenAbout: () -> Unit,
    onOpenWhitelist: () -> Unit,
    onDefaultDurationChange: (Int) -> Unit,
    onDefaultIntensityChange: (FocusIntensity) -> Unit,
    onAudioOnLaunchChange: (Boolean) -> Unit,
    onAudioDuringFocusChange: (Boolean) -> Unit,
    onDistractionGuardChange: (Boolean) -> Unit,
    onDistractionGraceChange: (Int) -> Unit,
    onDistractionMaxLeavesChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyLargeTitleScaffold(
        title = "我的",
        modifier = modifier,
    ) {
        item(key = "settings-entry") {
            SettingsEntrySection(
                appearanceName = state.appearance.theme.displayName,
                onOpenAppearance = onOpenAppearance,
                onOpenAccessibility = onOpenAccessibility,
                onOpenNotifications = onOpenNotifications,
                onOpenPermissions = onOpenPermissions,
                onOpenAbout = onOpenAbout,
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
    }
}

/**
 * 二级页的入口。
 *
 * 这几件事都要进二级页才放得下，放在一级页会把整页撑成一串目录。
 */
@Composable
private fun SettingsEntrySection(
    appearanceName: String,
    onOpenAppearance: () -> Unit,
    onOpenAccessibility: () -> Unit,
    onOpenNotifications: () -> Unit,
    onOpenPermissions: () -> Unit,
    onOpenAbout: () -> Unit,
) {
    MochiListSection {
        MochiListRow(
            title = "外观",
            subtitle = "配色、玻璃、顶栏样式与标签栏",
            value = appearanceName,
            onClick = onOpenAppearance,
            chevron = true,
        )
        MochiListRow(
            title = "无障碍",
            subtitle = "字号与高对比度",
            onClick = onOpenAccessibility,
            chevron = true,
        )
        MochiListRow(
            title = "通知与实时活动",
            subtitle = "提醒、锁屏计时与通知栏控制",
            onClick = onOpenNotifications,
            chevron = true,
        )
        MochiListRow(
            title = "权限",
            subtitle = "每一项权限的用途与获取方式",
            onClick = onOpenPermissions,
            chevron = true,
        )
        MochiListRow(
            title = "关于",
            subtitle = "版本、隐私与开源许可",
            onClick = onOpenAbout,
            chevron = true,
        )
    }
}

/**
 * 氛围播放。
 *
 * 之前氛围一进应用就自己响起来，用户找不到关掉的地方。
 * 现在有两个开关：一个管进应用时，一个管专注时，都摆在明面上。
 */
@Composable
private fun SettingsAudioSection(
    onLaunch: Boolean,
    duringFocus: Boolean,
    onLaunchChange: (Boolean) -> Unit,
    onDuringFocusChange: (Boolean) -> Unit,
) {
    MochiListSection(header = "氛围", footer = "两个开关都关掉时，应用不会发出任何声音") {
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
            subtitle = "专注计时期间播放选中的氛围",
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

/** 宽限期的三档。 */
private val graceOptions: List<Int> = listOf(90, 45, 15)

/** 宽限期落在哪一档。 */
private fun graceIndex(sec: Int): Int = graceOptions.indexOfFirst { it == sec }.coerceAtLeast(0)
