package com.tideisle.feature.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.design.TideisleBarIds
import ui.feice.mochi.basic.MochiBarButton
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.basic.MochiTextField
import ui.feice.mochi.basic.Text
import ui.feice.mochi.effect.content.MochiCounterText
import ui.feice.mochi.navigation.MochiBackButton
import ui.feice.mochi.navigation.MochiLazyCompactTitleScaffold
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 结算页。
 *
 * 分三段：时长与纯度；岛屿变化；下一步建议。
 * 阶段升级是唯一允许打断的时刻，并且只发生在这一页。
 */
@Composable
fun SettlementScreen(
    state: SettlementUiState,
    onRest: () -> Unit,
    onContinue: () -> Unit,
    onWriteNote: (String) -> Unit,
    modifier: Modifier = Modifier,
    onBack: (() -> Unit)? = null,
) {
    var note by remember(state.sessionId) { mutableStateOf("") }

    MochiLazyCompactTitleScaffold(
        title = if (state.stageChanged) "屿龄提升" else "专注结束",
        subtitle = state.stageName,
        modifier = modifier,
        navigationIcon = { MochiBackButton(onClick = onBack) },
        actions = {
            // 从专注页推开过来时，顶栏的「结束」会连续变形成这里的「完成」。
            MochiBarButton(
                text = "完成",
                onClick = onRest,
                navId = TideisleBarIds.PRIMARY,
            )
        },
    ) {
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = MochiDefaults.PageHorizontalPadding),
            ) {
                Text(
                    text = formatFocusDuration(state.durationSec),
                    style = MochiTheme.textStyles.displayMedium,
                )
                Text(
                    text = "纯度 ${formatPurity(state.purity)}",
                    style = MochiTheme.textStyles.subhead,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        item {
            MochiListSection(header = "岛屿变化") {
                MochiListRow(
                    title = "生长值",
                    trailing = {
                        MochiCounterText(
                            value = state.gpGain.toLong(),
                            style = MochiTheme.textStyles.titleMedium,
                        )
                    },
                )
                MochiListRow(
                    title = "贝壳",
                    trailing = {
                        MochiCounterText(
                            value = state.shellsGain.toLong(),
                            style = MochiTheme.textStyles.titleMedium,
                        )
                    },
                )
                if (state.nextStageLabel != null) {
                    MochiListRow(title = "下一阶段", subtitle = state.nextStageLabel)
                }
            }
        }

        if (state.notice != null) {
            item {
                Text(
                    text = state.notice,
                    style = MochiTheme.textStyles.footnote,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        horizontal = MochiDefaults.PageHorizontalPadding,
                        vertical = 8.dp,
                    ),
                )
            }
        }

        item {
            MochiListSection(header = "下一步") {
                MochiListRow(
                    title = "写一句备注",
                    subtitle = "只保存在本机，不上传",
                )
                Column(Modifier.padding(horizontal = 22.dp, vertical = 4.dp)) {
                    MochiTextField(
                        value = note,
                        onValueChange = { note = it },
                        placeholder = "这次专注做了什么",
                        singleLine = false,
                        maxLines = 3,
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        horizontal = MochiDefaults.PageHorizontalPadding,
                        vertical = MochiDefaults.StageSpacing,
                    ),
                horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MochiButton(onClick = onRest, style = MochiButtonStyle.Tonal) {
                    Text("休息一下")
                }
                MochiButton(
                    onClick = { if (note.isNotBlank()) onWriteNote(note) },
                    style = MochiButtonStyle.Filled,
                    enabled = note.isNotBlank(),
                ) {
                    Text("继续专注")
                }
            }
        }
    }
}
