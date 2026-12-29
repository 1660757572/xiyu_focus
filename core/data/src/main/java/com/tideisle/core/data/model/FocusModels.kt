package com.tideisle.core.data.model

/**
 * 专注计时模式（方案文档 表12）。
 *
 * @property label 界面上的名字。
 * @property modeCoefficient 生长值的模式系数（表8）。
 */
enum class FocusMode(
    val label: String,
    val modeCoefficient: Double,
) {
    /** 番茄：默认 25 分钟专注 + 5 分钟休息，4 轮后长休 15 分钟。 */
    Pomodoro("番茄", 1.00),

    /** 正计时：无目标，计满 1 分钟起算。 */
    Forward("正计时", 1.00),

    /** 深度：50 / 60 / 90 分钟单段，无中途休息，默认严格强度。 */
    Deep("深度", 1.10),

    /** 任务型：按任务预估番茄数推进。 */
    Task("任务型", 1.00),

    /** 共专注：与房间同步开始与结束。 */
    Together("共专注", 1.05),
    ;

    companion object {
        /** 从持久化值还原，非法值回落到番茄。 */
        fun fromStorage(raw: String?): FocusMode = entries.firstOrNull { it.name == raw } ?: Pomodoro
    }
}

/**
 * 会话结果状态（表27 的 status）。
 */
enum class SessionStatus {
    /** 正常完成。 */
    Completed,

    /** 主动放弃：完成度低于目标时长的一半。 */
    Abandoned,

    /** 中断：离场超限或离场次数过多。 */
    Interrupted,

    /** 进程被系统杀掉后按时间戳补结算。 */
    Recovered,
    ;

    /** 是否属于「中断」，影响纯度系数与潮痕等级。 */
    val isInterrupted: Boolean get() = this == Interrupted

    companion object {
        /** 从持久化值还原。 */
        fun fromStorage(raw: String?): SessionStatus = entries.firstOrNull { it.name == raw } ?: Completed
    }
}

/**
 * 专注强度档位（表14）。
 *
 * 强度是用户自己选的约束力档位，不做默认最强。
 */
enum class FocusIntensity(val label: String) {
    /** 温和：离开只做本地记录，不阻断。 */
    Gentle("温和"),

    /** 标准：离开时全屏提示，5 秒后可返回，超时判定中断。 */
    Standard("标准"),

    /** 严格：进入系统勿扰或专注模式，离开即触发遮罩并记离场。 */
    Strict("严格"),

    /** 极限：限制指定应用，需要屏幕使用时间权限。 */
    Extreme("极限"),
    ;

    companion object {
        /** 从持久化值还原，非法值回落到标准。 */
        fun fromStorage(raw: String?): FocusIntensity = entries.firstOrNull { it.name == raw } ?: Standard
    }
}

/**
 * 一次专注会话（表27 的 focus_session）。
 *
 * 会话表只追加不修改：时长与纯度进统计，生长值进岛屿，音景快照进回放与推荐。
 *
 * @property id 会话标识。
 * @property taskId 绑定的任务，可以为空表示无任务。
 * @property mode 计时模式。
 * @property planSec 目标时长（秒）。正计时为 0，表示不限。
 * @property actualSec 实际时长（秒）。
 * @property purity 纯度，0f 到 1f。
 * @property status 结果状态。
 * @property startedAt 开始时间，UTC 毫秒。
 * @property endedAt 结束时间，UTC 毫秒。
 * @property soundscapeId 使用的音景标识。
 * @property deviceId 设备标识，用于反作弊与多端合并。
 * @property leaveCount 离场次数。
 * @property leaveSec 离场累计时长（秒）。
 * @property zoneOffsetMillis 当时的时区偏移，用于按本地日聚合。
 */
data class FocusSession(
    val id: String,
    val taskId: String?,
    val mode: FocusMode,
    val planSec: Int,
    val actualSec: Int,
    val purity: Float,
    val status: SessionStatus,
    val startedAt: Long,
    val endedAt: Long,
    val soundscapeId: String,
    val deviceId: String,
    val leaveCount: Int = 0,
    val leaveSec: Int = 0,
    val zoneOffsetMillis: Int = 0,
) {
    /** 完成度：实际时长相对目标时长的比例。正计时没有目标，按 1 计。 */
    val completion: Float
        get() = if (planSec <= 0) 1f else (actualSec.toFloat() / planSec).coerceIn(0f, 1f)

    /** 是否是有效专注：目标达成且纯度不低于 80%。 */
    val isEffective: Boolean
        get() = status == SessionStatus.Completed && purity >= 0.8f &&
            (planSec <= 0 || actualSec >= planSec)

    /** 专注分钟数，向上取整到整分钟。 */
    val focusMinutes: Int get() = (actualSec + 59) / 60
}

/**
 * 生长事件（表27 的 growth_event）。
 *
 * 岛屿状态由生长事件重放得出，不直接覆盖。
 */
data class GrowthEvent(
    val id: String,
    val sessionId: String,
    val gp: Int,
    val reason: String,
    val createdAt: Long,
)
