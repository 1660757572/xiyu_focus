package com.tideisle.feature.social

import com.tideisle.core.sync.SyncState

/**
 * 一间自习室的界面数据。
 *
 * @property members 当前人数。
 * @property maxMembers 人数上限，2 到 8 人。
 * @property durationMin 单次专注的时长（分钟）。
 * @property joined 当前用户是否已在房间里。
 * @property isOwner 当前用户是否是房主。
 * @property sharedGoalMin 成员共享到共同岛屿的生长值目标（分钟）。
 * @property started 房间是否已经开始。
 */
data class StudyRoomUi(
    val id: String,
    val title: String,
    val members: Int,
    val maxMembers: Int,
    val durationMin: Int,
    val joined: Boolean,
    val isOwner: Boolean,
    val sharedGoalMin: Int,
    val started: Boolean,
)

/**
 * 好友岛屿的界面数据。
 *
 * @property stage 对方的屿龄阶段名。
 * @property purity 纯净专注率，0f 到 1f。
 * @property visited 今天是否已经参观过。
 * @property likedToday 今天是否已经点过赞。
 */
data class FriendIslandUi(
    val id: String,
    val name: String,
    val stage: String,
    val purity: Float,
    val visited: Boolean,
    val likedToday: Boolean,
)

/**
 * 一期组队挑战的界面数据。
 *
 * @property goalMin 目标专注分钟数。
 * @property doneMin 已经完成的分钟数。
 * @property daysLeft 还剩几天。
 * @property members 队伍人数，最多 5 人。
 * @property joined 当前用户是否已加入。
 */
data class ChallengeUi(
    val id: String,
    val title: String,
    val goalMin: Int,
    val doneMin: Int,
    val daysLeft: Int,
    val members: Int,
    val joined: Boolean,
)

/**
 * 「共处」页的整体数据。
 *
 * @property rooms 可以加入的自习室，不含自己所在的房间。
 * @property myRoom 自己所在的房间，没有时为 null。
 * @property friends 互相关注的好友岛屿。
 * @property challenges 可见的组队挑战。
 * @property socialEnabled 社交功能是否打开；关闭时整页只显示说明。
 * @property syncState 同步状态，用来在页面顶部说明数据存在哪里。
 */
data class SocialUiState(
    val rooms: List<StudyRoomUi> = emptyList(),
    val myRoom: StudyRoomUi? = null,
    val friends: List<FriendIslandUi> = emptyList(),
    val challenges: List<ChallengeUi> = emptyList(),
    val socialEnabled: Boolean = true,
    val syncState: SyncState = SyncState.Idle,
)
