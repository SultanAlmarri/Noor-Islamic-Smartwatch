package com.noor.app.ui.support

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.settings.IconTileLook
import com.noor.app.ui.settings.Tints
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/** The thank-you moment's measures. */
object SupportMoment {
    /** How long the light takes to go out from the sign. */
    const val MS = 1900
    /** The small stars that leave with it. */
    const val STARS = 9
}

/**
 * The page's sign: the Settings row's own disc of sky with its heart ([com.noor.app.ui.settings.IconTile], "Favorite":
 * the dusk's rose-violet, warm at its horizon), large, so the row, the card and the page are one thing seen at three
 * sizes. [lit]: support has been given: the horizon's light has risen in the disc and the heart is pale gold.
 *
 * The thank-you moment is drawn here ([moment] 0..1, 1 = over): two rings of light widen from the disc and fade, a soft
 * glow breathes once behind it, and a handful of Minhad's eight-pointed stars leave upwards and fade; the heart beats
 * once ([pulse], a spring). Read while drawing only: nothing of the page is laid out or composed again for it.
 */
@Composable
fun SupportHeart(lit: Boolean, moment: () -> Float, pulse: () -> Float, modifier: Modifier = Modifier, side: Dp = 88.dp) {
    val look = remember { IconTileLook.of(Tints.Pink) }
    // (Read only while drawing: the light rising in the disc composes nothing again.)
    val warmth = animateFloatAsState(if (lit) 1f else 0f, tween(if (LocalAmbientMotion.current) 700 else 0), label = "supportWarm")
    Box(modifier.size(side).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(side)) {
            val r = size.minDimension / 2f
            val t = moment()
            val warm = warmth.value
            // A breath of the disc's own colour round it, so it stands in the sky rather than on it.
            drawCircle(Brush.radialGradient(listOf(look.middle.copy(alpha = 0.22f), look.middle.copy(alpha = 0f)), center, r * 1.55f), r * 1.55f, center)
            if (t > 0f && t < 1f) light(t, r)
            drawCircle(Brush.verticalGradient(0f to look.top, 0.62f to look.middle, 1f to look.bottom, startY = center.y - r, endY = center.y + r), r, center)
            // Lit: the light of the disc's horizon has risen through it.
            if (warm > 0f) drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.60f * warm), Gold.copy(alpha = 0f)),
                center = Offset(center.x, center.y + r * 0.95f), radius = r * 1.9f), r, center)
            drawCircle(lerp(Color.White.copy(alpha = 0.18f), Pale.copy(alpha = 0.75f), warm), r, center, style = Stroke((1f + 0.5f * warm).dp.toPx()))
        }
        // The heart, white, and over it the same heart in pale gold as the light rises (two layers, so the change is drawn, not composed).
        val heart = Modifier.size(side * 0.46f)
        Icon(Icons.Rounded.Favorite, null, tint = Color.White,
            modifier = heart.graphicsLayer { val k = pulse(); scaleX = k; scaleY = k; translationY = side.toPx() * 0.012f; alpha = 1f - warmth.value })
        Icon(Icons.Rounded.Favorite, null, tint = Pale,
            modifier = heart.graphicsLayer { val k = pulse(); scaleX = k; scaleY = k; translationY = side.toPx() * 0.012f; alpha = warmth.value })
    }
}

private val Gold = Color(0xFFE3C27E)
private val Pale = Color(0xFFFBEBC6)

private fun out(x: Float) = 1f - (1f - x) * (1f - x) * (1f - x)

/** The light that goes out from the disc (radius [r]) at [t] of the moment. */
private fun DrawScope.light(t: Float, r: Float) {
    // A glow behind the disc that swells and goes.
    val glow = sin(PI * t).toFloat()
    drawCircle(Brush.radialGradient(listOf(Gold.copy(alpha = 0.30f * glow), Gold.copy(alpha = 0f)), center, r * 2.2f), r * 2.2f, center)
    // Two rings, the second a little after the first.
    for (k in 0..1) {
        val tt = ((t - k * 0.17f) / 0.70f).coerceIn(0f, 1f)
        if (tt <= 0f || tt >= 1f) continue
        drawCircle(Gold.copy(alpha = (1f - tt) * (1f - tt) * 0.60f), r * (1.02f + 0.72f * out(tt)), center, style = Stroke((1.6f - 0.9f * tt).dp.toPx()))
    }
    // Minhad's stars: a wide fan over the disc, each leaving a little after the last, slowing, turning, fading. They go
    // out more to the sides than upwards (an ellipse), so none reaches the bar's title above.
    for (i in 0 until SupportMoment.STARS) {
        val jitter = ((i * 37) % 11) / 10f                      // 0..1, the same every time
        val delay = 0.05f + 0.022f * ((i * 5) % SupportMoment.STARS)
        val tt = ((t - delay) / (1f - delay)).coerceIn(0f, 1f)
        if (tt <= 0f || tt >= 1f) continue
        val angle = Math.toRadians(-90.0 + (i - (SupportMoment.STARS - 1) / 2.0) * 27.0 + (jitter - 0.5) * 8.0)
        val reach = r * (1.20f + (0.80f + 0.50f * jitter) * out(tt))
        val up = r * (1.20f + (0.42f + 0.22f * jitter) * out(tt))
        val at = Offset(center.x + reach * cos(angle).toFloat(), center.y + up * sin(angle).toFloat())
        val alpha = if (tt < 0.12f) tt / 0.12f else 1f - ((tt - 0.12f) / 0.88f).let { it * it }
        star(at, (2.6f + 2.2f * jitter).dp.toPx() * (1f - 0.25f * tt), Pale.copy(alpha = 0.95f * alpha), 22.5f + 70f * tt * (if (i % 2 == 0) 1f else -1f))
    }
}

/** The eight-pointed star (the khatam), filled, turned by [degrees]. */
private fun DrawScope.star(at: Offset, outer: Float, color: Color, degrees: Float) {
    val inner = outer * 0.62f
    val path = Path()
    for (i in 0 until 16) {
        val a = Math.toRadians(degrees + i * 22.5)
        val rr = if (i % 2 == 0) outer else inner
        val x = at.x + rr * cos(a).toFloat(); val y = at.y + rr * sin(a).toFloat()
        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
    }
    path.close()
    drawPath(path, color)
}
