package com.tideisle.feature.island

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import com.tideisle.core.data.model.TideMarkLevel
import com.tideisle.core.data.model.WeatherKind
import com.tideisle.core.design.TideisleColors
import ui.feice.mochi.anim.mochiReduceMotion
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * 岛屿的 2.5D 渲染。
 *
 * 用分层绘制而不是三维：地形用阶段切片思路画轮廓，水面用带流动的渐变，
 * 粒子层负责萤火与雨。整体是低多边形加手绘质感的混合风格，边缘柔化。
 *
 * @param scene 画面快照。
 * @param modifier 修饰符。
 */
@Composable
fun IslandCanvas(
    scene: IslandScene,
    modifier: Modifier = Modifier,
) {
    val reduceMotion = mochiReduceMotion()
    // 相位自己算，不走无限动画：
    // 岛屿是慢速画面，每隔 FRAME_INTERVAL_NANOS 才重画一次就够了。
    // 每帧都重画整张渐变既费电，在没有硬件加速的设备上还会把 CPU 吃满，
    // 严重时界面会卡住不响应。
    var phase by remember { mutableFloatStateOf(0f) }
    LaunchedEffect(reduceMotion) {
        // 帧时间是纳秒，循环时长先换算成纳秒再取模。
        val periodNanos = (if (reduceMotion) REDUCED_PERIOD_MS else PHASE_PERIOD_MS) * 1_000_000L
        var lastDraw = 0L
        while (true) {
            withFrameNanos { now ->
                if (now - lastDraw >= FRAME_INTERVAL_NANOS) {
                    lastDraw = now
                    phase = ((now % periodNanos) / periodNanos.toFloat())
                }
            }
        }
    }

    Canvas(modifier = modifier) {
        drawScene(scene, phase)
    }
}

/** 一个完整循环的时长，毫秒。 */
private const val PHASE_PERIOD_MS: Long = 5_000L

/** 系统要求减弱动效时的循环时长，毫秒。 */
private const val REDUCED_PERIOD_MS: Long = 12_000L

/** 重画间隔，纳秒。约等于每秒二十帧，慢速画面看不出差别。 */
private const val FRAME_INTERVAL_NANOS: Long = 50_000_000L

/** 画一帧完整的岛屿画面。 */
private fun DrawScope.drawScene(scene: IslandScene, phase: Float) {
    val width = size.width
    val height = size.height
    if (width <= 0f || height <= 0f) return

    val horizon = height * 0.56f
    val stage = scene.stage.ordinal
    val night = scene.isNight

    val skyTop = skyTopColor(stage, night, scene.weather)
    val skyBottom = skyBottomColor(stage, night, scene.weather)
    val seaTop = seaTopColor(stage, night, scene.weather)
    val seaBottom = seaBottomColor(stage, night, scene.weather)

    // 天空
    drawRect(Brush.verticalGradient(listOf(skyTop, skyBottom), endY = horizon))

    // 日月
    val celestial = Offset(width * 0.78f, horizon * 0.34f)
    if (night) {
        drawCircle(Color(0xFFFFF3D6).copy(alpha = 0.92f), radius = width * 0.035f, center = celestial)
        drawCircle(Color(0xFFFFF3D6).copy(alpha = 0.12f), radius = width * 0.09f, center = celestial)
    } else {
        drawCircle(Color(0xFFFFF0C0).copy(alpha = 0.85f), radius = width * 0.045f, center = celestial)
        drawCircle(Color(0xFFFFF0C0).copy(alpha = 0.14f), radius = width * 0.11f, center = celestial)
    }

    // 海
    drawRect(Brush.verticalGradient(listOf(seaTop, seaBottom), startY = horizon, endY = height))

    // 浪：三条相位不同的曲线，做出流动感
    repeat(3) { index ->
        val y = horizon + height * (0.08f + index * 0.09f)
        val amplitude = height * (0.006f + index * 0.003f)
        val path = Path()
        var x = -width * 0.1f
        path.moveTo(x, y)
        while (x <= width * 1.1f) {
            val step = width * 0.06f
            val wave = sin((x / width) * (4f + index) * PI.toFloat() + phase * 2f * PI.toFloat() + index)
            path.quadraticTo(
                x + step / 2f,
                y + wave * amplitude,
                x + step,
                y,
            )
            x += step
        }
        drawPath(
            path = path,
            color = Color.White.copy(alpha = 0.10f + 0.05f * (2 - index)),
            style = Stroke(width = height * 0.004f),
        )
    }

    // 岛
    val baseRadius = min(width, height) * 0.30f
    val growth = 0.82f + 0.18f * scene.stageProgress
    val radius = baseRadius * growth * (0.62f + 0.38f * (stage + 1) / 6f)
    val center = Offset(width * 0.5f, horizon + height * 0.02f)
    val ground = groundColor(scene, stage)

    // 浪花：比岛大一圈的浅色环
    drawIsland(center, radius * 1.14f, Color.White.copy(alpha = 0.16f), seed = stage * 17 + 3)
    // 沙岸
    drawIsland(center, radius * 1.04f, sandColor(scene, stage), seed = stage * 17 + 3)
    // 陆地
    drawIsland(center, radius, ground, seed = stage * 17 + 3)

    drawStageDetails(scene, center, radius, phase)

    // 潮痕：礁石边缘多一道水线，背景多一层雾
    if (scene.tideMark != TideMarkLevel.None) {
        val markPath = Path()
        val lineY = center.y - radius * 0.12f
        var x = center.x - radius
        markPath.moveTo(x, lineY)
        while (x <= center.x + radius) {
            markPath.lineTo(x, lineY + sin(x / radius * 3f) * radius * 0.03f)
            x += radius * 0.08f
        }
        drawPath(
            path = markPath,
            color = TideisleColors.TideMarkLine.copy(alpha = 0.55f),
            style = Stroke(width = radius * 0.035f),
        )
        drawRect(
            brush = Brush.verticalGradient(
                listOf(Color.White.copy(alpha = 0.22f), Color.Transparent),
                startY = horizon,
                endY = horizon + height * 0.24f,
            ),
        )
    }

    // 旱季：整片岛偏灰
    if (scene.drought) {
        drawCircle(
            color = TideisleColors.DroughtOverlay.copy(alpha = 0.28f),
            radius = radius * 1.05f,
            center = center,
        )
    }

    // 粒子层
    if (night && stage >= 1) {
        drawFireflies(center, radius, phase)
    }
    if (scene.isRaining) {
        drawRain(width, height, phase)
    }
    if (stage >= 4) {
        drawBirds(width, height, phase)
    }
}

/** 画岛的轮廓。轮廓由几条谐波叠加得到，柔和且稳定。 */
private fun DrawScope.drawIsland(center: Offset, radius: Float, color: Color, seed: Int) {
    val path = Path()
    val steps = 56
    val points = ArrayList<Offset>(steps)
    for (i in 0 until steps) {
        val angle = i.toFloat() / steps * 2f * PI.toFloat()
        val r = radius * (
            1f +
                0.16f * sin(3f * angle + seed * 0.7f) +
                0.09f * sin(5f * angle + seed * 1.3f) +
                0.05f * sin(7f * angle + seed * 2.1f)
            )
        points.add(
            Offset(
                center.x + cos(angle) * r,
                center.y + sin(angle) * r * 0.40f,
            ),
        )
    }
    path.moveTo(points[0].x, points[0].y)
    for (i in 1..points.size) {
        val current = points[i % points.size]
        val previous = points[i - 1]
        val mid = Offset((current.x + previous.x) / 2f, (current.y + previous.y) / 2f)
        path.quadraticTo(previous.x, previous.y, mid.x, mid.y)
    }
    path.close()
    drawPath(path = path, color = color)
}

/** 按阶段画地貌细节。 */
private fun DrawScope.drawStageDetails(
    scene: IslandScene,
    center: Offset,
    radius: Float,
    phase: Float,
) {
    when (scene.stage.ordinal) {
        // 礁核：一块露出水面的礁石与一盏小灯
        0 -> {
            drawCircle(
                color = Color(0xFF5C615E),
                radius = radius * 0.22f,
                center = Offset(center.x - radius * 0.18f, center.y - radius * 0.05f),
            )
            val lamp = Offset(center.x + radius * 0.30f, center.y - radius * 0.12f)
            drawCircle(Color(0xFFF2B950).copy(alpha = 0.18f), radius = radius * 0.16f, center = lamp)
            drawCircle(TideisleColors.LampYellow, radius = radius * 0.045f, center = lamp)
        }

        // 沙洲：潮池与第一丛草
        1 -> {
            drawOval(
                color = TideisleColors.seaByStage[1].copy(alpha = 0.85f),
                topLeft = Offset(center.x - radius * 0.42f, center.y - radius * 0.16f),
                size = Size(radius * 0.55f, radius * 0.18f),
            )
            drawGrass(center, radius, 3)
        }

        // 潮生绿洲：灌木、林带与溪流入海
        2 -> {
            drawGrass(center, radius, 5)
            listOf(-0.34f, 0.05f, 0.38f).forEachIndexed { index, dx ->
                val tree = Offset(center.x + radius * dx, center.y - radius * (0.12f + index * 0.02f))
                drawRect(
                    color = Color(0xFF6B4A2F),
                    topLeft = Offset(tree.x - radius * 0.018f, tree.y),
                    size = Size(radius * 0.036f, radius * 0.11f),
                )
                drawCircle(
                    color = Color(0xFF7FA85C),
                    radius = radius * 0.12f,
                    center = Offset(tree.x, tree.y - radius * 0.08f),
                )
            }
            val stream = Path().apply {
                moveTo(center.x - radius * 0.1f, center.y - radius * 0.22f)
                cubicTo(
                    center.x + radius * 0.05f, center.y - radius * 0.05f,
                    center.x - radius * 0.05f, center.y + radius * 0.05f,
                    center.x + radius * 0.12f, center.y + radius * 0.2f,
                )
            }
            drawPath(stream, TideisleColors.seaByStage[2].copy(alpha = 0.9f), style = Stroke(radius * 0.045f))
        }

        // 灯岛：灯塔、木栈道与夜间灯带
        3 -> {
            val tower = Offset(center.x - radius * 0.05f, center.y - radius * 0.18f)
            drawRect(
                color = Color(0xFFF2EDE2),
                topLeft = Offset(tower.x - radius * 0.07f, tower.y - radius * 0.34f),
                size = Size(radius * 0.14f, radius * 0.34f),
            )
            drawRect(
                color = TideisleColors.DeepSeaTeal,
                topLeft = Offset(tower.x - radius * 0.07f, tower.y - radius * 0.22f),
                size = Size(radius * 0.14f, radius * 0.07f),
            )
            drawCircle(
                color = TideisleColors.LampYellow,
                radius = radius * 0.05f,
                center = Offset(tower.x, tower.y - radius * 0.37f),
            )
            drawRect(
                color = Color(0xFF8A6A45),
                topLeft = Offset(center.x - radius * 0.55f, center.y + radius * 0.02f),
                size = Size(radius * 1.1f, radius * 0.045f),
            )
        }

        // 群岛：副岛、渡口与盘旋的鸟群
        4 -> {
            drawIsland(
                center = Offset(center.x - radius * 0.78f, center.y + radius * 0.06f),
                radius = radius * 0.28f,
                color = groundColor(scene, 4),
                seed = 41,
            )
            drawIsland(
                center = Offset(center.x + radius * 0.82f, center.y + radius * 0.1f),
                radius = radius * 0.2f,
                color = groundColor(scene, 4),
                seed = 53,
            )
            drawRect(
                color = Color(0xFF8A6A45),
                topLeft = Offset(center.x - radius * 0.62f, center.y + radius * 0.02f),
                size = Size(radius * 0.34f, radius * 0.035f),
            )
        }

        // 浮屿群：漂浮的小岛群与星带
        else -> {
            listOf(-0.55f to -0.42f, 0.6f to -0.55f, 0.05f to -0.72f).forEachIndexed { index, (dx, dy) ->
                val float = Offset(center.x + radius * dx, center.y + radius * dy + sin(phase * 2f * PI.toFloat() + index) * radius * 0.03f)
                drawIsland(float, radius * 0.18f, groundColor(scene, 5), seed = 61 + index * 7)
            }
            repeat(14) { index ->
                val sx = center.x + sin(index * 2.7f) * radius * 0.95f
                val sy = center.y - radius * (0.6f + 0.35f * sin(index * 1.3f))
                drawCircle(
                    color = Color.White.copy(alpha = 0.35f + 0.35f * sin(phase * 2f * PI.toFloat() + index)),
                    radius = radius * 0.012f,
                    center = Offset(sx, sy),
                )
            }
        }
    }
}

/** 草丛。 */
private fun DrawScope.drawGrass(center: Offset, radius: Float, count: Int) {
    repeat(count) { index ->
        val x = center.x + radius * (-0.5f + index * (1f / max(count - 1, 1)))
        val y = center.y - radius * 0.02f
        val blade = Path().apply {
            moveTo(x, y)
            quadraticTo(x + radius * 0.03f, y - radius * 0.08f, x + radius * 0.06f, y - radius * 0.05f)
        }
        drawPath(blade, Color(0xFF8FB573), style = Stroke(radius * 0.018f))
    }
}

/** 夜间的萤火虫：数量随当日时长增加，这里按阶段给一个基础密度。 */
private fun DrawScope.drawFireflies(center: Offset, radius: Float, phase: Float) {
    repeat(9) { index ->
        val angle = index * 2.4f
        val orbit = radius * (0.35f + 0.55f * ((index % 3) / 3f))
        val x = center.x + cos(angle + phase * 2f * PI.toFloat()) * orbit
        val y = center.y + sin(angle * 1.3f + phase * 2f * PI.toFloat()) * orbit * 0.45f - radius * 0.2f
        val alpha = 0.35f + 0.45f * sin(phase * 4f * PI.toFloat() + index)
        drawCircle(
            color = Color(0xFFFFE9A8).copy(alpha = alpha.coerceIn(0.1f, 0.85f)),
            radius = radius * 0.016f,
            center = Offset(x, y),
        )
    }
}

/** 雨。 */
private fun DrawScope.drawRain(width: Float, height: Float, phase: Float) {
    repeat(40) { index ->
        val baseX = (index * 97f) % width
        val offset = (phase * height * 1.4f + index * 53f) % (height * 1.2f)
        val x = baseX + offset * 0.12f
        val y = offset % (height * 1.1f)
        drawLine(
            color = Color.White.copy(alpha = 0.18f),
            start = Offset(x, y),
            end = Offset(x - width * 0.012f, y + height * 0.035f),
            strokeWidth = width * 0.003f,
        )
    }
}

/** 盘旋的鸟群。 */
private fun DrawScope.drawBirds(width: Float, height: Float, phase: Float) {
    repeat(4) { index ->
        val t = phase * 2f * PI.toFloat() + index * 1.6f
        val x = width * 0.5f + cos(t) * width * 0.28f
        val y = height * 0.22f + sin(t * 1.3f) * height * 0.05f
        val wing = width * 0.018f
        drawLine(
            color = Color(0xFF2E3A3A).copy(alpha = 0.7f),
            start = Offset(x - wing, y),
            end = Offset(x, y - wing * 0.6f),
            strokeWidth = width * 0.004f,
        )
        drawLine(
            color = Color(0xFF2E3A3A).copy(alpha = 0.7f),
            start = Offset(x, y - wing * 0.6f),
            end = Offset(x + wing, y),
            strokeWidth = width * 0.004f,
        )
    }
}

// ---- 配色 ----

private fun skyTopColor(stage: Int, night: Boolean, weather: WeatherKind): Color {
    val base = TideisleColors.skyByStage[stage.coerceIn(0, 5)]
    return when {
        night -> blend(base, TideisleColors.NightOverlay, 0.72f)
        weather == WeatherKind.Overcast || weather == WeatherKind.Rain -> blend(base, Color(0xFF9AA6AC), 0.45f)
        weather == WeatherKind.Fog -> blend(base, Color(0xFFCFD6D6), 0.35f)
        else -> base
    }
}

private fun skyBottomColor(stage: Int, night: Boolean, weather: WeatherKind): Color {
    val base = TideisleColors.skyByStage[stage.coerceIn(0, 5)]
    return when {
        night -> blend(base, TideisleColors.NightOverlay, 0.55f)
        weather == WeatherKind.Overcast || weather == WeatherKind.Rain -> blend(base, Color(0xFFB6BFC2), 0.40f)
        else -> blend(base, Color.White, 0.25f)
    }
}

private fun seaTopColor(stage: Int, night: Boolean, weather: WeatherKind): Color {
    val base = TideisleColors.seaByStage[stage.coerceIn(0, 5)]
    return when {
        night -> blend(base, TideisleColors.NightOverlay, 0.6f)
        weather == WeatherKind.Rain || weather == WeatherKind.Overcast -> blend(base, Color(0xFF8C979B), 0.3f)
        else -> base
    }
}

private fun seaBottomColor(stage: Int, night: Boolean, weather: WeatherKind): Color {
    val base = TideisleColors.seaByStage[stage.coerceIn(0, 5)]
    return when {
        night -> blend(base, TideisleColors.NightOverlay, 0.72f)
        else -> blend(base, TideisleColors.DeepSeaTeal, 0.28f)
    }
}

private fun groundColor(scene: IslandScene, stage: Int): Color {
    val base = TideisleColors.groundByStage[stage.coerceIn(0, 5)]
    return when (scene.season) {
        com.tideisle.core.data.model.SeasonKind.Winter -> blend(base, Color(0xFFDDE6EC), 0.45f)
        com.tideisle.core.data.model.SeasonKind.Autumn -> blend(base, Color(0xFFD79A4E), 0.35f)
        com.tideisle.core.data.model.SeasonKind.Spring -> blend(base, Color(0xFFBFD98F), 0.25f)
        else -> base
    }
}

private fun sandColor(scene: IslandScene, stage: Int): Color {
    val base = TideisleColors.Sand
    return if (scene.drought) blend(base, TideisleColors.DroughtOverlay, 0.45f) else base
}

/** 两种颜色按比例混合。 */
private fun blend(a: Color, b: Color, ratio: Float): Color {
    val t = ratio.coerceIn(0f, 1f)
    return Color(
        red = a.red + (b.red - a.red) * t,
        green = a.green + (b.green - a.green) * t,
        blue = a.blue + (b.blue - a.blue) * t,
        alpha = a.alpha + (b.alpha - a.alpha) * t,
    )
}
