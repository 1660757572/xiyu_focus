package com.tideisle.feature.focus

import com.tideisle.core.data.model.FocusSession
import com.tideisle.core.data.model.GrowthRules
import com.tideisle.core.data.model.IslandStage
import com.tideisle.core.data.model.IslandState
import com.tideisle.core.data.model.SeasonKind
import com.tideisle.core.data.model.SessionStatus
import com.tideisle.core.data.model.ShellRules
import com.tideisle.core.data.model.TideMarkLevel
import com.tideisle.core.data.model.WeatherKind
import com.tideisle.core.data.repository.FocusRepository
import com.tideisle.core.data.repository.IslandRepository
import com.tideisle.core.data.repository.TaskRepository
import com.tideisle.core.data.util.TideisleClock

/**
 * 结算页的状态。
 *
 * 结算页分三段：时长与纯度；岛屿变化；下一步建议。
 *
 * @property durationSec 本次实际专注时长。
 * @property purity 纯度。
 * @property gpGain 本次拿到的生长值。
 * @property shellsGain 本次拿到的贝壳。
 * @property stageChanged 是否发生了阶段升级。
 * @property stageName 当前阶段名。
 * @property stageProgress 当前阶段内的进度。
 * @property nextStageLabel 距离下一阶段的说明。
 * @property status 本次会话的结果状态。
 * @property taskTitle 绑定任务的标题。
 * @property notice 需要说明的一句话，例如进程被杀后的补结算提示。
 */
data class SettlementUiState(
    val sessionId: String = "",
    val durationSec: Int = 0,
    val purity: Float = 1f,
    val gpGain: Int = 0,
    val shellsGain: Int = 0,
    val stageChanged: Boolean = false,
    val stageName: String = IslandStage.ReefCore.label,
    val stageProgress: Float = 0f,
    val nextStageLabel: String? = null,
    val status: SessionStatus = SessionStatus.Completed,
    val taskTitle: String? = null,
    val notice: String? = null,
)

/**
 * 专注结算。
 *
 * 一次专注生成一条会话记录，会话同时写入三处：时长与纯度进统计，
 * 生长值进岛屿，音景快照进回放与推荐。
 */
class FocusSettler(
    private val focusRepository: FocusRepository,
    private val islandRepository: IslandRepository,
    private val taskRepository: TaskRepository,
    private val userId: String,
) {
    /**
     * 结算一次专注。
     *
     * @param session 已结束的会话。
     * @param taskCompleted 是否完成了一个任务。
     * @param weather 当前岛屿天气。
     * @param season 当前季节。
     */
    suspend fun settle(
        session: FocusSession,
        taskCompleted: Boolean,
        weather: WeatherKind,
        season: SeasonKind,
    ): SettlementUiState {
        val streakDays = focusRepository.streakDays(userId)
        val todayStat = focusRepository.recentDailyStats(userId, 2)
            .firstOrNull { it.date == TideisleClock.today() }
        val gpEarnedToday = todayStat?.effectiveSec?.let { effectiveSec ->
            // 用今天的有效时长反推已拿到的生长值，量级与生长规则一致。
            (effectiveSec / 60) * 2
        } ?: 0

        val settlement = GrowthRules.settle(
            session = session,
            streakDays = streakDays,
            taskCompleted = taskCompleted,
            gpEarnedToday = gpEarnedToday,
        )

        val tideMark = when (session.status) {
            SessionStatus.Abandoned -> TideMarkLevel.Light
            SessionStatus.Interrupted -> TideMarkLevel.Deep
            else -> TideMarkLevel.None
        }

        // 一次专注可能包含多个番茄，贝壳按完成的番茄数给。
        val pomoCount = if (session.mode == com.tideisle.core.data.model.FocusMode.Pomodoro) {
            (session.actualSec / (25 * 60)).coerceAtLeast(if (session.status == SessionStatus.Completed) 1 else 0)
        } else if (session.status == SessionStatus.Completed) {
            1
        } else {
            0
        }
        var shells = pomoCount * ShellRules.PER_POMO
        if (tideMark != TideMarkLevel.None) shells += ShellRules.PER_REPAIR

        focusRepository.append(userId, session)
        focusRepository.appendGrowth(
            userId,
            com.tideisle.core.data.model.GrowthEvent(
                id = "gp_${session.id}",
                sessionId = session.id,
                gp = settlement.gp,
                reason = session.status.name,
                createdAt = session.endedAt,
            ),
        )

        val before = islandRepository.findIsland(userId)
        val current = before ?: IslandState(
            userId = userId,
            stage = IslandStage.ReefCore,
            gpTotal = 0,
            weather = weather,
            season = season,
            tideMark = TideMarkLevel.None,
            tideMarkAt = 0L,
            shells = 0,
            streakDays = streakDays,
            drought = false,
            updatedAt = 0L,
        )
        val after = islandRepository.applyGrowth(
            userId = userId,
            current = current,
            gpGain = settlement.gp,
            tideMark = tideMark,
            shellGain = shells,
            streakDays = streakDays,
            weather = weather,
            season = season,
            now = session.endedAt,
        )

        return SettlementUiState(
            sessionId = session.id,
            durationSec = session.actualSec,
            purity = session.purity,
            gpGain = settlement.gp,
            shellsGain = shells,
            stageChanged = before != null && after.stage.ordinal > current.stage.ordinal,
            stageName = after.stage.label,
            stageProgress = after.stageProgress,
            nextStageLabel = after.stage.next?.let { next ->
                "再攒 ${(next.threshold - after.gpTotal).coerceAtLeast(0)} 生长值进入「${next.label}」"
            },
            status = session.status,
            taskTitle = session.taskId?.let { taskRepository.find(it)?.title },
        )
    }
}

/**
 * 把时长格式化成一句人话。
 */
fun formatFocusDuration(seconds: Int): String {
    if (seconds < 60) return "不足 1 分钟"
    val hours = seconds / 3600
    val minutes = (seconds % 3600) / 60
    return when {
        hours > 0 && minutes > 0 -> "$hours 小时 $minutes 分钟"
        hours > 0 -> "$hours 小时"
        else -> "$minutes 分钟"
    }
}

/**
 * 把纯度格式化成百分比文本。
 */
fun formatPurity(purity: Float): String = "${(purity * 100).toInt()}%"
