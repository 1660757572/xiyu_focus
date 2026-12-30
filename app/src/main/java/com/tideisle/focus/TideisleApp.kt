package com.tideisle.focus

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Density
import com.tideisle.core.data.model.FocusIntensity
import com.tideisle.core.data.model.FocusMode
import com.tideisle.core.data.settings.NotificationSettings
import com.tideisle.core.design.TideisleAppearance
import com.tideisle.core.design.TideisleDarkMode
import com.tideisle.core.design.TideisleTheme
import com.tideisle.feature.focus.FocusSetupScreen
import com.tideisle.feature.focus.FocusSetupUiState
import com.tideisle.focus.ui.AboutScreen
import com.tideisle.focus.ui.AccessibilityRoute
import com.tideisle.focus.ui.AppearanceScreen
import com.tideisle.focus.ui.DistractionWhitelistScreen
import com.tideisle.focus.ui.FocusRunRoute
import com.tideisle.focus.ui.IslandTab
import com.tideisle.focus.ui.MeTab
import com.tideisle.focus.ui.MixerRoute
import com.tideisle.focus.ui.NotificationsRoute
import com.tideisle.focus.ui.OnboardingResult
import com.tideisle.focus.ui.OnboardingScreen
import com.tideisle.focus.ui.PermissionsScreen
import com.tideisle.focus.ui.ReportRoute
import com.tideisle.focus.ui.SettlementRoute
import com.tideisle.focus.ui.SoundLibraryRoute
import com.tideisle.focus.ui.StatsTab
import com.tideisle.focus.ui.TasksRoute
import com.tideisle.focus.ui.IslandLogRoute
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import ui.feice.mochi.anim.MochiMotionTokens
import ui.feice.mochi.basic.MochiTabItem
import ui.feice.mochi.effect.content.rememberMochiThemeRevealState
import ui.feice.mochi.effect.overscroll.ProvideMochiOverscroll
import ui.feice.mochi.icons.MochiIconStyle
import ui.feice.mochi.icons.MochiLucideIcon
import ui.feice.mochi.navigation.MochiNavHost
import ui.feice.mochi.navigation.MochiNavigator
import ui.feice.mochi.navigation.MochiTabScaffold
import ui.feice.mochi.navigation.rememberMochiNavigator
import ui.feice.mochi.navigation.rememberMochiTabScaffoldState
import ui.feice.mochi.theme.LocalMochiReflowSpec
import ui.feice.mochi.theme.MochiDefaults
import ui.feice.mochi.theme.MochiWidthClass

/**
 * 路由名。
 *
 * 全部页面都在同一个 `MochiNavHost` 里，推入下一页时顶栏按钮按 `navId` 配对，
 * 形状连续变形、内容原地模糊替换。
 */
object TideisleRoutes {
    /** 四个标签页的容器。 */
    const val TABS: String = "tabs"

    /** 专注进行页。 */
    const val FOCUS_RUN: String = "focus/run"

    /** 结算页。 */
    const val FOCUS_SETTLEMENT: String = "focus/settlement"

    /** 氛围库。 */
    const val SOUND_LIBRARY: String = "sound/library"

    /** 混音台。 */
    const val SOUND_MIXER: String = "sound/mixer"

    /** 任务页。 */
    const val STATS_TASKS: String = "stats/tasks"

    /** 周报。 */
    const val STATS_REPORT: String = "stats/report"

    /** 岛志。 */
    const val STATS_LOG: String = "stats/log"

    /** 外观页。 */
    const val APPEARANCE: String = "me/appearance"

    /** 无障碍页。 */
    const val ACCESSIBILITY: String = "me/accessibility"

    /** 通知与实时活动页。 */
    const val NOTIFICATIONS: String = "me/notifications"

    /** 关于页。 */
    const val ABOUT: String = "me/about"

    /** 权限页。 */
    const val PERMISSIONS: String = "me/permissions"

    /** 「不要分心」的白名单。 */
    const val WHITELIST: String = "me/whitelist"
}

/**
 * 应用根。
 *
 * 三套外观在这里统一装配，换肤只改 [appearance]，页面代码不按外观分支。
 * 深浅色切换走库自带的揭开动画。
 */
@Composable
fun TideisleApp(container: AppContainer) {
    val reveal = rememberMochiThemeRevealState()
    val systemDark = androidx.compose.foundation.isSystemInDarkTheme()

    // 外观先放在本地状态里：换肤要立刻改到界面上，
    // 落盘可以慢一步，不能让界面等磁盘。
    var appearance by remember { mutableStateOf(TideisleAppearance.Default) }

    // 字号跟着设置流走：之前只读了一次，改完档位界面不跟着变，
    // 用户看着像是开关坏了。这里改成订阅，写完立刻生效。
    val fontScale by container.settings.fontScale.collectAsState(initial = 1)

    LaunchedEffect(Unit) {
        appearance = TideisleAppearance.decode(container.settings.appearance.first())
    }

    /**
     * 改外观。
     *
     * 深浅色变了才走揭开动画：只是换玻璃或顶栏样式时，
     * 整套材质变了，用库自带的整页交叉淡化更稳。
     */
    fun updateAppearance(next: TideisleAppearance) {
        val changed = appearance.darkMode.resolve(systemDark) != next.darkMode.resolve(systemDark)
        val apply: () -> Unit = {
            appearance = next
            container.applicationScope.launch {
                container.settings.setAppearance(next.encode())
            }
        }
        if (changed) {
            reveal.reveal { apply() }
        } else {
            apply()
        }
    }

    // 主题揭开动画由 MochiTheme(look = …) 自带的转场盒负责，
    // 外面再套一层只会多出一整屏的离屏图层，白白多一次全屏拷贝。
    TideisleTheme(
        appearance = appearance,
        isDark = appearance.darkMode.resolve(systemDark),
        transition = reveal,
    ) {
        val density = LocalDensity.current
        // 字号档位改的是文字缩放：整页一起变大变小，版式不会散。
        CompositionLocalProvider(
            LocalDensity provides Density(
                density = density.density,
                fontScale = fontScaleFactor(fontScale),
            ),
        ) {
            ProvideMochiOverscroll {
                // 自适应换位的动画：窗口从手机宽度变成平板宽度时，
                // 底栏换成侧边导航栏、双栏展开都用这一条曲线。
                CompositionLocalProvider(
                    // 换位属于页面级位移，用库里的页面档位，和标签页切换、侧栏同一条曲线。
                    LocalMochiReflowSpec provides MochiMotionTokens.Page,
                ) {
                    TideisleContent(container = container, appearance = appearance, updateAppearance = ::updateAppearance)
                }
            }
        }
    }
}

/**
 * 应用内容。
 *
 * 引导没走完时只有引导页，走完了才有四个标签页。
 */
@Composable
private fun TideisleContent(
    container: AppContainer,
    appearance: TideisleAppearance,
    updateAppearance: (TideisleAppearance) -> Unit,
) {
    var onboarded by remember { mutableStateOf<Boolean?>(null) }
    LaunchedEffect(Unit) {
        onboarded = container.settings.onboardingDone.first()
    }

    when (onboarded) {
        null -> Unit
        false -> {
            OnboardingScreen(
                onDone = { result: OnboardingResult ->
                    // 用应用级作用域写：引导一结束这块界面就没了，
                    // 界面作用域会把还没落盘的写入一起取消掉。
                    container.applicationScope.launch {
                        container.settings.setOnboardingDone()
                        container.settings.setDefaultDuration(result.minutes)
                        container.settings.setDefaultIntensity(result.intensity.name)
                        container.settings.setDefaultSoundscape(result.soundscapeId)
                        container.settings.setNotifications(
                            NotificationSettings(
                                start = result.notifyStart,
                                breakEnd = result.notifyBreak,
                                report = result.notifyReport,
                                streak = false,
                            ),
                        )
                        container.focusPlan.value = container.focusPlan.value.copy(
                            mode = FocusMode.Pomodoro,
                            planSec = result.minutes * 60,
                            intensity = result.intensity,
                            soundscapeId = result.soundscapeId,
                        )
                        // 引导结束不自动响：氛围由用户自己决定什么时候放。
                        container.applyMix(result.soundscapeId)
                    }
                    onboarded = true
                },
                onPreview = { scene ->
                    container.applyMix(scene.id)
                    container.playMix()
                },
            )
        }

        true -> {
            val nav = rememberMochiNavigator(TideisleRoutes.TABS)

            // 上一次没做完的会话：进程被杀过，或设备重启过。
            // 按时间戳恢复，已经到点的会直接结算给用户看。
            LaunchedEffect(Unit) {
                if (container.focusEngine.restore() != null) {
                    nav.push(TideisleRoutes.FOCUS_RUN)
                }
            }

            // 打开应用时把上次的设置带出来：默认时长、默认强度、默认氛围。
            LaunchedEffect(Unit) {
                val minutes = container.settings.defaultDuration.first()
                val intensity = container.settings.defaultIntensity.first()
                val soundscape = container.settings.defaultSoundscape.first()
                val autoplay = container.settings.audioOnLaunch.first()
                container.focusPlan.value = container.focusPlan.value.copy(
                    planSec = minutes * 60,
                    intensity = FocusIntensity.fromStorage(intensity),
                    soundscapeId = soundscape,
                )
                container.applyMix(soundscape)
                // 「进入应用即播放」默认关着，应用不会自己响。
                if (autoplay) container.playMix()
            }

            TideisleNavHost(container = container, nav = nav, appearance = appearance, updateAppearance = updateAppearance)
        }
    }
}

/**
 * 导航宿主。
 */
@Composable
private fun TideisleNavHost(
    container: AppContainer,
    nav: MochiNavigator,
    appearance: TideisleAppearance,
    updateAppearance: (TideisleAppearance) -> Unit,
) {
    val tabState = rememberMochiTabScaffoldState()
    val tabs = remember {
        persistentListOf(
            MochiTabItem(
                label = "岛",
                selectedIcon = { tint -> MochiLucideIcon("anchor", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("anchor", tint = tint) },
            MochiTabItem(
                label = "专注",
                selectedIcon = { tint -> MochiLucideIcon("timer", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("timer", tint = tint) },
            MochiTabItem(
                label = "数据",
                selectedIcon = { tint -> MochiLucideIcon("chart-column", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("chart-column", tint = tint) },
            MochiTabItem(
                label = "我的",
                selectedIcon = { tint -> MochiLucideIcon("user", tint = tint, style = MochiIconStyle.Filled) },
            ) { tint -> MochiLucideIcon("user", tint = tint) },
        )
    }

    Box(Modifier.fillMaxSize()) {
        MochiNavHost(nav, modifier = Modifier.fillMaxSize()) { route ->
            when (route) {
                TideisleRoutes.TABS -> {
                    MochiTabScaffold(
                        items = tabs,
                        state = tabState,
                        onSelect = { index -> tabState.select(index) },
                        // 标签栏的排布由外观设置决定：文字要不要显示、文字放哪、
                        // 滚动时要不要收起，都交给库里的标签栏行为。
                        behavior = appearance.tabLabelPosition.toBehavior(appearance.tabLabels),
                        collapseOnScroll = appearance.tabCollapseOnScroll,
                    ) { index ->
                        TideisleTab(
                            container = container,
                            nav = nav,
                            tabIndex = index,
                            appearance = appearance,
                            updateAppearance = updateAppearance,
                            onOpenFocusRun = { startFocusSession(container, nav) },
                            onOpenSoundscapeLibrary = { nav.push(TideisleRoutes.SOUND_LIBRARY) },
                        )
                    }
                }

                TideisleRoutes.FOCUS_RUN -> {
                    FocusRunRoute(
                        container = container,
                        onSettled = { nav.push(TideisleRoutes.FOCUS_SETTLEMENT) },
                        // 这一轮已经结算过，就不要再进一次结算页，直接回到标签页。
                        onFinished = { nav.popTo(0) },
                    )
                }

                TideisleRoutes.FOCUS_SETTLEMENT -> {
                    // 结算是这一轮的终点：返回键和顶栏的「完成」都回到标签页，
                    // 不再退回已经结束的运行页。
                    BackHandler { nav.popTo(0) }
                    SettlementRoute(
                        container = container,
                        onClose = { nav.popTo(0) },
                        onBack = { nav.popTo(0) },
                    )
                }

                TideisleRoutes.STATS_TASKS -> {
                    TasksRoute(container = container, onBack = { nav.pop() })
                }

                TideisleRoutes.STATS_REPORT -> {
                    ReportRoute(container = container, onBack = { nav.pop() })
                }

                TideisleRoutes.STATS_LOG -> {
                    IslandLogRoute(container = container, onBack = { nav.pop() })
                }

                TideisleRoutes.SOUND_LIBRARY -> {
                    SoundLibraryRoute(
                        container = container,
                        onBack = { nav.pop() },
                        onOpenMixer = { nav.push(TideisleRoutes.SOUND_MIXER) },
                    )
                }

                TideisleRoutes.SOUND_MIXER -> {
                    MixerRoute(container = container, onBack = { nav.pop() })
                }

                TideisleRoutes.APPEARANCE -> {
                    AppearanceScreen(
                        appearance = appearance,
                        onAppearanceChange = updateAppearance,
                        onBack = { nav.pop() },
                    )
                }

                TideisleRoutes.ACCESSIBILITY -> {
                    AccessibilityRoute(
                        container = container,
                        appearance = appearance,
                        updateAppearance = updateAppearance,
                        onBack = { nav.pop() },
                    )
                }

                TideisleRoutes.NOTIFICATIONS -> {
                    NotificationsRoute(
                        container = container,
                        onBack = { nav.pop() },
                    )
                }

                TideisleRoutes.ABOUT -> {
                    AboutScreen(onBack = { nav.pop() })
                }

                TideisleRoutes.PERMISSIONS -> {
                    PermissionsScreen(onBack = { nav.pop() })
                }

                TideisleRoutes.WHITELIST -> {
                    DistractionWhitelistScreen(container = container, onBack = { nav.pop() })
                }
            }
        }
    }
}

/**
 * 开始一次专注。
 *
 * 已经在计时时只回到运行页，不重开一轮：正在进行的专注不能被悄悄顶掉。
 * 岛页和专注页用的是同一个入口，两边的行为一致。
 */
private fun startFocusSession(container: AppContainer, nav: MochiNavigator) {
    if (!container.focusEngine.hasLiveSession()) {
        val plan = container.focusPlan.value
        container.applyMix(plan.soundscapeId)
        container.focusEngine.start(plan)
    }
    // 专注时放不放氛围由用户自己定；默认是放的。
    if (container.audioDuringFocus.value) {
        container.playMix()
    } else {
        container.pauseMix()
    }
    nav.push(TideisleRoutes.FOCUS_RUN)
}

/**
 * 一个标签页的内容。
 *
 * 宽屏（840dp 以上）用双栏：左侧岛屿常驻，右侧计时与设置，
 * 不把手机布局拉伸；窄屏只显示一块。
 */
@Composable
private fun TideisleTab(
    container: AppContainer,
    nav: MochiNavigator,
    tabIndex: Int,
    appearance: TideisleAppearance,
    updateAppearance: (TideisleAppearance) -> Unit,
    onOpenFocusRun: () -> Unit,
    onOpenSoundscapeLibrary: () -> Unit,
) {
    val widthClass = MochiDefaults.widthClass()
    val openIslandLog = { nav.push(TideisleRoutes.STATS_LOG) }
    if (widthClass == MochiWidthClass.Expanded && tabIndex == 0) {
        Row(Modifier.fillMaxSize()) {
            IslandTab(
                container = container,
                onStartFocus = onOpenFocusRun,
                onOpenStageDetail = openIslandLog,
                modifier = Modifier.weight(1f).fillMaxHeight(),
            )
            Box(Modifier.weight(1f).fillMaxHeight()) {
                FocusTabContent(
                    container = container,
                    onStart = onOpenFocusRun,
                    onOpenSoundscapeLibrary = onOpenSoundscapeLibrary,
                    onOpenWhitelist = { nav.push(TideisleRoutes.WHITELIST) },
                )
            }
        }
        return
    }

    when (tabIndex) {
        0 -> IslandTab(
            container = container,
            onStartFocus = onOpenFocusRun,
            onOpenStageDetail = openIslandLog,
        )
        1 -> FocusTabContent(
            container = container,
            onStart = onOpenFocusRun,
            onOpenSoundscapeLibrary = onOpenSoundscapeLibrary,
            onOpenWhitelist = { nav.push(TideisleRoutes.WHITELIST) },
        )
        2 -> StatsTab(
            container = container,
            onOpenTasks = { nav.push(TideisleRoutes.STATS_TASKS) },
            onOpenReport = { nav.push(TideisleRoutes.STATS_REPORT) },
        )
        else -> MeTab(
            container = container,
            appearance = appearance,
            updateAppearance = updateAppearance,
            onOpenAppearance = { nav.push(TideisleRoutes.APPEARANCE) },
            onOpenAccessibility = { nav.push(TideisleRoutes.ACCESSIBILITY) },
            onOpenNotifications = { nav.push(TideisleRoutes.NOTIFICATIONS) },
            onOpenPermissions = { nav.push(TideisleRoutes.PERMISSIONS) },
            onOpenAbout = { nav.push(TideisleRoutes.ABOUT) },
            onOpenWhitelist = { nav.push(TideisleRoutes.WHITELIST) },
        )
    }
}

/**
 * 「专注」标签页的内容。
 */
@Composable
private fun FocusTabContent(
    container: AppContainer,
    onStart: () -> Unit,
    onOpenSoundscapeLibrary: () -> Unit,
    onOpenWhitelist: () -> Unit,
) {
    val userId = com.tideisle.focus.ui.rememberUserId(container)
    val plan by container.focusPlan.collectAsState()
    val tasks by container.taskRepository.observeTasks(userId).collectAsState(initial = emptyList())
    // 开关状态要用组合订阅拿：在组合里直接读 StateFlow 的值会被判成错误用法。
    val distractionGuardEnabled by container.distractionGuardEnabled.collectAsState()

    // 进到专注页就把当前氛围的素材合成好：合成一次要好几秒，
    // 提前在后台备好，用户按下开始时就能立刻出声。
    // 只换氛围不换播放状态，用户没按播放就不会自己响。
    LaunchedEffect(plan.soundscapeId) {
        container.applyMix(plan.soundscapeId)
        container.warmUpMix()
    }

    FocusSetupScreen(
        state = FocusSetupUiState(
            mode = plan.mode,
            planSec = plan.planSec,
            soundscapeId = plan.soundscapeId,
            intensity = plan.intensity,
            taskId = plan.taskId,
            tasks = tasks.filter { it.status == com.tideisle.core.data.model.TaskStatus.Open },
            soundscapes = com.tideisle.core.audio.SoundscapeCatalog.all,
            distractionGuardEnabled = distractionGuardEnabled,
        ),
        onModeChange = { mode ->
            container.focusPlan.value = plan.copy(mode = mode, planSec = defaultDurationFor(mode))
        },
        onDurationChange = { seconds -> container.focusPlan.value = plan.copy(planSec = seconds) },
        onSoundscapeChange = { id -> container.focusPlan.value = plan.copy(soundscapeId = id) },
        onIntensityChange = { intensity -> container.focusPlan.value = plan.copy(intensity = intensity) },
        onTaskChange = { taskId -> container.focusPlan.value = plan.copy(taskId = taskId) },
        onDistractionGuardChange = { enabled ->
            container.applicationScope.launch { container.settings.setDistractionGuard(enabled) }
        },
        onOpenDistractionWhitelist = onOpenWhitelist,
        onOpenSoundscapeLibrary = onOpenSoundscapeLibrary,
        onStart = {
            // 真正开一轮计时由 startFocusSession 统一做，这里只管把设置传出去。
            onStart()
        },
    )
}

/** 各模式的默认时长。 */
private fun defaultDurationFor(mode: FocusMode): Int = when (mode) {
    FocusMode.Pomodoro -> 25 * 60
    FocusMode.Deep -> 50 * 60
    FocusMode.Forward -> 0
    else -> 25 * 60
}

/**
 * 字号档位对应的文字缩放。
 *
 * 小号略微收紧，大号明显放大；两档之间差别够大，用户不看字也感觉得到。
 */
private fun fontScaleFactor(index: Int): Float = when (index) {
    0 -> 0.86f
    2 -> 1.18f
    else -> 1f
}
