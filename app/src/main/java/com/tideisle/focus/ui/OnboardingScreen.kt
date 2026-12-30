package com.tideisle.focus.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.tideisle.core.audio.Soundscape
import com.tideisle.core.audio.SoundscapeCatalog
import com.tideisle.core.data.model.FocusIntensity
import com.tideisle.feature.focus.FocusDurationWheel
import kotlinx.collections.immutable.persistentListOf
import ui.feice.mochi.anim.MochiMotionTokens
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
 * @property soundscapeId 默认氛围。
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

/** 引导一共四屏。 */
private const val STEP_COUNT: Int = 4

/**
 * 首次启动引导。
 *
 * 版式照着 iPhone 的激活引导页来：整屏铺开，上方一枚大图标，
 * 图标下面居中排文字，底部是页码圆点与按钮。
 * 换页时图标会自己变换过去，不是硬切。
 *
 * 前两屏讲清楚这个应用是干什么的：专注多久、岛怎么长、什么算离场。
 * 后面两屏把必须的几项设置好：默认时长、默认氛围、默认强度与提醒。
 * 设置当场生效，用户不用等到第一次专注完再去「我的」里翻。
 *
 * 不要求注册，也不要求任何权限，权限等到用得上的时候再要。
 *
 * @param onDone 引导结束。参数是用户定下的那几项设置。
 * @param onPreview 试听一条氛围。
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
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(24.dp))

        // 大图标：每一页一枚，换页时旧图标缩小淡出，新图标放大淡入。
        Box(
            modifier = Modifier.size(132.dp),
            contentAlignment = Alignment.Center,
        ) {
            AnimatedContent(
                targetState = step,
                transitionSpec = {
                    (fadeIn(MochiMotionTokens.Fade) +
                        scaleIn(initialScale = 0.82f, animationSpec = MochiMotionTokens.Pop))
                        .togetherWith(
                            fadeOut(MochiMotionTokens.FadeOut) +
                                scaleOut(targetScale = 1.18f, animationSpec = MochiMotionTokens.Pop),
                        )
                },
                label = "onboarding-icon",
            ) { current ->
                MochiLucideIcon(
                    name = stepIcon(current),
                    contentDescription = null,
                    size = 96.dp,
                    tint = MochiTheme.colorScheme.primary,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // 标题与正文居中排。
        AnimatedContent(
            targetState = step,
            transitionSpec = {
                fadeIn(MochiMotionTokens.Fade).togetherWith(fadeOut(MochiMotionTokens.FadeOut))
            },
            label = "onboarding-text",
        ) { current ->
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = stepTitle(current),
                    style = MochiTheme.textStyles.largeTitle,
                )
                Spacer(Modifier.height(10.dp))
                Text(
                    text = stepSubtitle(current),
                    style = MochiTheme.textStyles.bodyLarge,
                    color = MochiTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(20.dp))

        // 这一屏真正要动手的部分。
        Box(Modifier.weight(1f).fillMaxWidth()) {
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

        // 页码圆点。
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            repeat(STEP_COUNT) { index ->
                Box(
                    modifier = Modifier
                        .size(if (index == step) 8.dp else 6.dp)
                        .clip(MochiTheme.shapes.full)
                        .background(
                            if (index == step) {
                                MochiTheme.colorScheme.primary
                            } else {
                                MochiTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.35f)
                            },
                        ),
                )
            }
        }

        Spacer(Modifier.height(16.dp))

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
                    if (step < STEP_COUNT - 1) {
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
                Text(if (step < STEP_COUNT - 1) "继续" else "开始")
            }
        }

        Spacer(Modifier.height(16.dp))
    }
}

/**
 * 第一屏：这个应用是什么。
 *
 * 三件事说清楚：专注是计时，岛会长大，中断会被记下来。
 */
@Composable
private fun OnboardingIntro() {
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
            title = "氛围可以随时换",
            subtitle = "雨声、风声、海浪都能叠着放，最多同时响五条",
        )
    }
}

/** 第二屏：默认时长。 */
@Composable
private fun OnboardingDuration(minutes: Int, onMinutesChange: (Int) -> Unit) {
    // 滚轮自己只有固定宽度，居中放才不会贴在左边。
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        FocusDurationWheel(minutes = minutes, onMinutesChange = onMinutesChange)
    }
}

/** 第三屏：默认氛围。 */
@Composable
private fun OnboardingSoundscape(
    selectedId: String,
    onSelect: (String) -> Unit,
    onPreview: (Soundscape) -> Unit,
) {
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
    // 这一屏有两块内容，必须自己排成列：外面那层是 Box，
    // 直接放两个子项会叠在一起，分段选择器正好压住下面的小标题。
    Column(
        modifier = Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Spacer(Modifier.height(8.dp))
        MochiSegmentedControl(
            selectedIndex = intensity.ordinal,
            onSelect = { onIntensityChange(FocusIntensity.entries[it]) },
            items = persistentListOf(
                FocusIntensity.Gentle.label,
                FocusIntensity.Standard.label,
                FocusIntensity.Strict.label,
                FocusIntensity.Extreme.label,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(MochiDefaults.SectionSpacing))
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
}

/** 每一屏的大图标。 */
private fun stepIcon(step: Int): String = when (step) {
    0 -> "anchor"
    1 -> "timer"
    2 -> "audio-lines"
    else -> "gauge"
}

/** 每一屏的标题。 */
private fun stepTitle(step: Int): String = when (step) {
    0 -> "专注时，岛在生长"
    1 -> "一次专注多长"
    2 -> "用哪条氛围"
    else -> "要多严格"
}

/** 每一屏的正文。 */
private fun stepSubtitle(step: Int): String = when (step) {
    0 -> "选一段时长，挑一条氛围，专注结束就能看见岛长大。"
    1 -> "随时能改，这里定的是每次新建专注时带出来的时长。"
    2 -> "试听一下，选定的那条会跟着第一次专注一起响。"
    else -> "强度决定离开时怎么提醒你。提醒只在这一页设一次，之后在「我的」里随时能改。"
}
