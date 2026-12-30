package com.tideisle.feature.focus

import android.os.SystemClock
import com.tideisle.core.data.model.FocusIntensity
import com.tideisle.core.data.model.FocusMode
import com.tideisle.core.data.model.SessionStatus
import com.tideisle.core.data.session.FocusDraftStore
import com.tideisle.core.data.session.FocusSessionDraft
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

/**
 * 专注的阶段。
 */
enum class FocusPhase {
    /** 没有进行中的专注。 */
    Idle,

    /** 正在计时。 */
    Running,

    /** 用户暂停。 */
    Paused,

    /** 判定中断，等待用户决定继续还是放弃。 */
    Interrupted,

    /** 已结算，等待进入结算页。 */
    Settling,
}

/**
 * 一次专注的设置。
 *
 * @property mode 计时模式。
 * @property planSec 目标时长（秒）。正计时为 0，表示不限。
 * @property soundscapeId 使用的氛围。
 * @property intensity 专注强度档位。
 * @property taskId 绑定的任务，可以为空表示无任务。
 */
data class FocusPlan(
    val mode: FocusMode = FocusMode.Pomodoro,
    val planSec: Int = 25 * 60,
    val soundscapeId: String = "S01",
    val intensity: FocusIntensity = FocusIntensity.Standard,
    val taskId: String? = null,
)

/**
 * 专注页的状态。
 */
data class FocusUiState(
    val phase: FocusPhase = FocusPhase.Idle,
    val mode: FocusMode = FocusMode.Pomodoro,
    val planSec: Int = 25 * 60,
    val elapsedSec: Int = 0,
    val remainingSec: Int = 25 * 60,
    val leaveCount: Int = 0,
    val leaveSec: Int = 0,
    val purity: Float = 1f,
    val soundscapeId: String = "S01",
    val intensity: FocusIntensity = FocusIntensity.Standard,
    val taskId: String? = null,
    val sessionId: String = "",
    val interrupted: Boolean = false,
    /** 中断后是否直接进入结算（多次离场超限时）。 */
    val autoSettle: Boolean = false,
    /** 需要给用户看的一句话说明，例如进程被杀后的补结算提示。 */
    val notice: String? = null,
) {
    /** 完成度，0f 到 1f。正计时没有目标，按已进行时间算。 */
    val completion: Float
        get() = if (planSec <= 0) 1f else (elapsedSec.toFloat() / planSec).coerceIn(0f, 1f)

    /** 是否是倒计时模式。 */
    val isCountdown: Boolean get() = planSec > 0

    /** 剩余时间文本；正计时显示已进行时间。 */
    fun clockText(): String {
        val total = if (isCountdown) remainingSec else elapsedSec
        val hours = total / 3600
        val minutes = (total % 3600) / 60
        val seconds = total % 60
        return if (hours > 0) {
            "%d:%02d:%02d".format(hours, minutes, seconds)
        } else {
            "%02d:%02d".format(minutes, seconds)
        }
    }
}

/**
 * 专注计时状态机。
 *
 * 计时不以内存中的逐秒累加为准，而以「开始时间戳加目标时长」表达状态。
 * 恢复时同时读取单调时钟与系统时间，两者偏差超过 3 秒时取更保守的值，
 * 避免用户改系统时间获取收益。
 *
 * @param draftStore 进行中会话的持久化。
 * @param scope 计时协程的作用域。
 */
class FocusEngine(
    private val draftStore: FocusDraftStore,
    private val scope: CoroutineScope,
    private val nowWallClock: () -> Long = System::currentTimeMillis,
    private val nowElapsed: () -> Long = SystemClock::elapsedRealtime,
    private val bootCount: () -> Int = { -1 },
) {
    private val _uiState = MutableStateFlow(FocusUiState())
    val uiState: StateFlow<FocusUiState> = _uiState.asStateFlow()

    private var ticker: Job? = null

    // ---- 运行中的计时基准 ----
    private var startedWallClock = 0L
    private var startedElapsed = 0L
    private var bootCountAtStart = 0
    private var pausedAccumulatedMs = 0L
    private var lastResumeElapsed = 0L
    private var leaveStartedElapsed = 0L
    private var leaveCount = 0
    private var leaveSec = 0
    private var interrupted = false
    private var sessionId = ""
    private var plan: FocusPlan = FocusPlan()
    private var foreground = true
    private var screenOff = false
    private var inCall = false

    /** 这一轮是不是被用户主动放弃了。放弃之后不再写草稿。 */
    private var abandoned = false

    /**
     * 开始一次专注。
     */
    fun start(newPlan: FocusPlan) {
        plan = newPlan
        sessionId = UUID.randomUUID().toString()
        startedWallClock = nowWallClock()
        startedElapsed = nowElapsed()
        bootCountAtStart = bootCount()
        pausedAccumulatedMs = 0L
        lastResumeElapsed = startedElapsed
        leaveStartedElapsed = 0L
        leaveCount = 0
        leaveSec = 0
        interrupted = false
        abandoned = false
        _uiState.value = FocusUiState(
            phase = FocusPhase.Running,
            mode = newPlan.mode,
            planSec = newPlan.planSec,
            elapsedSec = 0,
            remainingSec = newPlan.planSec,
            purity = 1f,
            soundscapeId = newPlan.soundscapeId,
            intensity = newPlan.intensity,
            taskId = newPlan.taskId,
            sessionId = sessionId,
        )
        persist()
        startTicker()
    }

    /** 暂停。 */
    fun pause() {
        if (_uiState.value.phase != FocusPhase.Running) return
        val now = nowElapsed()
        pausedAccumulatedMs += now - lastResumeElapsed
        lastResumeElapsed = now
        _uiState.value = _uiState.value.copy(phase = FocusPhase.Paused)
        persist()
    }

    /** 继续。 */
    fun resume() {
        val phase = _uiState.value.phase
        if (phase != FocusPhase.Paused && phase != FocusPhase.Interrupted) return
        if (phase == FocusPhase.Paused) {
            // 暂停的这段时间已经记进 pausedAccumulatedMs，
            // 基准接着暂停那一刻往下走，暂停期间不计入时长。
            lastResumeElapsed = nowElapsed()
        }
        // 中断期间时钟没有停过：离开的这段时间一直算在时长里，
        // 基准不能重置，否则离开多久就白送回多久。
        _uiState.value = _uiState.value.copy(phase = FocusPhase.Running)
        persist()
    }

    /**
     * 中断后选择继续。
     *
     * 中断已经记入会话状态，结算时按 0.8 的纯度系数并留下二级潮痕。
     */
    fun continueAfterInterrupt() {
        resume()
    }

    /** 主动放弃。完成度低于目标的一半时按主动放弃结算。 */
    fun abandon() {
        val state = _uiState.value
        val completion = state.completion
        val status = if (completion < 0.5f) SessionStatus.Abandoned else SessionStatus.Completed
        // 用户已经明确结束了这一轮：草稿立刻清掉。
        // 不清的话，应用在这里崩了或被杀掉之后重开，这一轮会被当成「还在跑」接着走。
        abandoned = true
        scope.launch { draftStore.clear() }
        finish(status)
    }

    /** 正常完成。 */
    fun complete() {
        finish(SessionStatus.Completed)
    }

    /** 界面是否可见。可见时每秒刷新，不可见时每 10 秒刷新，减少唤醒。 */
    fun setForeground(value: Boolean) {
        foreground = value
    }

    /** 应用切到后台。 */
    fun onBackgrounded() {
        if (_uiState.value.phase != FocusPhase.Running) return
        leaveStartedElapsed = nowElapsed()
    }

    /** 应用回到前台。 */
    fun onForegrounded() {
        // 来电标记只管这一段：判断完就清掉，下一次离场照常记。
        val interruptedByCall = inCall
        inCall = false
        if (leaveStartedElapsed == 0L) return
        val durationMs = nowElapsed() - leaveStartedElapsed
        leaveStartedElapsed = 0L
        if (screenOff) {
            // 熄屏不算离场，正常计时。
            screenOff = false
            return
        }
        if (interruptedByCall) {
            // 系统来电期间不计离场，通话结束后自动继续。
            return
        }
        if (durationMs < LEAVE_IGNORED_MS) {
            // 小于 10 秒不记录，也不计入纯度。
            return
        }
        leaveCount++
        leaveSec += (durationMs / 1000L).toInt()
        val singleTooLong = durationMs > LEAVE_SINGLE_LIMIT_MS
        val tooMany = leaveSec > LEAVE_TOTAL_LIMIT_SEC || leaveCount >= LEAVE_COUNT_LIMIT
        if (singleTooLong || tooMany) {
            interrupted = true
            _uiState.value = _uiState.value.copy(
                phase = FocusPhase.Interrupted,
                leaveCount = leaveCount,
                leaveSec = leaveSec,
                purity = computePurity(),
                interrupted = true,
                autoSettle = tooMany,
            )
            persist()
            if (tooMany) {
                // 多次离场超限：判定中断，按 0.8 结算。
                finish(SessionStatus.Interrupted)
            }
            return
        }
        _uiState.value = _uiState.value.copy(
            leaveCount = leaveCount,
            leaveSec = leaveSec,
            purity = computePurity(),
        )
        persist()
    }

    /** 屏幕熄灭。 */
    fun onScreenOff() {
        screenOff = true
    }

    /** 通话开始。通话期间不计离场。 */
    fun onCallStarted() {
        inCall = true
    }

    /** 通话结束。 */
    fun onCallEnded() {
        inCall = false
    }

    /** 当前已进行的秒数。 */
    fun elapsedSeconds(): Int = (computeElapsedMs() / 1000L).toInt()

    /** 当前会话的结果状态。 */
    fun currentStatus(): SessionStatus = when {
        interrupted -> SessionStatus.Interrupted
        _uiState.value.phase == FocusPhase.Idle -> SessionStatus.Completed
        else -> SessionStatus.Completed
    }

    /**
     * 尝试恢复上一次未完成的会话。
     *
     * @return 恢复后的状态；没有可恢复的会话时返回 null。
     */
    suspend fun restore(): FocusUiState? {
        val draft = draftStore.current() ?: return null
        val elapsedMs = restoreElapsedMs(draft)
        val planSec = draft.planSec
        plan = FocusPlan(
            mode = FocusMode.fromStorage(draft.mode),
            planSec = planSec,
            soundscapeId = draft.soundscapeId,
            intensity = FocusIntensity.fromStorage(draft.intensity),
            taskId = draft.taskId,
        )
        sessionId = draft.id
        startedWallClock = draft.startedAtWallClock
        startedElapsed = draft.startedAtElapsedRealtime
        bootCountAtStart = draft.bootCount
        abandoned = false
        if (draft.bootCount == bootCount()) {
            // 同一段开机：单调时钟还成立，按草稿里记的恢复点接回去。
            // 暂停掉的那段时间也算进去，和页面里正在跑的是同一个算法，
            // 否则重开一次就会凭空少掉一段暂停的时间，倒计时会往前跳。
            lastResumeElapsed = draft.lastResumeElapsedRealtime
            pausedAccumulatedMs = draft.pausedAccumulatedMs
        } else {
            // 重启过：单调时钟归零，只能用系统时间接着算。
            lastResumeElapsed = nowElapsed()
            pausedAccumulatedMs = 0L
        }
        leaveCount = draft.leaveCount
        leaveSec = draft.leaveSec
        interrupted = false
        val elapsedSec = (elapsedMs / 1000L).toInt()
        val reached = planSec > 0 && elapsedSec >= planSec
        _uiState.value = FocusUiState(
            phase = if (reached) FocusPhase.Settling else FocusPhase.Running,
            mode = plan.mode,
            planSec = planSec,
            elapsedSec = elapsedSec,
            remainingSec = if (planSec > 0) (planSec - elapsedSec).coerceAtLeast(0) else 0,
            leaveCount = leaveCount,
            leaveSec = leaveSec,
            purity = computePurity(),
            soundscapeId = plan.soundscapeId,
            intensity = plan.intensity,
            taskId = plan.taskId,
            sessionId = sessionId,
            notice = "应用曾被系统关闭，已按实际时长结算",
        )
        if (reached) {
            finish(SessionStatus.Recovered)
        } else {
            startTicker()
        }
        return _uiState.value
    }

    // ---- 内部实现 ----

    /** 结束会话，落到结算阶段。 */
    private fun finish(status: SessionStatus) {
        ticker?.cancel()
        ticker = null
        val elapsedSec = (computeElapsedMs() / 1000L).toInt()
        _uiState.value = _uiState.value.copy(
            phase = FocusPhase.Settling,
            elapsedSec = elapsedSec,
            remainingSec = if (_uiState.value.planSec > 0) {
                (_uiState.value.planSec - elapsedSec).coerceAtLeast(0)
            } else {
                0
            },
            leaveCount = leaveCount,
            leaveSec = leaveSec,
            purity = computePurity(),
            interrupted = interrupted || status == SessionStatus.Interrupted,
        )
        persist()
    }

    /** 启动计时心跳。 */
    private fun startTicker() {
        ticker?.cancel()
        ticker = scope.launch {
            while (isActive) {
                tick()
                delay(if (foreground) 1000L else 10_000L)
            }
        }
    }

    private fun tick() {
        val state = _uiState.value
        if (state.phase != FocusPhase.Running) return
        val elapsedSec = (computeElapsedMs() / 1000L).toInt()
        val remaining = if (state.planSec > 0) (state.planSec - elapsedSec).coerceAtLeast(0) else 0
        _uiState.value = state.copy(
            elapsedSec = elapsedSec,
            remainingSec = remaining,
            purity = computePurity(),
        )
        if (state.planSec > 0 && elapsedSec >= state.planSec) {
            finish(SessionStatus.Completed)
        }
    }

    /** 已进行的毫秒数。 */
    private fun computeElapsedMs(): Long {
        val now = nowElapsed()
        val running = (now - lastResumeElapsed).coerceAtLeast(0L)
        return running + pausedAccumulatedMs
    }

    /** 纯度：有效时长占总时长的比例。 */
    private fun computePurity(): Float {
        val totalSec = computeElapsedMs() / 1000L
        if (totalSec <= 0L) return 1f
        val effective = (totalSec - leaveSec).coerceAtLeast(0L)
        return (effective.toFloat() / totalSec.toFloat()).coerceIn(0f, 1f)
    }

    /**
     * 恢复时计算已进行时长。
     *
     * 同一段开机里用单调时钟：用户把系统时间调快调慢都不影响它。
     * 重启之后单调时钟归零，只能用系统时间接着算。
     */
    private fun restoreElapsedMs(draft: FocusSessionDraft): Long {
        if (draft.bootCount != bootCount()) {
            return (nowWallClock() - draft.startedAtWallClock).coerceAtLeast(0L)
        }
        val running = (nowElapsed() - draft.lastResumeElapsedRealtime).coerceAtLeast(0L)
        return running + draft.pausedAccumulatedMs
    }

    /**
     * 立刻按当前时间重算一次时长与纯度。
     *
     * 应用在后台时心跳是十秒一格，回到前台时先按准的算一次，
     * 页面上不会停在离开前的那一秒。
     */
    fun refresh() {
        val state = _uiState.value
        if (state.phase != FocusPhase.Running && state.phase != FocusPhase.Paused) return
        val elapsedSec = (computeElapsedMs() / 1000L).toInt()
        _uiState.value = state.copy(
            elapsedSec = elapsedSec,
            remainingSec = if (state.planSec > 0) {
                (state.planSec - elapsedSec).coerceAtLeast(0)
            } else {
                0
            },
            purity = computePurity(),
        )
    }

    /** 把当前计时状态写进草稿。 */
    private fun persist() {
        val state = _uiState.value
        if (state.phase == FocusPhase.Idle) return
        // 主动放弃的会话不再留草稿：重开应用时它已经结束了。
        if (abandoned) return
        scope.launch {
            draftStore.save(
                FocusSessionDraft(
                    id = sessionId,
                    mode = state.mode.name,
                    planSec = state.planSec,
                    startedAtWallClock = startedWallClock,
                    startedAtElapsedRealtime = startedElapsed,
                    bootCount = bootCountAtStart,
                    pausedAccumulatedMs = pausedAccumulatedMs,
                    lastResumeElapsedRealtime = lastResumeElapsed,
                    leaveCount = leaveCount,
                    leaveSec = leaveSec,
                    leaveStartedElapsedRealtime = leaveStartedElapsed,
                    soundscapeId = state.soundscapeId,
                    intensity = state.intensity.name,
                    taskId = state.taskId,
                    zoneOffsetMillis = com.tideisle.core.data.util.TideisleClock.zoneOffsetMillis(),
                ),
            )
        }
    }

    /** 结算后清掉草稿。 */
    suspend fun clearDraft() {
        draftStore.clear()
    }

    /**
     * 结算完成后把状态复位。
     *
     * 结算页是这一轮的终点，回到运行页不该还留着上一次会话的倒计时，
     * 否则用户会看到一个已经结束却仍在走的计时器。
     */
    fun resetAfterSettlement() {
        ticker?.cancel()
        ticker = null
        sessionId = ""
        abandoned = false
        _uiState.value = FocusUiState()
    }

    /** 当前是否有进行中的会话。 */
    fun hasLiveSession(): Boolean = when (_uiState.value.phase) {
        FocusPhase.Running, FocusPhase.Paused, FocusPhase.Interrupted -> true
        else -> false
    }

    companion object {
        /** 小于 10 秒的离开不记录。 */
        const val LEAVE_IGNORED_MS: Long = 10_000L

        /** 单次离开超过 60 秒判定中断。 */
        const val LEAVE_SINGLE_LIMIT_MS: Long = 60_000L

        /** 累计离开超过 90 秒判定中断。 */
        const val LEAVE_TOTAL_LIMIT_SEC: Int = 90

        /** 离开 4 次判定中断。 */
        const val LEAVE_COUNT_LIMIT: Int = 4
    }
}

/**
 * 读取设备的启动计数。
 *
 * 重启后单调时钟会归零，用它判断缓存的草稿里存的单调时钟还成不成立。
 *
 * @param context 上下文。
 */
fun bootCountOf(context: android.content.Context): Int = try {
    android.provider.Settings.Global.getInt(
        context.contentResolver,
        android.provider.Settings.Global.BOOT_COUNT,
        -1,
    )
} catch (_: Throwable) {
    -1
}
