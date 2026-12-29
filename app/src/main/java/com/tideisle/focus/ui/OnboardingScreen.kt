package com.tideisle.focus.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.tideisle.core.audio.Soundscape
import com.tideisle.core.audio.SoundscapeCatalog
import com.tideisle.core.data.model.FocusIntensity
import com.tideisle.feature.focus.FocusDurationWheel
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.basic.MochiButton
import ui.feice.mochi.basic.MochiButtonStyle
import ui.feice.mochi.basic.MochiHeroIconButton
import ui.feice.mochi.basic.MochiSegmentedControl
import ui.feice.mochi.basic.MochiSwitch
import ui.feice.mochi.basic.Text
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.list.MochiListRow
import ui.feice.mochi.list.MochiListSection
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiTheme

/**
 * 引导结束时带走的设置。
 *
 * @property minutes 默认时长（分钟）。
 * @property intensity 默认强度档位。
 * @property soundscapeId 默认音景。
 * @property notifyStart 开始提醒。
 * @property notifyBreak 休息结束提醒。
 * @property notifyReport 周报提醒。
 */
data class OnboardingResult(
    val minutes: Int = 25,
    val intensity: FocusIntensity = FocusIntensity.Standard,
    val soundscapeId: String = SoundscapeCatalog.default.id,
    val notifyStart: Boolean = true,
    val notifyBreak: Boolean = true,
    val notifyReport: Boolean = true,
)

/**
 * 首次启动引导。
 *
 * 前面两屏讲清楚这个应用是干什么的：专注多久、岛怎么长、什么算离场。
 * 后面三屏把必��的几项设置好：默认时长、默认音景、默认强度与提醒。
 * 设置当场生效，用户不用等到第一次专注完再去「我的」里翻。
 *
 * 不要求注册，也不要求任何权限，权限等到用得上的时候再要。
 *
 * @param onDone 引导结束。参数是用户定下的那几项设置。
 * @param onPreview 试听一条音景。
 * @param modifier 作用在整页上。
 */
@Composable
fun OnboardingScreen(
    onDone: (OnboardingResult) -> Unit,
    onPreview: (Soundscape) -> Unit,
    modifier: Modifier = Modifier,
) {
    var step by remember { mutableIntStateOf(0) }
    var minutes by remember { mutableIntStateOf(25) }
    var intensity by remember { mutableStateOf(FocusIntensity.Standard) }
    var soundscapeId by remember { mutableStateOf(SoundscapeCatalog.default.id) }
    var notifyStart by remember { mutableStateOf(true) }
    var notifyBreak by remember { mutableStateOf(true) }
    var notifyReport by remember { mutableStateOf(true) }

    Column(
        modifier = modifier
            .fillMaxSize()
            // 这一页不是 mochi 的页面骨架，安全区得自己处理：
            // 否则底部的「开始」会落在系统手势条下面，点不到。
            .safeDrawingPadding()
            .padding(horizontal = MochiDefaults.PageHorizontalPadding),
        verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
    ) {
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing),
        ) {
            when (step) {
                0 -> OnboardingIntro()
                1 -> OnboardingDuration(minutes) { minutes = it }
                2 -> OnboardingSoundscape(
                    selectedId = soundscapeId,
                    onSelect = { soundscapeId = it },
                    onPreview = onPreview,
                )

                else -> OnboardingIntensity(
                    intensity = intensity,
                    onIntensityChange = { intensity = it },
                    notifyStart = notifyStart,
                    notifyBreak = notifyBreak,
                    notifyReport = notifyReport,
                    onNotifyStartChange = { notifyStart = it },
                    onNotifyBreakChange = { notifyBreak = it },
                    onNotifyReportChange = { notifyReport = it },
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (step > 0) {
                MochiButton(onClick = { step-- }, style = MochiButtonStyle.Tonal) {
                    Text("上一步")
                }
            }
            MochiButton(
                onClick = {
                    if (step < 3) {
                        step++
                    } else {
                        onDone(
                            OnboardingResult(
                                minutes = minutes,
                                intensity = intensity,
                                soundscapeId = soundscapeId,
                                notifyStart = notifyStart,
                                notifyBreak = notifyBreak,
                                notifyReport = notifyReport,
                            ),
                        )
                    }
                },
                style = MochiButtonStyle.Filled,
            ) {
                Text(if (step < 3) "继续" else "开始")
            }
        }
    }
}

/**
 * 第一屏：这个应用是什么。
 *
 * 三件事说清楚：专注是计时，岛会长大，中断会被记下来。
 */
@Composable
private fun OnboardingIntro() {
    Column(verticalArrangement = Arrangement.spacedBy(MochiDefaults.SectionSpacing)) {
        Text("专注时，岛在生长", style = MochiTheme.textStyles.largeTitle)
        Text(
            text = "选一段时长，挑一条音景，专注结束就能看见岛长大。",
            style = MochiTheme.textStyles.bodyLarge,
            color = MochiTheme.colorScheme.onSurfaceVariant,
        )
    }
    MochiListSection {
        MochiListRow(
            title = "一段专注是一次生长",
            subtitle = "时长到了岛就长一截，累计的时长决定岛长到多大",
        )
        MochiListRow(
            title = "中途离开会被记下来",
            subtitle = "专注期间切到别的应用算离场，纯度会跟着掉",
        )
        MochiListRow(
            title = "音景可以随时换",
            subtitle = "雨声、风声、海浪都能叠着放，音量分层调",
        )
    }
}

/** 第二屏：默认时长。 */
@Composable
private fun OnboardingDuration(minutes: Int, onMinutesChange: (Int) -> Unit) {
    Text("一次专注多长", style = MochiTheme.textStyles.largeTitle)
    Text(
        text = "随时能改，这里定的是每次新建专注时带出来的时长。",
        style = MochiTheme.textStyles.bodyLarge,
        color = MochiTheme.colorScheme.onSurfaceVariant,
    )
    // 滚轮自己只有固定宽度，居中放才不会贴在左边。
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        FocusDurationWheel(minutes = minutes, onMinutesChange = onMinutesChange)
    }
}

/** 第三屏：默认音景。 */
@Composable
private fun OnboardingSoundscape(
    selectedId: String,
    onSelect: (String) -> Unit,
    onPreview: (Soundscape) -> Unit,
) {
    Text("用哪条音景", style = MochiTheme.textStyles.largeTitle)
    Text(
        text = "试听一下，选定的那条会跟着第一次专注一起响。",
        style = MochiTheme.textStyles.bodyLarge,
        color = MochiTheme.colorScheme.onSurfaceVariant,
    )
    MochiListSection {
        SoundscapeCatalog.all.take(5).forEach { scene ->
            MochiListRow(
                title = scene.title,
                subtitle = scene.description,
                selected = scene.id == selectedId,
                onClick = { onSelect(scene.id) },
                trailing = {
                    MochiHeroIconButton(
                        onClick = { onPreview(scene) },
                        style = MochiButtonStyle.Tonal,
                        size = 40.dp,
                    ) {
                        MochiLucideIcon(
                            name = "play",
                            contentDescription = "试听${scene.title}",
                            size = 18.dp,
                        )
                    }
                },
            )
        }
    }
}

/** 第四屏：默认强度与提醒。 */
@Composable
private fun OnboardingIntensity(
    intensity: FocusIntensity,
    onIntensityChange: (FocusIntensity) -> Unit,
    notifyStart: Boolean,
    notifyBreak: Boolean,
    notifyReport: Boolean,
    onNotifyStartChange: (Boolean) -> Unit,
    onNotifyBreakChange: (Boolean) -> Unit,
    onNotifyReportChange: (Boolean) -> Unit,
) {
    Text("要多严格", style = MochiTheme.textStyles.largeTitle)
    Text(
        text = "强度决定离开时怎么提醒你。提醒只在这一页设一次，之后在「我的」里随时能改。",
        style = MochiTheme.textStyles.bodyLarge,
        color = MochiTheme.colorScheme.onSurfaceVariant,
    )
    MochiSegmentedControl(
        selectedIndex = intensity.ordinal,
        onSelect = { onIntensityChange(FocusIntensity.entries[it]) },
        items = persistentListOf(
            FocusIntensity.Gentle.label,
            FocusIntensity.Standard.label,
            FocusIntensity.Strict.label,
        ),
        modifier = Modifier.fillMaxWidth(),
    )
    MochiListSection(header = "提醒") {
        MochiListRow(
            title = "开始提醒",
            trailing = {
                MochiSwitch(checked = notifyStart, onCheckedChange = onNotifyStartChange)
            },
        )
        MochiListRow(
            title = "休息结束",
            trailing = {
                MochiSwitch(checked = notifyBreak, onCheckedChange = onNotifyBreakChange)
            },
        )
        MochiListRow(
            title = "周报",
            trailing = {
                MochiSwitch(checked = notifyReport, onCheckedChange = onNotifyReportChange)
            },
        )
    }
}
