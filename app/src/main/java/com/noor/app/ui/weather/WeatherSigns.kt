package com.noor.app.ui.weather

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** (0.36) The kinds of sky the weather page draws a sign for. */
enum class SkyKind { CLEAR, PARTLY, MOSTLY, CLOUDY, FOG, HAZE, DRIZZLE, RAIN, SHOWERS, SNOW, THUNDER, SUNRISE, SUNSET }

private val SUN = Color(0xFFFFCC57); private val SUN_HI = Color(0xFFFFE28A); private val SUN_DEEP = Color(0xFFFFB23F)
private val MOON = Color(0xFFEEF1FF); private val RAIN = Color(0xFF8CC8FF); private val DUST = Color(0xFFE9C79B); private val SNOW = Color(0xFFF2F7FF)
private val BOLT = Color(0xFFFFD45A)

/**
 * Minhad's weather signs: small drawings in colour on a 32 × 32 grid, one for each kind of sky (the prototype's
 * signs.js, the same shapes). [night] puts the Moon where the Sun would be.
 */
@Composable
fun WeatherSign(kind: SkyKind, night: Boolean, size: Dp = 28.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) { scale(this.size.width / 32f, this.size.height / 32f, Offset.Zero) { draw(kind, night) } }
}

// (0.36 glance: internal, so the Weather widget draws the same signs: widget/WeatherWidgets.kt.)
internal fun DrawScope.draw(kind: SkyKind, night: Boolean) {
    when (kind) {
        SkyKind.CLEAR -> if (night) moon(16f, 16f, 9f) else sun(16f, 16f, 6.2f)
        SkyKind.PARTLY -> { if (night) moon(13f, 12f, 7f) else sun(12.5f, 12f, 5f); cloud(6f, 27f, 23f) }
        SkyKind.MOSTLY -> { cloud(2f, 23f, 18f, dark = true); cloud(8f, 28f, 22f) }
        SkyKind.CLOUDY -> cloud(4f, 25f, 25f)
        SkyKind.FOG -> { cloud(5f, 17f, 22f, dark = true); for ((y, x0, x1) in listOf(Triple(21f, 5f, 27f), Triple(25.5f, 8f, 25f), Triple(30f, 6f, 22f)))
            drawLine(Color.White.copy(alpha = 0.85f), Offset(x0, y), Offset(x1, y), 2.2f, StrokeCap.Round) }
        SkyKind.HAZE -> { if (night) moon(16f, 12f, 7.5f) else sun(16f, 13f, 7.5f, rays = false); veil() }
        SkyKind.DRIZZLE -> { cloud(4f, 19f, 25f, dark = true); for (x in listOf(10f, 16.5f, 23f)) drawCircle(RAIN, 1.5f, Offset(x - 1f, 25.5f)) }
        SkyKind.RAIN -> { cloud(4f, 19f, 25f, dark = true); drops() }
        SkyKind.SHOWERS -> { if (night) moon(21f, 9f, 6f) else sun(21f, 9f, 5f); cloud(3f, 20f, 23f, dark = true); drops() }
        SkyKind.SNOW -> { cloud(4f, 19f, 25f, dark = true); for (x in listOf(10f, 16.5f, 23f)) flake(x - 1f, 26f) }
        SkyKind.THUNDER -> { cloud(4f, 19f, 25f, dark = true)
            drawPath(Path().apply { moveTo(17.5f, 20f); lineTo(12.5f, 26.5f); lineTo(16f, 26.5f); lineTo(14f, 31f); lineTo(20f, 24f); lineTo(16.5f, 24f); lineTo(18.5f, 20f); close() }, BOLT) }
        SkyKind.SUNRISE, SkyKind.SUNSET -> {
            drawLine(SUN, Offset(3f, 24f), Offset(29f, 24f), 2f, StrokeCap.Round)
            drawArc(Brush.radialGradient(listOf(SUN_HI, SUN_DEEP), Offset(14.5f, 19f), 8f), 180f, 180f, true, Offset(9f, 17f), Size(14f, 14f))
            val up = kind == SkyKind.SUNRISE
            val p = Path().apply {
                moveTo(16f, if (up) 13f else 5f); lineTo(16f, if (up) 6f else 12f)
                moveTo(12.5f, if (up) 9.5f else 8.5f); lineTo(16f, if (up) 6f else 12f); lineTo(19.5f, if (up) 9.5f else 8.5f)
            }
            drawPath(p, SUN, style = Stroke(2f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

private fun DrawScope.sun(cx: Float, cy: Float, r: Float, rays: Boolean = true) {
    drawCircle(Brush.radialGradient(listOf(SUN_HI, SUN_DEEP), Offset(cx - r * 0.2f, cy - r * 0.3f), r * 1.4f), r, Offset(cx, cy))
    if (rays) for (i in 0 until 8) {
        val a = i * PI / 4; val r1 = r + 2.6f; val r2 = r + 5.4f
        drawLine(SUN, Offset(cx + r1 * cos(a).toFloat(), cy + r1 * sin(a).toFloat()), Offset(cx + r2 * cos(a).toFloat(), cy + r2 * sin(a).toFloat()), 2.1f, StrokeCap.Round)
    }
}

/** A crescent: the disc less a disc offset towards the upper right. */
private fun DrawScope.moon(cx: Float, cy: Float, r: Float) {
    val disc = Path().apply { addOval(Rect(cx - r, cy - r, cx + r, cy + r)) }
    val bite = Path().apply { val k = r * 0.82f; val ox = cx + r * 0.55f; val oy = cy - r * 0.45f; addOval(Rect(ox - k, oy - k, ox + k, oy + k)) }
    drawPath(Path.combine(androidx.compose.ui.graphics.PathOperation.Difference, disc, bite), MOON)
}

/** A cumulus of three arcs on a flat base; (x, y) is the base's left end. */
private fun DrawScope.cloud(x: Float, y: Float, w: Float, dark: Boolean = false) {
    val k = w / 22f
    val p = Path().apply {
        addRoundRect(androidx.compose.ui.geometry.RoundRect(Rect(x + 3f * k, y - 5.2f * k, x + 20.4f * k, y), androidx.compose.ui.geometry.CornerRadius(2.6f * k)))
        addOval(Rect(Offset(x + 16.0f * k, y - 4.6f * k), 4.4f * k))
        addOval(Rect(Offset(x + 11.6f * k, y - 8.2f * k), 6.2f * k))
        addOval(Rect(Offset(x + 6.8f * k, y - 4.6f * k), 4.4f * k))
    }
    val top = if (dark) Color(0xFFC9D2E0) else Color.White; val bottom = if (dark) Color(0xFF9AA6B8) else Color(0xFFD3DCEA)
    drawPath(p, Brush.verticalGradient(listOf(top, bottom), y - 16f * k, y))
}

private fun DrawScope.drops() { for (x in listOf(9f, 15.5f, 22f)) drawLine(RAIN, Offset(x, 23f), Offset(x - 2f, 29f), 2.3f, StrokeCap.Round) }

private fun DrawScope.flake(x: Float, y: Float) {
    for (i in 0 until 3) { val a = i * PI / 3; val dx = 2.6f * cos(a).toFloat(); val dy = 2.6f * sin(a).toFloat()
        drawLine(SNOW, Offset(x - dx, y - dy), Offset(x + dx, y + dy), 1.4f, StrokeCap.Round) }
}

/** A veil of dust: three staggered rows of dots over the lower half. */
private fun DrawScope.veil() {
    listOf(18.5f to 0f, 22.5f to 2f, 26.5f to 0f).forEachIndexed { row, (y, off) ->
        var x = 5f + off
        while (x <= 27f) { drawCircle(DUST.copy(alpha = if (row == 1) 0.95f else 0.8f), if (row == 1) 1.45f else 1.3f, Offset(x, y)); x += 4f }
    }
}
