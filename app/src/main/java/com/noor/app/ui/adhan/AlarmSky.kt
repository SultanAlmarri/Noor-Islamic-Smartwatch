package com.noor.app.ui.adhan

import android.content.res.Resources
import android.graphics.Bitmap
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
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
import com.noor.app.ui.today.LoadMoonFace
import com.noor.app.ui.today.MoonLook
import com.noor.app.ui.today.NightSky
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SimpleLand
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyMoon
import com.noor.app.ui.today.SkyMoonPainter
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.SunDisc
import com.noor.app.ui.today.SunPaths
import com.noor.app.ui.today.SunSink
import com.noor.app.ui.today.Terrain
import com.noor.app.ui.today.drawMoon
import com.noor.app.ui.today.lightAt
import com.noor.app.ui.today.sunDiscShown
import com.noor.app.ui.today.sunGlowShown
import com.noor.app.ui.today.terrainFor
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.Moon
import java.time.Instant
import java.time.LocalDate
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * (25 December 2026, "make it more alive") An alarm's own sky: the sky over the user's place at the moment it rings. In the
 * editor it is that of the time the page opens with and stands still ([AlarmSkyWindow] can turn it with the time): night, the first light, the Sun up, noon, the long light, dusk, the stars.
 *
 * It is Minhad's own sky, nothing of a second kind: the air's colours are [Atmosphere]'s (with its limit for white words),
 * the Sun and the Moon stand where the home screen's stand ([SkyLook], [MoonLook]), as high over this land as [Climb] says, the stars are the catalogue's at their
 * places over that town at that minute ([NightSky]), the land is the user's scenery as the low graphics draw it
 * ([SimpleLand]). No clouds: no one knows that day's.
 *
 * What a frame costs: the air, the places and the stars are worked out off the main thread, one moment at a time, the
 * newest asked for; the frame draws one small picture stretched, a few paths and points. At rest nothing is drawn again.
 */
internal object AlarmSky {
    /**
     * The window's heights (dp). The words stand at its top, in the darkest of the sky, and the Sun and the Moon pass under
     * them: neither ever stands behind a letter. (First tried with the words in the middle and the arch round them: at 9
     * o'clock the Sun stood in the tail of the 9, the full Moon behind the figures left 1.3:1. AlarmSkyReadableTest.)
     */
    const val TOP = 20f
    /** Under the words: air, the noon Sun ([ARC]), the horizon ([HORIZON]) and the land down to the window's foot. */
    const val BELOW = 100f
    private const val ARC = 24f
    private const val HORIZON = 74f
    /** The Moon at the zenith (the winter's full Moon stands higher than the noon Sun): this far under the words. */
    private const val ZENITH = 12f

    fun layout(h: Float, density: Float): SceneLayout {
        val foot = h - BELOW * density
        return SceneLayout(cloudTop = 0.08f, arcTop = (foot + ARC * density) / h, horizon = (foot + HORIZON * density) / h, ground = 1f)
    }

    /**
     * A card of the list ([AlarmSkyStrip]), as high as it was without: its sky goes on this far under the time's own line (dp);
     * under the figures themselves there is air to the horizon and the land's foot.
     */
    const val STRIP_FOOT = 2f
    const val STRIP_BELOW = 11f
    private const val STRIP_LAND = 8f
    fun stripLayout(h: Float, density: Float) = SceneLayout(cloudTop = 0.08f, arcTop = 0.12f, horizon = (h - STRIP_LAND * density) / h, ground = 1f)

    /** Where the Moon stands at the zenith (px), in a window with its horizon at [horizonY]. */
    fun moonTop(horizonY: Float, density: Float): Float = horizonY - (HORIZON - ZENITH) * density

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

/**
 * The moment an alarm's sky shows, travelling to the one it is to show: along the time, setting off gently, there without a
 * bounce in half a second, never past it. Its place, its speed and its push go on when a new moment is asked for on the way:
 * begun anew each time (an animation's own way, a frame's halt at every row of the wheel), the sky stood and ran. Only to a
 * moment that is [near]: to others the sky changes ([AlarmSkies]).
 */
@Stable
internal class SkyTravel(private val place: RingPlace, private val sun: SunTimes?, at: Instant) {
    /** The day whose Sun and land are drawn. */
    var scene by mutableStateOf(AlarmSky.scene(place, at.atZone(place.zone).toLocalDate(), sun))
        private set
    /** The moment shown, seconds since 1970. */
    var seconds by mutableDoubleStateOf(at.epochSecond.toDouble())
        private set
    private var speed = 0.0
    private var push = 0.0
    private var frame = 0L

    /** Whether the way from the moment shown to [at] is short enough to be travelled: the same sky a few hours on or back. */
    fun near(at: Instant): Boolean = kotlin.math.abs(at.epochSecond - seconds) <= NEAR

    /** Goes to [at]; at once where nothing may move. */
    suspend fun go(at: Instant, motion: Boolean) {
        val day = at.atZone(place.zone).toLocalDate()
        if (day != scene.path.date) scene = withContext(Dispatchers.Default) { AlarmSky.scene(place, day, sun) }
        val goal = at.epochSecond.toDouble()
        while (motion && (kotlin.math.abs(goal - seconds) > 0.5 || kotlin.math.abs(speed) > 5)) withFrameNanos { now ->
            // (From rest, the first frame moves already; a frame that came late moves no more than three.)
            step(goal, if (frame == 0L || now - frame > 100_000_000L) 1 / 60.0 else ((now - frame) / 1e9).coerceIn(0.0, 0.05)); frame = now
        }
        seconds = goal; speed = 0.0; push = 0.0; frame = 0L
    }

    /** [t] seconds on towards [goal]: a weight on a spring that never swings, itself drawn along by one ((d/dt + P)^3 = 0). */
    private fun step(goal: Double, t: Double) {
        val a = seconds - goal; val b = speed + P * a; val c = (push + 2 * P * speed + P * P * a) / 2
        val e = kotlin.math.exp(-P * t); val x = a + b * t + c * t * t; val dx = b + 2 * c * t
        seconds = goal + e * x; speed = e * (dx - P * x); push = e * (2 * c - 2 * P * dx + P * P * x)
    }

    private companion object {
        const val NEAR = 3 * 3600.0
        /** Its pace: 99% of the way in half a second, at its fastest a fourteenth of it in a frame. */
        const val P = 16.5
    }
}

/** One sky of the window: its moment, and how much of it shows ([shown], once it is [drawn] for the first time). */
@Stable
internal class SkyPane(val travel: SkyTravel, shown: Float) {
    var shown by mutableFloatStateOf(shown)
    var drawn by mutableStateOf(shown > 0f)
}

/**
 * The skies of an alarm's window: one, travelling with the time ([SkyTravel]); on a step into another day or over more than
 * three hours a second that comes up over it, there [CHANGE_MS] after it was asked for, both standing still in their own time. (An hour more, from 12:11
 * AM to 1:11 AM, can be another day's: tomorrow's ring to today's. The Moon ran round the whole sky for it.)
 */
@Stable
internal class AlarmSkies(private val place: RingPlace, private val sun: SunTimes?, at: Instant) {
    val panes = androidx.compose.runtime.mutableStateListOf(SkyPane(SkyTravel(place, sun, at), 1f))

    /** Goes to [at]; a change goes on in [scope] when the next moment is asked for meanwhile. */
    suspend fun go(at: Instant, motion: Boolean, scope: kotlinx.coroutines.CoroutineScope) {
        val top = panes.last()
        if (!motion) { panes.removeRange(0, panes.size - 1); top.shown = 1f; top.travel.go(at, false); return }
        if (top.travel.near(at)) { top.travel.go(at, true); return }
        // (The time over it has changed already: what the new sky takes to be worked out is taken off its change.)
        val asked = scope.async { withFrameNanos { it } }
        // (Never more than three at a time: a wheel spun through the prayers waits for the first change to end.)
        snapshotFlow { panes.size }.first { it < 3 }
        val next = withContext(Dispatchers.Default) { SkyPane(SkyTravel(place, sun, at), 0f) }
        panes += next
        scope.launch {
            snapshotFlow { next.drawn }.first { it }
            var from = 0L; var length = 0L; val begun = asked.await()
            while (next.shown < 1f) withFrameNanos { now ->
                if (from == 0L) { from = now - 16_666_667L; length = (CHANGE_MS * 1_000_000L - (from - begun)).coerceIn(SHORTEST_MS * 1_000_000L, CHANGE_MS * 1_000_000L) }
                next.shown = CHANGE.transform(((now - from).toFloat() / length).coerceIn(0f, 1f))
            }
            panes.removeRange(0, panes.indexOf(next).coerceAtLeast(0))
        }
    }

    companion object {
        const val CHANGE_MS = 350
        /** Of a sky that comes late: soft still. */
        private const val SHORTEST_MS = 150
        /**
         * Even: at its fastest one and a half times its mean pace. (Not Compose's cubic curve through 0.35, 0 and 0.65, 1, nearly
         * the same: that one throws when a frame lands a few nanoseconds before the end, and the app is gone. CurvesNeverThrowTest.)
         */
        val CHANGE = Easing { t -> t * t * (3f - 2f * t) }
    }
}

/** What stays the same while the hours turn: the day, the window's size, the land's shapes. */
private class Stage(val scene: SkyScene, val w: Float, val h: Float, val density: Float, /** A card of the list: [AlarmSkyStrip]. */ val strip: Boolean = false) {
    val view = SkyView(scene, w, h, density, if (strip) AlarmSky.stripLayout(h, density) else AlarmSky.layout(h, density), rtl = false, sunR = SunDisc.LOW_DP * density)
    val land = SimpleLand.build(scene.terrain, scene.landSeed, scene, view.geometry, w, view.horizonY, h, density, rtl = false)
    /** Where the words end (px). */
    val wordsFoot = h - (if (strip) AlarmSky.STRIP_BELOW else AlarmSky.BELOW) * density
    /**
     * The window's lower edge: the card itself is the nearest dune. (A melting edge was tried: dark land at night fading into
     * the light theme's white card looked like smoke.)
     */
    val front = nearestDune(w, h, density * if (strip) 0.38f else 1f)

    /**
     * How strongly a star at [x], [y] ([alt] degrees high) shines (0..[DIM] steps): fainter behind the words, so no point is read
     * as a dot, and from there evenly to its own light, with no edge; low down the air dims it, as it does; and none stands
     * before the Moon, which is drawn larger than it is.
     */
    fun starStep(x: Float, y: Float, alt: Double, moonX: Float, moonY: Float): Int {
        // (In the list the words stand at both ends: a few stars, faint alike, none beside a letter.)
        if (strip) return if (y > view.horizonY - 4f * density || (y > wordsFoot - 34f * density && (x < 0.44f * w || x > 0.56f * w))) 0 else DIM / 2
        val mid = (AlarmSky.TOP * density + wordsFoot) / 2
        val off = kotlin.math.hypot((x - w / 2) / (0.36f * w), (y - mid) / (wordsFoot - mid))
        val words = 0.25f + 0.75f * SkyLook.smooth(0.6f, 1.7f, off)
        val air = 0.45f + 0.55f * SkyLook.smooth(0f, 16f, alt.toFloat())
        val moon = SkyLook.smooth(1.3f, 3f, kotlin.math.hypot(x - moonX, y - moonY) / moonR)
        return (words * air * moon * DIM).roundToInt()
    }
    val moonR = SkyMoon.radiusPx(w) * 1.25f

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
    /** How much of the disc stands over the land at [f], 0..1. */
    fun sunSeen(f: Double): Float { val e = evening(f); val y = sunY(f); val under = sunClimbs.first.y(0.0) * (1 - e) + sunClimbs.second.y(0.0) * e; return ((under - y) / (2 * sunR)).coerceIn(0f, 1f) }
    /** The Sun's height for its light at [f] (degrees): the true one, but round Shuruq and Maghrib by their clock, so that the glow goes with the disc. */
    fun lightElevation(f: Double): Double {
        val el = scene.elevationAt(f); val near = 1 - SkyLook.smooth(4f, 14f, kotlin.math.abs(el).toFloat())
        return el + near * (sunUp(f) + HORIZON - el)
    }

    /** One passage of the Moon over the sky: from its rise to its set (seconds since 1970). */
    private class MoonPass(val from: Double, val to: Double, val rise: Climb, val set: Climb, val riseAt: Double, val setAt: Double)
    private val moonPasses: List<MoonPass> by lazy {
        val a = scene.path.start.epochSecond.toDouble() - 14 * 3600; val b = scene.path.end.epochSecond.toDouble() + 14 * 3600
        fun moon(t: Double) = Moon.at(t, scene.latitude, scene.longitude)
        fun up(t: Double) = moon(t).let { it.apparentAltitude + it.semidiameter }
        fun climb(t: Double, inward: Double): Climb {
            val m = MoonLook.of(moon(t), view.geometry, 1f); val r = moonR * m.sizeScale
            return Climb(hidden(m.x, r), AlarmSky.moonTop(view.horizonY, density), r, CLEAR * density, up(t + inward) - up(t), 90.0)
        }
        Moon.risesAndSets(a, b, scene.latitude, scene.longitude).zipWithNext().filter { (r, s) -> r.second && !s.second }
            .map { (r, s) -> MoonPass(r.first, s.first, climb(r.first, 720.0), climb(s.first, -720.0), up(r.first), up(s.first)) }
    }
    private val moonFlat = Climb(view.horizonY + moonR, AlarmSky.moonTop(view.horizonY, density), moonR, CLEAR * density, 2.4, 90.0)
    /** Where the centre of the Moon [m] is drawn at [t] (px): out of the land at its rise and into it at its set, as the Sun. */
    fun moonY(m: MoonLook, t: Double): Float {
        val up = m.state.apparentAltitude + m.state.semidiameter
        if (m.visibility <= 0f) return view.horizonY + 4 * moonR
        val p = moonPasses.firstOrNull { t in it.from - 60..it.to + 60 } ?: return moonFlat.y(up)
        val e = SkyLook.smooth(0f, 1f, ((t - p.from) / (p.to - p.from)).toFloat())
        val over = up - (p.riseAt * (1 - e) + p.setAt * e)
        return p.rise.y(over) * (1 - e) + p.set.y(over) * e
    }
    companion object {
        const val DIM = 8
        /** How high (dp) the nearest dune's edge ([front]) reaches from the window's foot, and a little more. */
        const val EDGE = 20f
        /** The Sun's height as it rises and sets, its upper edge on the horizon and the air's bending counted (degrees). */
        const val HORIZON = -0.8333
        /** The sky left under a disc twelve minutes after it rose or before it sets (dp). */
        const val CLEAR = 2f
    }
}

/** One moment, worked out whole: everything the frame draws agrees, whatever moment is asked for meanwhile. */
private class Air(
    val picture: ImageBitmap, val look: SkyLook, val light: Light, val stars: List<FloatArray>, val starLight: Float,
    /** The Moon, and where its centre is drawn. */
    val moon: MoonLook, val moonY: Float,
    /** Where the Sun's disc is drawn, how much of its glow, how much of the disc itself. */
    val sun: Offset, val sunGlow: Float, val sunDisc: Float,
) {
    companion object {
        private const val ROWS = 48
        /** The catalogue down to this magnitude: what is seen in a window this small. */
        private const val FAINTEST = 4.6f
        /** The stars' sizes (dp) and strengths, brightest first, and the magnitude each group ends at. */
        val SIZES = floatArrayOf(2.5f, 1.8f, 1.3f, 1.0f)
        val STRENGTH = floatArrayOf(1f, 0.86f, 0.66f, 0.42f)
        private val TO = floatArrayOf(1.2f, 2.4f, 3.5f, FAINTEST)

        /** The air of [stage] at [at] (seconds since 1970). */
        fun of(stage: Stage, at: Double, res: Resources): Air {
            val s = stage.scene; val view = stage.view
            val start = s.path.start.epochSecond.toDouble()
            // (Over midnight the day goes round: a travel's few minutes of the evening before are this evening's.)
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
            val moon = MoonLook.of(Moon.at(at, s.latitude, s.longitude), view.geometry, look.night)
            val moonY = if (stage.strip) view.horizonY + 4 * stage.moonR else stage.moonY(moon, at)
            val starLight = SkyLook.smooth(0.35f, 1f, look.night)
            return Air(Bitmap.createBitmap(px, Atmosphere.NX, ROWS, Bitmap.Config.ARGB_8888).asImageBitmap(), look, light,
                if (starLight > 0.01f || stage.strip) stars(stage, at, moon, moonY, res) else emptyList(), starLight, moon, moonY,
                sun, sunGlowShown(el) * SunSink.glow(stage.sunSeen(f)), sunDiscShown(el))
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

        private fun stars(stage: Stage, at: Double, moon: MoonLook, moonY: Float, res: Resources): List<FloatArray> {
            val moonX = if (moon.visibility > 0f && !stage.strip) moon.x else -1e6f
            val view = stage.view
            val axes = NightSky.axes(stage.scene, view, Instant.ofEpochMilli((at * 1000).toLong()))
            val x = axes.celX; val y = axes.celY; val z = axes.celZ
            val out = List(TO.size * (Stage.DIM + 1)) { ArrayList<Float>(32) }
            for (star in NightSky.stars(res)) {
                if (star.mag > if (stage.strip) TO[2] else FAINTEST) continue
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
                val g = out[TO.indexOfFirst { star.mag <= it } * (Stage.DIM + 1) + stage.starStep(sx, sy, alt, moonX, moonY)]
                g += sx; g += sy
            }
            return out.map { it.toFloatArray() }
        }
    }
}

/**
 * The sky of [at] over [place], behind an alarm's words ([AlarmSky]), the Sun by the user's own Shuruq and Maghrib ([sun]). It
 * says nothing to TalkBack: the words over it do.
 */
@Composable
internal fun AlarmSkyWindow(place: RingPlace, at: Instant, modifier: Modifier = Modifier, sun: SunTimes? = null) {
    val motion = LocalAmbientMotion.current
    val skies = remember(place, sun) { AlarmSkies(place, sun, at) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(skies, at, motion) { skies.go(at, motion, scope) }
    LoadMoonFace()
    BoxWithConstraints(modifier.clearAndSetSemantics { }) {
        val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
        if (w > 0f && h > 0f) skies.panes.forEach { pane -> key(pane) { SkyPaneDrawn(pane, w, h) } }
    }
}

/** From the frame that shows a step of a sky on its way to the one after which the next is worked out: so every second frame of 60 a second shows one, every third of 120. */
private const val STEP_NANOS = 12_000_000L

@Composable
private fun SkyPaneDrawn(pane: SkyPane, w: Float, h: Float) {
    val res = LocalContext.current.resources
    val density = LocalDensity.current.density
    val travel = pane.travel
    // The window's first sky is there in its first frame; what comes after is worked out aside, the newest moment asked for.
    var drawn by remember(pane, w, h) {
        mutableStateOf(if (pane.drawn) Stage(travel.scene, w, h, density).let { it to Air.of(it, travel.seconds, res) } else null)
    }
    LaunchedEffect(pane, w, h) {
        snapshotFlow { travel.scene to travel.seconds }.collect { (s, t) ->
            val had = drawn?.first
            drawn = withContext(Dispatchers.Default) { (if (had?.scene === s) had else Stage(s, w, h, density)).let { it to Air.of(it, t, res) } }
            pane.drawn = true
            // (On its way, thirty or forty times a second: the wheel under it has the frames between to itself.)
            val at = withFrameNanos { it }
            while (withFrameNanos { it } - at < STEP_NANOS) Unit
        }
    }
    // (On a layer of its own, kept: the frames of the wheel, and of one sky coming up over another, only lay it down. It was drawn anew
    // in each, the land twice, and the turning wheel's frames took a third longer.)
    Spacer(Modifier.fillMaxSize().graphicsLayer { alpha = pane.shown; compositingStrategy = CompositingStrategy.Offscreen }.drawWithCache {
        val moon = SkyMoonPainter()
        val dots = Paint().apply { strokeCap = StrokeCap.Round }
        val sun = Sun(this.density)
        val a1 = BrushMemo(); val a2 = BrushMemo(); val a3 = BrushMemo()
        /** Where the strip begins that the nearest dune's edge runs through: the lights of the sky end over it. */
        val cut = floor(size.height - Stage.EDGE * this.density)
        val all = Rect(0f, 0f, size.width, size.height); val layer = Paint()
        onDrawBehind {
            val (st, a) = drawn ?: return@onDrawBehind
            val hy = st.view.horizonY
            // (The card is cut into the sky at the end: that needs a layer, which a picture drawn without the graphics chip has not.)
            val own = !drawContext.canvas.nativeCanvas.isHardwareAccelerated
            if (own) drawContext.canvas.saveLayer(all, layer)
            drawImage(a.picture, IntOffset.Zero, IntSize(a.picture.width, a.picture.height), IntOffset.Zero, IntSize(size.width.roundToInt(), hy.roundToInt() + 1), filterQuality = FilterQuality.Low)
            drawRect(a.light.horizon, Offset(0f, hy), Size(size.width, size.height - hy))
            drawStars(a.stars, dots, a.starLight)
            // (Down to the strip only: their light went on under the dune's edge, onto the card. In the strip the land lies over it.)
            clipRect(bottom = cut) {
                translate(0f, a.moonY - a.moon.y) {
                    drawMoon(a.moon, moon, st.moonR, a.look.night, SkyMoon.skyOf(a.light.zenith, a.light.mid, a.look.night))
                }
                if (a.sunGlow > 0f || a.sunDisc > 0f) with(sun) { draw(a.sun, a.light, a.sunGlow, a.sunDisc) }
            }
            val moonOn = if (a.moon.visibility > 0f) a.light.night * (1f - a.moon.low) * a.moon.illumination else 0f
            st.land.draw(this, a.light, landFoot(a.light), a1, a2, a3, a.sun.x, a.sunGlow, a.moon.x, moonOn)
            drawPath(st.front, Color.Black, blendMode = BlendMode.DstOut)
            if (own) drawContext.canvas.restore()
        }
    })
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
            val st = Stage(AlarmSky.scene(place, at.atZone(place.zone).toLocalDate(), sun), w.toFloat(), h.toFloat(), density, strip = true)
            val a = Air.of(st, at.epochSecond.toDouble(), res)
            val picture = ImageBitmap(w, h); val hy = st.view.horizonY
            CanvasDrawScope().draw(Density(density), LayoutDirection.Ltr, Canvas(picture), Size(w.toFloat(), h.toFloat())) {
                drawImage(a.picture, IntOffset.Zero, IntSize(a.picture.width, a.picture.height), IntOffset.Zero, IntSize(w, hy.roundToInt() + 1), filterQuality = FilterQuality.Low)
                drawRect(a.light.horizon, Offset(0f, hy), Size(size.width, size.height - hy))
                drawStars(a.stars, Paint().apply { strokeCap = StrokeCap.Round }, a.starLight)
                st.land.draw(this, a.light, landFoot(a.light), BrushMemo(), BrushMemo(), BrushMemo(), a.sun.x, 0f, a.moon.x, 0f)
                drawPath(st.front, Color.Black, blendMode = BlendMode.DstOut)
            }
            return SkyStrip(picture, a.stars).also { kept.put(key, it) }
        }
    }
}

/**
 * (26 December 2026) The sky of an alarm's own time at the head of its card in the list, quieter than the editor's: the light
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
        val key = at?.let { listOf(place, it, sun?.of(it.atZone(place.zone).toLocalDate()), w, h, density) }
        val sky by produceState(remember { key?.let { SkyStrip.ready(it) } }, key) {
            if (key != null && at != null) value = SkyStrip.ready(key) ?: withContext(Dispatchers.Default) { SkyStrip.of(key, place, at, sun, w, h, density, res) }
        }
        val shown = remember { Animatable(if (sky != null) 1f else 0f) }
        LaunchedEffect(sky != null, motion) { if (sky != null) { if (motion) shown.animateTo(1f, tween(AlarmSkies.CHANGE_MS)) else shown.snapTo(1f) } }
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

/** The nearest dune, which is the card itself: its edge over a window [w] x [h] (px), [u] px to a dp of the editor's. */
private fun nearestDune(w: Float, h: Float, u: Float) = Path().apply {
    moveTo(0f, h - 13f * u)
    cubicTo(w * 0.22f, h - 19f * u, w * 0.40f, h - 3f * u, w * 0.62f, h - 4f * u)
    cubicTo(w * 0.80f, h - 5f * u, w * 0.90f, h - 13f * u, w, h - 11f * u)
    lineTo(w, h + 1f); lineTo(0f, h + 1f); close()
}

/**
 * The head of an alarm's card: its [words] (given their inks: the time's, the line's, a warning's, and the shade under them)
 * under the sky of the moment it rings; on the card's own glass, as until 0.37, where no place is known or it does not ring.
 * While its first ring is still being worked out ([waiting]) the plain night stands there, the same for every alarm: a sky
 * would tell a time no one knows yet. Then the ring's own comes up over it.
 */
@Composable
internal fun AlarmSkyHead(place: RingPlace?, at: Instant?, sun: SunTimes? = null, waiting: Boolean = false, words: @Composable androidx.compose.foundation.layout.ColumnScope.(Color, Color, Color, Shadow?) -> Unit) {
    val c = com.noor.app.ui.theme.NoorTheme.colors
    val sky = place != null && (at != null || waiting)
    androidx.compose.foundation.layout.Box(Modifier.fillMaxWidth()) {
        if (place != null && sky) {
            val motion = LocalAmbientMotion.current
            val up = remember { Animatable(if (at != null) 1f else 0f) }
            LaunchedEffect(at != null, motion) { if (at != null) { if (motion) up.animateTo(1f, tween(AlarmSkies.CHANGE_MS, easing = AlarmSkies.CHANGE)) else up.snapTo(1f) } }
            Spacer(Modifier.matchParentSize().drawWithCache {
                val land = nearestDune(size.width, size.height, this.density)
                onDrawBehind { if (up.value < 1f) clipPath(land, ClipOp.Difference) { drawRect(NIGHT) } }
            })
            if (at != null) AlarmSkyWindow(place, at, Modifier.matchParentSize().graphicsLayer { alpha = up.value }, sun)
        }
        androidx.compose.foundation.layout.Column(
            Modifier.fillMaxWidth().then(if (sky) Modifier.padding(top = AlarmSky.TOP.dp, bottom = AlarmSky.BELOW.dp) else Modifier.padding(top = 22.dp, bottom = 12.dp)).padding(horizontal = 12.dp),
            horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
        ) {
            // (On the sky all three are white, the line whole: at 85% the small letters lose a sixth of their contrast.)
            if (sky) words(Color.White, Color.White, Color.White, AlarmSky.WordShade) else words(c.textPrimary, c.textSecondary, c.danger, null)
        }
    }
}

/** What the nearest dune darkens into at its foot: sand in shade by day, dusk's brown, the night's blue. */
private fun landFoot(l: Light): Color {
    val n = l.night.coerceIn(0f, 1f); val g = (l.golden * (1f - n)).coerceIn(0f, 1f)
    return Sky.mix(Sky.mix(Color(0xFF6E563C), Color(0xFF4A2F30), g), Color(0xFF10172A), n)
}

/** The low graphics' Sun (SimpleSky's own, which is private to it): the glow, the warm bloom when it is low, the soft disc. */
private class Sun(private val density: Float) {
    private val glowR = 54f * SunDisc.GLOW * density
    // (Paler and falling off without an edge: Home's yellow, on so small and so deep a blue, stood there as a brown disc.)
    private val halo = Sky.mix(Sky.SunGlow, Color.White, 0.55f)
    private val dayGlow = Brush.radialGradient(0f to halo.copy(alpha = 0.60f), 0.18f to halo.copy(alpha = 0.30f), 0.40f to halo.copy(alpha = 0.10f), 0.70f to halo.copy(alpha = 0.025f), 1f to halo.copy(alpha = 0f), center = Offset.Zero, radius = glowR)
    private val lowGlow = Brush.radialGradient(0f to Color(0xFFFF9A62).copy(alpha = 0.70f), 0.4f to Color(0xFFFF9A62).copy(alpha = 0.20f), 1f to Color.Transparent, center = Offset.Zero, radius = glowR)

    fun DrawScope.draw(at: Offset, l: Light, up: Float, disc: Float) {
        drawContext.transform.translate(at.x, at.y)
        val warm = l.golden.coerceIn(0f, 1f)
        if (warm < 0.99f) drawCircle(dayGlow, glowR, Offset.Zero, alpha = up * (1f - warm))
        if (warm > 0.01f) drawCircle(lowGlow, glowR, Offset.Zero, alpha = up * warm)
        val r = (7f + 1.5f * l.golden) * SunDisc.SCALE * density
        if (warm > 0.01f && up > 0f) drawCircle(SunDisc.lowBloom(0.55f * warm * up, Offset.Zero, r * SunDisc.BLOOM_REACH), r * SunDisc.BLOOM_REACH, Offset.Zero)
        if (disc > 0.001f) {
            val core = 3.2f * SunDisc.SCALE * density / (r * 1.12f)
            val pale = SunDisc.hot(l.sunCore, warm).copy(alpha = disc)
            drawCircle(Brush.radialGradient(0f to Color.White.copy(alpha = 0.92f * disc), core * 0.8f to Color.White.copy(alpha = 0.92f * disc),
                core * 1.6f to pale, 0.78f to pale, 0.9f to pale.copy(alpha = 0.55f * disc), 1f to pale.copy(alpha = 0f), center = Offset.Zero, radius = r * 1.12f), r * 1.12f, Offset.Zero)
        }
        drawContext.transform.translate(-at.x, -at.y)
    }
}
