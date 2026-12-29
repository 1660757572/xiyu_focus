package com.tideisle.core.data.repository

import com.tideisle.core.data.db.AchievementEntity
import com.tideisle.core.data.db.DailyStatEntity
import com.tideisle.core.data.db.GrowthEventEntity
import com.tideisle.core.data.db.IslandEntity
import com.tideisle.core.data.db.IslandItemEntity
import com.tideisle.core.data.db.SessionEntity
import com.tideisle.core.data.db.TaskEntity
import com.tideisle.core.data.model.Achievement
import com.tideisle.core.data.model.DailyStat
import com.tideisle.core.data.model.FocusMode
import com.tideisle.core.data.model.FocusSession
import com.tideisle.core.data.model.FocusTask
import com.tideisle.core.data.model.GrowthEvent
import com.tideisle.core.data.model.IslandItem
import com.tideisle.core.data.model.IslandStage
import com.tideisle.core.data.model.IslandState
import com.tideisle.core.data.model.SeasonKind
import com.tideisle.core.data.model.SessionStatus
import com.tideisle.core.data.model.TaskPriority
import com.tideisle.core.data.model.TaskStatus
import com.tideisle.core.data.model.TideMarkLevel
import com.tideisle.core.data.model.WeatherKind
import kotlinx.serialization.json.Json

/** 仓库层共用的 JSON 配置。 */
internal object Mappers {
    val json: Json = Json { ignoreUnknownKeys = true; encodeDefaults = true }
}

// 转换函数放在包级别，同包内直接可用，不用逐个 import。

fun SessionEntity.toModel(): FocusSession = FocusSession(
    id = id,
    taskId = taskId,
    mode = FocusMode.fromStorage(mode),
    planSec = planSec,
    actualSec = actualSec,
    purity = purity,
    status = SessionStatus.fromStorage(status),
    startedAt = startedAt,
    endedAt = endedAt,
    soundscapeId = soundscapeId,
    deviceId = deviceId,
    leaveCount = leaveCount,
    leaveSec = leaveSec,
    zoneOffsetMillis = zoneOffsetMillis,
)

fun FocusSession.toEntity(userId: String): SessionEntity = SessionEntity(
    id = id,
    userId = userId,
    taskId = taskId,
    mode = mode.name,
    planSec = planSec,
    actualSec = actualSec,
    purity = purity,
    status = status.name,
    startedAt = startedAt,
    endedAt = endedAt,
    soundscapeId = soundscapeId,
    deviceId = deviceId,
    leaveCount = leaveCount,
    leaveSec = leaveSec,
    zoneOffsetMillis = zoneOffsetMillis,
)

fun GrowthEventEntity.toModel(): GrowthEvent = GrowthEvent(id, sessionId, gp, reason, createdAt)

fun IslandEntity.toModel(): IslandState = IslandState(
    userId = userId,
    stage = runCatching { IslandStage.valueOf(stage) }.getOrDefault(IslandStage.ReefCore),
    gpTotal = gpTotal,
    weather = WeatherKind.fromStorage(weather),
    season = SeasonKind.fromStorage(season),
    tideMark = TideMarkLevel.fromStorage(tideMark),
    tideMarkAt = tideMarkAt,
    shells = shells,
    streakDays = streakDays,
    drought = drought,
    updatedAt = updatedAt,
)

fun IslandState.toEntity(): IslandEntity = IslandEntity(
    userId = userId,
    stage = stage.name,
    gpTotal = gpTotal,
    weather = weather.name,
    season = season.name,
    tideMark = tideMark.name,
    tideMarkAt = tideMarkAt,
    shells = shells,
    streakDays = streakDays,
    drought = drought,
    updatedAt = updatedAt,
)

fun TaskEntity.toModel(): FocusTask = FocusTask(
    id = id,
    title = title,
    estimatePomo = estimatePomo,
    actualSec = actualSec,
    priority = TaskPriority.fromStorage(priority),
    dueAt = dueAt,
    status = TaskStatus.fromStorage(status),
    tags = tags.split(',').map(String::trim).filter(String::isNotEmpty),
)

fun FocusTask.toEntity(userId: String): TaskEntity = TaskEntity(
    id = id,
    userId = userId,
    title = title,
    estimatePomo = estimatePomo,
    actualSec = actualSec,
    priority = priority.name,
    dueAt = dueAt,
    status = status.name,
    tags = tags.joinToString(","),
)

fun DailyStatEntity.toModel(): DailyStat = DailyStat(userId, date, effectiveSec, totalSec, purityAvg, sessions)

fun AchievementEntity.toModel(): Achievement = Achievement(id, userId, key, unlockedAt)

fun IslandItemEntity.toModel(): IslandItem = IslandItem(id, userId, slot, itemId, placedAt)
