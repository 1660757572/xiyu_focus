package com.tideisle.core.data.model

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * 生长值计算（方案文档 3.2 节 表8）。
 *
 * 生长值按分钟折算，再乘三个系数，最后加任务奖励。系数的作用是把「专注质量」写进数值，
 * 而不只是堆时长。
 */
object GrowthRules {

    /** 每日生长值上限。超出部分按 50% 折算贝壳。 */
    const val DAILY_GP_CAP: Int = 480

    /** 超出每日上限的部分折算成贝壳的比例。 */
    const val OVERFLOW_SHELL_RATIO: Double = 0.5

    /** 每完成一个任务的奖励。 */
    const val TASK_REWARD: Int = 5

    /** 连续性加成：每连续一天 2%，上限 20%。 */
    const val STREAK_STEP: Double = 0.02

    /** 连续性加成上限。 */
    const val STREAK_MAX: Double = 0.20

    /**
     * 纯度系数。
     *
     * 纯度越低系数越低，但最低不低于 0.8，中断不清零。
     */
    fun purityCoefficient(purity: Float, interrupted: Boolean): Double = when {
        interrupted -> 0.80
        purity >= 0.95f -> 1.15
        purity >= 0.80f -> 1.00
        else -> 0.85
    }

    /** 连续性加成。断签只重置加成，不重置累计生长值。 */
    fun streakBonus(streakDays: Int): Double =
        min(streakDays.coerceAtLeast(0) * STREAK_STEP, STREAK_MAX)

    /**
     * 计算一次会话带来的生长值。
     *
     * @param session 刚结算的会话。
     * @param streakDays 结算当天的连续专注天数。
     * @param taskCompleted 是否完成了一个任务。
     * @param gpEarnedToday 今天已经拿到的生长值。
     * @return 生长值与被折算成贝壳的溢出部分。
     */
    fun settle(
        session: FocusSession,
        streakDays: Int,
        taskCompleted: Boolean,
        gpEarnedToday: Int,
    ): GrowthSettlement {
        val coefficient = purityCoefficient(session.purity, session.status.isInterrupted)
        val bonus = streakBonus(streakDays)
        val raw = session.focusMinutes * coefficient * bonus * session.mode.modeCoefficient +
            if (taskCompleted) TASK_REWARD.toDouble() else 0.0
        var gp = raw.roundToInt().coerceAtLeast(0)

        // 主动放弃记 0 生长值，但留下潮痕。
        if (session.status == SessionStatus.Abandoned) gp = 0

        var overflow = 0
        if (gpEarnedToday + gp > DAILY_GP_CAP) {
            overflow = gpEarnedToday + gp - DAILY_GP_CAP
            gp -= overflow
        }
        return GrowthSettlement(
            gp = gp,
            overflowShells = (overflow * OVERFLOW_SHELL_RATIO).roundToInt(),
            coefficient = coefficient,
            streakBonus = bonus,
        )
    }
}

/**
 * 一次结算的结果。
 *
 * @property gp 实际计入的生长值。
 * @property overflowShells 超出每日上限后折算出的贝壳。
 * @property coefficient 纯度系数。
 * @property streakBonus 连续性加成。
 */
data class GrowthSettlement(
    val gp: Int,
    val overflowShells: Int,
    val coefficient: Double,
    val streakBonus: Double,
)

/**
 * 贝壳来源（表11）。贝壳只用于外观，来源全部与专注行为绑定。
 */
object ShellRules {
    /** 完成一个番茄。 */
    const val PER_POMO: Int = 3

    /** 每日上限。 */
    const val DAILY_CAP: Int = 60

    /** 修复潮痕。 */
    const val PER_REPAIR: Int = 15

    /** 参观好友岛屿并点赞。 */
    const val PER_VISIT_LIKE: Int = 5

    /** 每日点赞上限。 */
    const val VISIT_LIKE_DAILY_CAP: Int = 3

    /** 查看周报或月报。 */
    const val PER_REPORT: Int = 10

    /** 连续 7 天达成。 */
    const val PER_WEEK_STREAK: Int = 30

    /** 把当天的贝壳收入累加到余额上，返回新的余额。 */
    fun add(current: Int, delta: Int): Int = max(0, current + delta)

    /** 当日贝壳收入封顶。 */
    fun capDaily(total: Int): Int = min(total, DAILY_CAP)
}
