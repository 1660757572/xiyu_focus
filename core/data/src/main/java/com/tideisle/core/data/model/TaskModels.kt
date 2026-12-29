package com.tideisle.core.data.model

import kotlinx.serialization.Serializable

/**
 * 任务（表27 的 task）。
 *
 * 任务模块只做与专注直接相关的部分，不做完整的项目管理。
 */
data class FocusTask(
    val id: String,
    val title: String,
    val estimatePomo: Int,
    val actualSec: Int,
    val priority: TaskPriority,
    val dueAt: Long?,
    val status: TaskStatus,
    val tags: List<String>,
)

/** 任务优先级。 */
enum class TaskPriority(val label: String) {
    Low("低"),
    Normal("中"),
    High("高"),
    ;

    companion object {
        /** 从持久化值还原。 */
        fun fromStorage(raw: String?): TaskPriority = entries.firstOrNull { it.name == raw } ?: Normal
    }
}

/** 任务状态。 */
enum class TaskStatus(val label: String) {
    Open("进行中"),
    Done("已完成"),
    ;

    companion object {
        /** 从持久化值还原。 */
        fun fromStorage(raw: String?): TaskStatus = entries.firstOrNull { it.name == raw } ?: Open
    }
}

/**
 * 混音预设（表27 的 sound_preset）。
 *
 * 分享时只传参数，包括层标识、音量、EQ 与混响，不传音频文件。
 */
@Serializable
data class SoundPreset(
    val id: String,
    val userId: String,
    val name: String,
    val layers: List<SoundLayerConfig>,
    val eq: MixEq,
    val shared: Boolean,
)

/**
 * 一条音景的层配置。
 *
 * @property soundscapeId 音景标识。
 * @property layerId 层标识：bed / texture / event / melody。
 * @property volume 该层的音量，0f 到 1f。
 * @property enabled 该层是否参与播放。
 */
@Serializable
data class SoundLayerConfig(
    val soundscapeId: String,
    val layerId: String,
    val volume: Float,
    val enabled: Boolean,
)

/**
 * 混音台的 EQ 设置。
 *
 * @property lowHz 低频增益。
 * @property midHz 中频增益。
 * @property highHz 高频增益。
 * @property reverb 混响量。
 */
@Serializable
data class MixEq(
    val lowHz: Float = 0f,
    val midHz: Float = 0f,
    val highHz: Float = 0f,
    val reverb: Float = 0f,
) {
    companion object {
        /** 平直的 EQ。 */
        val Flat: MixEq = MixEq()
    }
}

/**
 * 按日聚合的统计（表27 的 daily_stat）。
 *
 * @property date 本地日期，形如 2026-12-28。
 */
data class DailyStat(
    val userId: String,
    val date: String,
    val effectiveSec: Int,
    val totalSec: Int,
    val purityAvg: Float,
    val sessions: Int,
)

/**
 * 岛志条目（表27 的 achievement）。
 */
data class Achievement(
    val id: String,
    val userId: String,
    val key: String,
    val unlockedAt: Long,
)

/**
 * 同步队列条目（表27 的 sync_op）。
 */
data class SyncOp(
    val id: String,
    val userId: String,
    val opType: String,
    val payload: String,
    val createdAt: Long,
    val synced: Boolean,
)
