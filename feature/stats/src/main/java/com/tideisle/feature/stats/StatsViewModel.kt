package com.tideisle.feature.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.tideisle.core.data.model.DailyStat
import com.tideisle.core.data.model.FocusSession
import com.tideisle.core.data.model.FocusTask
import com.tideisle.core.data.model.TaskPriority
import com.tideisle.core.data.model.TaskStatus
import com.tideisle.core.data.repository.FocusRepository
import com.tideisle.core.data.repository.TaskRepository
import com.tideisle.core.data.util.TideisleClock
import java.util.Calendar
import java.util.UUID
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import ui.feice.mochi.chart.MochiChartPoint

/** 热力图统计的会话条数上限：只看最近的记录，避免历史太多时每次都全表重算。 */
private const val HEAT_SESSION_LIMIT = 500

/** 统计页展示的天数。 */
private const val RECENT_DAYS = 7

/** 任务分布最多分几片，超出的合并成「其他」。 */
private const val MAX_TASK_SLICES = 6

/** 新建任务时的默认预估番茄数。 */
private const val DEFAULT_ESTIMATE = 1

/** 预估番茄数的上限。 */
private const val MAX_ESTIMATE = 24

/** 没有绑定任务的专注。 */
private const val NO_TASK_LABEL = "无任务"

/** 任务已经被删掉，但历史会话还留着。 */
private const val DELETED_TASK_LABEL = "已删除的任务"

/**
 * 统计与任务的状态持有者。
 *
 * 统计全部由会话和按日聚合重放得出，不另外存一份快照，
 * 这样会话改一次，四个数字和四张图同时跟着变。
 */
class StatsViewModel(
    private val focusRepository: FocusRepository,
    private val taskRepository: TaskRepository,
    private val userId: String,
) : ViewModel() {

    /** 外部预置的新任务标题，例如从「待专注」建议跳转过来时带上。 */
    private val presetTitle = MutableStateFlow("")

    /** 统计页的状态。 */
    val uiState: StateFlow<StatsUiState> = combine(
        focusRepository.observeDailyStats(userId),
        focusRepository.observeRecentSessions(userId, HEAT_SESSION_LIMIT),
        taskRepository.observeTasks(userId),
    ) { daily, sessions, tasks ->
        buildStats(daily = daily, sessions = sessions, tasks = tasks)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = StatsUiState(),
    )

    /** 任务页的状态。 */
    val tasksState: StateFlow<TasksUiState> = combine(
        taskRepository.observeTasks(userId),
        presetTitle,
    ) { tasks, title ->
        TasksUiState(tasks = sortTasks(tasks), newTaskTitle = title, loading = false)
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000),
        initialValue = TasksUiState(),
    )

    /**
     * 新建任务。
     *
     * 预估番茄数先给一个保守值，用户在任务页里用步进器改。
     */
    fun addTask(title: String) {
        val trimmed = title.trim()
        if (trimmed.isEmpty()) return
        viewModelScope.launch {
            taskRepository.save(
                userId = userId,
                task = FocusTask(
                    id = UUID.randomUUID().toString(),
                    title = trimmed,
                    estimatePomo = DEFAULT_ESTIMATE,
                    actualSec = 0,
                    priority = TaskPriority.Normal,
                    dueAt = null,
                    status = TaskStatus.Open,
                    tags = emptyList(),
                ),
            )
        }
    }

    /**
     * 勾选完成与取消完成。
     *
     * 这里不记时长：实际时长由专注结束后自动累加，
     * 手动勾选只改状态。
     */
    fun toggleDone(taskId: String) {
        viewModelScope.launch {
            val task = taskRepository.find(taskId) ?: return@launch
            if (task.status == TaskStatus.Done) {
                taskRepository.save(userId, task.copy(status = TaskStatus.Open))
            } else {
                taskRepository.accumulate(taskId, 0, done = true)
            }
        }
    }

    /** 删除任务。 */
    fun deleteTask(taskId: String) {
        viewModelScope.launch {
            taskRepository.delete(taskId)
        }
    }

    /** 改预估番茄数。 */
    fun changeEstimate(taskId: String, estimate: Int) {
        viewModelScope.launch {
            val task = taskRepository.find(taskId) ?: return@launch
            taskRepository.save(userId, task.copy(estimatePomo = estimate.coerceIn(0, MAX_ESTIMATE)))
        }
    }

    /** 预置新任务标题，页面会拿它当输入框的初值。 */
    fun presetNewTaskTitle(title: String) {
        presetTitle.value = title
    }

    /** 把仓库里的数据算成统计页要用的形状。 */
    private fun buildStats(
        daily: List<DailyStat>,
        sessions: List<FocusSession>,
        tasks: List<FocusTask>,
    ): StatsUiState {
        val today = TideisleClock.today()
        val byDate = daily.associateBy { it.date }
        val todayStat = byDate[today]
        // 最近七天要补齐没专注的日子，柱状图才有固定的七根
        val recent = (0 until RECENT_DAYS).map { offset ->
            val date = TideisleClock.shiftDate(today, -offset)
            byDate[date] ?: DailyStat(
                userId = userId,
                date = date,
                effectiveSec = 0,
                totalSec = 0,
                purityAvg = 0f,
                sessions = 0,
            )
        }
        val weekStart = TideisleClock.localDate(TideisleClock.startOfLocalWeek())
        val weekSec = daily
            .filter { it.date >= weekStart && it.date <= today }
            .sumOf { it.effectiveSec }
        val todayTotal = todayStat?.totalSec ?: 0
        // 纯度按方案文档的口径：有效时长占总时长的比例
        val purity = if (todayTotal > 0) {
            (todayStat?.effectiveSec ?: 0).toFloat() / todayTotal
        } else {
            0f
        }
        val heatmap = buildHeatmap(sessions)
        return StatsUiState(
            todaySec = todayStat?.effectiveSec ?: 0,
            weekSec = weekSec,
            streakDays = computeStreak(byDate, today),
            purity = purity,
            daily = recent,
            heatmap = heatmap,
            taskSlices = buildTaskSlices(sessions, tasks),
            purityTrend = buildPurityTrend(recent),
            bestHour = bestHourOf(heatmap),
            loading = false,
        )
    }

    /**
     * 连续专注天数。
     *
     * 口径和 [FocusRepository.streakDays] 一致：从今天往前数，遇到没有有效专注的一天就停。
     * 这里直接用手上已有的按日聚合重算，省掉一次多余的查询。
     */
    private fun computeStreak(byDate: Map<String, DailyStat>, today: String): Int {
        var streak = 0
        var cursor = today
        while (true) {
            val stat = byDate[cursor] ?: break
            if (stat.effectiveSec <= 0) break
            streak++
            cursor = TideisleClock.shiftDate(cursor, -1)
        }
        return streak
    }

    /** 24×7 热力：按会话开始时间落到本地日期与小时上。 */
    private fun buildHeatmap(sessions: List<FocusSession>): List<HeatCell> {
        val buckets = HashMap<Int, Int>()
        for (session in sessions) {
            if (session.actualSec <= 0) continue
            val date = TideisleClock.localDate(session.startedAt)
            val hour = TideisleClock.currentHour(session.startedAt)
            val key = dayOfWeek(date) * 24 + hour
            buckets[key] = (buckets[key] ?: 0) + session.actualSec
        }
        return buckets.entries
            .map { (key, seconds) ->
                HeatCell(dayOfWeek = key / 24, hour = key % 24, minutes = seconds / 60)
            }
            .sortedWith(compareBy({ it.dayOfWeek }, { it.hour }))
    }

    /** 任务分布：把会话按绑定的任务分摊时长。 */
    private fun buildTaskSlices(sessions: List<FocusSession>, tasks: List<FocusTask>): List<TaskSlice> {
        val titles = tasks.associate { it.id to it.title }
        val totals = HashMap<String, Int>()
        for (session in sessions) {
            if (session.actualSec <= 0) continue
            val label = session.taskId?.let { titles[it] ?: DELETED_TASK_LABEL } ?: NO_TASK_LABEL
            totals[label] = (totals[label] ?: 0) + session.actualSec
        }
        val sorted = totals.entries.sortedByDescending { it.value }
        if (sorted.size <= MAX_TASK_SLICES) {
            return sorted.map { (label, seconds) -> TaskSlice(label = label, value = seconds / 60f) }
        }
        // 扇区多了会挤在一起，尾巴合并成一片
        val head = sorted.take(MAX_TASK_SLICES - 1)
            .map { (label, seconds) -> TaskSlice(label = label, value = seconds / 60f) }
        val rest = sorted.drop(MAX_TASK_SLICES - 1).sumOf { it.value }
        return head + TaskSlice(label = "其他", value = rest / 60f)
    }

    /** 纯度趋势：从早到晚，折线才是从左往右看。 */
    private fun buildPurityTrend(recent: List<DailyStat>): List<MochiChartPoint> =
        recent.reversed().map { stat ->
            MochiChartPoint(label = shortDate(stat.date), value = purityPercent(stat))
        }

    /** 效率最高的小时。 */
    private fun bestHourOf(cells: List<HeatCell>): Int? {
        val totals = IntArray(24)
        for (cell in cells) totals[cell.hour] += cell.minutes
        val max = totals.max()
        if (max <= 0) return null
        return totals.indexOf(max)
    }

    /** 任务的排序：进行中的排前面，同一状态里优先级高的排前面。 */
    private fun sortTasks(tasks: List<FocusTask>): List<FocusTask> = tasks.sortedWith(
        compareBy<FocusTask> { if (it.status == TaskStatus.Done) 1 else 0 }
            .thenByDescending { it.priority.ordinal }
            .thenBy { it.title },
    )
}

/** 一天里的纯度百分比。 */
private fun purityPercent(stat: DailyStat): Float =
    if (stat.totalSec > 0) stat.effectiveSec * 100f / stat.totalSec else 0f

/**
 * 本地日期是星期几，0 表示周一。
 *
 * 日期是「年-月-日」，直接交给 [Calendar] 算最省事；
 * Calendar 的周日是 1，这里换成周一为 0。
 */
private fun dayOfWeek(date: String): Int {
    val parts = date.split('-')
    if (parts.size < 3) return 0
    val calendar = Calendar.getInstance()
    calendar.clear()
    calendar.set(parts[0].toInt(), parts[1].toInt() - 1, parts[2].toInt())
    return (calendar.get(Calendar.DAY_OF_WEEK) + 5) % 7
}
