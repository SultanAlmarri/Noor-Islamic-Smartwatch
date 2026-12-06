package com.noor.app.adhan

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.dp
import com.noor.app.ui.theme.Sky
import kotlin.math.asin
import kotlin.math.sqrt

/**
 * The picture of the ringing screen (0.33): Minhad's own mark come alive. The mark is "the crescent and its star over
 * the Earth's edge at first light" (tools/brand/logo.py); here the Earth's edge lies across the lower part of the
 * screen under the sky of the very moment the alert sounds, in the app's sky colours for the Sun's height at the
 * user's place ([Sky.colors]): the first light of Fajr, the blue of Dhuhr, Maghrib's embers, Isha's stars. What
 * sounds is seen in it: the light over the edge breathes with the sound, and a line of gold runs out along the edge
 * from its middle as the Adhan goes on.
 *
 * Drawn with a handful of fills (gradients on fills only: a gradient on a stroke has killed an emulator's graphics,
 * 0.18), no picture to read and no GPU program to build: it is there in the first frame on any phone and cannot fail.
 * Nature only (rule 10).
 *
 * The upper sky is deepened by day just enough for white text ([at] is what the text stands on; `RingContrastTest`
 * measures it at every height of the Sun); the controls stand on the Earth, which is dark at every hour.
 */
@Immutable
internal data class RingSky(
    /** The sky at the top of the screen, in its middle, and at the Earth's edge. */
    val top: Color, val mid: Color, val low: Color,
    /** The sky itself, from the top of the screen to the Earth's edge in [STEPS] even steps: a smooth run between the three, with no line where one gives way to the next. */
    val stops: List<Color>,
    /** The light over the Earth's edge, with its full strength as its alpha. */
    val glow: Color,
    /** The lit edge itself. */
    val rim: Color,
    /** The Earth, from its edge to the foot of the screen. */
    val earthTop: Color, val earthFoot: Color,
    /** 0 by day .. 1 in full night: how many stars there are. */
    val night: Float,
    /** The Sun's height in degrees while its disc is in the picture (low over the edge), and how strongly (0 = not drawn). */
    val sunDeg: Float, val sunAlpha: Float,
) {
    /** The sky's own colour at [f] of the way from the top of the screen (0) to the Earth's edge (1). */
    fun skyAt(f: Float): Color {
        val x = f.coerceIn(0f, 1f) * STEPS
        val i = x.toInt().coerceAtMost(STEPS - 1)
        return Sky.mix(stops[i], stops[i + 1], x - i)
    }

    /** What text stands on at [f], up the middle of the screen where the light is strongest: the sky with the glow over it. */
    fun at(f: Float): Color {
        // (The glow's centre is GLOW_DROP of its reach under the edge; its reach is GLOW_REACH of the sky's height.)
        val r = (1f - f) / GLOW_REACH + GLOW_DROP
        val lit = glow.copy(alpha = glow.alpha * glowFall(r)).compositeOver(skyAt(f))
        if (sunAlpha <= 0f) return lit
        // (The low Sun's own light, round where it stands over the edge.)
        val d = kotlin.math.abs(f - (1f - sunDeg / SUN_SPAN)) / SUN_HALO
        return Sky.SunGlow.copy(alpha = sunAlpha * sunFall(d)).compositeOver(lit)
    }

    companion object {
        const val STEPS = 16
        /** The Earth's radius, in screen widths (the icon's is 150 on a field of 108). */
        const val EARTH_R = 1.5f
        /** How high the glow reaches, as a part of the sky's height; how far under the edge its centre is, as a part of that. */
        const val GLOW_REACH = 0.40f
        const val GLOW_DROP = 0.10f
        /** How much wider than high the glow is: twilight lies along the horizon. */
        const val GLOW_WIDE = 2.1f
        /** The lowest text may stand, as a part of the sky's height: above this the contrast is measured. */
        const val TEXT_FLOOR = 0.72f
        /** The degrees of the Sun's height that the sky's whole height stands for, where the low Sun is drawn; its light's reach, as a part of the sky's height. */
        const val SUN_SPAN = 58f
        const val SUN_HALO = 0.17f
        /** The Sun's light at [d] of its reach from the Sun's middle. */
        fun sunFall(d: Float): Float = when { d <= 0f -> 0.55f; d < 0.35f -> 0.55f - 0.35f * d / 0.35f; d < 1f -> 0.20f * (1f - (d - 0.35f) / 0.65f); else -> 0f }
        private val Ink = Color(0xFF060A13)
        private val FirstLight = Color(0xFFC9D8FF)

        /** [c], deepened until the screen's quiet text reads on it at [min]:1 (the sky is never lightened). */
        private fun readable(c: Color, min: Double): Color {
            var x = c
            repeat(48) { if (Sky.contrast(Sky.OnSkySecondary.compositeOver(x), x) >= min) return x; x = Sky.mix(x, Ink, 0.04f) }
            return x
        }
        private val GlowStops = arrayOf(0f to 1f, 0.16f to 0.74f, 0.42f to 0.30f, 0.72f to 0.08f, 1f to 0f)

        /** The glow's strength at [r] of its reach from its centre (1 at the centre, 0 at and past its reach). */
        fun glowFall(r: Float): Float {
            if (r <= 0f) return 1f
            for (i in 1 until GlowStops.size) {
                val (r1, a1) = GlowStops[i]
                if (r <= r1) { val (r0, a0) = GlowStops[i - 1]; return a0 + (a1 - a0) * (r - r0) / (r1 - r0) }
            }
            return 0f
        }

        fun glowBrush(c: Color, centre: Offset, radius: Float): Brush =
            Brush.radialGradient(*GlowStops.map { (r, a) -> r to c.copy(alpha = c.alpha * a) }.toTypedArray(), center = centre, radius = radius)

        /** The sky for the Sun at [elevationDeg] at the user's place ([evening]: after noon). */
        fun of(elevationDeg: Double, evening: Boolean): RingSky {
            val s = Sky.colors(elevationDeg, evening)
            val twilight = (1.0 - kotlin.math.abs(elevationDeg + 1.5) / 10.5).coerceIn(0.0, 1.0).toFloat()
            val day = ((elevationDeg - 2.0) / 14.0).coerceIn(0.0, 1.0).toFloat()
            // The first light of the true dawn lies along the horizon from the hour of Fajr (the Sun some 18 degrees
            // under it); in the evening that light is gone by Isha. The app's palette is the same for both at that depth,
            // so the morning's edge is given a little of it here.
            val dawn = if (evening) 0f else ((elevationDeg + 20.5) / 3.5).coerceIn(0.0, 1.0).toFloat() * (1f - twilight)
            val low = Sky.mix(s.horizon, s.mid, 0.30f * day)
            val mid = readable(Sky.mix(s.mid, Ink, 0.10f + 0.20f * day), 5.0)
            val sun = when {
                elevationDeg < -2.2 || elevationDeg > 11.0 -> 0f
                elevationDeg > 7.0 -> ((11.0 - elevationDeg) / 4.0).toFloat()
                else -> 1f
            }
            val top = readable(Sky.mix(s.zenith, Ink, 0.14f + 0.22f * day), 5.0)
            // (The upper sky eases from the top's colour into the middle's; the horizon's colour comes in below, slowly at
            // first: the higher [power], the lower it stays.)
            fun sky(power: Float) = RingSky(
                top = top, mid = mid, low = low,
                stops = List(STEPS + 1) { i ->
                    val f = i / STEPS.toFloat()
                    val a = (f / 0.62f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
                    val b = Math.pow(((f - 0.40f) / 0.60f).coerceIn(0f, 1f).toDouble(), power.toDouble()).toFloat()
                    Sky.mix(Sky.mix(top, mid, a), low, b)
                },
                glow = Sky.mix(Sky.mix(s.horizon, FirstLight, 0.45f * dawn), Color.White, 0.30f + 0.12f * twilight).copy(alpha = 0.20f + 0.46f * twilight + 0.12f * day + 0.16f * dawn),
                rim = Sky.mix(Sky.mix(s.horizon, FirstLight, 0.40f * s.night), Color.White, 0.45f + 0.30f * twilight),
                earthTop = Sky.mix(Sky.mix(s.horizon, s.mid, 0.5f), Ink, 0.80f - 0.06f * day),
                earthFoot = Sky.mix(s.mid, Ink, 0.92f),
                night = s.night,
                sunDeg = elevationDeg.toFloat(), sunAlpha = sun,
            )
            // The horizon's own colour comes up the sky as far as the words allow: where they may still stand
            // ([TEXT_FLOOR]) the quiet text must read with the light over the edge at its strongest.
            var power = 2.2f
            var out = sky(power)
            while (power < 12f && Sky.contrast(Sky.OnSkySecondary.compositeOver(out.at(TEXT_FLOOR)), out.at(TEXT_FLOOR)) < 4.6) { power += 0.6f; out = sky(power) }
            return out
        }

        /** Before the place is known (it never is unknown when an alert has been planned, but a screen must never fail): the blue hour. */
        val Unknown = of(-6.0, true)
    }
}

/** A fixed scatter of faint stars (x, y as parts of the sky; brightness), the pages' own way of making them ([com.noor.app.ui.theme.SkyBackdrop]). */
private val RingStars: List<Triple<Float, Float, Float>> = run {
    var seed = 0x51A7C0DEL
    fun next(): Float { seed = (seed * 6364136223846793005L + 1442695040888963407L); return ((seed ushr 33) and 0xFFFFFF).toFloat() / 0xFFFFFF }
    List(150) { Triple(next(), next(), 0.20f + 0.75f * next() * next() * next()) }
}

/** The sky and its stars, down to the Earth's edge whose highest point is at [limbY]. Never mirrored: it is the sky. */
internal fun DrawScope.drawRingSky(sky: RingSky, limbY: Float) {
    drawRect(Brush.verticalGradient(sky.stops, startY = 0f, endY = limbY))
    if (sky.night > 0.05f) for ((x, y, b) in RingStars) {
        // (Fewer and fainter towards the edge, where the air is thick.)
        val a = sky.night * b * (1f - y * y)
        drawCircle(Color.White.copy(alpha = a.coerceAtMost(1f)), radius = (0.5f + 1.1f * b) * density, center = Offset(x * size.width, y * limbY * 0.96f))
    }
}

/** The light over the Earth's edge (drawn on a layer of its own, so its breathing costs the phone no drawing). */
internal fun DrawScope.drawRingGlow(sky: RingSky, limbY: Float) {
    val reach = limbY * RingSky.GLOW_REACH
    val centre = Offset(size.width / 2f, limbY + reach * RingSky.GLOW_DROP)
    scale(RingSky.GLOW_WIDE, 1f, centre) { drawCircle(RingSky.glowBrush(sky.glow, centre, reach), reach, centre) }
    if (sky.sunAlpha > 0f) {
        // The Sun itself, low over the edge at sunrise and sunset (its lower part behind the Earth, as it is).
        val c = Offset(size.width / 2f, limbY * (1f - sky.sunDeg / RingSky.SUN_SPAN))
        val r = 15.dp.toPx()
        val halo = limbY * RingSky.SUN_HALO
        drawCircle(Brush.radialGradient(0f to Sky.SunGlow.copy(alpha = RingSky.sunFall(0f) * sky.sunAlpha), 0.35f to Sky.SunGlow.copy(alpha = RingSky.sunFall(0.35f) * sky.sunAlpha), 1f to Color.Transparent,
            center = c, radius = halo), halo, c)
        drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = sky.sunAlpha), 0.7f to Sky.SunCore.copy(alpha = sky.sunAlpha), 1f to Sky.SunGlow.copy(alpha = 0f),
            center = c, radius = r * 1.25f), r * 1.25f, c)
    }
}

/** The Earth under its lit edge. */
internal fun DrawScope.drawRingEarth(sky: RingSky, limbY: Float) {
    val r = size.width * RingSky.EARTH_R
    val c = Offset(size.width / 2f, limbY + r)
    // The air over the edge, then the edge's own light (brightest in the middle, where the Sun is), then the Earth.
    drawCircle(sky.rim.copy(alpha = 0.07f), r + 7.dp.toPx(), c)
    drawCircle(sky.rim.copy(alpha = 0.12f), r + 3.5.dp.toPx(), c)
    drawCircle(Brush.horizontalGradient(0f to sky.rim.copy(alpha = 0.25f), 0.5f to sky.rim.copy(alpha = 0.95f), 1f to sky.rim.copy(alpha = 0.25f)), r + 1.25.dp.toPx(), c)
    drawCircle(Brush.verticalGradient(0f to sky.earthTop, 1f to sky.earthFoot, startY = limbY, endY = limbY + 190.dp.toPx()), r, c)
}

/**
 * The line of light along the Earth's edge: how far the sound has come ([progress] 0..1), growing from the middle to
 * both sides (so it has no reading direction to mirror). The whole of its way is a faint line. Plain colours only.
 */
internal fun DrawScope.drawRingArc(progress: Float, limbY: Float, alpha: Float = 1f) {
    if (progress < 0f || alpha <= 0f) return
    val r = size.width * RingSky.EARTH_R
    val box = Size(r * 2f, r * 2f)
    val topLeft = Offset(size.width / 2f - r, limbY)
    // (The edge leaves the screen at asin(0.5 / EARTH_R) from its top; the line stops short of that.)
    val half = Math.toDegrees(asin(0.5 / RingSky.EARTH_R)).toFloat() * 0.80f
    drawArc(Color.White.copy(alpha = 0.26f * alpha), 270f - half, half * 2f, false, topLeft, box, style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round))
    val p = progress.coerceIn(0f, 1f)
    if (p <= 0f) return
    val sweep = half * 2f * p
    // (A little of its own light round it.)
    drawArc(Sky.GoldOnSky.copy(alpha = 0.12f * alpha), 270f - sweep / 2f, sweep, false, topLeft, box, style = Stroke(7.dp.toPx(), cap = StrokeCap.Round))
    drawArc(Sky.GoldOnSky.copy(alpha = alpha), 270f - sweep / 2f, sweep, false, topLeft, box, style = Stroke(3.dp.toPx(), cap = StrokeCap.Round))
}

/** One ring of light on the Earth's edge, from side to side (an alarm's; its layer makes it rise and fade). A plain colour. */
internal fun DrawScope.drawRingRipple(limbY: Float) {
    val r = size.width * RingSky.EARTH_R
    val half = Math.toDegrees(asin(0.5 / RingSky.EARTH_R)).toFloat() * 1.05f
    drawArc(Sky.GoldOnSky, 270f - half, half * 2f, false, Offset(size.width / 2f - r, limbY), Size(r * 2f, r * 2f), style = Stroke(1.75.dp.toPx()))
}

/** How far the Earth's edge has dropped at the sides of a screen [width] wide. */
internal fun limbDrop(width: Float): Float { val r = width * RingSky.EARTH_R; return r - sqrt(r * r - width * width / 4f) }
