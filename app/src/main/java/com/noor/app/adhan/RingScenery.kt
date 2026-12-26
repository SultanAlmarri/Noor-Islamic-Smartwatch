package com.noor.app.adhan

import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawing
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
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.unit.dp
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.sky.Biome
import com.noor.app.sky.Observed
import com.noor.app.sky.RealSkyFrame
import com.noor.app.sky.SkyDirector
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
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.SunLift
import com.noor.app.ui.today.mediumSkyState
import com.noor.app.ui.today.skyBiomeOf
import com.noor.app.ui.today.SunPaths
import com.noor.app.ui.today.terrainFor
import com.noor.prayer.GeoPoint
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import com.noor.prayer.geo.dayIn
import kotlinx.coroutines.delay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.sin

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

/**
 * (26 December 2026) The words of what rings (its sign, its name, the time, the line under it): their top and foot, parts of the
 * screen's height, and half their width, a part of its width (they stand in the middle).
 */
internal data class RingWordsBox(val top: Float, val foot: Float, val half: Float)

/** (26 December 2026) Where those words stand, given by RingScreen as [LocalRingWords] is; null until they are first laid out. */
internal val LocalRingWordsBox = androidx.compose.runtime.compositionLocalOf<androidx.compose.runtime.State<RingWordsBox?>?> { null }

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
                         hidden: () -> Boolean = { false },
                         /** (16 December 2026) The moment to show at first (epoch ms; 0: now): the scene's picture is drawn ahead for its ring's. */
                         atMs: Long = 0L,
                         /** (16 December 2026) The scene's picture for this moment ([RingPicture]): the first frame, whole, under the live scene. */
                         picture: RingPicture.Shown? = null,
                         /** (16 December 2026) This ring's kind of layout ([RingPicture.key]): where the screen lays its scene out is kept under it. */
                         frameKey: String? = null,
                         /** (16 December 2026) The layout to draw with, in place of the screen's (the picture is drawn with the one kept). */
                         fixed: RingPicture.Frame? = null,
                         /** (16 December 2026) The live scene may be composed (the day's weather has been read); until then only the picture. */
                         liveReady: Boolean = true,
                         /** (23 December 2026) What rings, kept with the layout ([RingPicture.Shape]) so the screen can be laid out ahead in another language. */
                         shape: RingPicture.Shape? = null) {
    val context = LocalContext.current
    @Suppress("UNUSED_VARIABLE") val autoNow = SkyLevels.autoLevel.value   // (read: a step down recomposes, as on the home screen)
    val level = SkyLevels.resolve(context, place.graphics)
    val real = level == SkyLevel.HIGH && RealSky.usable(context, place.graphics) && RealSky.unusable.intValue == 0
    val simple = level == SkyLevel.LOW
    // The moment shown: now, by the clock, each second. (Debug builds only: RingDebug.skyAtMs shows another moment of the
    // day, moving on from when the screen opened as the clock does, for pictures of every prayer's scene.)
    val opened = remember { System.currentTimeMillis() }
    val shift = remember { (atMs.takeIf { it > 0 } ?: RingDebug.skyAtMs.takeIf { it > 0 })?.let { it - opened } ?: 0L }
    // (16 December 2026) The picture serves only a scene made from the same things: the place, scenery, level, weather.
    // The live scene is then laid out as the picture was (the layout kept from this kind of ring, measured on this screen).
    val rtl = androidx.compose.ui.platform.LocalLayoutDirection.current == androidx.compose.ui.unit.LayoutDirection.Rtl
    // (The day's weather may not be read yet: reading it took 3.4 s on a busy phone, and the screen waited for it. The
    // picture is shown at once if all else is the same; the weather is checked once it has been read, below.)
    val pic = remember {
        picture?.takeIf { p ->
            val look = RingPicture.look(place, level.name, Observed.today.value?.key)
            val ok = RingPicture.sameScene(p.meta.look, look, weather = liveReady) && p.meta.frame.rtl == rtl && (frameKey == null || p.meta.key.substringAfter('|') == frameKey.substringAfter('|')) &&
                (p.meta.key.startsWith("ALARM|") == frameKey?.startsWith("ALARM|"))
            if (!ok) {
                val apart = RingPicture.apart(p.meta.look, look)
                android.util.Log.i("NoorRing", "Picture not for this scene (${p.meta.key} / $frameKey; another $apart)")
            }
            ok
        }
    }
    val kept = fixed ?: pic?.meta?.frame
    val liveHorizon = horizon; val liveFoot = wordsFoot
    @Suppress("NAME_SHADOWING") val horizon = kept?.horizon ?: horizon
    @Suppress("NAME_SHADOWING") val wordsFoot = kept?.wordsFoot ?: wordsFoot
    val nowMs by produceState(System.currentTimeMillis() + shift) {
        while (true) { delay(1000 - System.currentTimeMillis() % 1000); value = System.currentTimeMillis() + shift }
    }
    val at = Instant.ofEpochMilli(nowMs)
    val date = at.dayIn(place.zone)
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
    val liveWords = LocalRingWords.current?.floatValue ?: 0f
    val wordsAt = kept?.wordsAt ?: liveWords
    val liveBox = LocalRingWordsBox.current?.value
    val wordsBox = if (kept != null) kept.box else liveBox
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
            // (26 December 2026) Then so that the Moon stands clear of the name and the time, and on an alarm the Sun ([RingSkyPlan.clearOfName]):
            // once too, when they are first laid out, so that the sky never moves because a minute's figures are wider.
            val laid = remember(layout, wordsAt, h, w, wordsBox != null) {
                if (h <= 0f || w <= 0f) layout
                else {
                    // (16 December 2026: the path of the disc this level draws, as LivingSky works it out: SunDisc.)
                    val geometry = { t: Float -> SkyGeometry(scene, w, h * layout.horizon, h * t, h * layout.ground,
                        com.noor.app.ui.today.SunDisc.radius(real, simple, android.os.Build.VERSION.SDK_INT >= 33, w, density.density)) }
                    val words = if (wordsAt > 0f) wordsAt / h else 0f
                    val top = if (words <= 0f) layout.arcTop else RingSkyPlan.clearOfWords(layout.arcTop, layout.horizon, words, wordsFoot) { t -> geometry(t).y(0.0, display) / h }
                    val clear = if (wordsBox == null) top
                        else RingSkyPlan.clearOfName(top, layout.horizon, RingSkyPlan.covered(scene, display, w, h, wordsBox, words, geometry))
                    if (words <= 0f && clear == layout.arcTop) layout else layout.copy(words = words, arcTop = clear)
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
            // (16 December 2026) Where this screen laid its scene out, kept for this kind of ring ([RingPicture.record]).
            // (23 December 2026) With the window's own bars and density, read where the screen reads them (its insets).
            val safe = androidx.compose.foundation.layout.WindowInsets.safeDrawing
            if (frameKey != null && fixed == null) LaunchedEffect(ready) {
                if (ready && w > 0f && h > 0f) RingPicture.record(context, frameKey, RingPicture.Frame(w.toInt(), h.toInt(), liveHorizon, liveFoot, liveWords, rtl, liveBox),
                    RingPicture.Bars(w.toInt(), h.toInt(), context.resources.displayMetrics.densityDpi, safe.getLeft(density, androidx.compose.ui.unit.LayoutDirection.Ltr),
                        safe.getTop(density), safe.getRight(density, androidx.compose.ui.unit.LayoutDirection.Ltr), safe.getBottom(density)), shape)
            }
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
            // (16 December 2026, the coordinator: the screen's own sky was not yet the scene's in three ways) Under the scene,
            // the screen's own sky of the moment from this very scene ([RingSkyPlan.base]): its Sun where it stands in it, its
            // scenery's land, its weather. Worked out once a minute, as the scene is.
            val horizonPx = h * laid.horizon
            // (16 December 2026) A picture not of this scene (a setting or the weather changed since it was drawn) that the
            // screen already opened on stays under it all the same, and the live scene fades in over it: it was replaced by
            // this screen's own sky at a stroke (the dunes, seen at once, gone, then back 3 s later: seen on emulator-5562).
            val stand = if (pic == null) picture?.takeIf { it.meta.frame.rtl == rtl && (frameKey == null || it.meta.key.substringAfter('|') == frameKey.substringAfter('|')) } else null
            val base = if (pic != null || stand != null) null else remember(minute, w, h, laid.horizon, place.scenery, real, place.seasons, prefer, Observed.today.value?.key) {
                if (w <= 0f || h <= 0f) null else runCatching { RingSkyPlan.base(scene, w, h, density.density, laid, display, place, real, prefer) }.getOrNull()
            }
            // (16 December 2026) The scene's picture, when there is one: the screen is shown with it, at once, and the
            // live scene takes over over it once whole (the same moment and weather: only the clouds' glide since).
            if (pic != null) {
                androidx.compose.foundation.Image(pic.bitmap, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
                LaunchedEffect(Unit) {
                    withFrameNanos { }; withFrameNanos { }
                    if (shownAt[0] == 0L) android.util.Log.i("NoorRing", "Screen shown on the scene's picture (${pic.meta.key}, for ${Instant.ofEpochMilli(pic.meta.atMs)}, made ${(System.currentTimeMillis() - pic.meta.madeAtMs) / 1000} s ago)")
                    show()
                }
            } else if (stand != null) androidx.compose.foundation.Image(stand.bitmap, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.FillBounds)
            else if (base != null) Box(Modifier.fillMaxSize().drawBehind { drawRingBase(base, horizonPx) })
            if (pic != null && liveReady) LaunchedEffect(Unit) {
                val look = RingPicture.look(place, level.name, Observed.today.value?.key)
                if (look != pic.meta.look) {
                    val apart = RingPicture.apart(pic.meta.look, look)
                    android.util.Log.w("NoorRing", "The day's weather read is not the picture's (another $apart): the live scene takes over over it")
                }
            }
            if (liveReady) Box(Modifier.fillMaxSize().graphicsLayer { alpha = reveal.value.let { it * it * (3f - 2f * it) } }) {
                if (setup != null) RealSkyLayer(Modifier.fillMaxSize(), onPicture = { whole = true }) { bridge.frame.value?.invoke() }
                LivingSky(scene, laid, display = display, scrubbing = false, page = PAGE, description = "",
                    modifier = Modifier.fillMaxSize(), real = setup, simple = simple, pathShown = false, cloudPrefer = prefer,
                    onWhole = if (setup == null) ({ whole = true }) else null, landToFoot = true,
                    // (25 December 2026) With no picture to stand in for it, the sky and the land do not wait for the clouds.
                    cloudsLater = pic == null && stand == null && fixed == null)
            }
        }
    }
}

/** (0.37) The decisions behind the ringing screen's scene, apart from drawing so that they can be tested. */
internal object RingSkyPlan {
    /**
     * (16 December 2026) The screen's own sky under [scene] at [display] (a [w] x [h] screen of [density] laid out as [layout]): the
     * Sun where the scene stands it (as RealSkyFrame.of does: the ray through its disc, or its true height where that is
     * higher under the horizon), the land of the user's scenery, and the day's weather over that scene at the moment,
     * chosen as the scene chooses it (LivingSky: the director's weather for the scenery, with the real weather of the day
     * where it is followed and the ringing screen's preferred sets [prefer]; [real]: the high level's real sky, whose
     * scenery and year it uses, or the medium and low levels' own).
     */
    fun base(scene: SkyScene, w: Float, h: Float, density: Float, layout: SceneLayout, display: Double, place: RingPlace, real: Boolean,
             prefer: ((Int, String) -> String)?): RingBase {
        val view = SkyView(scene, w, h, density, layout, false)
        val look = SkyLook.at(scene, view, display)
        val focalPx = SunLift.FOCAL * w
        val seen = RealSkyFrame.ray(look.sunDiscX(0.0135f * focalPx), look.sunDiscY(0.0135f * focalPx), w, h, focalPx, view.horizonY, false)
        val el = look.elevation
        val az = atan2(seen[0].toDouble(), seen[2].toDouble())
        val drawAlt = if (el > 0 || look.sunHorizon != null || seen[1] > sin(Math.toRadians(el))) asin(seen[1].toDouble().coerceIn(-1.0, 1.0)) else Math.toRadians(el)
        val landBiome = Biome.of(place.scenery)
        val skyBiome = if (real) landBiome else skyBiomeOf(scene.terrain)
        val year = if (real && place.seasons) SkyDirector.yearPhase(scene.now, scene.southernHemisphere) else skyBiome.signatureYear
        val realDay = Observed.today.value?.takeIf { it.start == scene.path.start.epochSecond }
        val weather = SkyDirector.weather(scene.seed, skyBiome, year).withReal(realDay).preferring(prefer)
        val state = mediumSkyState(scene, display, look.mist, skyBiome, weather, year)
        return RingBase.of(el, RingBase.Sun(az, drawAlt), landBiome.id, RingBase.Cover(state.overcast, state.halo))
    }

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

    /**
     * (26 December 2026, seen on a real ringing screen: the Moon lay on the title of an alarm, "25 minutes before Fajr", and the F could
     * not be read) The arch's top for a screen where [covered] says how much of a name the Moon or the Sun lies on for a given
     * top (0: none): [top] itself where that is nothing (most moments); otherwise the nearest one, within [HIGHEST_TOP] and the
     * arch's least height over [horizon], where it is nothing; where there is none, the one where it is least. The whole sky
     * keeps to its one map (`MoonMap`): the Moon is never put anywhere on its own.
     */
    fun clearOfName(top: Float, horizon: Float, covered: (Float) -> Float): Float {
        var least = covered(top)
        if (least <= 0f) return top
        val lowest = horizon - ARCH_LEAST
        val tops = (generateSequence(HIGHEST_TOP) { it + TOP_STEP }.takeWhile { it < lowest } + lowest).sortedBy { abs(it - top) }
        var best = top
        for (t in tops) {
            val c = covered(t)
            if (c <= 0f) return t
            if (c < least - 1e-3f) { least = c; best = t }
        }
        return best
    }

    /**
     * (26 December 2026) How deep (parts of the screen's height) the Moon and the Sun of the moment [display] stand in the words of
     * what rings ([box]), the Moon also in the Adhan's words ([words], their middle; 0: none) and in the status bar, on the arch
     * with a given top ([geometry]). By day the pale Moon does not count.
     */
    fun covered(scene: SkyScene, display: Double, w: Float, h: Float, box: RingWordsBox, words: Float, geometry: (Float) -> SkyGeometry): (Float) -> Float {
        val at = scene.instantAt(display)
        val moon = runCatching { com.noor.prayer.astro.Moon.at(at.epochSecond + at.nano / 1e9, scene.latitude, scene.longitude) }.getOrNull()
        val el = scene.elevationAt(display)
        val night = com.noor.app.ui.today.Atmosphere.night(el).toFloat()
        fun into(y: Float, r: Float, top: Float, foot: Float): Float = minOf(y + r - top, foot - (y - r)).coerceAtLeast(0f)
        fun beside(x: Float, r: Float) = abs(x / w - 0.5f) > box.half + r / w
        return { t ->
            val g = geometry(t)
            var c = 0f
            if (el > 0.0 && !beside(g.x(display), g.sunR)) c += 2f * into(g.y(el, display) / h, SUN_BY_NAME, box.top, box.foot)
            val m = moon?.let { com.noor.app.ui.today.MoonLook.of(it, g, night) }
            if (m != null && m.visibility > MOON_COUNTS) {
                val r = m.radius * MOON_ROOM
                if (!beside(m.x, r)) c += into(m.y / h, r / h, box.top, box.foot)
                if (words > 0f) c += 0.5f * into(m.y / h, r / h, words - WORDS_HALF, words + WORDS_HALF)
                c += 0.5f * into(m.y / h, r / h, 0f, BAR)
            }
            c
        }
    }

    /** The steps in which another top is looked for. */
    private const val TOP_STEP = 0.02f
    /** The Sun's middle is kept this far from a name, as [clearOfWords] keeps it. */
    private const val SUN_BY_NAME = 0.03f
    /** The Moon's disc with a little air round it; it counts from this visibility (`MoonLook`: paler by day). */
    private const val MOON_ROOM = 1.3f
    private const val MOON_COUNTS = 0.5f
    /** Half the height of the Adhan's words, and the status bar's height. */
    private const val WORDS_HALF = 0.06f
    private const val BAR = 0.04f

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
