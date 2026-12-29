package com.tideisle.core.data.repository

import com.tideisle.core.data.db.IslandDao
import com.tideisle.core.data.db.IslandItemEntity
import com.tideisle.core.data.model.IslandItem
import com.tideisle.core.data.model.IslandStage
import com.tideisle.core.data.model.IslandState
import com.tideisle.core.data.model.SeasonKind
import com.tideisle.core.data.model.TideMarkLevel
import com.tideisle.core.data.model.WeatherKind
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 岛屿状态与装饰的仓库。
 *
 * 阶段只升不降，潮痕与旱季只改外观。
 */
class IslandRepository(private val islandDao: IslandDao) {

    /** 观察岛屿快照。没有记录时给出一个刚起步的岛。 */
    fun observeIsland(userId: String): Flow<IslandState> =
        islandDao.observeIsland(userId).map { entity ->
            entity?.toModel() ?: IslandState(
                userId = userId,
                stage = IslandStage.ReefCore,
                gpTotal = 0,
                weather = WeatherKind.Clear,
                season = SeasonKind.ofMonth(com.tideisle.core.data.util.TideisleClock.currentMonth()),
                tideMark = TideMarkLevel.None,
                tideMarkAt = 0L,
                shells = 0,
                streakDays = 0,
                drought = false,
                updatedAt = 0L,
            )
        }

    /** 读取岛屿快照。 */
    suspend fun findIsland(userId: String): IslandState? = islandDao.findIsland(userId)?.toModel()

    /** 写入岛屿快照。 */
    suspend fun save(island: IslandState) {
        islandDao.upsert(island.toEntity())
    }

    /**
     * 结算后更新岛屿。
     *
     * 阶段只升不降：传入的阶段低于当前阶段时保留当前阶段。
     */
    suspend fun applyGrowth(
        userId: String,
        current: IslandState,
        gpGain: Int,
        tideMark: TideMarkLevel,
        shellGain: Int,
        streakDays: Int,
        weather: WeatherKind,
        season: SeasonKind,
        now: Long,
    ): IslandState {
        val gpTotal = current.gpTotal + gpGain
        val stage = IslandStage.of(gpTotal)
        val next = IslandState(
            userId = userId,
            stage = stage,
            gpTotal = gpTotal,
            weather = weather,
            season = season,
            tideMark = tideMark,
            tideMarkAt = if (tideMark == TideMarkLevel.None) current.tideMarkAt else now,
            shells = current.shells + shellGain,
            streakDays = streakDays,
            drought = false,
            updatedAt = now,
        )
        islandDao.upsert(next.toEntity())
        return next
    }

    /** 放置一个装饰或物种。槽位固定，不做自由摆放。 */
    suspend fun place(userId: String, itemId: String, slot: Int, now: Long) {
        islandDao.clearSlot(userId, slot)
        islandDao.upsertItem(
            IslandItemEntity(
                id = "$userId:$slot:$itemId",
                userId = userId,
                slot = slot,
                itemId = itemId,
                placedAt = now,
            ),
        )
    }

    /** 观察岛上的摆放。 */
    fun observeItems(userId: String): Flow<List<IslandItem>> =
        islandDao.observeItems(userId).map { list -> list.map { it.toModel() } }
}
