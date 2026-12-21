package com.noor.app.adhan

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.unit.dp
import com.noor.app.ui.theme.Sky
import com.noor.prayer.astro.MoonState
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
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
 * measures it at every height of the Sun); the controls stand on the Earth, which is dark at every hour (by day it takes
 * a little of the sky's blue, 0.35).
 *
 * (0.35, the owner: "each alarm and adhan screen matches the time of day") Each prayer's own light, all of it from the
 * moment itself, nothing set by the prayer's name: Fajr is the true dawn, al-fajr al-sadiq, a thin white light lying
 * along the whole horizon under a sky still full of night ([dawn]); Dhuhr the high, clear day; Asr the afternoon's
 * warmer, lower light, by how far the afternoon has gone from noon to sunset ([of]'s `afternoon`), not by the Sun's
 * height alone (which at Asr is still high in summer); Maghrib the Sun on the edge; Isha the night with its stars and,
 * where it is up, the Moon in its real phase ([moon]). An alarm gets the light of its own moment the same way.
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
    /** (0.35) The true dawn's white band along the horizon, 0..1 (only in the morning, from the Sun 19.5 degrees down). */
    val dawn: Float = 0f,
    /** (0.35) The Moon, where it is above the horizon. */
    val moon: RingMoon? = null,
    /** (0.37) The morning's sky (the Sun rising), not the evening's: the low Sun comes up into its place as the screen opens, or down. */
    val rising: Boolean = true,
    /** (16 December 2026) The scene's own sky of this moment, under a scene ([RingBase]); null where it is not known. */
    val base: RingBase? = null,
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

        private val LateLow = Color(0xFFF1C995)
        private val LateGlow = Color(0xFFFFD7A0)
        private val DawnWhite = Color(0xFFE9EFFF)

        private fun smooth(a: Double, b: Double, x: Double): Double { val t = ((x - a) / (b - a)).coerceIn(0.0, 1.0); return t * t * (3 - 2 * t) }

        /** (0.35) The true dawn's band at the Sun's height [elevationDeg] in the morning: it rises from 20.5 degrees down to its fullest at 18 (Fajr by the usual angles), and is lost in the day's own light by 3 degrees down. */
        fun dawnBand(elevationDeg: Double, evening: Boolean): Float =
            if (evening) 0f else (smooth(-20.5, -18.0, elevationDeg) * (1.0 - smooth(-9.0, -3.0, elevationDeg))).toFloat()

        /** (0.35) The afternoon's late light: by how far it has gone from noon to sunset ([afternoon] 0..1), less as the Sun nears the edge, where sunset's own colours take over. */
        fun lateLight(elevationDeg: Double, evening: Boolean, afternoon: Float): Float =
            if (!evening || afternoon < 0f || elevationDeg <= 0.0) 0f
            else (smooth(0.2, 0.8, afternoon.toDouble()) * smooth(1.0, 9.0, elevationDeg)).toFloat()

        /**
         * The sky for the Sun at [elevationDeg] at the user's place ([evening]: after noon); [afternoon]: how far the
         * afternoon has gone, 0 at noon to 1 at sunset (below 0: not known, or the morning); [moon]: the Moon, if it is up.
         */
        fun of(elevationDeg: Double, evening: Boolean, afternoon: Float = -1f, moon: RingMoon? = null): RingSky {
            val s = Sky.colors(elevationDeg, evening)
            val band = dawnBand(elevationDeg, evening)
            val warm = lateLight(elevationDeg, evening, afternoon)
            val twilight = (1.0 - kotlin.math.abs(elevationDeg + 1.5) / 10.5).coerceIn(0.0, 1.0).toFloat()
            val day = ((elevationDeg - 2.0) / 14.0).coerceIn(0.0, 1.0).toFloat()
            // The first light of the true dawn lies along the horizon from the hour of Fajr (the Sun some 18 degrees
            // under it); in the evening that light is gone by Isha. The app's palette is the same for both at that depth,
            // so the morning's edge is given a little of it here.
            val dawn = if (evening) 0f else ((elevationDeg + 20.5) / 3.5).coerceIn(0.0, 1.0).toFloat() * (1f - twilight)
            // (The late light lies low: the sky over the edge and the light on it warm; the high sky stays blue.)
            val low = Sky.mix(Sky.mix(s.horizon, s.mid, 0.30f * day), LateLow, 0.42f * warm)
            val mid = readable(Sky.mix(Sky.mix(s.mid, LateLow, 0.10f * warm), Ink, 0.10f + 0.20f * day), 5.0)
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
                glow = Sky.mix(Sky.mix(Sky.mix(s.horizon, FirstLight, 0.45f * dawn), Color.White, 0.30f + 0.12f * twilight), LateGlow, 0.60f * warm)
                    .copy(alpha = 0.20f + 0.46f * twilight + 0.12f * day + 0.16f * dawn + 0.14f * warm),
                rim = Sky.mix(Sky.mix(Sky.mix(s.horizon, FirstLight, 0.40f * s.night), Color.White, 0.45f + 0.30f * twilight), LateGlow, 0.45f * warm),
                // (0.35) By day the Earth takes a little of the sky's blue; it stays dark enough for everything on it.
                earthTop = Sky.mix(Sky.mix(s.horizon, s.mid, 0.5f), Ink, 0.80f - 0.20f * day),
                earthFoot = Sky.mix(s.mid, Ink, 0.92f - 0.12f * day),
                night = s.night,
                sunDeg = elevationDeg.toFloat(), sunAlpha = sun,
                dawn = band, moon = moon, rising = !evening,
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

/**
 * The sky and its stars, down to the Earth's edge whose highest point is at [limbY]. Never mirrored: it is the sky.
 * (0.37) [stars] false: the stars are drawn apart ([drawRingStars]), where they come out one by one and twinkle.
 */
internal fun DrawScope.drawRingSky(sky: RingSky, limbY: Float, moonLit: Path? = null, stars: Boolean = true) {
    drawRect(Brush.verticalGradient(sky.stops, startY = 0f, endY = limbY))
    if (stars) drawRingStars(sky, limbY, -1f, 1f)
    sky.moon?.let { drawRingMoon(it, sky, limbY, moonLit) }
    if (sky.dawn > 0f) {
        // The true dawn: a thin white light lying along the whole of the horizon, following its curve, brightest on the
        // edge and gone a little way up (the Earth, drawn over it, takes its lower half).
        val r = size.width * RingSky.EARTH_R
        val reach = limbY * 0.085f
        val f0 = r / (r + reach)
        val a = sky.dawn
        drawCircle(Brush.radialGradient(0f to Color.Transparent, f0 * 0.999f to Color.Transparent, f0 to DawnBand.copy(alpha = 0.62f * a),
            f0 + (1f - f0) * 0.22f to DawnBand.copy(alpha = 0.30f * a), f0 + (1f - f0) * 0.55f to DawnBand.copy(alpha = 0.09f * a), 1f to Color.Transparent,
            center = Offset(size.width / 2f, limbY + r), radius = r + reach), r + reach, Offset(size.width / 2f, limbY + r))
    }
}

/**
 * (0.37) The stars at [t] seconds (below 0: still, each at its own brightness), [appear] of the way through the screen's
 * entrance (0..1): each comes out at its own moment, the brightest first, as they do at dusk; then each twinkles a little
 * in its own time, never off. Not where the Moon's disc is.
 */
internal fun DrawScope.drawRingStars(sky: RingSky, limbY: Float, t: Float, appear: Float) {
    if (sky.night <= 0.05f) return
    val moon = sky.moon?.let { Offset(it.x * size.width, it.y * limbY) }
    val clear = RingMoon.RADIUS.toPx() * 1.6f
    for ((i, star) in RingStars.withIndex()) {
        val (x, y, b) = star
        // (Fewer and fainter towards the edge, where the air is thick; at dawn the stars low in the sky go first.)
        var a = sky.night * b * (1f - y * y) * (1f - sky.dawn * ((y - 0.40f) / 0.50f).coerceIn(0f, 1f))
        if (appear < 1f) {
            val at = 0.02f + 0.60f * (1f - b) * StarSeeds[i].first
            a *= ((appear - at) / 0.14f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        }
        if (t >= 0f) {
            val (s1, s2) = StarSeeds[i]
            a *= 0.72f + 0.28f * (0.5f + 0.5f * kotlin.math.sin(t * (0.55f + 1.6f * s1) + 6.2832f * s2))
        }
        if (a <= 0.004f) continue
        val c = Offset(x * size.width, y * limbY * 0.96f)
        if (moon != null && (c - moon).getDistance() < clear) continue
        drawCircle(Color.White.copy(alpha = a.coerceIn(0f, 1f)), radius = (0.5f + 1.1f * b) * density, center = c)
    }
}

/** (0.37) Each star's own moment to come out and its own twinkle (pace, phase): fixed, as the stars are. */
private val StarSeeds: List<Pair<Float, Float>> = run {
    var seed = 0x2F6E2B1L
    fun next(): Float { seed = (seed * 6364136223846793005L + 1442695040888963407L); return ((seed ushr 33) and 0xFFFFFF).toFloat() / 0xFFFFFF }
    List(RingStars.size) { next() to next() }
}

private val DawnBand = Color(0xFFE6EEFF)
private val MoonLight = Color(0xFFF6F1E2)
private val MoonHalo = Color(0xFFBFD0F5)

/**
 * (0.35) Where the Moon is drawn and how it is lit. It is drawn on its own side of the sky (the side its direction is on,
 * looking towards the Sun's noon), at its height (the edge 0 degrees, the top of the sky 90), never across the words in
 * the middle; at its true phase ([lit], the lit part of its disc) turned as it is seen ([limbDeg]: the direction of its
 * lit side from straight up, counter-clockwise, `MoonState.brightLimb`). Not to scale: a little larger than life.
 */
@androidx.compose.runtime.Immutable
internal data class RingMoon(val x: Float, val y: Float, val lit: Float, val limbDeg: Float, val alpha: Float) {
    companion object {
        /** The Moon of [m] seen from a place at [latitude]; null when it is not up. */
        fun of(m: MoonState, latitude: Double): RingMoon? {
            if (!m.up) return null
            val facing = if (latitude >= 0.0) 180.0 else 0.0
            val dx = sin(Math.toRadians(m.azimuth - facing)).toFloat()
            val side = if (dx < 0f) -1f else 1f
            val alt = m.apparentAltitude.coerceIn(0.0, 90.0).toFloat()
            return RingMoon(0.5f + side * (0.33f + 0.09f * abs(dx)), 0.92f - 0.78f * alt / 90f, m.illuminated.toFloat().coerceIn(0f, 1f), m.brightLimb.toFloat(),
                ((m.apparentAltitude + 1.0) / 4.0).coerceIn(0.0, 1.0).toFloat())
        }
        /** Its radius on the screen. */
        val RADIUS = 11.dp
    }
}

/** (0.35) The lit part of the Moon's disc, as a shape round (0, 0) of radius [r] (from [RingMoon.lit] and [RingMoon.limbDeg]). */
internal fun moonLitPath(m: RingMoon, r: Float): Path {
    // In a frame where the lit side faces +x: its rim from the bottom round to the top, then the line between day and
    // night back down (an ellipse: on the lit side for a crescent, on the dark side past the half).
    val t = Math.toRadians(m.limbDeg.toDouble())
    val turn = atan2(-cos(t), -sin(t))
    val e = (2f * m.lit - 1f) * r
    val path = Path()
    val n = 36
    for (i in 0..n) {
        val a = -PI_HALF + Math.PI * i / n
        val px = r * cos(a); val py = r * sin(a)
        path.rot(px, py, turn, i == 0)
    }
    for (i in 0..n) {
        val a = PI_HALF - Math.PI * i / n
        path.rot(-e * cos(a), r * sin(a), turn, false)
    }
    path.close()
    return path
}

private const val PI_HALF = Math.PI / 2
private fun Path.rot(x: Double, y: Double, turn: Double, first: Boolean) {
    val c = cos(turn); val s = sin(turn)
    val rx = (x * c - y * s).toFloat(); val ry = (x * s + y * c).toFloat()
    if (first) moveTo(rx, ry) else lineTo(rx, ry)
}

private fun DrawScope.drawRingMoon(m: RingMoon, sky: RingSky, limbY: Float, lit: Path?) {
    val r = RingMoon.RADIUS.toPx()
    val c = Offset(m.x * size.width, m.y * limbY)
    // (Seen best at night; by day a pale Moon in the blue, as it is.)
    val a = m.alpha * (0.50f + 0.50f * sky.night)
    if (a <= 0f) return
    drawCircle(Brush.radialGradient(0f to MoonHalo.copy(alpha = 0.26f * a * (0.3f + 0.7f * m.lit)), 0.35f to MoonHalo.copy(alpha = 0.08f * a * (0.3f + 0.7f * m.lit)), 1f to Color.Transparent,
        center = c, radius = r * 6f), r * 6f, c)
    // Its disc hides the stars behind it; its dark part shows faintly (the Earth's light on it). By day there are no stars
    // to hide and its dark part is the sky's own blue: only the lit part is drawn.
    if (sky.night > 0f) drawCircle(sky.skyAt(m.y), r, c, alpha = a * sky.night)
    drawCircle(MoonHalo, r, c, alpha = 0.10f * a * sky.night)
    val path = lit ?: moonLitPath(m, r)
    translate(c.x, c.y) { drawPath(path, MoonLight, alpha = a) }
}

/** The light over the Earth's edge (drawn on a layer of its own, so its breathing costs the phone no drawing). */
internal fun DrawScope.drawRingGlow(sky: RingSky, limbY: Float) {
    val reach = limbY * RingSky.GLOW_REACH
    val centre = Offset(size.width / 2f, limbY + reach * RingSky.GLOW_DROP)
    scale(RingSky.GLOW_WIDE, 1f, centre) { drawCircle(RingSky.glowBrush(sky.glow, centre, reach), reach, centre) }
}

/** (0.35) The Earth's round, for cutting away what lies behind it. */
internal fun earthPath(width: Float, limbY: Float): Path {
    val r = width * RingSky.EARTH_R
    return Path().apply { addOval(Rect(Offset(width / 2f, limbY + r), r)) }
}

/**
 * The Sun itself, low over the edge at sunrise and sunset, its lower part behind the Earth ([earth], cut away), as it
 * is. (0.35) Drawn over the Adhan's line on the edge: the line passes behind the Sun, not across it.
 */
internal fun DrawScope.drawRingSun(sky: RingSky, limbY: Float, earth: Path) {
    if (sky.sunAlpha <= 0f) return
    val c = Offset(size.width / 2f, limbY * (1f - sky.sunDeg / RingSky.SUN_SPAN))
    val r = 15.dp.toPx()
    val halo = limbY * RingSky.SUN_HALO
    clipPath(earth, ClipOp.Difference) {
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
internal fun DrawScope.drawRingArc(progress: Float, limbY: Float, alpha: Float = 1f, rim: Color? = null, sun: Float = 0f) {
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
    // (0.35: no wider line of light under it any more: over a bright edge it read as a dark seam. With the Sun on the
    // edge the line takes some of the edge's own light, and passes behind the Sun.)
    val ink = if (rim != null && sun > 0f) Sky.mix(Sky.GoldOnSky, rim, 0.5f * sun) else Sky.GoldOnSky
    drawArc(ink.copy(alpha = alpha), 270f - sweep / 2f, sweep, false, topLeft, box, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
}

/**
 * One ring of light on the Earth's edge, from side to side (an alarm's in gold; 0.37, the Adhan's in the light of the hour
 * [color], [width] dp); its layer makes it rise and fade. A plain colour.
 */
internal fun DrawScope.drawRingRipple(limbY: Float, color: Color = Sky.GoldOnSky, width: Float = 1.75f) {
    val r = size.width * RingSky.EARTH_R
    val half = Math.toDegrees(asin(0.5 / RingSky.EARTH_R)).toFloat() * 1.05f
    drawArc(color, 270f - half, half * 2f, false, Offset(size.width / 2f - r, limbY), Size(r * 2f, r * 2f), style = Stroke(width.dp.toPx()))
}

/** How far the Earth's edge has dropped at the sides of a screen [width] wide. */
internal fun limbDrop(width: Float): Float { val r = width * RingSky.EARTH_R; return r - sqrt(r * r - width * width / 4f) }
