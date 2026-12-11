package com.noor.app.adhan

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.ui.theme.Kufi
import com.noor.prayer.Prayer
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * (0.37, the owner on the second draft: "make something more breathtaking") Three concepts for what stands behind the
 * Adhan's ringing screen, quick prototypes for the owner to choose from; abstract only (no people, no buildings, no
 * figures). Each is drawn at once (nothing to load), comes alive with the screen's entrance, breathes with the Adhan's
 * voice, and is a still picture with "Remove animations".
 *
 * - [GEOMETRY] "Sacred geometry": on midnight into indigo, an eight-fold rosette of fine gold lines draws itself from
 *   the centre outward, then turns slowly and breathes, its glow with the voice; small motes of gold drift.
 * - [CALL] "The call spreading": rings of soft light go out from a point of light behind the prayer's name, as the call
 *   carries; a dotted arc of the horizon catches them as they pass; the sky's colours are the prayer's own.
 * - [CALLIGRAPHY] "Light and calligraphy": a beam of warm light sweeps in, the prayer's name in Kufi writes itself in
 *   glowing gold (right to left, as it is written), and motes of light rise slowly.
 */
internal enum class RingBackdrop { GEOMETRY, CALL, CALLIGRAPHY }

/** What a backdrop is given: where the words' middle and the land's edge stand (parts of the height), and the clocks. */
internal class RingStage(
    val mid: () -> Float, val horizon: () -> Float,
    /** The entrance, 0..1. */ val enter: () -> Float,
    /** Seconds alive (below 0: still). */ val time: () -> Float,
    /** How loud the voice is, 0..1. */ val voice: () -> Float,
)

@Composable
internal fun RingBackdropLayer(look: RingBackdrop, prayer: Prayer?, stage: RingStage, english: String?) {
    when (look) {
        RingBackdrop.GEOMETRY -> Geometry(stage)
        RingBackdrop.CALL -> Call(prayer, stage)
        RingBackdrop.CALLIGRAPHY -> Calligraphy(prayer, stage, english)
    }
}

private val Gold = Color(0xFFF2CF86)
private val GoldDeep = Color(0xFFD9A54E)

private fun ease(x: Float): Float { val y = 1f - x.coerceIn(0f, 1f); return 1f - y * y * y }

// ---------------------------------------------------------------- A · Sacred geometry

/** A line of the rosette and when it is drawn (0..1 of its drawing). */
private class Seg(val a: Offset, val b: Offset, val at: Float)

/**
 * The eight-fold rosette, in units of its innermost radius, ring by ring outward: the eight-pointed star of two squares
 * (khatam), then the star {8/3}, each within its circle, turned half a step ring by ring, as in a girih medallion.
 */
private val Rosette: List<Seg> = run {
    val out = ArrayList<Seg>()
    fun pt(r: Float, deg: Float) = Offset(r * cos(deg * PI.toFloat() / 180f), r * sin(deg * PI.toFloat() / 180f))
    val radii = floatArrayOf(4.2f, 5.6f, 7.4f, 9.6f, 12.2f)
    for ((k, r) in radii.withIndex()) {
        val turn = if (k % 2 == 0) 22.5f else 0f
        val at0 = k / radii.size.toFloat()
        val span = 1f / radii.size
        val step = if (k % 2 == 0) 2 else 3
        // The star, point by point.
        for (i in 0 until 8) out += Seg(pt(r, turn + i * 45f), pt(r, turn + (i + step) * 45f), at0 + span * 0.55f * i / 8f)
        // Its circle, drawn round in 64 short lines.
        for (i in 0 until 64) out += Seg(pt(r, i * 5.625f), pt(r, (i + 1) * 5.625f), at0 + span * (0.2f + 0.8f * i / 64f))
    }
    out
}

/** Fixed motes: x, y (parts of the screen), size, pace. */
private val MoteSeeds: List<FloatArray> = run {
    var seed = 0x3C6EF372L
    fun next(): Float { seed = seed * 6364136223846793005L + 1442695040888963407L; return ((seed ushr 33) and 0xFFFFFF).toFloat() / 0xFFFFFF }
    List(46) { floatArrayOf(next(), next(), 0.6f + 1.8f * next() * next(), 0.4f + next()) }
}

@Composable
private fun Geometry(stage: RingStage) {
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val bg = Brush.verticalGradient(0f to Color(0xFF050914), 0.45f to Color(0xFF0E1440), 1f to Color(0xFF1A1452))
            val c = Offset(size.width / 2f, size.height * stage.mid())
            val pool = Brush.radialGradient(0f to Color(0xFF2B2A7A).copy(alpha = 0.55f), 1f to Color.Transparent, center = c, radius = size.width * 0.9f)
            onDrawBehind { drawRect(bg); drawRect(pool) }
        })
        // The rosette's glow: the same lines, wide and faint, as bright as the voice is loud.
        val draw: androidx.compose.ui.graphics.drawscope.DrawScope.(Float, Float, Color) -> Unit = { progress, width, color ->
            val c = Offset(size.width / 2f, size.height * stage.mid())
            val unit = size.width * 0.052f
            for (s in Rosette) {
                val f = ((progress - s.at) / 0.10f).coerceIn(0f, 1f)
                if (f <= 0f) continue
                val a = c + s.a * unit; val b = c + s.b * unit
                val fade = (1f - (s.a.getDistance() / 16f)).coerceIn(0.3f, 1f)
                drawLine(color.copy(alpha = color.alpha * fade), a, a + (b - a) * f, width.dp.toPx(), StrokeCap.Round)
            }
        }
        fun Modifier.turning() = graphicsLayer {
            val t = stage.time()
            val k = if (t < 0f) 1f else 1f + 0.018f * sin(2f * PI.toFloat() * t / 6f)
            scaleX = k; scaleY = k
            rotationZ = if (t < 0f) 0f else t * 1.2f
            transformOrigin = TransformOrigin(0.5f, stage.mid())
        }
        Canvas(Modifier.fillMaxSize().turning().graphicsLayer { alpha = 0.25f + 0.75f * stage.voice() }) {
            draw(ease((stage.enter() / 0.85f).coerceIn(0f, 1f)), 5f, GoldDeep.copy(alpha = 0.16f))
        }
        Canvas(Modifier.fillMaxSize().turning()) {
            draw(ease((stage.enter() / 0.85f).coerceIn(0f, 1f)), 0.9f, Gold.copy(alpha = 0.62f))
        }
        Motes(stage, rise = 0.004f)
    }
}

/** Motes of gold drifting ([rise]: how far up a second, as a part of the height). */
@Composable
private fun Motes(stage: RingStage, rise: Float, color: Color = Gold) {
    Canvas(Modifier.fillMaxSize()) {
        val t = stage.time().coerceAtLeast(0f)
        val e = stage.enter()
        for ((i, m) in MoteSeeds.withIndex()) {
            val y = ((m[1] - t * rise * m[3]) % 1f + 1f) % 1f
            val x = m[0] + 0.012f * sin(t * 0.4f * m[3] + i)
            val tw = 0.55f + 0.45f * sin(t * (0.8f + m[3]) + i * 1.7f)
            val a = (0.55f * tw * e).coerceIn(0f, 1f) * (0.4f + 0.6f * stage.voice())
            drawCircle(color.copy(alpha = a), m[2] * density, Offset(x * size.width, y * size.height))
        }
    }
}

// ---------------------------------------------------------------- B · The call spreading

/** The prayer's own colours: top, middle, foot, light. */
private fun palette(p: Prayer?): List<Color> = when (p) {
    Prayer.FAJR -> listOf(Color(0xFF0D1633), Color(0xFF3A3466), Color(0xFFB87A8C), Color(0xFFFFD6C8))
    Prayer.SHURUQ -> listOf(Color(0xFF16305C), Color(0xFF5A6E9E), Color(0xFFE8A97A), Color(0xFFFFE2B8))
    Prayer.DHUHR -> listOf(Color(0xFF123A6B), Color(0xFF2F6AA0), Color(0xFFD8B46A), Color(0xFFFFF0C2))
    Prayer.ASR -> listOf(Color(0xFF1C2E52), Color(0xFF6B5A6E), Color(0xFFD89048), Color(0xFFFFD596))
    Prayer.MAGHRIB -> listOf(Color(0xFF1A1238), Color(0xFF5A2058), Color(0xFFC0463E), Color(0xFFFFB27A))
    Prayer.ISHA -> listOf(Color(0xFF03060F), Color(0xFF0B1433), Color(0xFF1E2B5C), Color(0xFFC8D4FF))
    null -> listOf(Color(0xFF0B1433), Color(0xFF1E2B5C), Color(0xFF3A4A80), Color(0xFFFFE2B8))
}

@Composable
private fun Call(prayer: Prayer?, stage: RingStage) {
    val pal = remember(prayer) { palette(prayer) }
    val light = pal[3]
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val bg = Brush.verticalGradient(0f to pal[0], 0.55f to pal[1], 1f to pal[2])
            onDrawBehind { drawRect(bg) }
        })
        // The point of light behind the name.
        Spacer(Modifier.fillMaxSize().graphicsLayer {
            alpha = ease(stage.enter() / 0.4f) * (0.55f + 0.45f * stage.voice())
            val k = 0.9f + 0.2f * stage.voice()
            scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0.5f, stage.mid())
        }.drawWithCache {
            val c = Offset(size.width / 2f, size.height * stage.mid())
            val r = size.width * 0.55f
            val glow = Brush.radialGradient(0f to light.copy(alpha = 0.55f), 0.18f to light.copy(alpha = 0.22f), 1f to Color.Transparent, center = c, radius = r)
            onDrawBehind { drawCircle(glow, r, c) }
        })
        // The rings: each one circle, drawn once; its layer grows and fades. Six, a second and a bit apart.
        val n = 6
        val period = 7.5f
        for (k in 0 until n) Canvas(Modifier.fillMaxSize().graphicsLayer {
            val t = stage.time()
            val p = if (t < 0f) (k + 0.5f) / n else ((t / period + k / n.toFloat()) % 1f)
            val s = 0.05f + 2.2f * p
            scaleX = s; scaleY = s; transformOrigin = TransformOrigin(0.5f, stage.mid())
            alpha = ease(stage.enter() / 0.6f) * (1f - p).let { it * it } * (0.25f + 0.75f * stage.voice()) * (if (t < 0f) 0.6f else 1f)
        }) {
            val c = Offset(size.width / 2f, size.height * stage.mid())
            drawCircle(light.copy(alpha = 0.55f), size.width * 0.5f, c, style = Stroke(2.5.dp.toPx() / 1f))
        }
        // The dotted arc of the horizon, catching the rings as they pass.
        Canvas(Modifier.fillMaxSize()) {
            val t = stage.time()
            val c = Offset(size.width / 2f, size.height * stage.mid())
            val big = size.width * 1.6f
            val earth = Offset(size.width / 2f, size.height * stage.horizon() + big)
            val e = ease((stage.enter() - 0.2f) / 0.6f)
            for (row in 0 until 3) {
                val rr = big - row * 16.dp.toPx()
                val count = 70 - row * 12
                for (i in 0..count) {
                    val ang = (-PI / 2 + (i / count.toFloat() - 0.5f) * 1.25f).toFloat()
                    val pnt = Offset(earth.x + rr * cos(ang), earth.y + rr * sin(ang))
                    if (pnt.y > size.height) continue
                    val d = (pnt - c).getDistance() / (size.width * 0.5f)
                    var lit = 0f
                    if (t >= 0f) for (k in 0 until n) {
                        val p = (t / period + k / n.toFloat()) % 1f
                        val ring = 0.05f + 2.2f * p
                        lit += (1f - kotlin.math.abs(d - ring) / 0.12f).coerceAtLeast(0f) * (1f - p)
                    }
                    val a = e * (0.18f + 0.7f * lit.coerceAtMost(1f) * (0.3f + 0.7f * stage.voice())) * (1f - row * 0.28f)
                    drawCircle(lerp(Color.White, light, 0.5f).copy(alpha = a.coerceIn(0f, 1f)), (1.1f + 0.9f * lit.coerceAtMost(1f)) * density, pnt)
                }
            }
        }
    }
}

// ---------------------------------------------------------------- C · Light and calligraphy

@Composable
private fun Calligraphy(prayer: Prayer?, stage: RingStage, english: String?) {
    val measurer = rememberTextMeasurer()
    val name = prayer?.ar ?: "الأذان"
    Box(Modifier.fillMaxSize()) {
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val bg = Brush.verticalGradient(0f to Color(0xFF07080F), 0.5f to Color(0xFF181226), 1f to Color(0xFF2A1A18))
            onDrawBehind { drawRect(bg) }
        })
        // The beam: a broad soft band of warm light that sweeps in from the upper side and settles, falling across.
        Spacer(Modifier.fillMaxSize().graphicsLayer {
            val e = ease(stage.enter() / 0.7f)
            val t = stage.time()
            alpha = e * (0.75f + 0.25f * stage.voice()) * (if (t < 0f) 1f else 0.9f + 0.1f * sin(t * 0.5f))
            rotationZ = -24f + 10f * (1f - e)
            translationX = -size.width * 0.9f * (1f - e)
            transformOrigin = TransformOrigin(0.5f, 0f)
        }.drawWithCache {
            val w = size.width
            val beam = Brush.horizontalGradient(0f to Color.Transparent, 0.38f to Color(0xFFFFD9A0).copy(alpha = 0.10f), 0.5f to Color(0xFFFFE2B0).copy(alpha = 0.22f),
                0.62f to Color(0xFFFFD9A0).copy(alpha = 0.10f), 1f to Color.Transparent, startX = w * 0.15f, endX = w * 0.85f)
            onDrawBehind { drawRect(beam, topLeft = Offset(0f, -size.height * 0.2f), size = androidx.compose.ui.geometry.Size(w, size.height * 1.6f)) }
        })
        // The name, written in light, right to left.
        Canvas(Modifier.fillMaxSize()) {
            val style = TextStyle(fontFamily = Kufi, fontSize = 96.sp, color = Gold, textAlign = TextAlign.Center,
                shadow = Shadow(GoldDeep.copy(alpha = 0.85f), Offset.Zero, 28f))
            val text = measurer.measure(name, style)
            val cx = size.width / 2f
            val top = size.height * (stage.mid() + (stage.horizon() - stage.mid()) * 0.52f) - text.size.height / 2f
            val left = cx - text.size.width / 2f
            val p = ease(((stage.enter() - 0.15f) / 0.75f).coerceIn(0f, 1f))
            // Its right end first: the clip opens leftward.
            val edge = left + text.size.width * (1f - p)
            val breathe = 0.75f + 0.25f * stage.voice()
            clipRect(left = edge, top = 0f, right = size.width, bottom = size.height) {
                drawText(text, topLeft = Offset(left, top), alpha = breathe)
            }
            // The pen's light at the writing edge.
            if (p in 0.01f..0.99f) {
                val pen = Offset(edge, top + text.size.height * 0.55f)
                drawCircle(Brush.radialGradient(0f to Color(0xFFFFF2D0).copy(alpha = 0.9f), 1f to Color.Transparent, center = pen, radius = 26.dp.toPx()), 26.dp.toPx(), pen, blendMode = BlendMode.Plus)
            }
            if (english != null) {
                val en = measurer.measure(english.uppercase(), TextStyle(fontSize = 15.sp, letterSpacing = 6.sp, color = Gold.copy(alpha = 0.8f)))
                drawText(en, topLeft = Offset(cx - en.size.width / 2f, top + text.size.height + 4.dp.toPx()), alpha = ease((stage.enter() - 0.7f) / 0.3f))
            }
        }
        RisingMotes(stage)
    }
}

/** Motes of light rising slowly. */
@Composable
private fun RisingMotes(stage: RingStage) = Motes(stage, rise = 0.018f, color = Color(0xFFFFE6B8))

