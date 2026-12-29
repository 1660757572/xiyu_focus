package com.tideisle.core.data.repository

import com.tideisle.core.data.db.AchievementDao
import com.tideisle.core.data.db.AchievementEntity
import com.tideisle.core.data.db.SoundPresetDao
import com.tideisle.core.data.db.TaskDao
import com.tideisle.core.data.model.Achievement
import com.tideisle.core.data.model.FocusTask
import com.tideisle.core.data.model.MixEq
import com.tideisle.core.data.model.SoundLayerConfig
import com.tideisle.core.data.model.SoundPreset
import com.tideisle.core.data.model.TaskStatus
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 任务仓库。任务与专注通过 task_id 关联。 */
class TaskRepository(private val taskDao: TaskDao) {
    fun observeTasks(userId: String): Flow<List<FocusTask>> =
        taskDao.observeTasks(userId).map { list -> list.map { it.toModel() } }

    suspend fun openTasks(userId: String): List<FocusTask> = taskDao.openTasks(userId).map { it.toModel() }

    suspend fun find(id: String): FocusTask? = taskDao.find(id)?.toModel()

    suspend fun save(userId: String, task: FocusTask) {
        taskDao.insert(task.toEntity(userId))
    }

    suspend fun delete(id: String) {
        taskDao.delete(id)
    }

    /** 专注结束后累加实际时长，并可同时把任务标记为完成。 */
    suspend fun accumulate(id: String, seconds: Int, done: Boolean) {
        taskDao.accumulate(id, seconds, if (done) TaskStatus.Done.name else TaskStatus.Open.name)
    }
}

/** 混音预设仓库。分享只传参数，不传音频文件。 */
class SoundPresetRepository(private val presetDao: SoundPresetDao) {

    fun observePresets(userId: String): Flow<List<SoundPreset>> =
        presetDao.observePresets(userId).map { list -> list.map { it.toModel() } }

    suspend fun countPresets(userId: String): Int = presetDao.countPresets(userId)

    suspend fun save(userId: String, preset: SoundPreset) {
        presetDao.upsert(
            com.tideisle.core.data.db.SoundPresetEntity(
                id = preset.id,
                userId = userId,
                name = preset.name,
                layersJson = Mappers.json.encodeToString(preset.layers),
                eqJson = Mappers.json.encodeToString(preset.eq),
                shared = preset.shared,
            ),
        )
    }

    suspend fun delete(id: String) {
        presetDao.delete(id)
    }

    private fun com.tideisle.core.data.db.SoundPresetEntity.toModel(): SoundPreset {
        val layers = runCatching {
            Mappers.json.decodeFromString<List<SoundLayerConfig>>(layersJson)
        }.getOrDefault(emptyList())
        val eq = runCatching { Mappers.json.decodeFromString<MixEq>(eqJson) }.getOrDefault(MixEq.Flat)
        return SoundPreset(id, userId, name, layers, eq, shared)
    }
}

/** 岛志仓库：成就以条目呈现，含描述、达成日期与当时的岛屿缩略图。 */
class AchievementRepository(private val achievementDao: AchievementDao) {
    fun observeAchievements(userId: String): Flow<List<Achievement>> =
        achievementDao.observeAchievements(userId).map { list -> list.map { it.toModel() } }

    suspend fun find(userId: String, key: String): Achievement? = achievementDao.find(userId, key)?.toModel()

    suspend fun unlock(userId: String, key: String, now: Long) {
        if (find(userId, key) != null) return
        achievementDao.upsert(
            AchievementEntity(
                id = "$userId:$key",
                userId = userId,
                key = key,
                unlockedAt = now,
            ),
        )
    }
}
