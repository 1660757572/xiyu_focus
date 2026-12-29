package com.tideisle.feature.social

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import com.tideisle.core.sync.SyncState
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.list.MochiListStatusChip
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 「共处」页。
 *
 * 页面分三块：自习室、岛屿参观、组队挑战。三块都只读 [SocialUiState]，
 * 所有动作通过回调抛出去，页面自己不碰数据。
 */
@Composable
fun SocialScreen(
    state: SocialUiState,
    onOpenRoom: (String) -> Unit,
    onJoinRoom: (String) -> Unit,
    onLeaveRoom: () -> Unit,
    onVisitIsland: (String) -> Unit,
    onLikeIsland: (String) -> Unit,
    onJoinChallenge: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    MochiLazyLargeTitleScaffold(
        title = "共处",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        if (!state.socialEnabled) {
            // 社交关掉以后整页只留一句说明，不显示任何房间和好友。
            item {
                MochiEmptyState(
                    title = "共处已关闭",
                    message = "社交功能已在设置里关闭",
                    icon = { MochiLucideIcon("users", contentDescription = null) },
                )
            }
            return@MochiLazyLargeTitleScaffold
        }

        val hasContent = state.myRoom != null ||
            state.rooms.isNotEmpty() ||
            state.friends.isNotEmpty() ||
            state.challenges.isNotEmpty()
        if (!hasContent) {
            item {
                MochiEmptyState(
                    title = "还没有可以一起专注的人",
                    message = "加入一间自习室，或者和好友互相关注，这里就会有内容。",
                    icon = { MochiLucideIcon("users", contentDescription = null) },
                )
            }
            return@MochiLazyLargeTitleScaffold
        }

        // 同步状态放在页面顶部，只说明数据存在哪里，不用红字，也不用弹窗。
        item { SyncStatusLine(state.syncState) }

        item {
            MochiListSection(
                header = "自习室",
                footer = "房间静音，文字只在休息时可见；成员共享 10% 生长值到共同岛屿。当前是本机占位数据。",
            ) {
                state.myRoom?.let { room ->
                    MochiListRow(
                        title = room.title,
                        subtitle = roomSubtitle(room),
                        value = "${room.members}/${room.maxMembers} 人",
                        status = { RoomStatusChip(room.started) },
                        trailing = {
                            MochiButton(onClick = onLeaveRoom, style = MochiButtonStyle.Tonal) {
                                Text("离开", style = MochiTheme.textStyles.body)
                            }
                        },
                        onClick = { onOpenRoom(room.id) },
                    )
                }
                state.rooms.forEach { room ->
                    MochiListRow(
                        title = room.title,
                        subtitle = roomSubtitle(room),
                        value = "${room.members}/${room.maxMembers} 人",
                        status = { RoomStatusChip(room.started) },
                        trailing = {
                            MochiButton(onClick = { onJoinRoom(room.id) }, style = MochiButtonStyle.Tonal) {
                                Text("加入", style = MochiTheme.textStyles.body)
                            }
                        },
                        onClick = { onOpenRoom(room.id) },
                    )
                }
            }
        }

        item {
            MochiListSection(
                header = "岛屿参观",
                footer = "每天可以参观 3 个好友的岛屿，点赞得贝壳。当前是本机占位数据。",
            ) {
                state.friends.forEach { friend ->
                    MochiListRow(
                        title = friend.name,
                        subtitle = "纯净专注率 ${(friend.purity * 100).toInt()}%",
                        value = friend.stage,
                        leading = { MochiLucideIcon("shell", contentDescription = null) },
                        trailing = {
                            MochiButton(
                                onClick = { onLikeIsland(friend.id) },
                                enabled = !friend.likedToday,
                                style = MochiButtonStyle.Tonal,
                            ) {
                                Text("点赞", style = MochiTheme.textStyles.body)
                            }
                        },
                        onClick = { onVisitIsland(friend.id) },
                    )
                }
            }
        }

        item {
            MochiListSection(
                header = "组队挑战",
                footer = "每期两周，最多 5 人；达成目标全员得限定装饰。当前是本机占位数据。",
            ) {
                state.challenges.forEach { challenge ->
                    // 已加入的挑战不再是一个入口，行不可点，状态交给角标说明。
                    val action: (() -> Unit)? = if (challenge.joined) null else {
                        { onJoinChallenge(challenge.id) }
                    }
                    val status: (@Composable () -> Unit)? = if (challenge.joined) {
                        { MochiListStatusChip("已加入") }
                    } else {
                        null
                    }
                    MochiListRow(
                        title = challenge.title,
                        subtitle = "剩余 ${challenge.daysLeft} 天",
                        value = "${challenge.doneMin}/${challenge.goalMin} 分钟",
                        status = status,
                        onClick = action,
                    )
                }
            }
        }
    }
}

/** 自习室的副标题：时长与共享目标。 */
private fun roomSubtitle(room: StudyRoomUi): String =
    "时长 ${room.durationMin} 分钟，共享目标 ${room.sharedGoalMin} 分钟"

/** 自习室的状态角标：进行中或等待中。 */
@Composable
private fun RoomStatusChip(started: Boolean) {
    if (started) {
        MochiListStatusChip("进行中")
    } else {
        MochiListStatusChip(
            text = "等待中",
            containerColor = MochiTheme.colorScheme.secondaryContainer,
            contentColor = MochiTheme.colorScheme.onSecondaryContainer,
        )
    }
}

/**
 * 页面顶部的同步说明。
 *
 * 没有后端时同步一定失败，这里照实说「未连接服务器」，不用错误色也不用弹窗：
 * 数据都留在本机，专注本身不受影响。
 */
@Composable
private fun SyncStatusLine(syncState: SyncState) {
    val text = when (syncState) {
        SyncState.Idle -> "数据保存在本机"
        SyncState.Syncing -> "正在同步"
        SyncState.Failed -> "未连接服务器，数据保存在本机"
        SyncState.Disabled -> "同步已关闭，数据只保存在本机"
    }
    Text(
        text,
        style = MochiTheme.textStyles.subhead,
        color = MochiTheme.colorScheme.onSurfaceVariant,
        // 与分组小标题对齐：列表本身已经留了 16dp，这里再补一份。
        modifier = Modifier.padding(horizontal = MochiDefaults.PageHorizontalPadding, vertical = 4.dp),
    )
}
