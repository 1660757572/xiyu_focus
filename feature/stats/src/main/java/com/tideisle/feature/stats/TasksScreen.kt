package com.tideisle.feature.stats

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.data.model.FocusTask
import com.tideisle.core.data.model.TaskStatus
import java.util.Calendar
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.basic.MochiCheckbox
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.basic.MochiStepper
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiSwipeAction
import ui.feice.mochi.list.MochiSwipeRow
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiTheme

/** 一个番茄按 25 分钟算，用来把累计时长换算成番茄数。 */
private const val PomoSeconds = 25 * 60

/** 预估番茄数的可调范围。 */
private val EstimateRange = 0..24

/**
 * 任务页。
 *
 * 任务模块只做与专注直接相关的部分：标题、预估番茄数、实际时长、优先级、截止日。
 */
@Composable
fun TasksScreen(
    state: TasksUiState,
    onAddTask: (String) -> Unit,
    onToggleDone: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onChangeEstimate: (String, Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 输入草稿放在页面里：标题是每次输入的内容，不适合跟着状态仓库一起存。
    // 状态里的 newTaskTitle 只作为初值（例如从别处带过来的标题）。
    var draft by rememberSaveable(state.newTaskTitle) { mutableStateOf(state.newTaskTitle) }

    MochiLazyCompactTitleScaffold(
        title = "任务",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        item(key = "tasks-add") {
            AddTaskRow(
                draft = draft,
                onDraftChange = { draft = it },
                onAdd = {
                    onAddTask(draft)
                    draft = ""
                },
            )
        }
        if (state.tasks.isEmpty()) {
            item(key = "tasks-empty") {
                MochiEmptyState(
                    title = "还没有任务",
                    message = "写下一件想专注的事，开始专注时就能带上它。",
                )
            }
        } else {
            item(key = "tasks-list") {
                MochiListCard {
                    state.tasks.forEach { task ->
                        TaskRow(
                            task = task,
                            onToggleDone = onToggleDone,
                            onDeleteTask = onDeleteTask,
                            onChangeEstimate = onChangeEstimate,
                        )
                    }
                }
            }
        }
    }
}

/** 顶部的新建任务一行。 */
@Composable
private fun AddTaskRow(draft: String, onDraftChange: (String) -> Unit, onAdd: () -> Unit) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MochiTextField(
            value = draft,
            onValueChange = onDraftChange,
            modifier = Modifier.weight(1f),
            placeholder = "要专注什么",
        )
        MochiButton(onClick = onAdd, enabled = draft.isNotBlank()) {
            Text("添加")
        }
    }
}

/**
 * 一个任务行。
 *
 * 勾选框放在行尾表示完成，预估番茄数用步进器就地调整，删除靠左滑露出。
 */
@Composable
private fun TaskRow(
    task: FocusTask,
    onToggleDone: (String) -> Unit,
    onDeleteTask: (String) -> Unit,
    onChangeEstimate: (String, Int) -> Unit,
) {
    val done = task.status == TaskStatus.Done
    MochiSwipeRow(
        actions = listOf(
            MochiSwipeAction(
                label = "删除",
                color = MochiTheme.colorScheme.error,
                onClick = { onDeleteTask(task.id) },
                removesRow = true,
                icon = { tint ->
                    MochiLucideIcon("trash-2", tint = tint, contentDescription = null)
                },
            ),
        ),
    ) {
        MochiListRow(
            title = task.title,
            subtitle = task.dueAt?.let { formatDueAt(it) },
            value = taskValue(task),
            enabled = !done,
            trailing = {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    MochiStepper(
                        value = task.estimatePomo,
                        onValueChange = { onChangeEstimate(task.id, it) },
                        enabled = !done,
                        range = EstimateRange,
                        showValue = false,
                    )
                    MochiCheckbox(
                        checked = done,
                        onCheckedChange = { onToggleDone(task.id) },
                    )
                }
            },
        )
    }
}

/** 行的右尾：有预估番茄数就显示进度，没有就显示累计时长。 */
private fun taskValue(task: FocusTask): String {
    if (task.estimatePomo > 0) {
        val donePomo = task.actualSec / PomoSeconds
        return "$donePomo/${task.estimatePomo}"
    }
    return formatDuration(task.actualSec)
}

/** 截止日只显示到天，具体时刻由提醒负责。 */
private fun formatDueAt(dueAt: Long): String {
    val calendar = Calendar.getInstance().apply { timeInMillis = dueAt }
    val month = calendar.get(Calendar.MONTH) + 1
    val day = calendar.get(Calendar.DAY_OF_MONTH)
    return "$month 月 $day 日"
}
