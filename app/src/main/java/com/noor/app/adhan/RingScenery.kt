package com.noor.app.adhan

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.sky.Biome
import com.noor.app.sky.RealSky
import com.noor.app.sky.RealSkyBridge
import com.noor.app.sky.RealSkyLayer
import com.noor.app.sky.RealSkySetup
import com.noor.app.sky.RingClouds
import com.noor.app.sky.SkyLevel
import com.noor.app.sky.SkyLevels
import com.noor.app.ui.today.LivingSky
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyGeometry
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SunPaths
import com.noor.app.ui.today.terrainFor
import com.noor.prayer.GeoPoint
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * What the ringing screen's scene is drawn from: the user's place, scenery and graphics, as the home screen has them.
 * [landSeed]: the home screen's own seed for the place (`TodayScreen`), so that the day's weather is the same.
 */
/**
 * (16 December 2026) Where the Adhan's words stand over the scene: their middle, px from the top of the screen; 0 until
 * they are first laid out (none on an alarm). RingScreen gives it, and the sky eases its light behind them
 * (SceneLayout.words): at Asr the Sun and the brightest cloud stand right there.
 */
internal val LocalRingWords = androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.FloatState?> { null }

internal data class RingPlace(
    val point: GeoPoint, val zone: ZoneId, val scenery: Scenery, val graphics: SkyGraphics, val hijriAdjust: Int, val landSeed: Long,
    val seasons: Boolean = false, val trueStars: Boolean = false,
)

/**
 * (0.37, the owner approved the preview on 11 December 2026: "this level of quality for each adhan of the day and for all
 * of the sceneries ... whatever quality level and scenery and language the user chooses will be reflected on the adhan
 * screen and the alarm screen") The ringing screen's scene: the home screen's own sky and scenery, the whole screen
 * behind the words, at the real moment at the user's place, moving on with the clock (1 to 1: never faster, so the sky
 * never shows a time that is not now). At Maghrib the Sun has just gone under and the screen opens on the afterglow,
 * which darkens over the Adhan; at Fajr the dawn twilight; at Isha the stars. An alarm shows the sky of its own moment.
 *
 * - The user's scenery, and the user's graphics level resolved as the home screen resolves it (Automatic included): the
 *   real sky at High where the phone runs it, the 0.9 sky at Medium, the simplest at Low. Never more than the user's.
 * - The view: where the Sun is within [FACE_SUN] degrees of the horizon, on its rising or setting side, the screen turns to
 *   face it, so it stands in the middle ([SkyScene.centre]); otherwise the scenery's own view (the home screen's). At night
 *   the real sky's stars are its showcase sky, the Milky Way framed clear of the Moon (RealSkyFrame.showcaseSky).
 * - The clouds: as much as the day's weather has (the real weather where it is followed), the best sets of that amount
 *   for the light of the moment ([RingClouds]).
 * - Never in the way of the alert: the screen shows its own sky of the moment at once (drawn under this); the real sky is
 *   built off the main thread by its renderer and comes in over it when its first whole picture is on the screen
 *   ([onShown]); if it never comes, what is under it stays. The renderer lets go of the view when the screen goes.
 *
 * [horizon]: where the land's edge stands, as a part of the screen's height.
 */
@Composable
internal fun RingScenery(place: RingPlace, horizon: Float, modifier: Modifier = Modifier, wordsFoot: Float = 0f, onShown: () -> Unit = {},
                         /** (15 December 2026) The screen is still out of sight ([AdhanAlertActivity.reveal]): the scene, once whole, is simply there. */
                         hidden: () -> Boolean = { false }) {
    val context = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val autoNow = SkyLevels.autoLevel.value   // (read: a step down recomposes, as on the home screen)
    val level = SkyLevels.resolve(context, place.graphics)
    val real = level == SkyLevel.HIGH && RealSky.usable(context, place.graphics) && RealSky.unusable.intValue == 0
    val simple = level == SkyLevel.LOW
    // The moment shown: now, by the clock, each second. (Debug builds only: RingDebug.skyAtMs shows another moment of the
    // day, moving on from when the screen opened as the clock does, for pictures of every prayer's scene.)
    val opened = remember { System.currentTimeMillis() }
    val shift = remember { RingDebug.skyAtMs.takeIf { it > 0 }?.let { it - opened } ?: 0L }
    val nowMs by produceState(System.currentTimeMillis() + shift) {
        while (true) { delay(1000 - System.currentTimeMillis() % 1000); value = System.currentTimeMillis() + shift }
    }
    val at = Instant.ofEpochMilli(nowMs)
    val date = at.atZone(place.zone).toLocalDate()
    val path = remember(date, place.point, place.zone) { SunPaths.of(date, place.point, place.zone) }
    val events = remember(path) { RingSkyPlan.sunEvents(path, date, place.zone) }
    // (The view is chosen once, as the screen opens, and kept: it never swings while the screen is up.)
    val centre = remember(path) { RingSkyPlan.facing(path, events, Instant.ofEpochMilli(opened + shift)) }
    val minute = Instant.ofEpochSecond(at.epochSecond / 60 * 60)
    val scene = remember(path, events, minute, place, centre) {
        SkyScene(path, events, minute, null, hijriDay = HijriDate.of(date, place.hijriAdjust).day, southernHemisphere = place.point.latitude < 0,
            terrain = terrainFor(place.scenery), seed = place.landSeed * 1_000_003L + date.toEpochDay() + RingDebug.seedOffset * 1_000_003L,
            landSeed = place.landSeed, latitude = place.point.latitude, longitude = place.point.longitude, centre = centre)
    }
    val prefer = remember(path, minute) { RingClouds.prefer(RingClouds.lightOf(path.elevationAt(minute))) }
    val display = path.fraction(at).coerceIn(0.0, 1.0)
    val layout = remember(horizon, wordsFoot) {
        val h = horizon.coerceIn(0.45f, 0.9f)
        SceneLayout(cloudTop = 0.10f, arcTop = RingSkyPlan.arcTop(wordsFoot, h), horizon = h, ground = (horizon + 0.22f).coerceAtMost(0.98f))
    }
    val wordsAt = LocalRingWords.current?.floatValue ?: 0f
    val bridge = remember { RealSkyBridge() }
    val density = LocalDensity.current
    // (The scene comes in over the screen's own sky once it is there: at once for the drawn skies, which are ready on
    // their first frame; for the real sky, when its first whole picture is on the screen.)
    val reveal = remember { Animatable(0f) }
    val shownAt = remember { longArrayOf(0L) }
    val show: () -> Unit = remember {
        {
            if (shownAt[0] == 0L) {
                shownAt[0] = System.currentTimeMillis()
                android.util.Log.i("NoorRing", "First sky after ${shownAt[0] - opened} ms (${if (real) "real" else if (simple) "low" else "medium"})")
                onShown()
            }
        }
    }
    Box(modifier.clearAndSetSemantics { }) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val w = constraints.maxWidth.toFloat(); val h = constraints.maxHeight.toFloat()
            // (16 December 2026, the coordinator: at Asr the Sun's disc stood right behind the Adhan's words) The arch is
            // chosen once, when the words are first laid out (before the scene is shown), so that the Sun of that moment
            // stands clear of them ([RingSkyPlan.clearOfWords]); it is then kept while the screen is up.
            val laid = remember(layout, wordsAt, h, w) {
                if (wordsAt <= 0f || h <= 0f) layout
                else {
                    val top = RingSkyPlan.clearOfWords(layout.arcTop, layout.horizon, wordsAt / h, wordsFoot) { t ->
                        // (16 December 2026: the path of the disc this level draws, as LivingSky works it out: SunDisc.)
                        SkyGeometry(scene, w, h * layout.horizon, h * t, h * layout.ground,
                            com.noor.app.ui.today.SunDisc.radius(real, simple, android.os.Build.VERSION.SDK_INT >= 33, w, density.density)).y(0.0, display) / h
                    }
                    layout.copy(words = wordsAt / h, arcTop = top)
                }
            }
            val radius = with(density) { 28.dp.toPx() }
            val setup = if (real) remember(bridge, place.scenery, place.seasons, place.trueStars, w, h) {
                // (No glass under this sky: its foot is the screen's.)
                RealSkySetup(bridge, Biome.of(place.scenery), w, h, h + radius * 4f, radius, false, floatArrayOf(PAGE.red, PAGE.green, PAGE.blue),
                    seasons = place.seasons, trueStars = place.trueStars)
            } else null
            // (15 December 2026) Ready when its first whole picture is drawn, at every level: the real sky's (onPicture),
            // and the drawn skies' once their light, every set of cloud of the moment and the painted land are in
            // (LivingSky's onWhole). Until then the screen is out of sight; it then shows the scene whole, at once. (Only
            // when the screen had to be shown before that, the scene comes in over the screen's own sky, as until 0.37.)
            var whole by remember { mutableStateOf(false) }
            var ready by remember { mutableStateOf(false) }
            // (Debug builds only, RING_SKY --ei late N: the scene is whole N ms later, as on a slow phone.)
            val late = remember { RingDebug.lateSkyMs }
            LaunchedEffect(whole) { if (whole) { if (late > 0) delay(late); ready = true } }
            LaunchedEffect(ready) {
                if (!ready) return@LaunchedEffect
                if (hidden()) {
                    reveal.snapTo(1f)
                    // (The screen is shown only once a picture with the scene in it has been drawn.)
                    withFrameNanos { }; withFrameNanos { }
                    show()
                    return@LaunchedEffect
                }
                // (16 December 2026, the coordinator: on a busy phone the screen was shown, HOLD_MS over, on its own sky,
                // and the scene came in 2.5 s later at a stroke) Shown before the scene was whole, the scene fades in over
                // the screen's own sky in about [REVEAL_MS], the words and buttons standing as they are: by the frame
                // clock, but never more than [REVEAL_STEP] a frame, so that a slow phone's long frames (the very case:
                // its renderer busy with the scene's first pictures) still give a fade, longer, never a cut. Also with
                // the phone's animations off: a fade is not motion, and the cut is what the owner refused.
                show()
                var last = withFrameNanos { it }
                while (reveal.value < 1f) {
                    val now = withFrameNanos { it }
                    reveal.snapTo((reveal.value + minOf((now - last) / 1e6f / REVEAL_MS, REVEAL_STEP)).coerceAtMost(1f))
                    last = now
                }
            }
            Box(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value.let { it * it * (3f - 2f * it) } }) {
                if (setup != null) RealSkyLayer(Modifier.fillMaxSize(), onPicture = { whole = true }) { bridge.frame.value?.invoke() }
                LivingSky(scene, laid, display = display, scrubbing = false, page = PAGE, description = "",
                    modifier = Modifier.fillMaxSize(), real = setup, simple = simple, pathShown = false, cloudPrefer = prefer,
                    onWhole = if (setup == null) ({ whole = true }) else null)
            }
        }
    }
}

/** (0.37) The decisions behind the ringing screen's scene, apart from drawing so that they can be tested. */
internal object RingSkyPlan {
    /**
     * The day's sunrise and sunset, where the Sun's upper edge meets the horizon (-0.8333°, refraction included) on the
     * very path the scene draws: the scene stands its Sun on them. (The prayer times' Shuruq and Maghrib are the same
     * moments for most calculation methods, but some add minutes of caution to Maghrib: the drawing needs the Sun's own.)
     */
    fun sunEvents(path: SunPath, date: LocalDate, zone: ZoneId): List<Pair<Prayer, Instant>> {
        fun up(t: Instant) = path.elevationAt(t) > HORIZON
        fun cross(a: Instant, b: Instant): Instant? {
            val up0 = up(a)
            if (up0 == up(b)) return null
            var lo = a.epochSecond; var hi = b.epochSecond
            while (hi - lo > 1) { val m = (lo + hi) / 2; if (up(Instant.ofEpochSecond(m)) == up0) lo = m else hi = m }
            return Instant.ofEpochSecond(hi)
        }
        val noon = path.samples.maxByOrNull { it.second }?.first ?: 0.5
        val noonAt = path.start.plusMillis(((path.end.toEpochMilli() - path.start.toEpochMilli()) * noon).toLong())
        return listOfNotNull(cross(path.start, noonAt)?.let { Prayer.SHURUQ to it }, cross(noonAt, path.end)?.let { Prayer.MAGHRIB to it })
    }

    /**
     * The moment of the day the view faces (a fraction of it): [at] itself, so the Sun stands in the middle of the screen,
     * when it is within [FACE_SUN] degrees of the horizon on a day it rises and sets; null (the scenery's own view)
     * otherwise.
     */
    fun facing(path: SunPath, events: List<Pair<Prayer, Instant>>, at: Instant): Double? {
        if (events.size < 2) return null
        val el = path.elevationAt(at)
        return if (abs(el) <= FACE_SUN) path.fraction(at) else null
    }

    /**
     * (0.38) The top of the Sun's and the Moon's arch (a part of the screen's height), where the Sun stands at its highest:
     * [SUN_UNDER_WORDS] under the foot of the prayer's words ([wordsFoot]; 0 before they are measured), so that the name
     * and its line are never written over the disc (the owner, 15 Dec: Dhuhr's Sun stood behind "Dhuhr"); never higher
     * than 0.37's [ARC_TOP], nor so low that the arch is shorter than [ARCH_LEAST] over the land's edge ([horizon]).
     */
    fun arcTop(wordsFoot: Float, horizon: Float): Float = maxOf(ARC_TOP, minOf(wordsFoot + SUN_UNDER_WORDS, horizon - ARCH_LEAST))

    const val ARC_TOP = 0.16f
    const val SUN_UNDER_WORDS = 0.07f
    const val ARCH_LEAST = 0.22f

    /**
     * (16 December 2026) The arch's top for a screen whose Adhan words stand at [words] (their middle, a part of the
     * screen's height), so that the Sun of the moment stands clear of them: [top] itself when it does already (most of the
     * day; always at night, at sunrise and at sunset); otherwise the top that puts it just above them (in the open sky
     * between them and the prayer's name and time, which end at [nameFoot]), or where that cannot be, just under them
     * (where the reply's pane comes and goes), within [HIGHEST_TOP] (the ringing screen draws no path: only where the Sun
     * stands counts) and the arch's least height over [horizon]; where neither can be, as far from them as those bounds
     * allow. [sunAt]: where the Sun stands (a part of the height) on the arch with a given top.
     */
    fun clearOfWords(top: Float, horizon: Float, words: Float, nameFoot: Float, sunAt: (Float) -> Float): Float {
        val y0 = sunAt(top)
        val lo = words - CLEAR_ABOVE; val hi = words + CLEAR_BELOW
        if (y0.isNaN() || y0 <= lo || y0 >= hi) return top
        // (On the arch the Sun's height is a straight line in its top: base - (base - top) * sin(pi u).)
        val probe = if (top + 0.05f <= horizon - ARCH_LEAST) top + 0.05f else top - 0.05f
        val s = (sunAt(probe) - y0) / (probe - top)
        if (!(s > 0.05f)) return top
        val base = (y0 - s * top) / (1 - s)
        val least = horizon - ARCH_LEAST
        // (Where the arch cannot reach that far, within its bounds, it goes as far as it can, the way that leaves the Sun
        // furthest from the words.)
        val tops = listOf(lo - 0.005f, hi + 0.005f).filter { it > nameFoot + 0.03f && it < horizon }
            .map { y -> (base - (base - y) / s).coerceIn(HIGHEST_TOP, least) }
        val clear = tops.firstOrNull { t -> sunAt(t).let { !it.isNaN() && (it <= lo || it >= hi) } }
        if (clear != null) return clear
        val far = tops.maxByOrNull { t -> sunAt(t).let { if (it.isNaN()) -1f else abs(it - words) } } ?: return top
        return if (abs(sunAt(far) - words) > abs(y0 - words)) far else top
    }

    /** The Sun's disc, with the brightest of its glare, kept this far above the middle of the Adhan's words, and below it. */
    const val CLEAR_ABOVE = 0.085f
    const val CLEAR_BELOW = 0.095f
    /** The highest the arch's top goes to keep the Sun clear of the words. */
    const val HIGHEST_TOP = 0.06f
    private const val HORIZON = -0.8333
    /** The Sun this near the horizon (degrees, over or under it): the screen faces it. */
    const val FACE_SUN = 12.0
}

/** (16 December 2026) How long the scene takes to come in over the screen's own sky when the screen was shown first. */
private const val REVEAL_MS = 1000f
/** The most it comes in by in one frame: at least 12 frames, however slow they are. */
private const val REVEAL_STEP = 1f / 12f

/** The page the scene comes in from: the night's own blue. */
private val PAGE = Color(0xFF0B1426)
