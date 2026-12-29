package com.tideisle.core.sync

import com.tideisle.core.data.model.FocusSession
import com.tideisle.core.data.model.GrowthEvent
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/**
 * 队列里用的操作类型。
 *
 * 类型写成「对象.动作」的形式，服务端按类型分派，客户端不解释语义。
 */
object SyncOpTypes {
    /** 一次专注会话结束。 */
    const val SESSION = "session.append"

    /** 一条生长事件。 */
    const val GROWTH = "growth.append"

    /** 加入自习室。 */
    const val ROOM_JOIN = "study_room.join"

    /** 离开自习室。 */
    const val ROOM_LEAVE = "study_room.leave"

    /** 参观好友岛屿。 */
    const val ISLAND_VISIT = "island.visit"

    /** 点赞好友岛屿。 */
    const val ISLAND_LIKE = "island.like"

    /** 加入组队挑战。 */
    const val CHALLENGE_JOIN = "challenge.join"
}

/**
 * 会话上传用的载荷。
 *
 * 字段用协议里的英文名，服务端不认客户端的枚举名，改枚举不会破坏历史数据。
 * 时间一律 UTC 毫秒；时区偏移一起存上去，跨时区旅行时按当时的本地日归档。
 */
@Serializable
data class SessionPayload(
    val id: String,
    val mode: String,
    val planSec: Int,
    val actualSec: Int,
    val purity: Float,
    val status: String,
    val startedAt: Long,
    val endedAt: Long,
    val deviceId: String,
    val zoneOffsetMillis: Int,
)

/** 生长事件上传用的载荷。 */
@Serializable
data class GrowthPayload(
    val id: String,
    val sessionId: String,
    val gp: Int,
    val reason: String,
    val createdAt: Long,
    val zoneOffsetMillis: Int,
)

/**
 * 载荷的编解码。
 *
 * 队列里存的是字符串而不是对象：Room 的表结构不跟着协议变，老队列照样能读。
 */
object SyncPayloads {

    private val json = Json {
        encodeDefaults = true
        ignoreUnknownKeys = true
    }

    /** 把一次专注会话编码成队列里的载荷。 */
    fun encodeSession(session: FocusSession): String = json.encodeToString(
        SessionPayload.serializer(),
        SessionPayload(
            id = session.id,
            mode = session.mode.name,
            planSec = session.planSec,
            actualSec = session.actualSec,
            purity = session.purity,
            status = session.status.name,
            startedAt = session.startedAt,
            endedAt = session.endedAt,
            deviceId = session.deviceId,
            zoneOffsetMillis = session.zoneOffsetMillis,
        ),
    )

    /** 解码一次专注会话；载荷坏了就当没有这条，返回 null。 */
    fun decodeSession(payload: String): SessionPayload? =
        runCatching { json.decodeFromString(SessionPayload.serializer(), payload) }.getOrNull()

    /** 把一条生长事件编码成队列里的载荷。 */
    fun encodeGrowth(event: GrowthEvent, zoneOffsetMillis: Int): String = json.encodeToString(
        GrowthPayload.serializer(),
        GrowthPayload(
            id = event.id,
            sessionId = event.sessionId,
            gp = event.gp,
            reason = event.reason,
            createdAt = event.createdAt,
            zoneOffsetMillis = zoneOffsetMillis,
        ),
    )

    /** 解码一条生长事件；载荷坏了就当没有这条，返回 null。 */
    fun decodeGrowth(payload: String): GrowthPayload? =
        runCatching { json.decodeFromString(GrowthPayload.serializer(), payload) }.getOrNull()
}
