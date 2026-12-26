package com.noor.app.ui.onboarding

import androidx.compose.animation.core.withInfiniteAnimationFrameNanos
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SimpleSkyLayer
import com.noor.app.ui.today.SkyGeometry
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.Terrain
import com.noor.app.ui.today.sunDiscShown
import com.noor.app.ui.theme.Sky
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * The welcome's sky (0.33): the home screen's own sky, alive. Until 0.32 the welcome stood on a picture of its own
 * (the Earth's edge at first light) and told in words what Minhad is; now it shows it: the sky of a day as the home
 * screen draws it (its low graphics, [SimpleSkyLayer]: one gradient, the Sun, the Moon, the stars and the dunes as
 * flat silhouettes; no shader, no picture to load, so it is there in the first frame on any phone), with the Sun's
 * path across it and the day's prayers on the path. On the cover the day passes by itself, and follows the finger
 * (the home screen's own gesture); on the pages after it the Sun stands at a moment of its own (the morning for the
 * place, the hour before sunset for the Adhan), and on the way out it goes to the hour it really is.
 *
 * The day shown is a model day, worked out by the app's own engine: Makkah on 19 April 2026 (a spring day: the Sun
 * rises a little north of east, so the arch is broad, three quarters of the screen across; that evening a two-day-old
 * crescent hangs over the sunset). It never shows a time of day in figures, so it claims nothing about the user's
 * own times.
 */
internal object WelcomeDay {
    val scene: SkyScene by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val zone = ZoneId.of("Asia/Riyadh")
        val date = LocalDate.of(2026, 4, 19)
        val point = GeoPoint(21.4225, 39.8262)
        val config = WatchConfig(point = point, zoneId = zone.id, placeEn = "", placeAr = null, fromGps = false, profileId = Profiles.MWL.id, asrSchool = null,
            highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = config.day(date)
        val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
        val path = SunPath.of(date, point, zone)
        SkyScene(path, events, path.start.plusSeconds(12 * 3600L), Prayer.DHUHR, hijriDay = HijriDate.of(date, 0).day, southernHemisphere = false,
            terrain = Terrain.DUNES, seed = 1L, landSeed = LAND, latitude = point.latitude, longitude = point.longitude)
    }

    /** For tests: what time it is (the place's next prayer, and where the way out takes the day). */
    @Volatile var clockForTests: (() -> java.time.Instant)? = null
    fun now(): java.time.Instant = clockForTests?.invoke() ?: java.time.Instant.now()

    /** The lie of the welcome's dunes (chosen on the renders: a long quiet line, lower in the middle). */
    private const val LAND = 41L

    /** The day's events as fractions of the day, in order. */
    val events: List<Pair<Prayer, Double>> by lazy(LazyThreadSafetyMode.PUBLICATION) { scene.events.map { it.first to scene.path.fraction(it.second) } }

    fun at(p: Prayer): Double = events.first { it.first == p }.second

    /** (26 December 2026) How deep under the horizon Fajr's and Isha's marks stand on the Sun's constant curve, in shares of the arch: the land they need. */
    val marksDeep: Float by lazy(LazyThreadSafetyMode.PUBLICATION) {
        val g = SkyGeometry(scene, 1000f, 500f, 200f, 900f)
        (maxOf(g.y(0.0, at(Prayer.FAJR)), g.y(0.0, at(Prayer.ISHA))) - 500f) / 300f
    }

    /** Whose time it is at [fraction] of the day (before Fajr: still the night's Isha). */
    fun prayerAt(fraction: Double): Prayer = events.lastOrNull { it.second <= fraction }?.first ?: Prayer.ISHA

    /** Where the day begins on the cover: the last of the night, a little before Fajr. */
    val dawn: Double get() = at(Prayer.FAJR) - 0.022
    /** The cover without motion: a morning, the Sun just up. */
    val still: Double get() = at(Prayer.SHURUQ) + 0.016
    /** The place's page: the middle of the morning. */
    val morning: Double get() = at(Prayer.SHURUQ) + 0.46 * (at(Prayer.DHUHR) - at(Prayer.SHURUQ))
    /** The Adhan's page: the hour before sunset. */
    val evening: Double get() = at(Prayer.MAGHRIB) - 0.017

    /**
     * (0.33 review) Where the Sun stands on the model day once a place is known: between the marks of the prayer whose
     * time it is there ([since]) and the next ([next], the one the place's header names), [progress] of the way from
     * one to the other, as it really is at that place. So the next mark ahead of the Sun is always the prayer the header
     * names, and the Sun is where the hour is: the review found "Asr · 3:09 PM" over a Sun low in the morning (the
     * place's moment) and then near sunset (the Adhan's). The model day's own clock times are not the place's, so the
     * Sun is placed by the prayers, not by the clock.
     */
    fun between(since: Prayer, next: Prayer, progress: Double): Double {
        val a = at(since)
        var b = at(next)
        if (b <= a) b += 1.0
        val x = a + progress.coerceIn(0.0, 1.0) * (b - a)
        return x - floor(x)
    }

    /**
     * Where the day goes on the way out: the start of the time it really is, so that the home screen's own sweep
     * (from the start of the current prayer's time to this moment, `OpeningSky.startFraction`) goes on from there.
     * [clock] is the fraction of the day it is on the user's clock.
     */
    fun handOver(clock: Double): Double {
        val now = clock.coerceIn(0.0, 1.0)
        val prev = events.map { it.second }.filter { it < now }.maxOrNull() ?: (now - 3.0 / 24)
        return prev.coerceIn(now - 6.0 / 24, now - 50.0 / 1440).coerceAtLeast(0.0)
    }

    /** How fast the day passes on the cover (days a second): the day in about fourteen seconds, the night in four. */
    fun pace(fraction: Double): Double {
        val el = scene.elevationAt(fraction)
        val night = ((-6.0 - el) / 10.0).coerceIn(0.0, 1.0)
        return 0.044 * (1.0 + 2.4 * night * night * (3 - 2 * night))
    }
}

/**
 * The moment the welcome's sky shows, and what moves it: by itself round the day ([loop]), to a moment and at rest
 * there ([rest]), or after the finger ([grab], [dragTo], [release]). One value, read while drawing; nothing is
 * recomposed by it but the sky's own picture.
 *
 * It moves as a weight on a spring (critically damped: it arrives, it does not bounce), so a change of mind in the
 * middle of a move (back, forward, the finger) carries its speed on. The day is a circle: every move takes the
 * shorter way round. At rest nothing asks for a frame.
 */
@Stable
internal class DayClock(start: Double) {
    /** The day unwound: 3.25 is a quarter into the fourth day. */
    private val turns = mutableDoubleStateOf(start)
    private var looping by mutableStateOf(false)
    private var target by mutableDoubleStateOf(start)
    private var fingerAt by mutableDoubleStateOf(start)
    private var speed = 0.0

    /** The fraction of the day shown, 0..1. */
    val shown: Double get() = turns.doubleValue.let { it - floor(it) }
    /** The finger has the Sun. */
    var held by mutableStateOf(false)
        private set
    /** The Sun has been moved by hand at least once. */
    var touched by mutableStateOf(false)
        private set
    /** Where the clock is going when it is not looping (a fraction of the day). */
    val goal: Double get() = target - floor(target)

    private fun near(fraction: Double): Double {
        val x = turns.doubleValue
        var d = (fraction - x) % 1.0
        if (d > 0.5) d -= 1.0
        if (d < -0.5) d += 1.0
        return x + d
    }

    fun loop() { looping = true }
    fun rest(at: Double) { target = near(at); looping = false }
    fun snap(at: Double) { turns.doubleValue = near(at); target = turns.doubleValue; speed = 0.0 }
    fun grab(at: Double) { fingerAt = near(at); held = true; touched = true }
    fun dragTo(at: Double) { if (held) fingerAt = near(at) }
    fun release() { if (held) { held = false; if (!looping) target = turns.doubleValue } }

    /**
     * Runs the clock for as long as the caller lives. [motion] false ("Remove animations"): every move is made at
     * once and nothing loops. [onPass]: a prayer's mark was passed under the finger.
     */
    suspend fun run(motion: Boolean, onPass: (Prayer) -> Unit = {}) {
        if (!motion) {
            snapshotFlow { if (held) fingerAt else target }.collect { to ->
                val from = shown
                turns.doubleValue = to; speed = 0.0
                if (held) passed(from, shown)?.let(onPass)
            }
            return
        }
        var last = -1L
        while (true) {
            if (!held && !looping && abs(turns.doubleValue - target) < 2e-4 && abs(speed) < 2e-3) {
                turns.doubleValue = target; speed = 0.0
                val was = target
                snapshotFlow { held || looping || target != was }.first { it }
                last = -1L
            }
            // (Going round by itself is an endless animation, and is asked for as one: where those are not allowed,
            // a test that waits for stillness, the day stands until it is taken somewhere.)
            val now = if (looping && !held) frameOfEndless() else withFrameNanos { it }
            if (now == null) { snapshotFlow { held || !looping }.first { it }; last = -1L; continue }
            // (A long frame does not throw the Sun across the sky: at most 34 ms a frame, as the opening's clock.)
            val dt = if (last < 0L) 0.016 else ((now - last) / 1e9).coerceIn(0.0, 0.034)
            last = now
            val from = shown
            when {
                held -> pull(fingerAt, 520.0, dt)
                looping -> {
                    speed += (WelcomeDay.pace(shown) - speed) * min(1.0, dt * 3.5)
                    turns.doubleValue += speed * dt
                }
                else -> pull(target, 30.0, dt)
            }
            if (held) passed(from, shown)?.let(onPass)
        }
    }

    private fun pull(to: Double, stiffness: Double, dt: Double) {
        val x = turns.doubleValue
        speed += (-stiffness * (x - to) - 2.0 * sqrt(stiffness) * speed) * dt
        turns.doubleValue = x + speed * dt
    }

    private fun passed(from: Double, to: Double): Prayer? {
        if (abs(to - from) > 0.5) return null
        val lo = min(from, to); val hi = maxOf(from, to)
        return WelcomeDay.events.firstOrNull { it.second > lo && it.second <= hi }?.first
    }
}

/** The next frame of an endless animation, or null where endless animations are not allowed (and the caller lives on). */
internal suspend fun frameOfEndless(): Long? = try { withInfiniteAnimationFrameNanos { it } } catch (e: kotlin.coroutines.cancellation.CancellationException) {
    kotlin.coroutines.coroutineContext.ensureActive(); null
}

/** Where the sky's parts stand in its box, in fractions of its height (as the home screen's [SceneLayout]). */
internal fun stageLayout(arcTop: Float, horizon: Float, ground: Float) = SceneLayout(cloudTop = arcTop, arcTop = arcTop, horizon = horizon, ground = ground)

/** The welcome sky's geometry in a box of [w] x [h] px (the one [WelcomeSky] draws with). */
/** (16 December 2026) [sunR]: the welcome's disc (7.5 dp, [WELCOME_DISC_DP]) in px: its path is the disc's centre's own. */
internal fun welcomeGeometry(layout: SceneLayout, w: Float, h: Float, sunR: Float = 0f) = SkyGeometry(WelcomeDay.scene, w, h * layout.horizon, h * layout.arcTop, h * layout.ground, sunR)
/** The welcome's Sun's disc (dp). */
internal const val WELCOME_DISC_DP = 7.5f * com.noor.app.ui.today.SunDisc.SCALE

/**
 * (0.33 review) Where the cover's tag (whose time it is) stands: beside the Sun, on the inside of its arch, so that the
 * name is read with the Sun it belongs to (until then it stood in the middle of the sky, far from a Sun rising at the
 * arch's foot: "Shuruq" alone in the sky, worst on a phone on its side). It follows the Sun along the path, under the
 * finger too; deep in the night, where the Sun is far under the land or off the screen, it goes back to the middle of
 * the arch ([slot]), smoothly. Always inside the sky's box, above the horizon, clear of the Sun's disc and its ring.
 */
internal object SunTag {
    /** Between the Sun's centre and the tag's nearest edge (the Sun's ring reaches 16 dp; the arch's line clears it). */
    const val GAP_DP = 26f
    /** Kept from the box's sides, and above the horizon. */
    private const val SIDE_DP = 12f
    private const val LAND_DP = 10f

    /** Where the tag's centre stands for the Sun at [fraction] of the day (px; [slot] its place in the night). */
    fun centre(g: SkyGeometry, fraction: Double, tagW: Float, tagH: Float, slot: Offset, dp: Float): Offset {
        val el = WelcomeDay.scene.elevationAt(fraction)
        val sun = Offset(g.x(fraction), g.y(el, fraction))
        // Inward: towards a point inside the arch, two fifths of its height over the horizon.
        val inner = Offset(g.width / 2f, g.horizonY - (g.horizonY - g.arcTopY) * 0.4f)
        val v = inner - sun
        val len = v.getDistance()
        val n = if (len > 1f) v / len else Offset(0f, 1f)
        val reach = abs(n.x) * tagW / 2f + abs(n.y) * tagH / 2f
        val beside = sun + n * (GAP_DP * dp + reach)
        val side = SIDE_DP * dp
        val held = Offset(
            beside.x.coerceIn(tagW / 2f + side, (g.width - tagW / 2f - side).coerceAtLeast(tagW / 2f + side)),
            beside.y.coerceIn(tagH / 2f + side, (g.horizonY - tagH / 2f - LAND_DP * dp).coerceAtLeast(tagH / 2f + side)),
        )
        // The night: from 4 degrees under the horizon to 14, it goes to the middle of the arch.
        val night = ((-4.0 - el) / 10.0).coerceIn(0.0, 1.0).toFloat().let { it * it * (3 - 2 * it) }
        return Offset(held.x + (slot.x - held.x) * night, held.y + (slot.y - held.y) * night)
    }
}

private val PathLine = Color.White
private val PathGold = Sky.SunGlow
private val MarkRim = Color(0xFF0B1020)
private val Deep = Color(0x40000A24)

/**
 * The sky of the welcome in its box: the home screen's low sky at the clock's moment (the Sun, the Moon, the stars,
 * the dunes flowing into [page] at its foot) and, over it, the Sun's path with the day's prayers.
 *
 * - The part of the path the Sun has travelled is gold; each prayer's mark turns gold as the Sun passes it, and a
 *   ring of light leaves it (drawn from the moment shown itself, so it plays the same under the finger, forward
 *   and back).
 * - [interactive]: a finger dragged across the sky takes the Sun along its path, as on the home screen.
 * - [beacon] 0..1: "you are here" on the land (the place's page); [found] 0..1 a ring of light going out from it once,
 *   when the place is known. [breath] 0..1 turns endlessly while ambient motion is allowed (the Sun's ring breathes,
 *   the beacon's rings go out); below 0 they are still.
 * - [starless]: where Minhad's mark and name stand, a piece of the sky without stars.
 * - Never mirrored: the Sun rises on the left in every language (the owner, 18 November 2026).
 */
@Composable
internal fun WelcomeSky(
    clock: DayClock,
    layout: SceneLayout,
    page: Color,
    description: String,
    prayerName: (Prayer) -> String,
    modifier: Modifier = Modifier,
    interactive: Boolean = false,
    pathShown: () -> Float = { 1f },
    beacon: () -> Float = { 0f },
    found: () -> Float = { 0f },
    breath: () -> Float = { -1f },
    starless: () -> Rect = { Rect.Zero },
) {
    val scene = remember { WelcomeDay.scene }
    val geometry = remember { arrayOfNulls<SkyGeometry>(1) }
    Box(
        modifier
            .clipToBounds()
            .semantics(mergeDescendants = true) {
                contentDescription = description
                stateDescription = prayerName(WelcomeDay.prayerAt(clock.shown))
                if (interactive) {
                    progressBarRangeInfo = ProgressBarRangeInfo(clock.shown.toFloat(), 0f..1f)
                    setProgress { v -> clock.snap(v.toDouble().coerceIn(0.0, 0.999)); true }
                }
            }
            .then(if (interactive) Modifier.pointerInput(clock) {
                detectHorizontalDragGestures(
                    onDragStart = { at -> geometry[0]?.let { clock.grab(it.fractionAt(at.x)) } },
                    onDragEnd = { clock.release() }, onDragCancel = { clock.release() },
                ) { change, _ -> geometry[0]?.let { clock.dragTo(it.fractionAt(change.position.x)) } }
            } else Modifier),
    ) {
        Picture(clock, scene, layout, page, starless)
        Box(Modifier.fillMaxSize().drawWithCache {
            val w = size.width; val h = size.height
            val g = SkyGeometry(scene, w, h * layout.horizon, h * layout.arcTop, h * layout.ground, WELCOME_DISC_DP.dp.toPx())
            geometry[0] = g
            val horizonY = h * layout.horizon
            fun at(f: Double) = Offset(g.x(f), g.y(scene.elevationAt(f), f))
            // The arch (sunrise to sunset) as one line; the night's part of the path as dots, every 7 dp along it.
            val arch = Path()
            var first = true
            // (16 December 2026) Between where the path, the disc's centre's own, crosses the horizon: at the true sunrise and
            // sunset it is the disc's radius under it, where an arch drawn to g.rise and g.set ran on into the land.
            for (f in g.pathFractions) if (f >= g.dayFrom && f <= g.dayTo) { val p = at(f); if (first) { arch.moveTo(p.x, p.y); first = false } else arch.lineTo(p.x, p.y) }
            // (The night's part: from Fajr up to the sunrise and from the sunset down to Isha, and a few fainter dots
            // beyond each, where the path goes on down into the night.)
            val dots = ArrayList<Offset>(); val tails = ArrayList<Offset>()
            val gap = 7.dp.toPx()
            val fajr = WelcomeDay.at(Prayer.FAJR); val isha = WelcomeDay.at(Prayer.ISHA)
            fun dotted(fs: List<Double>, tail: (Double) -> Boolean) {
                var prev: Offset? = null; var run = gap / 2
                for (f in fs) {
                    val p = at(f)
                    prev?.let { q -> run += (p - q).getDistance(); if (run >= gap) { (if (tail(f)) tails else dots) += p; run = 0f } }
                    prev = p
                }
            }
            dotted(g.pathFractions.filter { it <= g.dayFrom && it >= fajr - 0.016 }.reversed()) { it < fajr }
            dotted(g.pathFractions.filter { it >= g.dayTo && it <= isha + 0.016 }) { it > isha }
            val marks = WelcomeDay.events.map { (p, f) -> Triple(p, f, at(f)) }
            // The sky a little deeper overhead than the home screen's (most at the top, nothing at the horizon), so that
            // the small words written on it keep their contrast at noon (WelcomeDesignTest measures it at every hour).
            // (Held through the upper half, where the mark's small Latin name stands: 4.5:1 at the brightest hours, the
            // sunrise's and the sunset's pale tops, which the first measure missed by a little.)
            val deep = Brush.verticalGradient(0f to Deep, 0.5f to Deep, 1f to Deep.copy(alpha = 0f), startY = 0f, endY = horizonY)
            onDrawBehind {
                drawRect(deep, size = Size(w, horizonY))
                val shown = pathShown()
                if (shown <= 0f) return@onDrawBehind
                val f = clock.shown
                val el = scene.elevationAt(f)
                val up = sunDiscShown(el)
                val sun = at(f)
                // (What the Sun has travelled is forgotten through the night: at midnight the path is plain again.)
                val gold = (1f - ((f - isha - 0.02) / (0.97 - isha - 0.02)).toFloat().coerceIn(0f, 1f)).let { it * it * (3 - 2 * it) }
                val discR = WELCOME_DISC_DP.dp.toPx()
                val disc = Offset(g.discX(f, discR), g.discY(f, discR))
                // (Polish hunt, 15 December 2026) The path passes behind the risen Sun, never across it: the gold of the
                // way travelled, cut where the Sun is, lay over half its disc (white on one side, gold on the other).
                val hole = Path().apply { if (up > 0.01f) addOval(androidx.compose.ui.geometry.Rect(disc, discR * up + 1.dp.toPx())) }
                clipPath(hole, androidx.compose.ui.graphics.ClipOp.Difference) {
                    drawPoints(dots, PointMode.Points, PathLine.copy(alpha = 0.36f * shown), 2.dp.toPx(), StrokeCap.Round)
                    drawPoints(tails, PointMode.Points, PathLine.copy(alpha = 0.16f * shown), 2.dp.toPx(), StrokeCap.Round)
                    drawPath(arch, PathLine.copy(alpha = 0.40f * shown), style = Stroke(1.5.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    if (gold > 0.01f) clipRect(right = sun.x) {
                        drawPoints(dots, PointMode.Points, PathGold.copy(alpha = 0.80f * shown * gold), 2.dp.toPx(), StrokeCap.Round)
                        drawPath(arch, PathGold.copy(alpha = 0.20f * shown * gold), style = Stroke(6.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                        drawPath(arch, PathGold.copy(alpha = shown * gold), style = Stroke(2.25.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
                    }
                }
                for ((_, mf, at) in marks) {
                    val since = (f - mf).toFloat()
                    val passed = if (since >= 0f) gold else 0f
                    // (Polish hunt, 15 December 2026) A mark the risen Sun stands on gives way to it: the cover without
                    // motion showed the Shuruq mark's rim and dot half under the Sun and its ring, two suns at a glance.
                    val clear = 1f - up * (1f - (((at - disc).getDistance() - discR - 9.dp.toPx()) / 12.dp.toPx()).coerceIn(0f, 1f))
                    val seen = shown * clear
                    // The ring of light: out from the mark over the first half hour after the Sun has reached it.
                    val ring = since / 0.024f
                    if (ring in 0f..1f) drawCircle(PathGold.copy(alpha = 0.75f * (1f - ring) * (1f - ring) * seen), (4f + 16f * ring).dp.toPx(), at, style = Stroke(1.5.dp.toPx()))
                    val swell = if (ring in 0f..1f) 1f + 0.5f * sin(ring * PI.toFloat()) else 1f
                    drawCircle(MarkRim.copy(alpha = 0.28f * seen), 4.75.dp.toPx() * swell, at)
                    drawCircle(Sky.mix(Color.White, PathGold, passed).copy(alpha = seen), 3.25.dp.toPx() * swell, at)
                }
                // The Sun's ring: round the disc while it is up (it breathes: it can be taken), and alone where the
                // Sun is under the horizon, so the path always shows where the Sun is.
                val b = breath().let { if (it < 0f) 0.5f else 0.5f - 0.5f * kotlin.math.cos(it * 2f * PI.toFloat()) }
                if (up > 0f && interactive) drawCircle(Color.White.copy(alpha = (0.50f - 0.26f * b) * up * shown), (12.5f + 3.5f * b).dp.toPx(), disc, style = Stroke(1.5.dp.toPx()))
                // (Deep in the night, where the path runs off the screen's side, it fades out before it reaches the
                // edge: never a ring cut in half by the frame, as the first renders had it at one in the morning.)
                val inside = ((minOf(sun.x, w - sun.x) - 10.dp.toPx()) / 22.dp.toPx()).coerceIn(0f, 1f)
                val under = (1f - up) * inside * shown
                if (under > 0f) {
                    drawCircle(MarkRim.copy(alpha = 0.30f * under), 8.dp.toPx(), sun)
                    drawCircle(PathGold.copy(alpha = under), 6.dp.toPx(), sun, style = Stroke(2.dp.toPx()))
                    drawCircle(PathGold.copy(alpha = 0.9f * under), 2.dp.toPx(), sun)
                }
                val here = beacon()
                if (here > 0f) beacon(Offset(w / 2f, horizonY + min(30.dp.toPx(), (h - horizonY) * 0.36f)), here, found(), breath())
            }
        })
    }
}

/** The sky's own picture: the one part that is composed again as the moment changes (it hands the moment on to the draw). */
@Composable
private fun Picture(clock: DayClock, scene: SkyScene, layout: SceneLayout, page: Color, starless: () -> Rect) {
    SimpleSkyLayer(scene, layout, clock.shown, page, rtl = false, parallax = { 0f }, modifier = Modifier.fillMaxSize(), starless = starless)
}

/**
 * "You are here": a point of light on the land, with rings lying on the ground round it (drawn flat, as seen from
 * where one stands). [presence] 0..1 brings it in; [found] 0..1 sends one bright ring out; [phase] as [WelcomeSky]'s breath.
 */
private fun DrawScope.beacon(at: Offset, presence: Float, found: Float, phase: Float) {
    val flat = 0.34f
    fun ground(r: Float, alpha: Float, width: Float) {
        if (alpha <= 0.003f) return
        drawOval(Color.White.copy(alpha = alpha.coerceIn(0f, 1f)), Offset(at.x - r, at.y - r * flat), Size(2 * r, 2 * r * flat), style = Stroke(width))
    }
    val hair = 1.25.dp.toPx()
    ground(34.dp.toPx(), 0.30f * presence, hair)
    ground(62.dp.toPx(), 0.15f * presence, hair)
    if (phase >= 0f) ground((16f + 70f * phase).dp.toPx(), 0.55f * sin(phase * PI.toFloat()) * presence, hair * 1.3f)
    if (found > 0f && found < 1f) ground((16f + 130f * found).dp.toPx(), 0.9f * (1f - found) * presence, hair * 2f)
    val lift = 10.dp.toPx()
    val head = Offset(at.x, at.y - lift)
    drawOval(Color.Black.copy(alpha = 0.22f * presence), Offset(at.x - 7.dp.toPx(), at.y - 2.dp.toPx()), Size(14.dp.toPx(), 4.dp.toPx()))
    drawCircle(Color.White.copy(alpha = 0.20f * presence), 17.dp.toPx() * (0.6f + 0.4f * presence), head)
    drawCircle(Color.White.copy(alpha = presence), 9.dp.toPx() * (0.6f + 0.4f * presence), head)
    drawCircle(Color(0xFFDDA450).copy(alpha = presence), 6.dp.toPx() * (0.6f + 0.4f * presence), head)
}

/** For tests: the part of the sky's box that never holds the land or the path's night (above the horizon). */
internal fun skyPart(box: Rect, layout: SceneLayout) = Rect(box.left, box.top, box.right, box.top + box.height * layout.horizon)
