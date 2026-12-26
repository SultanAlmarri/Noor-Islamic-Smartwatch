package com.noor.app.ui.adhan

import android.content.res.Resources
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.testTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.adhan.RingPlace
import com.noor.app.adhan.RingSkyPlan
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.Sky
import com.noor.app.ui.today.Atmosphere
import com.noor.app.ui.today.BrushMemo
import com.noor.app.ui.today.Light
import com.noor.app.ui.today.NightSky
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SimpleLand
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.SunDisc
import com.noor.app.ui.today.SunPaths
import com.noor.app.ui.today.Terrain
import com.noor.app.ui.today.lightAt
import com.noor.app.ui.today.terrainFor
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.geo.dayIn
import java.time.Instant
import java.time.LocalDate
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * (25 December 2026, "make it more alive") An alarm's own sky: the sky over the user's place at the moment it rings, at the head
 * of its card in the list ([AlarmSkyStrip]): night, the first light, the Sun up, noon, the long light, dusk, the stars.
 *
 * It is Minhad's own sky, nothing of a second kind: the air's colours are [Atmosphere]'s (with its limit for white words), the
 * Sun it is lit by stands where the home screen's stands ([SkyLook]), as high over this land as [Climb] says, the stars are the
 * catalogue's at their places over that town at that minute ([NightSky]), the land is the user's scenery as the low graphics draw
 * it ([SimpleLand]). No clouds: no one knows that day's.
 *
 * What it costs: each is worked out off the main thread, once, and kept as one picture. At rest nothing is drawn again.
 */
internal object AlarmSky {
    /**
     * A card of the list ([AlarmSkyStrip]), as high as it was without: its sky goes on this far under the time's own line (dp);
     * under the figures themselves there is air to the horizon and the land's foot.
     */
    const val STRIP_FOOT = 2f
    const val STRIP_BELOW = 11f
    private const val STRIP_LAND = 8f
    fun stripLayout(h: Float, density: Float) = SceneLayout(cloudTop = 0.08f, arcTop = 0.12f, horizon = (h - STRIP_LAND * density) / h, ground = 1f)

    /**
     * How the air's heights fill the window: by day as on the home screen ([SkyView.altitudeAt]). This sky is two thirds as high
     * as the home screen's, and by the same share dawn's and dusk's orange was a hard stripe: with the Sun low, the colours
     * between the glow on the horizon and the violet above (2 to 11 degrees) get about as many dp as they have there, the glow
     * itself no more than its own (measured against the home screen at the same minutes, 25 December 2026).
     */
    fun airAltitude(y: Float, horizonY: Float, elevation: Double): Double {
        val t = ((horizonY - y) / horizonY).toDouble().coerceIn(0.0, 1.0); val low = lowSun(elevation)
        return SkyView.ALT_TOP * (low * (0.32 * t + 0.68 * t * t * t) + (1 - low) * t.pow(1.25))
    }
    /** 1 with the Sun low or down, 0 from 20 degrees up, evenly between. */
    fun lowSun(elevation: Double): Float = 1f - SkyLook.smooth(6f, 20f, elevation.toFloat())
    /** How much greyer the air is made at [share] of the sky's height over the horizon, so the wider colours are not louder too. */
    fun mute(share: Float, elevation: Double): Float = 0.22f * lowSun(elevation) * (1f - SkyLook.smooth(0f, 0.35f, share))

    /** How long a sky takes to come up on its card, and to darken as its alarm is switched off. */
    const val CHANGE_MS = 350

    /** The soft shade under the words, as on the home screen's sky. */
    val WordShade = Shadow(Color(0x59081530), Offset(0f, 1.5f), 10f)

    /**
     * The day over [place] on [date], as the home screen's scene has it; the Sun rises and sets at the user's own Shuruq and
     * Maghrib ([sun]), which stand in the line over it, where they are the Sun's: an authority's few minutes of caution, not a
     * school's Maghrib in the dusk (4 degrees and more under the horizon).
     */
    fun scene(place: RingPlace, date: LocalDate, sun: SunTimes? = null): SkyScene {
        val path = SunPaths.of(date, place.point, place.zone)
        val own = sun?.of(date)
        val events = RingSkyPlan.sunEvents(path, date, place.zone).map { (p, t) ->
            p to ((if (p == Prayer.SHURUQ) own?.first else own?.second)?.takeIf { path.elevationAt(it) in -2.6..-0.2 } ?: t)
        }
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600L), null,
            hijriDay = HijriDate.of(date, place.hijriAdjust).day, southernHemisphere = place.point.latitude < 0,
            terrain = terrainFor(place.scenery), seed = place.landSeed * 1_000_003L + date.toEpochDay(), landSeed = place.landSeed,
            latitude = place.point.latitude, longitude = place.point.longitude)
    }

}

/** The user's own Shuruq and Maghrib, day by day ([WatchConfig.day]): when the Sun over an alarm rises and sets. */
internal data class SunTimes(private val config: WatchConfig) {
    fun of(date: LocalDate): Pair<Instant?, Instant?> = config.day(date).let { it.instant(Prayer.SHURUQ) to it.instant(Prayer.MAGHRIB) }
}

/**
 * How high a disc (the Sun's, the Moon's) stands over the land as it climbs out of it, and the same way down. [hidden]: where
 * its centre is (px) when the land just hides it whole, there where it rises; [top]: where it is at its highest; [r] its radius.
 *
 * (26 December 2026) In a window this low the home screen's even scale put the Sun half into the dunes twelve minutes before
 * Maghrib and under them three minutes before it: drawn ten times its true size, it had some 3 dp for its last 2.5 degrees. So
 * the scale is wide at the land and closer the higher it stands, bent evenly, with no corner: its last edge leaves the skyline
 * at the minute of Maghrib, its first shows at the minute of Shuruq, and twelve minutes from them the whole disc stands clear
 * ([clear] px of sky under it), as the true one does. [first]: what it climbs in those twelve minutes (degrees), [highest]: the
 * most it climbs.
 */
internal class Climb(private val hidden: Float, top: Float, r: Float, clear: Float, first: Double, highest: Double) {
    private val c: Double; private val b: Double
    init {
        val out = 2.0 * r + clear; val all = (hidden - top).toDouble().coerceAtLeast(out); val q = first.coerceIn(0.3, 4.0)
        val k = all * q / (out * highest.coerceAtLeast(q))
        // (A day so low that twelve minutes are a fair part of its climb: straight, at that pace.)
        b = if (k < 0.98) (k * highest - q) / (1 - k) else 1e6
        c = out * (q + b) / q
    }
    /** Where the centre is (px), [up] degrees over where it rose; under it, straight on down. */
    fun y(up: Double): Float = (hidden - if (up > 0) c * up / (up + b) else c / b * up).toFloat()
}

/** A day over a card of the list: its size, the land's shapes. */
private class Stage(val scene: SkyScene, val w: Float, val h: Float, val density: Float) {
    val view = SkyView(scene, w, h, density, AlarmSky.stripLayout(h, density), rtl = false, sunR = SunDisc.LOW_DP * density)
    val land = SimpleLand.build(scene.terrain, scene.landSeed, scene, view.geometry, w, view.horizonY, h, density, rtl = false)
    /** Where the words end (px). */
    val wordsFoot = h - AlarmSky.STRIP_BELOW * density
    /**
     * The window's lower edge: the card itself is the nearest dune. (A melting edge was tried: dark land at night fading into
     * the light theme's white card looked like smoke.)
     */
    val front = nearestDune(w, h, density * 0.38f)

    /**
     * How strongly a star at [x], [y] shines (0..[DIM] steps): the words stand at both ends, so there are a few, faint alike, and
     * none beside a letter.
     */
    fun starStep(x: Float, y: Float): Int =
        if (y > view.horizonY - 4f * density || (y > wordsFoot - 34f * density && (x < 0.44f * w || x > 0.56f * w))) 0 else DIM / 2

    /** The visible skyline at [x]: the land's top, or the water before it. */
    private fun edge(x: Float): Float {
        val y = land.skylineAt(x.coerceIn(0f, w))
        return if (scene.terrain == Terrain.SEA || scene.terrain == Terrain.ARCTIC) minOf(y, view.horizonY) else y
    }
    /** Where the centre of a disc of radius [r] over [x] stands when the land just hides it whole. */
    private fun hidden(x: Float, r: Float): Float {
        var y = -Float.MAX_VALUE; var d = -r
        while (d <= r) { y = maxOf(y, edge(x + d) + kotlin.math.sqrt(r * r - d * d)); d += density }
        return y
    }

    val sunR = SunDisc.LOW_DP * density
    private val rise = scene.events.firstOrNull { it.first == Prayer.SHURUQ }?.let { scene.path.fraction(it.second) }
    private val set = scene.events.firstOrNull { it.first == Prayer.MAGHRIB }?.let { scene.path.fraction(it.second) }
    private val riseEl = rise?.let(scene::elevationAt) ?: set?.let(scene::elevationAt) ?: HORIZON
    private val setEl = set?.let(scene::elevationAt) ?: riseEl
    private fun evening(f: Double): Float = SkyLook.smooth((rise ?: 0.25).toFloat(), (set ?: 0.75).toFloat(), f.toFloat())
    /** How far the Sun is at [f] over where it rises and sets (degrees). */
    private fun sunUp(f: Double): Double { val e = evening(f); return scene.elevationAt(f) - (riseEl * (1 - e) + setEl * e) }
    private val sunClimbs: Pair<Climb, Climb> = run {
        val minutes = 12.0 * 60 / (scene.path.end.epochSecond - scene.path.start.epochSecond)
        fun of(at: Double?, inward: Double, el: Double): Climb? = at?.let {
            Climb(hidden(view.geometry.discX(it, sunR), sunR), view.arcTopY, sunR, CLEAR * density, scene.elevationAt(it + inward) - el, scene.path.maxElevation - el)
        }
        val a = of(rise, minutes, riseEl); val b = of(set, -minutes, setEl)
        val flat = Climb(view.horizonY + sunR, view.arcTopY, sunR, CLEAR * density, 2.4, scene.path.maxElevation - HORIZON)
        (a ?: b ?: flat) to (b ?: a ?: flat)
    }
    /** Where the Sun's centre is drawn at [f] (px). */
    fun sunY(f: Double): Float { val up = sunUp(f); val e = evening(f); return sunClimbs.first.y(up) * (1 - e) + sunClimbs.second.y(up) * e }
    /** The Sun's height for its light at [f] (degrees): the true one, but round Shuruq and Maghrib by their clock, so that the glow goes with the disc. */
    fun lightElevation(f: Double): Double {
        val el = scene.elevationAt(f); val near = 1 - SkyLook.smooth(4f, 14f, kotlin.math.abs(el).toFloat())
        return el + near * (sunUp(f) + HORIZON - el)
    }

    companion object {
        const val DIM = 8
        /** The Sun's height as it rises and sets, its upper edge on the horizon and the air's bending counted (degrees). */
        const val HORIZON = -0.8333
        /** The sky left under a disc twelve minutes after it rose or before it sets (dp). */
        const val CLEAR = 2f
    }
}

/** One moment, worked out whole: everything the frame draws agrees, whatever moment is asked for meanwhile. */
private class Air(
    val picture: ImageBitmap, val light: Light, val stars: List<FloatArray>, val starLight: Float,
    /** Where the Sun stands. */
    val sun: Offset,
) {
    companion object {
        private const val ROWS = 48
        /** The stars' sizes (dp) and strengths, brightest first, and the magnitude each group ends at: what is seen on a card this small. */
        val SIZES = floatArrayOf(2.5f, 1.8f, 1.3f)
        val STRENGTH = floatArrayOf(1f, 0.86f, 0.66f)
        private val TO = floatArrayOf(1.2f, 2.4f, 3.5f)

        /** The air of [stage] at [at] (seconds since 1970). */
        fun of(stage: Stage, at: Double, res: Resources): Air {
            val s = stage.scene; val view = stage.view
            val start = s.path.start.epochSecond.toDouble()
            val f = ((at - start) / (s.path.end.epochSecond - start)).let { it - floor(it) }
            val look = SkyLook.at(s, view, f)
            val el = stage.lightElevation(f)
            val sun = Offset(look.sunDiscX(stage.sunR), stage.sunY(f))
            val lut = IntArray(Atmosphere.NX * Atmosphere.NY)
            // (The glow where the Sun is drawn, by this window's own map; under the horizon at its true depth: SkyLook.at.)
            val drawn = Math.toRadians(AlarmSky.airAltitude(sun.y, view.horizonY, el) + minOf(el, 0.0))
            Atmosphere.frame(el, look.sunAzimuth.toDouble(), drawn, view.fov, NO_LIMIT, lut)
            val px = IntArray(Atmosphere.NX * ROWS)
            for (r in 0 until ROWS) {
                val v = Atmosphere.rowOf(AlarmSky.airAltitude((r + 0.5f) / ROWS * view.horizonY, view.horizonY, el))
                val grey = AlarmSky.mute(1f - (r + 0.5f) / ROWS, el)
                for (i in 0 until Atmosphere.NX) px[r * Atmosphere.NX + i] = greyer(Atmosphere.sample(lut, i / (Atmosphere.NX - 1.0), v), grey)
            }
            quieten(px, stage)
            fun mean(row: Int): Color {
                var a = 0; var b = 0; var c = 0
                for (i in 0 until Atmosphere.NX) { val p = px[row * Atmosphere.NX + i]; a += p shr 16 and 255; b += p shr 8 and 255; c += p and 255 }
                val n = Atmosphere.NX * 255f
                return Color(a / n, b / n, c / n)
            }
            // The land in the light of the same air: its haze and its shade take the colours the sky really has here.
            val light = lightAt(el, s.eveningShare(f)).copy(zenith = mean(0), mid = mean((ROWS * 0.58f).toInt()), horizon = mean(ROWS - 1))
            return Air(Bitmap.createBitmap(px, Atmosphere.NX, ROWS, Bitmap.Config.ARGB_8888).asImageBitmap(), light, stars(stage, at, res), SkyLook.smooth(0.35f, 1f, look.night), sun)
        }

        /** [p] taken [k] (0..1) of the way to the grey as light as itself. */
        private fun greyer(p: Int, k: Float): Int {
            val r = p shr 16 and 255; val g = p shr 8 and 255; val b = p and 255
            val l = 0.299f * r + 0.587f * g + 0.114f * b
            fun to(c: Int) = (c + (l - c) * k).roundToInt().coerceIn(0, 255)
            return (0xFF shl 24) or (to(r) shl 16) or (to(g) shl 8) or to(b)
        }

        /** (The table's own limit for text lifts within 15 degrees, a step in a window this low: [quieten] instead.) */
        private const val NO_LIMIT = 120.0
        /** White has 4.5:1 up to a luminance of 0.183; the Sun's glow and the rounding take their part. */
        private const val WORDS_LUMINANCE = 0.160
        private val LINEAR = DoubleArray(256) { val c = it / 255.0; if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4) }
        private fun coded(l: Double): Int = ((if (l <= 0.0031308) l * 12.92 else 1.055 * l.pow(1 / 2.4) - 0.055) * 255).roundToInt().coerceIn(0, 255)

        /**
         * The sky behind the words as dark as white letters need, whatever the hour: its light taken down there by one measure
         * (the colour stays), and from the words' foot to the horizon evenly back to the whole, so no edge is seen. A sky that
         * is dark enough by itself stays as it is.
         */
        private fun quieten(px: IntArray, stage: Stage) {
            val nx = Atmosphere.NX; val row = stage.view.horizonY / ROWS
            var most = 0.0
            for (r in 0 until ROWS) if (r * row <= stage.wordsFoot) for (i in 0 until nx) {
                val p = px[r * nx + i]
                most = maxOf(most, 0.2126 * LINEAR[p shr 16 and 255] + 0.7152 * LINEAR[p shr 8 and 255] + 0.0722 * LINEAR[p and 255])
            }
            if (most <= WORDS_LUMINANCE) return
            val least = WORDS_LUMINANCE / most
            for (r in 0 until ROWS) {
                val k = least + (1 - least) * SkyLook.smooth(stage.wordsFoot, stage.view.horizonY, (r + 0.5f) * row)
                for (i in 0 until nx) {
                    val p = px[r * nx + i]
                    px[r * nx + i] = (0xFF shl 24) or (coded(LINEAR[p shr 16 and 255] * k) shl 16) or (coded(LINEAR[p shr 8 and 255] * k) shl 8) or coded(LINEAR[p and 255] * k)
                }
            }
        }

        private fun stars(stage: Stage, at: Double, res: Resources): List<FloatArray> {
            val view = stage.view
            val axes = NightSky.axes(stage.scene, view, Instant.ofEpochMilli((at * 1000).toLong()))
            val x = axes.celX; val y = axes.celY; val z = axes.celZ
            val out = List(TO.size * (Stage.DIM + 1)) { ArrayList<Float>(32) }
            for (star in NightSky.stars(res)) {
                if (star.mag > TO.last()) continue
                val ra = Math.toRadians(star.ra); val de = Math.toRadians(star.dec)
                val a = (kotlin.math.cos(de) * kotlin.math.cos(ra)).toFloat(); val b = (kotlin.math.cos(de) * kotlin.math.sin(ra)).toFloat(); val c = kotlin.math.sin(de).toFloat()
                val up = a * x[1] + b * y[1] + c * z[1]
                if (up < 0.05f) continue
                val alt = Math.toDegrees(asin(up.coerceAtMost(1f).toDouble()))
                if (alt >= SkyView.ALT_TOP) continue
                val az = atan2((a * x[0] + b * y[0] + c * z[0]).toDouble(), (a * x[2] + b * y[2] + c * z[2]).toDouble())
                if (kotlin.math.abs(az) > view.fov / 2) continue
                val sx = (view.w * (0.5 + az / view.fov)).toFloat()
                val sy = (view.horizonY * (1 - (alt / SkyView.ALT_TOP).pow(1 / SkyView.ALT_POW))).toFloat()
                val g = out[TO.indexOfFirst { star.mag <= it } * (Stage.DIM + 1) + stage.starStep(sx, sy)]
                g += sx; g += sy
            }
            return out.map { it.toFloatArray() }
        }
    }
}

/** [stars] (their places, grouped by size and strength: [Air]) at [light], 0..1. */
private fun DrawScope.drawStars(stars: List<FloatArray>, dots: Paint, light: Float) {
    if (light > 0.01f) drawIntoCanvas { c ->
        for (i in stars.indices) {
            if (stars[i].isEmpty() || i % (Stage.DIM + 1) == 0) continue
            val k = i / (Stage.DIM + 1)
            dots.color = Color.White.copy(alpha = light * Air.STRENGTH[k] * (i % (Stage.DIM + 1)) / Stage.DIM); dots.strokeWidth = Air.SIZES[k] * this.density
            c.drawRawPoints(PointMode.Points, stars[i], dots)
        }
    }
}

/** The sky of one card of the list, whole in one picture, drawn once; its [stars] shine again over an alarm that is off. */
private class SkyStrip(val picture: ImageBitmap, val stars: List<FloatArray>) {
    companion object {
        /** Kept while the app runs, some eight million bytes of them: a card back in sight has its sky in its first frame. */
        private val kept = object : android.util.LruCache<Any, SkyStrip>(8 shl 20) {
            override fun sizeOf(key: Any, value: SkyStrip) = value.picture.width * value.picture.height * 4
        }
        fun ready(key: Any): SkyStrip? = kept.get(key)

        fun of(key: Any, place: RingPlace, at: Instant, sun: SunTimes?, w: Int, h: Int, density: Float, res: Resources): SkyStrip {
            kept.get(key)?.let { return it }
            val st = Stage(AlarmSky.scene(place, at.dayIn(place.zone), sun), w.toFloat(), h.toFloat(), density)
            val a = Air.of(st, at.epochSecond.toDouble(), res)
            val picture = ImageBitmap(w, h); val hy = st.view.horizonY
            CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(picture), Size(w.toFloat(), h.toFloat())) {
                drawImage(a.picture, IntOffset.Zero, IntSize(a.picture.width, a.picture.height), IntOffset.Zero, IntSize(w, hy.roundToInt() + 1), filterQuality = FilterQuality.Low)
                drawRect(a.light.horizon, Offset(0f, hy), Size(size.width, size.height - hy))
                drawStars(a.stars, Paint().apply { strokeCap = StrokeCap.Round }, a.starLight)
                st.land.draw(this, a.light, landFoot(a.light), BrushMemo(), BrushMemo(), BrushMemo(), a.sun.x, 0f, 0f, 0f)
                drawPath(st.front, Color.Black, blendMode = BlendMode.DstOut)
            }
            return SkyStrip(picture, a.stars).also { kept.put(key, it) }
        }
    }
}

/**
 * (26 December 2026) The sky of an alarm's own time at the head of its card in the list, quiet: the light
 * of the hour, a few stars, the land's line; no Sun or Moon, which would pass behind the time and the switch. [dark]: how much
 * of its night has fallen, 0..1: an alarm that is off lies in it. Each sky is worked out aside and kept as one picture; until it
 * is there, and while no one knows yet when it rings ([at] null), the card has the night, and then its hour comes up. At rest
 * nothing is drawn.
 */
@Composable
internal fun AlarmSkyStrip(place: RingPlace, at: Instant?, sun: SunTimes?, dark: () -> Float, modifier: Modifier = Modifier) {
    val motion = LocalAmbientMotion.current
    val res = LocalContext.current.resources
    val density = LocalDensity.current.density
    BoxWithConstraints(modifier.clearAndSetSemantics { testTag = "alarm_sky" }) {
        val w = constraints.maxWidth; val h = constraints.maxHeight
        if (w <= 0 || h <= 0) return@BoxWithConstraints
        val key = at?.let { listOf(place, it, sun?.of(it.dayIn(place.zone)), w, h, density) }
        val sky by produceState(remember { key?.let { SkyStrip.ready(it) } }, key) {
            if (key != null && at != null) value = SkyStrip.ready(key) ?: withContext(Dispatchers.Default) { SkyStrip.of(key, place, at, sun, w, h, density, res) }
        }
        val shown = remember { Animatable(if (sky != null) 1f else 0f) }
        LaunchedEffect(sky != null, motion) { if (sky != null) { if (motion) shown.animateTo(1f, tween(AlarmSky.CHANGE_MS)) else shown.snapTo(1f) } }
        Spacer(Modifier.fillMaxSize().drawWithCache {
            val dots = Paint().apply { strokeCap = StrokeCap.Round }
            val land = nearestDune(size.width, size.height, 0.38f * this.density)
            onDrawBehind {
                val there = shown.value; val night = dark()
                if (there < 1f) clipPath(land, ClipOp.Difference) { drawRect(NIGHT) }
                val s = sky ?: return@onDrawBehind
                // (Its night is laid into the picture itself, which keeps the land's edge as it is cut.)
                drawImage(s.picture, IntOffset.Zero, IntSize(s.picture.width, s.picture.height), IntOffset.Zero, IntSize(size.width.roundToInt(), size.height.roundToInt()), alpha = there,
                    colorFilter = if (night > 0f) ColorFilter.tint(NIGHT.copy(alpha = NIGHT_DEPTH * night), BlendMode.SrcAtop) else null, filterQuality = FilterQuality.None)
                if (night > 0f) drawStars(s.stars, dots, night * there)
            }
        })
    }
}
/** The night an alarm that is off lies in, and how deep. */
private val NIGHT = Color(0xFF0B1226)
private const val NIGHT_DEPTH = 0.80f

/** The nearest dune, which is the card itself: its edge over a window [w] x [h] (px), [u] px high to the unit. */
private fun nearestDune(w: Float, h: Float, u: Float) = Path().apply {
    moveTo(0f, h - 13f * u)
    cubicTo(w * 0.22f, h - 19f * u, w * 0.40f, h - 3f * u, w * 0.62f, h - 4f * u)
    cubicTo(w * 0.80f, h - 5f * u, w * 0.90f, h - 13f * u, w, h - 11f * u)
    lineTo(w, h + 1f); lineTo(0f, h + 1f); close()
}

/** What the nearest dune darkens into at its foot: sand in shade by day, dusk's brown, the night's blue. */
private fun landFoot(l: Light): Color {
    val n = l.night.coerceIn(0f, 1f); val g = (l.golden * (1f - n)).coerceIn(0f, 1f)
    return Sky.mix(Sky.mix(Color(0xFF6E563C), Color(0xFF4A2F30), g), Color(0xFF10172A), n)
}
