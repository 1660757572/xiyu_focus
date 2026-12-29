package com.tideisle.core.data.repository

import com.tideisle.core.data.db.DailyStatEntity
import com.tideisle.core.data.db.FocusSessionDao
import com.tideisle.core.data.db.GrowthEventEntity
import com.tideisle.core.data.model.DailyStat
import com.tideisle.core.data.model.FocusSession
import com.tideisle.core.data.model.GrowthEvent
import com.tideisle.core.data.util.TideisleClock
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 专注会话与生长事件的仓库。
 *
 * 会话与生长事件只追加不修改；统计由会话重放得出。
 */
class FocusRepository(
    private val sessionDao: FocusSessionDao,
    private val dailyStatDao: com.tideisle.core.data.db.DailyStatDao,
) {
    /** 追加一次会话，并同步刷新当天的聚合。 */
    suspend fun append(userId: String, session: FocusSession) {
        sessionDao.insertSession(session.toEntity(userId))
        refreshDailyStat(userId, session)
    }

    /** 追加一条生长事件。 */
    suspend fun appendGrowth(userId: String, event: GrowthEvent) {
        sessionDao.insertGrowthEvent(
            GrowthEventEntity(
                id = event.id,
                userId = userId,
                sessionId = event.sessionId,
                gp = event.gp,
                reason = event.reason,
                createdAt = event.createdAt,
            ),
        )
    }

    /** 观察某用户的会话列表，最新的在前。 */
    fun observeSessions(userId: String): Flow<List<FocusSession>> =
        sessionDao.observeSessions(userId).map { list -> list.map { it.toModel() } }

    /** 观察最近若干条会话。 */
    fun observeRecentSessions(userId: String, limit: Int): Flow<List<FocusSession>> =
        sessionDao.observeRecentSessions(userId, limit).map { list -> list.map { it.toModel() } }

    /** 累计生长值。 */
    fun observeGpTotal(userId: String): Flow<Int> = sessionDao.observeGpTotal(userId)

    /** 观察生长事件。 */
    fun observeGrowthEvents(userId: String): Flow<List<GrowthEvent>> =
        sessionDao.observeGrowthEvents(userId).map { list -> list.map { it.toModel() } }

    /** 观察按日聚合的统计。 */
    fun observeDailyStats(userId: String): Flow<List<DailyStat>> =
        dailyStatDao.observeDailyStats(userId).map { list -> list.map { it.toModel() } }

    /** 今天的聚合。 */
    fun observeToday(userId: String): Flow<DailyStat> =
        dailyStatDao.observeDailyStats(userId).map { list ->
            list.firstOrNull { it.date == TideisleClock.today() }?.toModel() ?: DailyStat(
                userId = userId,
                date = TideisleClock.today(),
                effectiveSec = 0,
                totalSec = 0,
                purityAvg = 0f,
                sessions = 0,
            )
        }

    /** 最近 [limit] 天的聚合，最新的在前。 */
    suspend fun recentDailyStats(userId: String, limit: Int): List<DailyStat> =
        dailyStatDao.recent(userId, limit).map { it.toModel() }

    /**
     * 连续专注天数。
     *
     * 断签只重置连续性加成，不重置累计生长值。
     */
    suspend fun streakDays(userId: String): Int {
        val stats = dailyStatDao.recent(userId, 400).map { it.toModel() }
        var streak = 0
        var cursor = TideisleClock.today()
        while (true) {
            val stat = stats.firstOrNull { it.date == cursor } ?: break
            if (stat.effectiveSec <= 0) break
            streak++
            cursor = TideisleClock.shiftDate(cursor, -1)
        }
        return streak
    }

    /** 连续专注天数，随统计变化。 */
    fun observeStreakDays(userId: String): Flow<Int> =
        dailyStatDao.observeDailyStats(userId).map { stats ->
            var streak = 0
            var cursor = TideisleClock.today()
            while (true) {
                val stat = stats.firstOrNull { it.date == cursor } ?: break
                if (stat.effectiveSec <= 0) break
                streak++
                cursor = TideisleClock.shiftDate(cursor, -1)
            }
            streak
        }

    /** 重算并写入某一天的聚合。 */
    private suspend fun refreshDailyStat(userId: String, session: FocusSession) {
        val date = TideisleClock.localDate(session.startedAt)
        val sessions = sessionDao.sessionsSince(userId, 0).filter {
            TideisleClock.localDate(it.startedAt) == date
        }
        val total = sessions.sumOf { it.actualSec }
        val effective = sessions.filter { it.toModel().isEffective }.sumOf { it.actualSec }
        val purity = if (sessions.isEmpty()) 0f else sessions.sumOf { it.purity.toDouble() }.toFloat() / sessions.size
        dailyStatDao.upsert(
            DailyStatEntity(
                id = "$userId:$date",
                userId = userId,
                date = date,
                effectiveSec = effective,
                totalSec = total,
                purityAvg = purity,
                sessions = sessions.size,
            ),
        )
    }
}
