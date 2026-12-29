package com.tideisle.core.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

/**
 * 本地库（表27）。
 *
 * 本地库与云端表结构保持一致。会话表只追加不修改，岛屿状态由生长事件重放得出。
 */
@Database(
    entities = [
        SessionEntity::class,
        GrowthEventEntity::class,
        TaskEntity::class,
        IslandEntity::class,
        IslandItemEntity::class,
        SoundPresetEntity::class,
        AchievementEntity::class,
        DailyStatEntity::class,
        SyncOpEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class TideisleDatabase : RoomDatabase() {
    abstract fun focusSessionDao(): FocusSessionDao
    abstract fun taskDao(): TaskDao
    abstract fun islandDao(): IslandDao
    abstract fun soundPresetDao(): SoundPresetDao
    abstract fun achievementDao(): AchievementDao
    abstract fun dailyStatDao(): DailyStatDao
    abstract fun syncOpDao(): SyncOpDao

    companion object {
        private const val NAME = "tideisle.db"

        @Volatile
        private var instance: TideisleDatabase? = null

        /** 进程内唯一的数据库实例。 */
        fun get(context: Context): TideisleDatabase = instance ?: synchronized(this) {
            instance ?: build(context.applicationContext).also { instance = it }
        }

        private fun build(context: Context): TideisleDatabase =
            Room.databaseBuilder(context, TideisleDatabase::class.java, NAME)
                .fallbackToDestructiveMigration()
                .build()
    }
}
