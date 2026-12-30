package com.tideisle.focus.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.tideisle.core.data.settings.NotificationSettings
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold

/**
 * 「通知与实时活动」二级页。
 *
 * 所有通知相关的开关都收在这一页：提醒四类，实时活动两档。
 *
 * @param notifications 各类通知的开关。
 * @param liveActivityFocus 有专注进行时，锁屏与通知栏显示计时。
 * @param liveActivityAmbient 没有专注时，通知栏显示氛围控制。
 * @param onNotificationChange 通知开关变了。
 * @param onLiveActivityFocusChange 专注计时的实时活动开关变了。
 * @param onLiveActivityAmbientChange 氛围控制的实时活动开关变了。
 * @param onBack 返回键。
 * @param modifier 作用在整页上。
 */
@Composable
fun NotificationsScreen(
    notifications: NotificationSettings,
    liveActivityFocus: Boolean,
    liveActivityAmbient: Boolean,
    onNotificationChange: (NotificationSettings) -> Unit,
    onLiveActivityFocusChange: (Boolean) -> Unit,
    onLiveActivityAmbientChange: (Boolean) -> Unit,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyLargeTitleScaffold(
        title = "通知与实时活动",
        subtitle = "提醒与锁屏上的计时",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        item(key = "notifications") {
            MochiListSection(
                header = "提醒",
                footer = "专注进行时不推送任何提醒，结束之后才补发",
            ) {
                MochiListRow(
                    title = "开始提醒",
                    subtitle = "一轮专注开始时提醒一次",
                    trailing = {
                        MochiSwitch(
                            checked = notifications.start,
                            onCheckedChange = { onNotificationChange(notifications.copy(start = it)) },
                        )
                    },
                )
                MochiListRow(
                    title = "休息结束",
                    subtitle = "休息结束时提醒一次",
                    trailing = {
                        MochiSwitch(
                            checked = notifications.breakEnd,
                            onCheckedChange = { onNotificationChange(notifications.copy(breakEnd = it)) },
                        )
                    },
                )
                MochiListRow(
                    title = "周报",
                    subtitle = "每周一次，回顾这周的专注",
                    trailing = {
                        MochiSwitch(
                            checked = notifications.report,
                            onCheckedChange = { onNotificationChange(notifications.copy(report = it)) },
                        )
                    },
                )
                MochiListRow(
                    title = "连续天数将断",
                    subtitle = "当天还没专注时提醒一句",
                    trailing = {
                        MochiSwitch(
                            checked = notifications.streak,
                            onCheckedChange = { onNotificationChange(notifications.copy(streak = it)) },
                        )
                    },
                )
            }
        }
        item(key = "live-activity") {
            MochiListSection(
                header = "实时活动",
                footer = "锁屏与通知栏上的那块常驻卡片，专注优先，闲时显示氛围",
            ) {
                MochiListRow(
                    title = "专注时显示计时",
                    subtitle = "倒计时显示剩余时间，正计时显示已专注时长",
                    trailing = {
                        MochiSwitch(
                            checked = liveActivityFocus,
                            onCheckedChange = onLiveActivityFocusChange,
                        )
                    },
                )
                MochiListRow(
                    title = "闲时显示氛围",
                    subtitle = "没有专注时显示氛围控制，可以直接在通知栏暂停",
                    trailing = {
                        MochiSwitch(
                            checked = liveActivityAmbient,
                            onCheckedChange = onLiveActivityAmbientChange,
                        )
                    },
                )
            }
        }
    }
}
