package com.tideisle.core.design

import ui.feice.mochi.basic.MochiTabBarBehavior
import ui.feice.mochi.basic.MochiTabBarDefaults
import ui.feice.mochi.ios.Ios
import ui.feice.mochi.ios.IosHighContrast
import ui.feice.mochi.nothing.Nothing as NothingLookColors
import ui.feice.mochi.theme.MochiGlass
import ui.feice.mochi.theme.MochiGlassDefaults
import ui.feice.mochi.theme.MochiListStyle
import ui.feice.mochi.theme.MochiLook
import ui.feice.mochi.theme.MochiLookColors
import ui.feice.mochi.theme.MochiLooks
import ui.feice.mochi.theme.MochiTopBarStyle

/**
 * 液态玻璃的样式。
 *
 * [None] 表示不用玻璃：栏、菜单和面板改用纯色，
 * 这样在不支持液态玻璃的旧机型上不会退化成一层脏灰。
 */
enum class TideisleGlass {
    /** 不用液态玻璃。 */
    None,

    /** 标准玻璃：边缘有明显折射，用于栏和栏里的按钮。 */
    Regular,

    /** 厚实玻璃：透出的背景更少，文字更清楚，用于菜单和对话框。 */
    Thick,

    /** 系统蓝染色的标准玻璃：强调按钮用。 */
    TintedBlue,
    ;

    /** 对应的库内玻璃。[None] 返回 `null`，表示整条都不用玻璃。 */
    internal fun toMochiGlass(): MochiGlass? = when (this) {
        None -> null
        Regular -> MochiGlassDefaults.Regular
        Thick -> MochiGlassDefaults.Thick
        TintedBlue -> MochiGlassDefaults.TintedBlue
    }
}

/**
 * 顶栏的样式：内容滚到顶栏后面时的表现。
 *
 * [None] 表示顶栏没有效果，内容直接压在栏下面。
 */
enum class TideisleTopBar {
    /** 无效果。 */
    None,

    /** 整条均匀模糊，下方有一条细线。 */
    Frosted,

    /** 渐进式模糊：模糊自上而下逐渐减弱，没有硬边界。 */
    GradientBlur,

    /** 用页面底色，下边缘逐渐变透明。 */
    SolidFade,

    /** 用半透明底色，从上到下逐渐变透明。 */
    TranslucentFade,
    ;

    /** 对应的库内顶栏样式。[None] 返回 `null`，表示没有效果。 */
    internal fun toMochiTopBar(): MochiTopBarStyle? = when (this) {
        None -> null
        Frosted -> MochiTopBarStyle.Frosted
        GradientBlur -> MochiTopBarStyle.GradientBlur
        SolidFade -> MochiTopBarStyle.SolidFade
        TranslucentFade -> MochiTopBarStyle.TranslucentFade
    }
}

/**
 * 配色来源。
 *
 * [Brand] 用汐屿的品牌色（深海青）自己生成配色，
 * [Wallpaper] 跟随系统壁纸取色（莫奈），取不到时回落到品牌色。
 */
enum class TideisleColorSource {
    /** 品牌色（深海青）。 */
    Brand,

    /** 系统壁纸取色（莫奈），取不到时回落到品牌色。 */
    Wallpaper,
}

/**
 * 深浅模式。
 */
enum class TideisleDarkMode {
    /** 跟随系统。 */
    System,

    /** 一直用浅色。 */
    Light,

    /** 一直用深色。 */
    Dark,
    ;

    /** 按系统当前的深浅算出实际要用的深浅。 */
    fun resolve(systemDark: Boolean): Boolean = when (this) {
        System -> systemDark
        Light -> false
        Dark -> true
    }
}

/**
 * 列表样式。
 */
enum class TideisleListStyle {
    /** 一整张卡片，行与行之间用细线分隔。 */
    Grouped,

    /** 每行分开，行更高，图标更大。 */
    Separate,
    ;

    /** 对应的库内列表样式。 */
    internal fun toMochiListStyle(): MochiListStyle = when (this) {
        Grouped -> MochiListStyle.Grouped
        Separate -> MochiListStyle.Separate
    }
}

/**
 * 标签栏上文字的显示方式。
 *
 * 这三项对应库内标签栏行为里的两个开关：文字要不要显示、
 * 文字是不是只在选中项上显示。
 */
enum class TideisleTabLabels(val label: String) {
    /** 每个标签都带文字。 */
    Always("全部文字"),

    /** 只有选中的标签带文字。 */
    SelectedOnly("仅选中文字"),

    /** 一律不带文字，只留图标。 */
    IconOnly("仅图标"),
    ;

    /** 对应的库内标签栏行为。 */
    fun toBehavior(): MochiTabBarBehavior = when (this) {
        Always -> MochiTabBarDefaults.behavior(showLabels = true, selectedLabelOnly = false)
        SelectedOnly -> MochiTabBarDefaults.behavior(showLabels = true, selectedLabelOnly = true)
        IconOnly -> MochiTabBarDefaults.behavior(showLabels = false, selectedLabelOnly = false)
    }
}

/**
 * 标签文字放在图标下面还是图标右边。
 *
 * 库里的标签栏只有两种排法：文字压在图标下面（叠放），
 * 或者文字横向展开在图标右边（行内）。行内排法只对选中项成立。
 */
enum class TideisleTabLabelPosition(val label: String) {
    /** 文字在图标下面。 */
    Below("图标下方"),

    /** 文字在图标右边。 */
    Beside("图标右侧"),
    ;

    /** 这一排法对应的库内标签栏行为。 */
    fun toBehavior(labels: TideisleTabLabels): MochiTabBarBehavior = when (this) {
        Below -> labels.toBehavior()

        // 行内排法只在「仅图标」那一档上带文字；
        // 其余两档都让选中的标签把文字展开在图标右边。
        Beside -> if (labels == TideisleTabLabels.IconOnly) {
            MochiTabBarDefaults.iconOnlyBehavior()
        } else {
            MochiTabBarDefaults.iconOnlyBehavior(selectedLabelOnly = true)
        }
    }
}

/**
 * 全部外观设置。
 *
 * 这一份是「外观」二级页要改的全部内容：外观名、玻璃、顶栏样式、配色来源、
 * 对比度、高对比度、深浅模式、纯黑深色和列表样式。
 *
 * 它只描述设置，不持有状态，也不碰界面；
 * 应用层负责把它存起来，启动时用 [decode] 还原，
 * 根主题用 [TideisleTheme] 把它变成实际的 Mochi 外观。
 *
 * @property theme 三套外观之一。
 * @property glass 液态玻璃。
 * @property topBar 顶栏的渐进式模糊样式。
 * @property colorSource 配色来源。
 * @property contrast 对比度，0f 到 1f。
 * @property highContrast 高对比度。
 * @property darkMode 深浅模式。
 * @property pureBlackDark 深色背景是否用纯黑。`null` 表示跟随这套配色自己的默认：
 *   iOS 深色本来就是纯黑，汐屿与 Nothing 不是。
 * @property listStyle 列表样式。
 * @property tabLabels 标签栏上文字的显示方式。
 * @property tabLabelPosition 标签文字放在图标下面还是图标右边。
 * @property tabCollapseOnScroll 标签栏是否随内容滚动收起。
 */
data class TideisleAppearance(
    val theme: TideisleTheme = TideisleTheme.Mochi,
    val glass: TideisleGlass = TideisleGlass.Regular,
    val topBar: TideisleTopBar = TideisleTopBar.GradientBlur,
    val colorSource: TideisleColorSource = TideisleColorSource.Brand,
    val contrast: Float = 0f,
    val highContrast: Boolean = false,
    val darkMode: TideisleDarkMode = TideisleDarkMode.System,
    val pureBlackDark: Boolean? = null,
    val listStyle: TideisleListStyle = TideisleListStyle.Grouped,
    val tabLabels: TideisleTabLabels = TideisleTabLabels.Always,
    val tabLabelPosition: TideisleTabLabelPosition = TideisleTabLabelPosition.Below,
    val tabCollapseOnScroll: Boolean = true,
) {

    /**
     * 编码成一行字符串，用于持久化。
     *
     * 用「键=值」而不是裸值，这样以后加一项时旧版本读到也能认得别的字段，
     * 不会因为多一个分隔符就整条读不出来。
     */
    fun encode(): String = buildString {
        append(KEY_THEME).append('=').append(theme.name)
        append(';').append(KEY_GLASS).append('=').append(glass.name)
        append(';').append(KEY_TOP_BAR).append('=').append(topBar.name)
        append(';').append(KEY_COLOR_SOURCE).append('=').append(colorSource.name)
        append(';').append(KEY_CONTRAST).append('=').append(contrast.coerceIn(0f, 1f).toString())
        append(';').append(KEY_HIGH_CONTRAST).append('=').append(highContrast.toString())
        append(';').append(KEY_DARK_MODE).append('=').append(darkMode.name)
        append(';').append(KEY_PURE_BLACK).append('=').append(
            when (pureBlackDark) {
                null -> "auto"
                true -> "true"
                false -> "false"
            },
        )
        append(';').append(KEY_LIST_STYLE).append('=').append(listStyle.name)
        append(';').append(KEY_TAB_LABELS).append('=').append(tabLabels.name)
        append(';').append(KEY_TAB_LABEL_POSITION).append('=').append(tabLabelPosition.name)
        append(';').append(KEY_TAB_COLLAPSE).append('=').append(tabCollapseOnScroll.toString())
    }

    /**
     * 换成实际的 Mochi 外观。
     *
     * 只在模块内部用：外面只需要 [TideisleTheme] 这一层，
     * 直接拿到 [MochiLook] 反而会让上层绕过「同一个 MochiTheme 调用点」这条约束。
     */
    internal fun toLook(): MochiLook = MochiLooks.Mochi.customize {
        colors = lookColors()
        glass = this@TideisleAppearance.glass.toMochiGlass()
        topBar = this@TideisleAppearance.topBar.toMochiTopBar()
        lists = this@TideisleAppearance.listStyle.toMochiListStyle()
        // 纯黑与否交给配色自己判断，这里只把用户的开关传下去。
        pureBlackDark = this@TideisleAppearance.pureBlackDark
    }

    /**
     * 这一套设置对应的配色。
     *
     * 汐屿这套是自己生成的配色，所以对比度能调；
     * iOS 和 Nothing 用的是各家的固定色板，高对比度是 iOS 自己的一套，
     * Nothing 没有高对比度可给，对比度对它不生效。
     */
    private fun lookColors(): MochiLookColors {
        val level = contrast.coerceIn(0f, 1f).toDouble()
        return when (theme) {
            TideisleTheme.Mochi -> when (colorSource) {
                TideisleColorSource.Brand ->
                    MochiLookColors.seed(TideisleColors.DeepSeaTeal, contrastLevel = level)

                // 壁纸取色在 Android 12 以下取不到，
                // 回落色要自己给，给成品牌色而不是库里的默认绿。
                TideisleColorSource.Wallpaper ->
                    MochiLookColors.wallpaper(fallback = TideisleColors.DeepSeaTeal, contrastLevel = level)
            }

            TideisleTheme.Ios ->
                if (highContrast) MochiLookColors.IosHighContrast else MochiLookColors.Ios

            TideisleTheme.Nothing -> MochiLookColors.NothingLookColors
        }
    }

    companion object {
        /** 持久化用的键。 */
        const val STORAGE_KEY: String = "tideisle.appearance"

        /** 默认外观：汐屿品牌色、标准玻璃、渐进式模糊顶栏。 */
        val Default: TideisleAppearance = TideisleAppearance()

        /** 从持久化值还原，非法值回落到默认值。 */
        fun decode(raw: String?): TideisleAppearance {
            val text = raw?.trim().orEmpty()
            if (text.isEmpty()) return Default
            // 旧版本只存了外观名（"Mochi"/"Ios"/"Nothing"），这里补上其余项的默认值。
            if (!text.contains('=')) return TideisleAppearance(theme = TideisleTheme.fromStorage(text))

            val fields = HashMap<String, String>()
            for (part in text.split(';')) {
                val at = part.indexOf('=')
                if (at <= 0) continue
                fields[part.substring(0, at).trim()] = part.substring(at + 1).trim()
            }

            return TideisleAppearance(
                theme = TideisleTheme.fromStorage(fields[KEY_THEME]),
                glass = enumOrNull<TideisleGlass>(fields[KEY_GLASS]) ?: TideisleGlass.Regular,
                topBar = enumOrNull<TideisleTopBar>(fields[KEY_TOP_BAR]) ?: TideisleTopBar.GradientBlur,
                colorSource = enumOrNull<TideisleColorSource>(fields[KEY_COLOR_SOURCE]) ?: TideisleColorSource.Brand,
                contrast = fields[KEY_CONTRAST]?.toFloatOrNull()?.coerceIn(0f, 1f) ?: 0f,
                highContrast = booleanOrNull(fields[KEY_HIGH_CONTRAST]) ?: false,
                darkMode = enumOrNull<TideisleDarkMode>(fields[KEY_DARK_MODE]) ?: TideisleDarkMode.System,
                pureBlackDark = triStateOrNull(fields[KEY_PURE_BLACK]),
                listStyle = enumOrNull<TideisleListStyle>(fields[KEY_LIST_STYLE]) ?: TideisleListStyle.Grouped,
                tabLabels = enumOrNull<TideisleTabLabels>(fields[KEY_TAB_LABELS]) ?: TideisleTabLabels.Always,
                tabLabelPosition = enumOrNull<TideisleTabLabelPosition>(fields[KEY_TAB_LABEL_POSITION])
                    ?: TideisleTabLabelPosition.Below,
                tabCollapseOnScroll = booleanOrNull(fields[KEY_TAB_COLLAPSE]) ?: true,
            )
        }

        /**
         * 读三态布尔：读不出「自动」时返回 `null`，交给配色自己决定。
         */
        private fun triStateOrNull(raw: String?): Boolean? = when (raw?.trim()?.lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> null
        }

        /** 按名字认枚举，认不出就返回 `null`，由调用方回落默认值。 */
        private inline fun <reified T : Enum<T>> enumOrNull(raw: String?): T? {
            if (raw.isNullOrEmpty()) return null
            return enumValues<T>().firstOrNull { it.name == raw }
        }

        /** 按布尔读，认不出就返回 `null`。 */
        private fun booleanOrNull(raw: String?): Boolean? = when (raw?.trim()?.lowercase()) {
            "true", "1", "yes" -> true
            "false", "0", "no" -> false
            else -> null
        }

        private const val KEY_THEME = "theme"
        private const val KEY_GLASS = "glass"
        private const val KEY_TOP_BAR = "topBar"
        private const val KEY_COLOR_SOURCE = "colorSource"
        private const val KEY_CONTRAST = "contrast"
        private const val KEY_HIGH_CONTRAST = "highContrast"
        private const val KEY_DARK_MODE = "darkMode"
        private const val KEY_PURE_BLACK = "pureBlackDark"
        private const val KEY_LIST_STYLE = "listStyle"
        private const val KEY_TAB_LABELS = "tabLabels"
        private const val KEY_TAB_LABEL_POSITION = "tabLabelPosition"
        private const val KEY_TAB_COLLAPSE = "tabCollapseOnScroll"
    }
}
