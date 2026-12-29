package com.tideisle.feature.focus

/**
 * 「不要分心」的判定结果。
 */
enum class DistractionVerdict {
    /** 继续专注。 */
    Continue,

    /** 提醒用户：离开太久还没回来。 */
    Warn,

    /** 终止这一轮专注。 */
    Terminate,
}

/**
 * 「不要分心」的判定阈值。
 *
 * 阈值全部可配置：不同用户对「离开多久算分心」的容忍度差很多，
 * 写死一套数值会让一半用户觉得太严。
 *
 * @property graceSec 宽限期（秒）。离开不超过这么久还算没超时。
 * @property maxLeaveCount 允许的离开次数。超过这个次数就终止。
 * @property singleLeaveLimitSec 单次离开的上限（秒）。超过就终止。
 */
data class DistractionGuardLimits(
    val graceSec: Int = 45,
    val maxLeaveCount: Int = 4,
    val singleLeaveLimitSec: Int = 180,
)

/**
 * 一次判定需要的现场信息。
 *
 * @property foregroundPackage 系统查到的当前前台包名。查不到时为 null，例如没有用量访问权限。
 * @property lastLeaveAtMillis 上次离开的时刻（毫秒）。没有离开记录时为 0。
 * @property leaveCount 这一轮已经发生的离开次数，不含当前这次还没回来的离开。
 * @property whitelist 白名单包名。白名单里的应用是用户自己放行的，不算分心。
 * @property limits 判定阈值。
 * @property nowMillis 当前时刻（毫秒）。
 */
data class DistractionGuardInput(
    val foregroundPackage: String?,
    val lastLeaveAtMillis: Long,
    val leaveCount: Int,
    val whitelist: Set<String>,
    val limits: DistractionGuardLimits = DistractionGuardLimits(),
    val nowMillis: Long,
)

/**
 * 判定的结果。
 *
 * @property verdict 判定结果。
 * @property reason 一句话原因。终止时这句话可以直接写进结算备注。
 * @property countedAsLeave 这次离开要不要计入离开次数。白名单与查不到前台时不计入。
 */
data class DistractionGuardResult(
    val verdict: DistractionVerdict,
    val reason: String,
    val countedAsLeave: Boolean,
)

/**
 * 一轮专注里的离开记录，由上层保存并在进程恢复时还原。
 *
 * @property lastLeaveAtMillis 上次离开的时刻（毫秒），没有离开时为 0。
 * @property leaveCount 这一轮已经发生的离开次数。
 */
data class DistractionGuardSession(
    val lastLeaveAtMillis: Long = 0L,
    val leaveCount: Int = 0,
)

/**
 * 「不要分心」的判定。
 *
 * 这里只做判定：查前台应用要用 UsageStatsManager，发通知要发通知权限，
 * 两件事都依赖系统权限，放在 app 层做。feature 层给出「继续 / 提醒 / 终止」
 * 和一句能直接写进结算备注的原因。
 */
object DistractionGuard {
    /**
     * 判定当前这一次离开要不要提醒或终止。
     *
     * 判定顺序：白名单 → 没有离开记录 → 离开次数 → 单次时长 → 宽限期。
     * 次数排在时长前面，因为反复离开比单次待得久更需要终止。
     */
    fun evaluate(input: DistractionGuardInput): DistractionGuardResult {
        val limits = input.limits
        val foreground = input.foregroundPackage
        // 查不到前台应用时不作判断：没有权限不代表用户分心，不能因此作废一轮专注。
        if (foreground == null) {
            return DistractionGuardResult(
                verdict = DistractionVerdict.Continue,
                reason = "没有取到前台应用，暂时不判定分心",
                countedAsLeave = false,
            )
        }
        // 白名单里的应用是用户自己放行的，不算分心，也不计入离开次数。
        if (foreground in input.whitelist) {
            return DistractionGuardResult(
                verdict = DistractionVerdict.Continue,
                reason = "在白名单应用里，不算分心",
                countedAsLeave = false,
            )
        }
        // 没有离开记录说明人还在本应用里。
        if (input.lastLeaveAtMillis <= 0L) {
            return DistractionGuardResult(
                verdict = DistractionVerdict.Continue,
                reason = "没有离开记录",
                countedAsLeave = false,
            )
        }
        val awaySec = ((input.nowMillis - input.lastLeaveAtMillis) / 1000L).coerceAtLeast(0L)
        // 这次离开算第 leaveCount + 1 次。次数超过上限才终止，也就是上限用完之后的第一次离开会终止。
        val leaveTimes = input.leaveCount + 1
        if (leaveTimes > limits.maxLeaveCount) {
            return DistractionGuardResult(
                verdict = DistractionVerdict.Terminate,
                reason = "已经离开 $leaveTimes 次，超过上限 ${limits.maxLeaveCount} 次，这一轮专注作废",
                countedAsLeave = true,
            )
        }
        if (awaySec > limits.singleLeaveLimitSec) {
            return DistractionGuardResult(
                verdict = DistractionVerdict.Terminate,
                reason = "单次离开 ${awaySec / 60} 分钟，超过上限 ${limits.singleLeaveLimitSec / 60} 分钟，这一轮专注作废",
                countedAsLeave = true,
            )
        }
        if (awaySec > limits.graceSec) {
            return DistractionGuardResult(
                verdict = DistractionVerdict.Warn,
                reason = "离开已经 $awaySec 秒，超过 ${limits.graceSec} 秒宽限期",
                countedAsLeave = true,
            )
        }
        return DistractionGuardResult(
            verdict = DistractionVerdict.Continue,
            reason = "离开 $awaySec 秒，还在宽限期内",
            countedAsLeave = true,
        )
    }
}
