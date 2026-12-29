package com.tideisle.core.design

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import ui.feice.mochi.effect.content.MochiThemeRevealState
import ui.feice.mochi.effect.content.rememberMochiThemeRevealState
import ui.feice.mochi.theme.MochiLook
import ui.feice.mochi.theme.MochiTheme

/**
 * 汐屿的三套外观。
 *
 * 直接采用 mochi-compose 的 Mochi、iOS、Nothing 三套方案，不另造第四套：
 *
 * - [Mochi]：默认外观，主色换成汐屿的深海青，走品牌配色。
 * - [Ios]：iOS 系统颜色、分组卡片列表与液态玻璃。
 * - [Nothing]：黑白灰配红色强调。
 *
 * 三套都打开液态玻璃与渐进式模糊顶栏，页面本身不需要按外观分支。
 * 外观的其余可调项（玻璃样式、顶栏样式、配色来源、对比度、深浅模式等）
 * 收在 [TideisleAppearance] 里，由「外观」二级页负责。
 */
enum class TideisleTheme {
    /** 品牌外观，汐屿主色。 */
    Mochi,

    /** iOS 外观。 */
    Ios,

    /** Nothing 外观。 */
    Nothing,
    ;

    /** 该外观的默认 Mochi Look：标准玻璃、渐进式模糊顶栏。 */
    val look: MochiLook
        get() = TideisleDefaultLooks.of(this)

    /** 设置页里的展示名。 */
    val displayName: String
        get() = when (this) {
            Mochi -> "汐屿"
            Ios -> "iOS"
            Nothing -> "Nothing"
        }

    /** 设置页里的一句话说明。 */
    val description: String
        get() = when (this) {
            Mochi -> "深海青主色，白色卡片列表"
            Ios -> "系统颜色，分组卡片与液态玻璃"
            Nothing -> "黑白灰，用红色标记选中"
        }

    companion object {
        /** 持久化用的键。 */
        const val STORAGE_KEY: String = "tideisle.theme"

        /** 从持久化值还原，非法值回落到默认外观。 */
        fun fromStorage(raw: String?): TideisleTheme =
            entries.firstOrNull { it.name == raw } ?: Mochi
    }
}

/**
 * 应用根主题。
 *
 * 三套外观都挂在**同一个** `MochiTheme(look = …)` 调用点上：
 * 换外观时只改 [appearance]，整页从旧外观淡入新外观，
 * 页面与滚动位置保持不变，不会因为换肤把导航状态重建一遍。
 *
 * @param appearance 当前外观设置。
 * @param isDark 是否为深色，由调用方按 [TideisleDarkMode] 决定。
 * @param transition 换肤时的过渡状态。传 `null` 时自己建一个，
 *   传进来则由调用方掌握，深浅色切换可以从手指处揭开。
 * @param content 应用内容。
 */
@Composable
fun TideisleTheme(
    appearance: TideisleAppearance,
    isDark: Boolean = isSystemInDarkTheme(),
    transition: MochiThemeRevealState? = null,
    content: @Composable () -> Unit,
) {
    // 外观没变就不重新组装 MochiLook：
    // 库的「只换颜色时逐帧渐变」靠的是前后两套外观的其余部分完全相同，
    // 换玻璃、换顶栏样式时整套材质不同，才走整页过渡。
    val look = remember(appearance) { appearance.toLook() }
    // 状态要无条件地建：调用方给了就用调用方的，没给才用自己这个。
    // 条件调用 remember 会打乱组合的顺序。
    val ownTransition = rememberMochiThemeRevealState()

    MochiTheme(
        look = look,
        isDark = isDark,
        transition = transition ?: ownTransition,
        content = content,
    )
}

/**
 * 应用根主题（旧入口）。
 *
 * 等价于 `TideisleTheme(appearance = TideisleAppearance(theme = theme), isDark = isDark, content)`，
 * 保留下来让上层能先接一部分、慢慢迁到 [TideisleAppearance]。
 *
 * @param theme 当前外观。
 * @param isDark 是否为深色，默认跟随系统。
 * @param content 应用内容。
 */
@Composable
fun TideisleTheme(
    theme: TideisleTheme,
    isDark: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    TideisleTheme(
        appearance = TideisleAppearance(theme = theme),
        isDark = isDark,
        content = content,
    )
}

/**
 * 三套外观的默认实例。
 *
 * 放在对象里而不是内联表达式，是为了让同一个外观在应用生命周期内保持同一实例，
 * 设置页预览时不会每次重组都造一套新的。
 */
private object TideisleDefaultLooks {

    private val byTheme: Map<TideisleTheme, MochiLook> = TideisleTheme.entries.associateWith { theme ->
        TideisleAppearance(theme = theme).toLook()
    }

    fun of(theme: TideisleTheme): MochiLook = byTheme.getValue(theme)
}
