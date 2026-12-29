package com.tideisle.core.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/**
 * 一次专注会话（表27 的 focus_session）。
 *
 * 只追加不修改：一次专注生成一条会话记录，时长与纯度进统计，生长值进岛屿，音景快照进回放与推荐。
 */
@Entity(
    tableName = "focus_session",
    indices = [Index("started_at"), Index("task_id"), Index("ended_at")],
)
data class SessionEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "task_id") val taskId: String?,
    @ColumnInfo(name = "mode") val mode: String,
    @ColumnInfo(name = "plan_sec") val planSec: Int,
    @ColumnInfo(name = "actual_sec") val actualSec: Int,
    @ColumnInfo(name = "purity") val purity: Float,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "started_at") val startedAt: Long,
    @ColumnInfo(name = "ended_at") val endedAt: Long,
    @ColumnInfo(name = "soundscape_id") val soundscapeId: String,
    @ColumnInfo(name = "device_id") val deviceId: String,
    @ColumnInfo(name = "leave_count") val leaveCount: Int,
    @ColumnInfo(name = "leave_sec") val leaveSec: Int,
    @ColumnInfo(name = "zone_offset_millis") val zoneOffsetMillis: Int,
)

/** 生长事件（表27 的 growth_event）。岛屿状态由此重放。 */
@Entity(
    tableName = "growth_event",
    indices = [Index("session_id"), Index("created_at")],
)
data class GrowthEventEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "session_id") val sessionId: String,
    @ColumnInfo(name = "gp") val gp: Int,
    @ColumnInfo(name = "reason") val reason: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)

/** 任务（表27 的 task）。 */
@Entity(tableName = "task", indices = [Index("status")])
data class TaskEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "title") val title: String,
    @ColumnInfo(name = "estimate_pomo") val estimatePomo: Int,
    @ColumnInfo(name = "actual_sec") val actualSec: Int,
    @ColumnInfo(name = "priority") val priority: String,
    @ColumnInfo(name = "due_at") val dueAt: Long?,
    @ColumnInfo(name = "status") val status: String,
    @ColumnInfo(name = "tags") val tags: String,
)

/** 岛屿快照（表27 的 island）。 */
@Entity(tableName = "island")
data class IslandEntity(
    @PrimaryKey @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "stage") val stage: String,
    @ColumnInfo(name = "gp_total") val gpTotal: Int,
    @ColumnInfo(name = "weather") val weather: String,
    @ColumnInfo(name = "season") val season: String,
    @ColumnInfo(name = "tide_mark") val tideMark: String,
    @ColumnInfo(name = "tide_mark_at") val tideMarkAt: Long,
    @ColumnInfo(name = "shells") val shells: Int,
    @ColumnInfo(name = "streak_days") val streakDays: Int,
    @ColumnInfo(name = "drought") val drought: Boolean,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)

/** 岛屿上的装饰与物种放置（表27 的 island_item）。 */
@Entity(tableName = "island_item", indices = [Index("user_id")])
data class IslandItemEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "slot") val slot: Int,
    @ColumnInfo(name = "item_id") val itemId: String,
    @ColumnInfo(name = "placed_at") val placedAt: Long,
)

/** 混音预设（表27 的 sound_preset）。 */
@Entity(tableName = "sound_preset", indices = [Index("user_id")])
data class SoundPresetEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "name") val name: String,
    @ColumnInfo(name = "layers_json") val layersJson: String,
    @ColumnInfo(name = "eq_json") val eqJson: String,
    @ColumnInfo(name = "shared") val shared: Boolean,
)

/** 成就（表27 的 achievement）。 */
@Entity(tableName = "achievement", indices = [Index("user_id")])
data class AchievementEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "key") val key: String,
    @ColumnInfo(name = "unlocked_at") val unlockedAt: Long,
)

/** 按日聚合的统计（表27 的 daily_stat）。 */
@Entity(tableName = "daily_stat", indices = [Index("user_id")])
data class DailyStatEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "date") val date: String,
    @ColumnInfo(name = "effective_sec") val effectiveSec: Int,
    @ColumnInfo(name = "total_sec") val totalSec: Int,
    @ColumnInfo(name = "purity_avg") val purityAvg: Float,
    @ColumnInfo(name = "sessions") val sessions: Int,
)

/** 同步队列（表27 的 sync_op）。 */
@Entity(tableName = "sync_op", indices = [Index("synced")])
data class SyncOpEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "user_id") val userId: String,
    @ColumnInfo(name = "op_type") val opType: String,
    @ColumnInfo(name = "payload") val payload: String,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "synced") val synced: Boolean,
)
