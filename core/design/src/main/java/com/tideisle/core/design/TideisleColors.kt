package com.tideisle.core.design

import androidx.compose.ui.graphics.Color

/**
 * 汐屿的产品色板与岛态色板。
 *
 * 品牌色取自方案文档「表23 主色板」：深海青为主色，沙为次色，灯黄为强调色，
 * 夜为深色背景，潮痕灰专用于中断与退化状态，不当警示红使用。
 *
 * 这些颜色只用于岛屿渲染与图表这类自定义绘制。界面上的按钮、开关、列表等
 * 仍然走 Mochi 的语义色（`MochiTheme.colorScheme`），由当前外观统一接管，
 * 不在这里硬编码控件颜色。
 */
object TideisleColors {

    // ---- 品牌色板（方案文档 表23）----

    /** 深海青。主色，岛屿海水与主要按钮。 */
    val DeepSeaTeal: Color = Color(0xFF1F4B4A)

    /** 沙。次色，沙地与卡片底色。 */
    val Sand: Color = Color(0xFFE8DCC8)

    /** 灯黄。强调色，灯光与完成状态。 */
    val LampYellow: Color = Color(0xFFF2B950)

    /** 夜。深色模式背景。 */
    val Night: Color = Color(0xFF0E1518)

    /** 潮痕灰。��断与退化状态。 */
    val TideMarkGray: Color = Color(0xFF8A9499)

    // ---- 派生色 ----

    /** 深色模式下的深海青，作为墨绿使用。 */
    val DeepSeaTealDark: Color = Color(0xFF2C6360)

    /** 灯黄在深色背景上的高光。 */
    val LampYellowDark: Color = Color(0xFFFFCF72)

    /** 潮痕灰在深色背景上的读数色。 */
    val TideMarkGrayDark: Color = Color(0xFF9AA5AA)

    /** 浅色背景上的沙色，比 [Sand] 更贴近页面底。 */
    val SandSoft: Color = Color(0xFFF3EBDF)

    /** 深色背景上的沙色。 */
    val SandDark: Color = Color(0xFF2A2620)

    // ---- 岛屿渲染色板 ----

    /** 每个屿龄阶段的水面颜色，由浅滩到深洋。 */
    val seaByStage: List<Color> = listOf(
        Color(0xFF5E9AA0),
        Color(0xFF4F8F97),
        Color(0xFF3F7F8A),
        Color(0xFF2F6C7A),
        Color(0xFF245A6B),
        Color(0xFF1B4557),
    )

    /** 每个屿龄阶段的天空颜色，随昼夜再叠加一层夜色。 */
    val skyByStage: List<Color> = listOf(
        Color(0xFFBFD9E0),
        Color(0xFFC3DCE2),
        Color(0xFFC7DEE0),
        Color(0xFFAFC9D4),
        Color(0xFFB6CEDA),
        Color(0xFFBFCFDE),
    )

    /** 每个屿龄阶段的地表颜色，礁石到植被。 */
    val groundByStage: List<Color> = listOf(
        Color(0xFF7C7F7B),
        Color(0xFFD8C9A8),
        Color(0xFFB9C489),
        Color(0xFF9DBE7C),
        Color(0xFF8FB573),
        Color(0xFFA9C79B),
    )

    /** 夜间叠加在天空与海面上的夜色。 */
    val NightOverlay: Color = Color(0xFF0A1420)

    /** 旱季（连续 7 天无有效专注）时叠在岛上的灰调。 */
    val DroughtOverlay: Color = Color(0xFF6E6A62)

    /** 潮痕在礁石边缘留下的水线色。 */
    val TideMarkLine: Color = Color(0xFF6E8288)
}
