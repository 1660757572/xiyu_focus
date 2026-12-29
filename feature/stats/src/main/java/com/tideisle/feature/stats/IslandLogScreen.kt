package com.tideisle.feature.stats

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import java.util.Calendar
import java.util.Locale
import ui.feice.mochi.basic.MochiEmptyState
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListCard
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.navigation.MochiLazyLargeTitleScaffold
import ui.feice.mochi.theme.MochiTheme

/**
 * 岛志页：按达成时间倒序列出成就。
 *
 * 未解锁的条目排在最后，靠整行的禁用态变淡，和已解锁的区分开。
 */
@Composable
fun IslandLogScreen(
    entries: List<IslandLogEntry>,
    modifier: Modifier = Modifier,
) {
    val sorted = remember(entries) {
        entries.sortedWith(
            compareByDescending<IslandLogEntry> { it.unlocked }
                .thenByDescending { it.unlockedAt },
        )
    }
    MochiLazyLargeTitleScaffold(
        title = "岛志",
        modifier = modifier,
        navigationIcon = { MochiBackButton() },
    ) {
        if (sorted.isEmpty()) {
            item(key = "island-log-empty") {
                MochiEmptyState(
                    title = "还没有岛志",
                    message = "专注攒下的记录会一条条出现在这里。",
                )
            }
        } else {
            item(key = "island-log") {
                MochiListCard {
                    sorted.forEach { entry ->
                        IslandLogRow(entry)
                    }
                }
            }
        }
    }
}

/** 岛志的一行：图标、名称、说明与达成日期。 */
@Composable
private fun IslandLogRow(entry: IslandLogEntry) {
    MochiListRow(
        title = entry.title,
        subtitle = entry.description,
        value = if (entry.unlocked) formatUnlockedDate(entry.unlockedAt) else "未解锁",
        // 未解锁的行整体变淡，图标也跟着一起淡，不需要单独给图标调透明度
        enabled = entry.unlocked,
        leading = {
            MochiLucideIcon(
                name = IslandLogCatalog.iconOf(entry.key),
                contentDescription = null,
            )
        },
        titleTrailing = {
            Text(
                text = IslandLogCatalog.categoryOf(entry.key),
                style = MochiTheme.textStyles.labelSmall,
                color = MochiTheme.colorScheme.onSurfaceVariant,
            )
        },
    )
}

/** 达成日期只到天，成就看的是「哪天拿到」，不是具体时刻。 */
private fun formatUnlockedDate(millis: Long): String {
    val calendar = Calendar.getInstance().apply { timeInMillis = millis }
    return String.format(
        Locale.ROOT,
        "%d/%02d/%02d",
        calendar.get(Calendar.YEAR),
        calendar.get(Calendar.MONTH) + 1,
        calendar.get(Calendar.DAY_OF_MONTH),
    )
}
