package com.tideisle.focus.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import com.tideisle.focus.permissions.AppPermissions
import ui.feice.mochi.list.MochiListDefaults
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListSectionHeader
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiDefaults

/**
 * 「权限」二级页。
 *
 * 这一页只回答两件事：应用需要哪些权限，每一个是干什么用的。
 * 每一项都能直接跳到系统里对应的那一页去开，不用用户自己在设置里翻。
 *
 * @param onBack 返回键。
 * @param modifier 作用在整页上。
 */
@Composable
fun PermissionsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    // 从系统设置跳回来时页面可能已经重建，这里每次进来都重新查一遍状态。
    var refreshKey by remember { mutableIntStateOf(0) }

    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { refreshKey++ }

    val usageGranted = remember(refreshKey) { AppPermissions.usageAccessGranted(context) }
    val notifyGranted = remember(refreshKey) { AppPermissions.notificationsGranted(context) }
    val batteryGranted = remember(refreshKey) { AppPermissions.batteryUnrestricted(context) }
    val alarmGranted = remember(refreshKey) { AppPermissions.exactAlarmAllowed(context) }

    MochiLazyLargeTitleScaffold(
        title = "权限",
        subtitle = "每一项都写清楚用途",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        item(key = "permissions-list") {
            PermissionList(
                usageGranted = usageGranted,
                notifyGranted = notifyGranted,
                batteryGranted = batteryGranted,
                alarmGranted = alarmGranted,
                onRequestUsage = {
                    context.startActivity(AppPermissions.usageAccessSettingsIntent(context))
                },
                onRequestNotify = {
                    // Android 13 以下没有这个权限，申请了会失败。
                    AppPermissions.notificationPermission()?.let(notificationLauncher::launch)
                },
                onRequestBattery = {
                    context.startActivity(AppPermissions.batterySettingsIntent(context))
                },
                onRequestAlarm = {
                    AppPermissions.exactAlarmSettingsIntent(context)?.let(context::startActivity)
                },
            )
        }
    }
}

/**
 * 权限列表。
 *
 * 单独一个函数是为了让这张卡片有自己的一层，页面里不会堆出一长串等重的卡片。
 */
@Composable
private fun PermissionList(
    usageGranted: Boolean,
    notifyGranted: Boolean,
    batteryGranted: Boolean,
    alarmGranted: Boolean,
    onRequestUsage: () -> Unit,
    onRequestNotify: () -> Unit,
    onRequestBattery: () -> Unit,
    onRequestAlarm: () -> Unit,
) {
    Column {
        // 这一行标题自己画：库自带的标题紧贴卡片，读起来像挤在一起。
        // 上下各留一段间距，标题与第一行之间才断得开。
        MochiListSectionHeader(
            text = "需要的权限",
            modifier = Modifier.padding(horizontal = MochiListDefaults.TextRowPadding),
        )
        Spacer(Modifier.height(MochiDefaults.SectionSpacing))
        MochiListSection(
            footer = "没有这些权限应用照样能用，只是对应的功能会失效",
        ) {
            MochiListRow(
                title = "使用情况访问",
                subtitle = "判断你是否切到了别的应用，不要分心要用它",
                value = if (usageGranted) "已允许" else "未允许",
                onClick = onRequestUsage,
                chevron = true,
            )
            MochiListRow(
                title = "通知",
                subtitle = "专注开始与结束时的提醒",
                value = if (notifyGranted) "已允许" else "未允许",
                onClick = onRequestNotify,
                chevron = true,
            )
            MochiListRow(
                title = "后台运行",
                subtitle = "把应用移出电池优化，计时在后台才不被掐断",
                value = if (batteryGranted) "已允许" else "未允许",
                onClick = onRequestBattery,
                chevron = true,
            )
            MochiListRow(
                title = "精确闹钟",
                subtitle = "到点的提醒准点送达",
                value = if (alarmGranted) "已允许" else "未允许",
                onClick = onRequestAlarm,
                chevron = true,
            )
        }
    }
}
