package com.tideisle.feature.social

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tideisle.core.data.model.IslandStage
import com.tideisle.core.data.settings.TideisleSettings
import com.tideisle.core.data.util.TideisleClock
import com.tideisle.core.sync.SyncEngine
import com.tideisle.core.sync.SyncOpTypes
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/**
 * 「共处」页的状态。
 *
 * 本阶段没有后端：房间、好友与挑战都是本地的占位数据，
 * 只用来把界面和操作流程排出来，不代表真实用户，也不代表已经连上服务器。
 * 所有会改变服务端状态的操作都写进同步队列，等有后端了再由服务端结算。
 */
class SocialViewModel(
    private val syncEngine: SyncEngine,
    private val userId: String,
    private val settings: TideisleSettings? = null,
) : ViewModel() {

    private val roomsState = MutableStateFlow(OfflineSampleData.rooms)
    private val myRoomState = MutableStateFlow<StudyRoomUi?>(null)
    private val friendsState = MutableStateFlow(OfflineSampleData.friends)
    private val challengesState = MutableStateFlow(OfflineSampleData.challenges)
    private val socialEnabledState = MutableStateFlow(true)

    // 每天只能参观 3 次，跨过本地日后重新计数。
    private val visitDateState = MutableStateFlow(TideisleClock.today())
    private val visitCountState = MutableStateFlow(0)

    /** 页面数据。 */
    val uiState: StateFlow<SocialUiState> = combine(
        combine(roomsState, myRoomState, friendsState, challengesState) { rooms, myRoom, friends, challenges ->
            SocialData(rooms, myRoom, friends, challenges)
        },
        socialEnabledState,
        syncEngine.status,
    ) { data, socialEnabled, status ->
        SocialUiState(
            rooms = data.rooms,
            myRoom = data.myRoom,
            friends = data.friends,
            challenges = data.challenges,
            socialEnabled = socialEnabled,
            syncState = status.state,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, SocialUiState())

    init {
        // 设置里的开关才是唯一的事实来源；没有传设置时默认打开。
        settings?.let { s ->
            viewModelScope.launch {
                s.socialEnabled.collect { socialEnabledState.value = it }
            }
        }
    }

    /** 打开自习室详情。详情页还没有后端，这里只记住选了哪间房。 */
    fun openRoom(roomId: String) {
        selectedRoomId = roomId
    }

    /** 加入自习室。人数是本地先加的，真正的人数由服务端算。 */
    fun joinRoom(roomId: String) {
        val room = roomsState.value.firstOrNull { it.id == roomId } ?: return
        if (room.members >= room.maxMembers) return
        roomsState.value = roomsState.value.map { current ->
            if (current.id == roomId) current.copy(members = current.members + 1) else current
        }
        myRoomState.value = room.copy(joined = true, members = room.members + 1)
        syncEngine.enqueue(SyncOpTypes.ROOM_JOIN, socialPayload("roomId", roomId))
    }

    /** 离开自习室。 */
    fun leaveRoom() {
        val room = myRoomState.value ?: return
        myRoomState.value = null
        roomsState.value = roomsState.value.map { current ->
            if (current.id == room.id) current.copy(members = (current.members - 1).coerceAtLeast(0)) else current
        }
        syncEngine.enqueue(SyncOpTypes.ROOM_LEAVE, socialPayload("roomId", room.id))
    }

    /** 参观好友岛屿，每天最多 3 次。 */
    fun visitIsland(friendId: String) {
        val today = TideisleClock.today()
        if (visitDateState.value != today) {
            visitDateState.value = today
            visitCountState.value = 0
        }
        if (visitCountState.value >= MAX_DAILY_VISITS) return
        visitCountState.value += 1
        friendsState.value = friendsState.value.map { current ->
            if (current.id == friendId) current.copy(visited = true) else current
        }
        syncEngine.enqueue(SyncOpTypes.ISLAND_VISIT, socialPayload("friendId", friendId))
    }

    /** 给好友的岛屿点赞。贝壳由服务端结算，本地只记下这次操作。 */
    fun likeIsland(friendId: String) {
        val friend = friendsState.value.firstOrNull { it.id == friendId } ?: return
        if (friend.likedToday) return
        friendsState.value = friendsState.value.map { current ->
            if (current.id == friendId) current.copy(likedToday = true) else current
        }
        syncEngine.enqueue(SyncOpTypes.ISLAND_LIKE, socialPayload("friendId", friendId))
    }

    /** 加入组队挑战。 */
    fun joinChallenge(challengeId: String) {
        val challenge = challengesState.value.firstOrNull { it.id == challengeId } ?: return
        if (challenge.joined) return
        challengesState.value = challengesState.value.map { current ->
            if (current.id == challengeId) current.copy(joined = true, members = current.members + 1) else current
        }
        syncEngine.enqueue(SyncOpTypes.CHALLENGE_JOIN, socialPayload("challengeId", challengeId))
    }

    /** 打开或关闭社交功能，同时写回设置。 */
    fun setSocialEnabled(enabled: Boolean) {
        socialEnabledState.value = enabled
        viewModelScope.launch { settings?.setSocialEnabled(enabled) }
    }

    /** 最近一次打开的自习室，供详情页读取。 */
    var selectedRoomId: String? = null
        private set

    /** 队列里的载荷用 JSON，后面接上后端时不用改结构。 */
    private fun socialPayload(key: String, value: String): String =
        buildJsonObject {
            put("userId", userId)
            put(key, value)
        }.toString()

    private data class SocialData(
        val rooms: List<StudyRoomUi>,
        val myRoom: StudyRoomUi?,
        val friends: List<FriendIslandUi>,
        val challenges: List<ChallengeUi>,
    )

    private companion object {
        /** 每天最多参观 3 个好友的岛屿。 */
        const val MAX_DAILY_VISITS = 3
    }
}

/**
 * 本地占位数据。
 *
 * 这些条目是写死的示例，不代表真实用户，也不来自服务器。
 * 接上后端后这里换成远端数据，界面的读法不用改。
 */
private object OfflineSampleData {

    val rooms: List<StudyRoomUi> = listOf(
        StudyRoomUi(
            id = "room-dawn",
            title = "晨读小岛",
            members = 3,
            maxMembers = 8,
            durationMin = 50,
            joined = false,
            isOwner = false,
            sharedGoalMin = 10,
            started = true,
        ),
        StudyRoomUi(
            id = "room-night",
            title = "夜航自习室",
            members = 5,
            maxMembers = 8,
            durationMin = 90,
            joined = false,
            isOwner = false,
            sharedGoalMin = 15,
            started = false,
        ),
        StudyRoomUi(
            id = "room-weekend",
            title = "周末长跑",
            members = 2,
            maxMembers = 6,
            durationMin = 120,
            joined = false,
            isOwner = false,
            sharedGoalMin = 20,
            started = false,
        ),
    )

    val friends: List<FriendIslandUi> = listOf(
        FriendIslandUi(
            id = "friend-che",
            name = "阿澈",
            stage = IslandStage.GreenOasis.label,
            purity = 0.86f,
            visited = false,
            likedToday = false,
        ),
        FriendIslandUi(
            id = "friend-mu",
            name = "小木",
            stage = IslandStage.Sandbar.label,
            purity = 0.74f,
            visited = false,
            likedToday = false,
        ),
        FriendIslandUi(
            id = "friend-yan",
            name = "砚青",
            stage = IslandStage.LanternIsle.label,
            purity = 0.92f,
            visited = true,
            likedToday = true,
        ),
    )

    val challenges: List<ChallengeUi> = listOf(
        ChallengeUi(
            id = "challenge-tide",
            title = "七日潮线",
            goalMin = 600,
            doneMin = 320,
            daysLeft = 5,
            members = 4,
            joined = false,
        ),
        ChallengeUi(
            id = "challenge-lighthouse",
            title = "灯塔守夜",
            goalMin = 900,
            doneMin = 900,
            daysLeft = 1,
            members = 5,
            joined = true,
        ),
    )
}
