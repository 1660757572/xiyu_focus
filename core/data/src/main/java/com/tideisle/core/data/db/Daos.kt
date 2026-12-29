package com.tideisle.core.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

/** 会话与生长事件：只追加，不修改。 */
@Dao
interface FocusSessionDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: SessionEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSessions(sessions: List<SessionEntity>)

    @Query("SELECT * FROM focus_session WHERE user_id = :userId ORDER BY started_at DESC")
    fun observeSessions(userId: String): Flow<List<SessionEntity>>

    @Query("SELECT * FROM focus_session WHERE user_id = :userId ORDER BY started_at DESC LIMIT :limit")
    fun observeRecentSessions(userId: String, limit: Int): Flow<List<SessionEntity>>

    @Query("SELECT * FROM focus_session WHERE id = :id")
    suspend fun findSession(id: String): SessionEntity?

    @Query("SELECT * FROM focus_session WHERE user_id = :userId AND started_at >= :since ORDER BY started_at DESC")
    suspend fun sessionsSince(userId: String, since: Long): List<SessionEntity>

    @Query("SELECT * FROM focus_session WHERE user_id = :userId ORDER BY started_at DESC")
    suspend fun allSessions(userId: String): List<SessionEntity>

    @Query("SELECT * FROM focus_session WHERE user_id = :userId AND ended_at >= :since ORDER BY started_at DESC LIMIT 1")
    suspend fun lastSessionSince(userId: String, since: Long): SessionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertGrowthEvent(event: GrowthEventEntity)

    @Query("SELECT * FROM growth_event WHERE user_id = :userId ORDER BY created_at DESC")
    fun observeGrowthEvents(userId: String): Flow<List<GrowthEventEntity>>

    @Query("SELECT COALESCE(SUM(gp), 0) FROM growth_event WHERE user_id = :userId")
    fun observeGpTotal(userId: String): Flow<Int>

    @Query("SELECT COALESCE(SUM(gp), 0) FROM growth_event WHERE user_id = :userId AND created_at >= :since")
    suspend fun gpSince(userId: String, since: Long): Int
}

/** 任务清单。 */
@Dao
interface TaskDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(task: TaskEntity)

    @Query("DELETE FROM task WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM task WHERE user_id = :userId ORDER BY status ASC, priority DESC, due_at ASC")
    fun observeTasks(userId: String): Flow<List<TaskEntity>>

    @Query("SELECT * FROM task WHERE user_id = :userId AND status = 'Open' ORDER BY priority DESC, due_at ASC")
    suspend fun openTasks(userId: String): List<TaskEntity>

    @Query("SELECT * FROM task WHERE id = :id")
    suspend fun find(id: String): TaskEntity?

    @Query("UPDATE task SET actual_sec = actual_sec + :seconds, status = :status WHERE id = :id")
    suspend fun accumulate(id: String, seconds: Int, status: String)
}

/** 岛屿快照与装饰。 */
@Dao
interface IslandDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(island: IslandEntity)

    @Query("SELECT * FROM island WHERE user_id = :userId")
    fun observeIsland(userId: String): Flow<IslandEntity?>

    @Query("SELECT * FROM island WHERE user_id = :userId")
    suspend fun findIsland(userId: String): IslandEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertItem(item: IslandItemEntity)

    @Query("DELETE FROM island_item WHERE user_id = :userId AND slot = :slot")
    suspend fun clearSlot(userId: String, slot: Int)

    @Query("SELECT * FROM island_item WHERE user_id = :userId ORDER BY slot ASC")
    fun observeItems(userId: String): Flow<List<IslandItemEntity>>
}

/** 混音预设。 */
@Dao
interface SoundPresetDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: SoundPresetEntity)

    @Query("DELETE FROM sound_preset WHERE id = :id")
    suspend fun delete(id: String)

    @Query("SELECT * FROM sound_preset WHERE user_id = :userId ORDER BY rowid DESC")
    fun observePresets(userId: String): Flow<List<SoundPresetEntity>>

    @Query("SELECT COUNT(*) FROM sound_preset WHERE user_id = :userId")
    suspend fun countPresets(userId: String): Int
}

/** 岛志。 */
@Dao
interface AchievementDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(achievement: AchievementEntity)

    @Query("SELECT * FROM achievement WHERE user_id = :userId ORDER BY unlocked_at DESC")
    fun observeAchievements(userId: String): Flow<List<AchievementEntity>>

    @Query("SELECT * FROM achievement WHERE user_id = :userId AND `key` = :key LIMIT 1")
    suspend fun find(userId: String, key: String): AchievementEntity?
}

/** 按日聚合的统计。 */
@Dao
interface DailyStatDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stat: DailyStatEntity)

    @Query("SELECT * FROM daily_stat WHERE user_id = :userId ORDER BY date ASC")
    fun observeDailyStats(userId: String): Flow<List<DailyStatEntity>>

    @Query("SELECT * FROM daily_stat WHERE user_id = :userId AND date = :date LIMIT 1")
    suspend fun findByDate(userId: String, date: String): DailyStatEntity?

    @Query("SELECT * FROM daily_stat WHERE user_id = :userId ORDER BY date DESC LIMIT :limit")
    suspend fun recent(userId: String, limit: Int): List<DailyStatEntity>
}

/** 同步队列。 */
@Dao
interface SyncOpDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun enqueue(op: SyncOpEntity)

    @Query("SELECT * FROM sync_op WHERE synced = 0 ORDER BY created_at ASC LIMIT :limit")
    suspend fun pending(limit: Int): List<SyncOpEntity>

    @Update
    suspend fun update(op: SyncOpEntity)

    @Query("UPDATE sync_op SET synced = 1 WHERE id = :id")
    suspend fun markSynced(id: String)
}
