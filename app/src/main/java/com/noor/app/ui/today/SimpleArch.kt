package com.noor.app.ui.today

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.noor.prayer.Prayer
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * The Sun's path on the home screen (0.23, the default; since 0.27 the only one: the owner, 28 November 2026, "the sun
 * path real sky option, it just should be removed"). The owner, 18 November 2026: "the default sun path, which is
 * consistent, it should have some realism ... like where the sun rises and sets, depending on your location. But the
 * shape should not change".
 *
 * - **The shape never changes**: a half sine, `base − (base − arcTop)·sin(π·u)`, `u` the day's progress from sunrise
 *   (0) to sunset (1). Its top is always at [arcTopY], at the middle of the day; it is round there, never flat, never a loop.
 * - **Its ends are real**: sunrise and sunset sit on the horizon where the Sun really rises and sets: their azimuths from
 *   the noon Sun's, the observer facing the noon Sun ([SunPanorama]: the southern hemisphere's Sun rises on the right),
 *   on one fixed scale for every place and day: half the width is [HALF_SPAN] degrees. Anything wider is held [MARGIN]
 *   of the width from the edge. So the arch is only stretched across between the two real points: narrow in Dubai in
 *   December (sunrise about 66° from the south), wide in June (about 117°).
 * - **On the horizon that is seen** (0.27): where the scenery's far land closes the horizon all across (the green hills;
 *   [SkyScene.rim]), the ends stand on its crest at their x, not under it; elsewhere on the true horizon. The owner, 28
 *   November 2026, of the green hills: "the sun path ... It's like totally covered in the terrain. I don't feel like it's
 *   aligned with the horizon."
 * - The Sun moves along it evenly in time from sunrise to sunset.
 * - **Under the horizon, the real Sun** (0.27): from sunset to Isha and from Fajr to sunrise the path goes down as deep as
 *   the Sun really is (its apparent depression, from the SPA engine), on the arch's own vertical scale ([kArch]: the
 *   arch's height for the noon Sun's apparent elevation), so the gap from Maghrib down to Isha stands to the arch as the
 *   Sun's depth at Isha stands to its height at noon. Only where that would not fit the room under the horizon (a short
 *   winter day far north: London in December, the noon Sun 15° up and Isha 17° down) the night's scale is made smaller
 *   ([kNight] < [kArch]), the same for the morning and the evening. Fajr and Isha stand at their real azimuths (at least
 *   [GAP] of the width outside sunrise and sunset). Beyond Fajr and Isha, the deep night is carried on to the edges of
 *   the screen, going on down smoothly (never deeper than [CAP] of the room). Until 0.26 the night's part was a fixed
 *   shallow dip, its depth from the distance across: Isha sat 6 dp under Maghrib in Dubai, where the Sun is 18° down
 *   (the owner: "the path between Maghrib and Isha is too close. It's not ... astronomy accurate").
 * - **Polar day** (no sunrise or sunset, the Sun up): the arch takes the whole day, its ends at the margins at midnight
 *   (the low midnight Sun on the horizon). **Polar night** (no sunrise or sunset, the Sun down): no arch; the whole day
 *   in a dip, highest (a third of the dip down) at noon in the middle. One of the two missing (a day the Sun rises but
 *   does not set before midnight): the other mirrored about noon.
 */
internal class SimpleArch(
    private val scene: SkyScene, private val w: Float, private val horizonY: Float, private val arcTopY: Float, groundY: Float,
    /**
     * (16 December 2026) The radius (px) of the Sun's disc as it is seen at the level this path is drawn for ([SunSink]):
     * on a day of the wave the path is where that disc's centre goes ([waveY]), so the disc, the path and its marks are
     * one point. 0: a point Sun (the Moon's map, and drawings with no disc).
     */
    val sunR: Float = 0f,
) {
    /**
     * (16 December 2026) The rule this arch was made with ([SunSink.Rule.CENTRE] but in the tests' before and after), and
     * the radius its own path is drawn for. Read first: the sinks below are made while the class is set up.
     */
    private val centreRule = SunSink.ruleForTests == SunSink.Rule.CENTRE
    private val pathR: Float = if (centreRule) max(sunR, 0f) else 0f
    private val p = scene.panorama
    val travel = p.travel
    private val height = max(horizonY - arcTopY, 0f)
    /** The deepest the polar night's dip goes (px under the horizon). */
    private val dip: Float = if (groundY - horizonY > 1f) 0.5f * (groundY - horizonY) else 0.3f * height
    private val kA = 0.5f * w / HALF_SPAN.toFloat()
    /** Screen x of an azimuth [a] from the noon Sun's (degrees), on the fixed scale, held within the margins. */
    fun xOfAcross(a: Double): Float = (w / 2 + kA * a).toFloat().coerceIn(MARGIN * w, (1 - MARGIN) * w)

    /** (0.27) The seen horizon's height over the true one at screen x [x] (px; 0 without a rim), at most [MAX_RIM] of the arch. */
    fun rimAt(x: Float): Float = scene.rim?.let { min(com.noor.app.sky.HorizonRim.at(it, x / w) * w, MAX_RIM * height) } ?: 0f

    private val f: Map<Prayer, Double> = scene.events.associate { (pr, t) -> pr to scene.path.fraction(t) }
    private val noon = scene.noonFraction
    private val up = scene.path.maxElevation > -0.8333
    /**
     * (Round 12b) The day as one wave (the owner, 9 December 2026: "like a sine wave ... a cycle that starts from the
     * bottom ... the very top would be noon and the very bottom would be midnight"). On any day with a sunrise and a
     * sunset: across, time, evenly, the true midnight before at one edge, noon in the middle, the next midnight at the
     * other edge (the way the Sun goes: right to left in the southern hemisphere); up and down, the Sun's own height
     * ([waveY]). Polar days and nights keep the earlier drawing.
     */
    val wave: Boolean = up && f[Prayer.SHURUQ]?.let { it < noon } == true && f[Prayer.MAGHRIB]?.let { it > noon } == true
    /**
     * (0.37) The moment of the day in the middle of the screen: noon on the home screen; the ringing screen may turn to
     * face the rising or setting Sun ([SkyScene.centre]), so that it stands in the middle.
     */
    private val mid: Double = scene.centre?.takeIf { wave } ?: noon
    private fun waveX(t: Double): Float = (w / 2 + travel * (t - mid) * w).toFloat()
    /** (Round 12b) The wave's even time axis at [t], not held to the screen (the finger's axis, SkyGeometry.dragX). */
    fun axisX(t: Double): Float = waveX(t)
    /** The fractions of the day at the screen's two edges: the true midnights on a day of the wave, else the day's ends. */
    val edgeStart: Double get() = if (wave) mid - 0.5 else 0.0
    val edgeEnd: Double get() = if (wave) mid + 0.5 else 1.0
    /** Sunrise and sunset (fractions of the day; outside 0..1 in a polar day), and whether there is an arch at all. */
    val rise: Double; val set: Double; val arch: Boolean
    /** The Sun up all day (no sunrise or sunset): outside the arch's day it stays on the horizon. */
    private val polarDay = up && f[Prayer.SHURUQ] == null && f[Prayer.MAGHRIB] == null && scene.path.minElevation > -0.8333
    private val xRise: Float; private val xSet: Float
    init {
        val r = f[Prayer.SHURUQ]?.takeIf { it < noon }; val s = f[Prayer.MAGHRIB]?.takeIf { it > noon }
        val polar = up && r == null && s == null
        val start = if (travel > 0) MARGIN * w else (1 - MARGIN) * w
        val end = if (travel > 0) (1 - MARGIN) * w else MARGIN * w
        when {
            r != null && s != null -> { rise = r; set = s; arch = true
                xRise = if (wave) waveX(r) else xOfAcross(p.acrossAt(r)); xSet = if (wave) waveX(s) else xOfAcross(p.acrossAt(s)) }
            r != null -> { rise = r; set = 2 * noon - r; arch = true; xRise = xOfAcross(p.acrossAt(r)); xSet = w - xRise }
            s != null -> { rise = 2 * noon - s; set = s; arch = true; xSet = xOfAcross(p.acrossAt(s)); xRise = w - xSet }
            polar -> { rise = noon - 0.5; set = noon + 0.5; arch = true; xRise = start; xSet = end }
            else -> { rise = noon; set = noon; arch = false; xRise = w / 2; xSet = w / 2 }
        }
    }
    /** (0.27) Where the ends stand (px): on the horizon that is seen there ([rimAt]). */
    val baseRise: Float = horizonY - rimAt(xRise)
    val baseSet: Float = horizonY - rimAt(xSet)

    /**
     * (Round 12b) The wave's scale (px a degree): noon's height over the horizon (its apparent elevation) is the arch's.
     * (Round 12b, the tests: [SkyGeometry.apparent] is already the upper edge's visible height, 0 at the true sunrise and
     * sunset; a further + 0.8333° here counted the upper edge twice and put the path's horizon crossing where the Sun's
     * centre is 1.55° down, some 3 to 7 minutes after the true sunset: SunMarkTest, SunSinksTest. The same scale as [kArch].
     * Measured from the horizon under noon itself ([archBase]), so that noon is at the arch's top over a seen horizon too.)
     */
    private val kWave: Float by lazy { kWaveFor(0f) }
    /**
     * (16 December 2026) The wave's scale for the centre of a disc of radius [r] px: noon's centre at the arch's top, and
     * the disc's upper edge on the horizon when the Sun's is ([waveY]): the noon centre stands r + the noon height over the
     * point where the centre is at the true sunrise and sunset (r under the horizon).
     */
    private fun kWaveFor(r: Float): Float = ((archBase + r - arcTopY) / lift(noonApp, r)).toFloat()
    private val kWaveR: Float by lazy { kWaveFor(pathR) }
    /** The noon Sun's apparent height (degrees, at least half a degree): the top of the wave. */
    private val noonApp: Double by lazy { max(0.5, SkyGeometry.apparent(scene.path.maxElevation)) }
    /**
     * (16 December 2026) The bend of a disc's path ([lift]) for a disc of radius [r] px: m, the path's slope at the horizon
     * against the even scale's above [LIFT_FOOT_DEG], or 1 (the even scale) where the arch is tall enough. Chosen so that
     * at the horizon the disc's diameter stands for [LIFT_DISC_DEG] degrees of the Sun's height:
     * `2r · lift(E) / ((archBase + r − arcTop) · m) = LIFT_DISC_DEG` with lift(E) = E + (m − 1)·c ([footC]), so
     * `m = 2r (E − c) / (LIFT_DISC_DEG (archBase + r − arcTop) − 2r c)`.
     */
    private fun liftM(r: Float): Double {
        if (!centreRule || r <= 0f) return 1.0
        mLast.let { if (it.first == r) return it.second }
        val c = footC()
        val den = LIFT_DISC_DEG * (archBase + r - arcTopY) - 2.0 * r * c
        val m = if (den <= 0.0) LIFT_M_MAX else (2.0 * r * (noonApp - c) / den).coerceIn(1.0, LIFT_M_MAX)
        mLast = r to m
        return m
    }
    /** The last radius asked and its bend, together (the sky is worked out on more than one thread). */
    @Volatile private var mLast: Pair<Float, Double> = Float.NaN to 1.0
    /** How much higher than the even scale the foot lifts everything over it (degrees, for m − 1 = 1): ∫₀^min(E, F) (1 − e/F)² de. */
    private fun footC(): Double {
        val f = LIFT_FOOT_DEG
        val u = 1.0 - min(noonApp, f) / f
        return f / 3.0 * (1.0 - u * u * u)
    }
    /**
     * (16 December 2026) How high a disc of radius [r] px stands for the Sun's apparent height [e] (≥ 0), in degrees at the
     * even scale's: for a disc ([r] > 0, rule [SunSink.Rule.CENTRE]) the even scale above [LIFT_FOOT_DEG], the lowest
     * degrees bent (its slope m ([liftM]) at the horizon, easing smoothly to 1 at [LIFT_FOOT_DEG]:
     * lift'(e) = 1 + (m − 1)(1 − e/F)², which meets the even scale there with the same slope and the same bend), else e
     * itself.
     * The arch is far lower than the sky (a common phone's is 28 dp for Dubai's 41° in December), so on one even scale
     * the disc, 17 px, stood for some 15° of height: the land covered it for an hour and a quarter, a sliver of it for
     * the last half hour before the true sunset (the bench's sheets, 16 December). Bent so at its foot, the disc stands for
     * [LIFT_DISC_DEG] at the horizon: a sixth of it still shows three minutes before the true sunset (SunSinksTest), the
     * land covers it in under half an hour in Dubai (the real Sun's in about 3: it is drawn larger than it is), and its
     * pace grows smoothly towards the horizon to a glide of some 2 px a minute. With the discs 0.6 of their old size
     * ([SunDisc.SCALE]) the arch keeps some 0.6 of its height over 10° (main's: 0.75). (A foot of 6° with the full-size
     * disc 3.6° kept main's crown, but left the disc's lower part in the land for 55 minutes in December and 100 in June;
     * feet of 12° and 18° with the full-size disc were a mesa and a top hat (the lead, 16 December 2026): the disc was a
     * third of the arch's height, and no path could do all of it.)
     * (The first bend, `e0·ln(1 + e/e0)` with the disc 2.5° at the horizon, flattened the whole crown into a plateau on
     * steep sides, a top hat (the lead, 16 December 2026, of the device's frames): only the foot is bent now.)
     * On a tall arch the even scale already does that, and it is kept. The point Sun's path (r = 0: the Moon's map, the
     * opening's focus) keeps the even scale.
     */
    private fun lift(e: Double, r: Float): Double {
        val m = liftM(r)
        if (m <= 1.0) return e
        val f = LIFT_FOOT_DEG
        if (e >= f) return e + (m - 1.0) * f / 3.0
        val u = 1.0 - e / f
        return e + (m - 1.0) * f / 3.0 * (1.0 - u * u * u)
    }
    /** (16 December 2026) The path's scale at the horizon on a day of the wave (px a degree of the Sun's apparent height: the bent foot's, k·m), else NaN. */
    val kSun: Float get() = if (wave) kWaveR * liftM(pathR).toFloat() else Float.NaN
    /** (Tests) The foot's steepness against the even scale for the path's disc (1: no foot). */
    val footM: Double get() = if (wave) liftM(pathR) else 1.0
    /** (16 December 2026) How far the disc's centre stands over its place at the true sunrise and sunset (px) when the Sun's apparent height is [e] ≥ 0. */
    fun sunLiftPx(e: Double): Double = if (!wave) Double.NaN else kWaveR * lift(max(0.0, e), pathR)
    /**
     * The Sun's elevation at [t], a fraction of the day that may run past midnight on either side: the day's own samples
     * carried on, moved by the day's drift (the midnight Sun's height at the day's end against its start) so that the
     * wave runs on without a step at the clock's midnight (until the tests, a step of up to half a pixel there).
     */
    private fun elevAt(t: Double): Double {
        if (t in 0.0..1.0) return scene.elevationAt(t)
        val drift = scene.elevationAt(1.0) - scene.elevationAt(0.0)
        return if (t < 0.0) scene.elevationAt(t + 1.0) - drift else scene.elevationAt(t - 1.0) + drift
    }
    /** (Round 12b) The horizon under the wave at [t]: the seen one at sunrise and at sunset, smoothly from one to the other. */
    private fun waveBase(t: Double): Float =
        when { t <= rise -> baseRise; t >= set -> baseSet; else -> baseRise + (baseSet - baseRise) * baseStep((t - rise) / (set - rise)).toFloat() }
    /**
     * (22 December 2026) How the seen horizon under the path passes from the sunrise's to the sunset's: v − sin(4πv)/4π,
     * one way, level at both ends and at the middle of the day, so that the wave's crown, level at noon, is the path's
     * top on the screen too. (A smoothstep until then, steepest at noon: with the room C arch's taller rims, the top came
     * some minutes before noon, 0.3 px over noon's height: SunRiseSetSmoothTest's check 4.)
     */
    private fun baseStep(v: Double): Double = if (!(centreRule && timeWave)) smoothstep(0.0, 1.0, v) else v.coerceIn(0.0, 1.0).let { it - sin(4 * PI * it) / (4 * PI) }
    /**
     * (Round 12b) The wave's height at [t]: over the horizon, the Sun's apparent height (its upper edge's: 0 at the true
     * sunrise and sunset) on [kWave]; under it, the same scale, gently held to the room under the horizon
     * (room·(1 − e^(−depth/room)), which leaves the horizon at the same slope: no corner), deepest at the true midnight.
     * The horizon is the seen one at sunrise and at sunset, passing smoothly from one to the other through the day.
     */
    private fun waveY(t: Double): Float = waveY(t, pathR)

    /**
     * (16 December 2026) Where the centre of a disc of radius [r] px stands at [t] on the wave: its upper edge at the Sun's
     * own upper edge, `base − k·e` with e the upper edge's apparent height ([SkyGeometry.apparent]: 0 at the true sunrise
     * and sunset), so the centre is `base + r − k·e`, on one scale k ([kWaveFor]) through the whole day, the noon centre at
     * the arch's top. The disc moves along it as the real Sun goes, evenly, and its upper edge meets the horizon exactly at
     * the true sunrise and sunset: the horizon covers it gradually, never faster than the Sun itself goes down.
     *
     * The owner, 16 December 2026, of 0.36's wave: "the sun is just very fast and it sets extremely quickly and it doesn't
     * follow the correct path ... It looks like it disappears immediately." Until now the path was the point Sun's
     * (r = 0: its centre on the horizon at the true sunset), and the disc, half over the horizon there, ran on ahead along
     * it by as long as the path takes to go a radius under the horizon (some 45 minutes of path on a common phone's 28 dp
     * arch, where a degree is under 2 px and the disc's radius 17 px) in the last 4 minutes before the true sunset
     * ([onPath], [SINK_MINUTES]): up to 19 times its pace, 37 px off its own trail, half of it gone in those 4 minutes;
     * at sunrise held as far back and then shot up out of the horizon in 4 minutes. Now nothing is squeezed: the path
     * itself is where the disc's centre goes.
     *
     * Under the horizon (the disc hidden), the same scale gently held to the room under it (R·(1 − e^(−k·depth/R)), which
     * leaves the horizon at the same slope: no corner), deepest at the true midnight.
     */
    private fun waveY(t: Double, r: Float): Float {
        val base = waveBase(t)
        val y = if (centreRule && timeWave) timeWaveY(t, r, base) else {
            val e = SkyGeometry.apparent(elevAt(t))
            val k = if (r == pathR) kWaveR else if (r == 0f) kWave else kWaveFor(r)
            if (e >= 0) base + r - k * lift(e, r).toFloat() else underY(e, base, k, r)
        }
        // (21 December 2026, HomeSkySweepTest) A disc of another radius than the drawn path's (only the tests draw one)
        // keeps within its radius under that path, never over it: each radius bends its own foot, and where the noon Sun
        // is barely up (Tromsø in January and February, half a degree or so) a degree stands for 150 px, so the two paths
        // parted by more than a radius within a degree of the horizon. The drawn disc is on its path itself.
        if (r == pathR) return y
        val onPath = waveY(t, pathR)
        return y.coerceIn(onPath, onPath + r)
    }

    /**
     * (22 December 2026) The true sunrise and sunset of the wave's day (fractions of the day; outside 0..1 past a
     * midnight): where the Sun's upper edge is on the horizon (its apparent height 0).
     */
    private val trueRise: Double by lazy { crossing(rising = true) }
    private val trueSet: Double by lazy { crossing(rising = false) }
    private fun crossing(rising: Boolean): Double {
        var lo = if (rising) noon - 0.5 else noon; var hi = if (rising) noon else noon + 0.5
        repeat(60) { val m = (lo + hi) / 2; if ((SkyGeometry.apparent(elevAt(m)) >= 0.0) == rising) hi = m else lo = m }
        return (lo + hi) / 2
    }
    /**
     * The wave's fullness ([WAVE_K]; the design sheets try others) and whether the day is the wave in time: taken once,
     * when this geometry is made, so that everything drawn from it (the dots, the travelled line, the marks, the disc,
     * the drag) is one curve. (22 December 2026: read at each use, a geometry kept by a drawing cache drew its dots with
     * the fullness of the candidate before while its disc and travelled line took the new one: the design sheet's dots
     * ran beside the line, SunOneCurveTest.)
     */
    internal val waveK: Double = waveKForTests ?: WAVE_K
    internal val timeWave: Boolean = timeWaveForTests

    /**
     * (22 December 2026) The day as one wave in time (the owner, 9 December 2026: "like a sine wave ... a cycle that
     * starts from the bottom ... the very top would be noon and the very bottom would be midnight"; the lead's
     * specification of 22 December). Until now the wave's height was the Sun's own height on one scale, bent at its foot
     * so that the disc cleared the land in time: on a 28 dp arch the line shot up from the horizon, turned at a shoulder
     * some 9° up and ran on nearly flat (the owner, of the sunset video: "Why is the sun path so weird?"), and where the
     * noon Sun stands nearly overhead (Dubai's June) its height falls away from noon in a straight line: a tent, with a
     * corner at noon, however tall the arch.
     *
     * By day, u from the true sunrise (0) to the true sunset (1), the centre of a disc of radius [r] stands at
     * `base + r − H·S(u) − b·τ0·tanh(τ/τ0)`, `S(u) = sin(π·u + k·sin(2π·u))` ([WAVE_K]: a little fuller than a sine, a
     * rounded dome with no corner anywhere), H the rest of the noon centre's height over the horizon, so the noon centre
     * is at the arch's top and the upper edge meets the horizon at the true sunrise and sunset by construction. The last
     * term, τ the minutes to the nearer of the two, steepens only the last minutes by the land, by under 2 dp in all
     * ([sinkBoost]), so that a sixth of the disc still shows three minutes before the true sunset (SunSinksTest): the
     * Maghrib and Shuruq marks stand over it. By night, the same wave carried on with the same slope at the horizon,
     * spread down to the true midnight in the room there is under the horizon ([nightShape]): no corner, no straight
     * stretch.
     */
    private fun timeWaveY(t: Double, r: Float, base: Float): Float {
        // (Noon, the Sun's highest, at u = ½ exactly: the morning and the afternoon each spread over their own half, which
        // differ by a minute or two as the days lengthen or shorten. Where u turns, at the crown, the wave is level.)
        val am = (noon - trueRise).coerceAtLeast(1e-4); val pm = (trueSet - noon).coerceAtLeast(1e-4)
        val tau = SINK_TAU_MIN / 1440.0
        val b = sinkBoost(r, 2 * max(am, pm))
        val h = (archBase + r - arcTopY - b * tau).coerceAtLeast(1.0)
        val k = kFor(r, am, pm)
        if (t in trueRise..trueSet) {
            val u = if (t <= noon) 0.5 * (t - trueRise) / am else 0.5 + 0.5 * (t - noon) / pm
            val s = sin(PI * u + k * sin(2 * PI * u))
            val near = min(t - trueRise, trueSet - t)
            return (base + r - h * s - b * tau * kotlin.math.tanh(near / tau)).toFloat()
        }
        // The night, deepest at the true midnights, the screen's edges: the evening's half from the sunset to the
        // midnight after it (and from the sunset the day before to the midnight at the screen's start), the morning's
        // from the midnight to the sunrise (and from the midnight at the screen's end to the next day's sunrise).
        val evening = edgeEnd - trueSet; val morning = trueRise - edgeStart
        val (x, half, near) = when {
            t > trueSet && t <= edgeEnd -> Triple((t - trueSet) / evening, evening, t - trueSet)
            t > edgeEnd -> Triple((trueRise + 1.0 - t) / morning, morning, trueRise + 1.0 - t)
            t >= edgeStart -> Triple((trueRise - t) / morning, morning, trueRise - t)
            else -> Triple((t - (trueSet - 1.0)) / evening, evening, t - (trueSet - 1.0))
        }
        // The wave's own slope at the sunset and at the sunrise (px a day's fraction, without the boost).
        val slopeSet = h * PI * (1 + 2 * k) / (2 * pm); val slopeRise = h * PI * (1 + 2 * k) / (2 * am)
        val slope = if (half == evening) slopeSet else slopeRise
        val room = max(cap - r - (b * tau).toFloat(), 1f).toDouble()
        // One depth for both halves: the shallower half's quarter sine's, or the room's if that is less ([nightHalf]).
        val depth = min(room, 2.0 * min(evening * slopeSet, morning * slopeRise) / PI)
        return (base + r + depth * nightHalf(x.coerceIn(0.0, 1.0), 2.0 * half * slope / (PI * depth)) + b * tau * kotlin.math.tanh(max(0.0, near) / tau)).toFloat()
    }
    /**
     * Half of the night, x from the horizon (0) to the true midnight (1): sin(π/2·(1 − (1 − x)^p)), its slope π/2·p at
     * the horizon, which [p] matches to the day's ([timeWaveY]), and none at midnight. p = 1 is a quarter sine; where the
     * night is long against the room under the horizon, p is more and the trough flatter towards midnight.
     */
    private fun nightHalf(x: Double, p: Double): Double = sin(PI / 2 * (1.0 - (1.0 - x).pow(max(1.0, p))))
    /**
     * The extra pace by the land (px a day's fraction at the horizon itself, fading over [SINK_TAU_MIN]): only what a
     * sixth of the disc's height (2r/6) three minutes before the true sunset needs over the wave's own pace, with 6 %
     * to spare; none where the wave is steep enough.
     */
    private fun sinkBoost(r: Float, d: Double): Double {
        if (r <= 0f) return 0.0
        val tau = SINK_TAU_MIN / 1440.0
        val k = kFor(r, d / 2, d / 2)
        val h0 = (archBase + r - arcTopY).toDouble()
        val three = 3.0 / 1440.0
        val own = h0 * sin(PI * (three / d) + k * sin(2 * PI * three / d))
        val need = 1.06 * 2.0 * r / 6.0 - own
        return if (need <= 0.0) 0.0 else need / (tau * kotlin.math.tanh(three / tau))
    }

    /**
     * The wave's fullness for a disc of radius [r] on a day whose morning and afternoon are [am] and [pm] (fractions of
     * the day): [waveK], or more where the arch is low against the disc (a narrow phone, the seen horizon's raised ends,
     * a large text size, a long summer day) so that its slope at the horizon takes the disc under within [COVER_MINUTES],
     * up to [WAVE_K_MAX]. (The three-minute sixth is the last minutes' steepening's, [sinkBoost], as the lead asked.)
     * (The lead, 22 December 2026: "If the cover limit fails in long summer days, raise k or the arch a little before
     * anything else.") The slope at the horizon is H·π·(1 + 2k) / (2·half): the disc's height 2r in the minutes asked.
     */
    private fun kFor(r: Float, am: Double, pm: Double): Double {
        val k0 = waveK
        if (r <= 0f) return k0
        val h0 = (archBase + r - arcTopY).toDouble()
        if (h0 <= 0.0) return max(k0, WAVE_K_MAX)
        val cover = 2.0 * r * 2.0 * max(am, pm) / (COVER_MINUTES / 1440.0 * h0 * PI)
        return ((cover - 1.0) / 2.0).coerceIn(k0, max(k0, WAVE_K_MAX))
    }

    /** (Tests) What the wave in time is made from, for the tests' own account of it (TimeWaveSpec): the rest is the formula. */
    internal class WaveSpec(val k: Double, val archBase: Float, val cap: Float, val sinkPx: Double)
    internal val waveSpec: WaveSpec get() = WaveSpec(kFor(pathR, noon - trueRise, trueSet - noon), archBase, cap, sinkBoost(pathR, 2 * max(noon - trueRise, trueSet - noon)) * SINK_TAU_MIN / 1440.0)

    /** (16 December 2026) [waveY] under the horizon, at apparent height [e] < 0. */
    private fun underY(e: Double, base: Float, k: Float, r: Float): Float {
        // (Under the horizon at the slope the path meets it with: k·m on a bent foot, so there is no corner; then, within
        // some [LIFT_EASE_DEG], back to the even scale k: the disc is hidden there, and the steep foot carried on down to
        // Fajr and Isha read as a mesa's legs at night (the lead, 16 December 2026).)
        val kb = k * liftM(r).toFloat()
        val d = (-e).toFloat()
        val s = LIFT_EASE_DEG.toFloat()
        val depth = if (kb > k) k * d + (kb - k) * s * (1f - kotlin.math.exp(-d / s)) else kb * d
        val room = max(cap - r, 1f)
        return base + r + room * (1f - kotlin.math.exp(-depth / room))
    }

    /** (16 December 2026) Whether the disc of each level is drawn on its own path's centre ([waveY]): a day of the wave. */
    private val onCentre: Boolean get() = centreRule && wave

    /**
     * (0.27) The arch's own vertical scale (px per degree): its height for the noon Sun's apparent elevation. NaN when
     * there is no arch, or the noon Sun is too low for a scale (under half a degree).
     */
    val kArch: Float = run {
        val noonApp = SkyGeometry.apparent(scene.path.maxElevation)
        if (!arch || noonApp < 0.5) Float.NaN else (archBase - arcTopY) / noonApp.toFloat()
    }
    /**
     * The horizon the arch's height is measured from: (Round 12b) on a day of the wave the one under noon ([waveBase]: over
     * a seen horizon whose ends differ, noon is then exactly at the arch's top; until then a fraction of a pixel off it,
     * HorizonRimTest); else halfway between the ends' as before.
     */
    private val archBase: Float get() = if (wave) waveBase(noon) else (baseRise + baseSet) / 2
    /** How deep the Sun is under the horizon at [t] (degrees of apparent depression, 0 above it). */
    private fun depression(t: Double): Double = max(0.0, -SkyGeometry.apparent(scene.elevationAt(t.coerceIn(0.0, 1.0))))
    private val fajr = f[Prayer.FAJR]?.takeIf { it < rise - 1e-4 }
    private val isha = f[Prayer.ISHA]?.takeIf { it > set + 1e-4 }
    /** The depth (degrees) where each night's part starts: where the Sun is at the sunrise and sunset marks (0 but for offsets). */
    private val depRise = if (rise in 0.0..1.0) depression(rise) else 0.0
    private val depSet = if (set in 0.0..1.0) depression(set) else 0.0
    private val depFajr = fajr?.let { max(0.0, depression(it) - depRise) } ?: 0.0
    private val depIsha = isha?.let { max(0.0, depression(it) - depSet) } ?: 0.0
    /** The room under the ends, down to the foot of the scene (px). */
    private val room = max(groundY - max(baseRise, baseSet), 1f)
    /**
     * (0.27) The night's vertical scale (px per degree): the arch's ([kArch]) wherever Fajr and Isha fit [FIT] of the room
     * under the horizon on it; else smaller, the same for both.
     */
    val kNight: Float = run {
        val fit = FIT * room / max(max(depFajr, depIsha), 1.0).toFloat()
        if (kArch.isNaN()) fit else min(kArch, fit)
    }
    private val cap = CAP * room
    /** How far under its end the path is at [t] (px): the real depth on [kNight] down to Fajr or Isha ([knee]), softly deeper beyond. */
    private fun depth(t: Double, from: Double, knee: Float): Float {
        val raw = (kNight * max(0.0, depression(t) - from)).toFloat()
        if (raw <= knee) return raw
        val span = cap - knee
        return if (span <= 1e-3f) knee else knee + span * tanh((raw - knee) / span)
    }
    private val kneeMorning = (kNight * depFajr).toFloat()
    private val kneeEvening = (kNight * depIsha).toFloat()

    private val edgeFrom = if (travel > 0) -EDGE * w else (1 + EDGE) * w
    private val edgeTo = if (travel > 0) (1 + EDGE) * w else -EDGE * w
    /** Fajr's and Isha's x: their real azimuths, at least [GAP] outside sunrise and sunset (the way the Sun goes). */
    private fun outside(x: Float, from: Float, dir: Int): Float {
        val gap = GAP * w
        val held = if ((x - from) * dir < gap) from + dir * gap else x
        return held.coerceIn(0.01f * w, 0.99f * w)
    }
    // The night's parts: monotone curves (in the direction of travel) through midnight at the edge, Fajr, sunrise.
    private val morning: ((Double) -> Double)?
    private val evening: ((Double) -> Double)?
    init {
        fun curve(pts: List<Pair<Double, Float>>): (Double) -> Double {
            val xs = pts.map { it.first }.toDoubleArray(); val ys = pts.map { travel * it.second.toDouble() }.toDoubleArray()
            val c = monotoneCubic(xs, ys)
            return { t -> travel * c(t) }
        }
        val xFajr = fajr?.let { outside(xOfAcross(p.acrossAt(it.coerceIn(0.0, 1.0))), xRise, -travel) }
        val xIsha = isha?.let { outside(xOfAcross(p.acrossAt(it.coerceIn(0.0, 1.0))), xSet, travel) }
        // (Fajr before midnight or Isha after it, in a high summer: the night's part ends at its mark, not at the edge.)
        morning = if (rise > 1e-4) curve(
            if (fajr != null && fajr <= 1e-4) listOf(0.0 to xFajr!!, rise to xRise)
            else listOfNotNull(0.0 to edgeFrom, fajr?.let { it to xFajr!! }, rise to xRise)) else null
        evening = if (set < 1 - 1e-4) curve(
            if (isha != null && isha >= 1 - 1e-4) listOf(set to xSet, 1.0 to xIsha!!)
            else listOfNotNull(set to xSet, isha?.let { it to xIsha!! }, 1.0 to edgeTo)) else null
    }

    /**
     * The fraction of the day [fraction] held to the day, or to the arch's own day where it runs past midnight (a high
     * summer's Maghrib after midnight: its mark stands at the arch's end, on the horizon).
     */
    private fun held(fraction: Double): Double = if (wave) fraction.coerceIn(noon - 0.5, noon + 0.5) else fraction.coerceIn(min(0.0, rise), max(1.0, set))

    /** Screen x of the Sun at [fraction] of the day. */
    fun x(fraction: Double): Float {
        val t = held(fraction)
        if (wave) return waveX(t)
        if (smooth && t < rise) return edgeFrom + (xRise - edgeFrom) * (t / rise).toFloat()
        if (smooth && t > set) return xSet + (edgeTo - xSet) * ((t - set) / (1.0 - set)).toFloat()
        return when {
            t < rise -> morning?.invoke(t)?.toFloat() ?: xRise
            t > set -> evening?.invoke(t)?.toFloat() ?: xSet
            set - rise < 1e-9 -> xRise
            else -> xRise + (xSet - xRise) * ((t - rise) / (set - rise)).toFloat()
        }
    }

    /** Screen y of the Sun at [fraction] of the day: the arch by day, the Sun's real depth by night. */
    fun y(fraction: Double): Float {
        val t = held(fraction)
        if (wave) return waveY(t)
        if (!arch) {
            // Polar night: the whole day in the dip, highest at noon in the middle.
            val d = min(1f, abs(x(t) - w / 2) / (0.5f * w))
            return horizonY - rimAt(w / 2) + dip * (1f / 3 + 2f / 3 * sin(PI / 2 * d).toFloat())
        }
        if (t in rise..set) {
            val u = (t - rise) / (set - rise)
            val base = baseRise + (baseSet - baseRise) * u.toFloat()
            return base - (base - arcTopY) * sin(PI * u).toFloat()
        }
        if (polarDay) return if (t < rise) baseRise else baseSet
        if (smooth) return if (t < rise) baseRise + troughMorning!!.at(depression(t) - depRise) else baseSet + troughEvening!!.at(depression(t) - depSet)
        return if (t < rise) baseRise + depth(t, depRise, kneeMorning) else baseSet + depth(t, depSet, kneeEvening)
    }

    /**
     * (Round 12) The night's part of the path, one smooth curve: the owner, 9 December 2026, "even below the horizon, it
     * should be very accurate until it reaches ... midnight ... The curves would look real ... maybe they look like a
     * sine wave ... the two edges of the screen would have midnight, and the middle will be ... the sun at its highest
     * point, and the edges ... the sun at the lowest point". Until now the night was a monotone curve through Fajr's and
     * Isha's azimuths with a depth of its own: it met the arch at a corner and bent at their marks.
     *
     * Now, from sunset to midnight (and midnight to sunrise): across, evenly in time, from the arch's end to the edge of
     * the screen (midnight); down, by the Sun's real depth under the horizon through a smooth curve ([Trough]) chosen so
     * that the path leaves the horizon at the arch's own slope (no corner), and is deepest at midnight, on the arch's own
     * scale ([kArch]) where that fits the room under the horizon ([CAP]), less where not. The Sun's depth decides the
     * height everywhere, so Isha (18° down) stands as much deeper than Maghrib as it really is, near enough, and the curve
     * is as smooth as the Sun's own motion.
     */
    private class Trough(private val deepest: Float, private val q: Double) {
        /** Px under the end for a depth [d] (degrees past the end's own): a quarter of a sine, level at the deepest. */
        fun at(d: Double): Float {
            if (q < 1e-3 || d <= 0.0) return 0f
            return (deepest * kotlin.math.sin(PI / 2 * min(d, q) / q)).toFloat()
        }
        companion object {
            /**
             * The quarter sine that leaves its end at [startSlope] px a degree, as deep as that makes it (the arch's own
             * curve carried on, a whole wave from midnight to midnight), but never deeper than [room] px.
             */
            fun of(room: Float, q: Double, startSlope: Double): Trough {
                if (q < 1e-3 || room <= 0f) return Trough(0f, q)
                return Trough(min((startSlope * 2 * q / PI).toFloat(), room), q)
            }
        }
    }

    /** (Round 12) Whether the night's parts are the smooth troughs: a day with an arch that rises and sets, not polar. */
    private val smooth = arch && !polarDay && rise > 1e-4 && set < 1 - 1e-4 && !kArch.isNaN()

    private fun trough(rising: Boolean): Trough? {
        if (!smooth) return null
        val endT = if (rising) rise else set
        val edgeT = if (rising) 0.0 else 1.0
        val dep0 = if (rising) depRise else depSet
        // The deepest the Sun goes between the arch's end and the edge (at the true midnight, or the edge's if that
        // comes first), past the end's own depth.
        var q = 0.0
        for (i in 1..96) q = max(q, depression(endT + (edgeT - endT) * i / 96.0) - dep0)
        // The arch's slope at its end (px down a px across) ...
        val spanX = max(1f, abs(xSet - xRise))
        val archSlope = if (rising) (PI * (baseRise - arcTopY) - (baseSet - baseRise)) / spanX else (PI * (baseSet - arcTopY) + (baseSet - baseRise)) / spanX
        // ... and the night's pace across and the Sun's rate of going down just past the end (degrees per fraction of the day).
        val across = abs(if (rising) (xRise - edgeFrom) / rise else (edgeTo - xSet) / (1.0 - set))
        val step = 2.0 / (24 * 60)
        val t1 = if (rising) endT - step else endT + step
        val rate = (depression(t1) - dep0) / step
        if (rate <= 1e-6) return Trough.of(cap, q, cap / max(q, 1e-3))
        return Trough.of(cap, q, max(0.0, archSlope.toDouble()) * across / rate)
    }
    private val troughMorning: Trough? = trough(rising = true)
    private val troughEvening: Trough? = trough(rising = false)

    /** (0.31) Whether the Sun really rises (morning) and sets (evening) through the arch's ends that day. */
    private val risesHere = f[Prayer.SHURUQ]?.let { it < noon } == true
    private val setsHere = f[Prayer.MAGHRIB]?.let { it > noon } == true

    /**
     * (0.31) The horizon under the path at [fraction] (px), on the half of the day whose end the Sun really rises or sets
     * through; null where it does not (a polar day's or night's, the mirrored end of a day the Sun only rises or only
     * sets). The same line the path's ends stand on ([baseRise], [baseSet]).
     */
    fun horizonUnder(fraction: Double): Float? {
        if (!arch) return null
        val t = held(fraction)
        if (if (t < noon) !risesHere else !setsHere) return null
        if (t < rise) return baseRise
        if (t > set) return baseSet
        // (Round 12b, the tests: the wave's own horizon, which passes from one end's to the other's smoothly; until then this
        // stayed the straight line, a hair off the one the wave stands on wherever the two ends' horizons differ.)
        if (wave) return waveBase(t)
        val u = ((t - rise) / (set - rise)).toFloat()
        return baseRise + (baseSet - baseRise) * u
    }

    /**
     * (0.32) How the disc goes down into the horizon on one half of the day ([SunSink]): its upper edge goes under the
     * horizon at [at] (the true sunset, or comes over it at the true sunrise: a fraction of the day), where the path still
     * stands [lead] px over that horizon (an authority's minutes of precaution put the arch's end a little further on:
     * Dubai's IACAD, Maghrib 2 minutes after the true sunset and Shuruq 4 before the true sunrise). [across]: the path's
     * pace across at the moment (px a day; even along the arch), [slope] its own way down there (px down a px across).
     * [span] (a fraction of the day): the length of 0.32's and round 2's sinks, kept for the tests' before and after.
     * (0.33) The sink itself is worked out for each visible Sun's radius ([shape]).
     */
    private inner class Sink(val at: Double, val lead: Float, val rising: Boolean, val across: Double, val slope: Double, val span: Double) {
        private val shapes = arrayOfNulls<SunSink.Shape>(4)
        private var next = 0
        /** The sink of a visible Sun of radius [r] px (kept for the last few radii asked: one or two a level). */
        fun shape(r: Float): SunSink.Shape {
            for (s in shapes) if (s != null && s.r == r) return s
            val made = make(r)
            synchronized(shapes) { shapes[next] = made; next = (next + 1) % shapes.size }
            return made
        }

        private fun make(r: Float): SunSink.Shape {
            val minute = 1.0 / (24 * 60)
            val perMinute = across * minute
            // Three minutes before the moment (after it, rising): the path's height over its horizon there.
            val t3 = if (rising) at + SunSink.CHECK_MINUTES * minute else at - SunSink.CHECK_MINUTES * minute
            val over3 = ((horizonUnder(t3) ?: y(t3)) - y(t3)).toDouble()
            val widest = min(SunSink.WIDEST * r.toDouble(), abs(xSet - xRise) / 6.0)
            val cMax = Math.toRadians(SunSink.TURN_PER_REF) / (SunSink.REF_RADIUS * w)
            return SunSink.Shape.solve(r, lead.toDouble(), slope, perMinute, over3, widest, cMax)
        }
    }

    /**
     * (0.31) The moment the Sun's centre truly crosses the elevation [el] (degrees, refraction-free as the samples are)
     * within [window] days of [near], rising or setting; null if it does not. At -0.8333 degrees that is the upper edge
     * on the horizon: the true sunrise and sunset. The arch's ends are the prayer times, and an authority's minutes of
     * precaution move them from the true sunrise and sunset (Dubai's IACAD: Shuruq 4 minutes before it, Maghrib 2 after;
     * some authorities 7).
     */
    private fun crossing(near: Double, rising: Boolean, el: Double = -0.8333, window: Double = 30.0 / (24 * 60)): Double? {
        var lo = (near - window).coerceIn(0.0, 1.0); var hi = (near + window).coerceIn(0.0, 1.0)
        fun under(t: Double) = scene.elevationAt(t) < el
        if (under(lo) != rising || under(hi) == rising) return null
        repeat(40) { val m = (lo + hi) / 2; if (under(m) == rising) lo = m else hi = m }
        return (lo + hi) / 2
    }

    /**
     * (0.32) The sink of one half of the day. Its moment is the true crossing (0.31: until then the disc's last sliver was
     * put out by the true sunset's rule two minutes before the path's end in Dubai, seen on an emulator with a real GPU).
     * 0.32's length was the time the true Sun takes to go down (or up) through the height of the disc as it is drawn
     * (about 1.5 degrees: some 7 minutes in Dubai). 0.33's first rule (round 2, kept for the tests) a window in space of
     * up to 8 reference radii. 0.33's rule ([SunSink.Shape]) is worked out for each visible Sun's radius.
     */
    private fun sink(end: Double, rising: Boolean): Sink {
        // (Round 12b, the tests: on its own half of the day. Until then only between the prayer and noon: where the
        // timetable's minute put Maghrib a few seconds before the true sunset (Shuruq after the true sunrise) the sink
        // went to the prayer's moment instead, its upper edge up to a few pixels off the horizon at the true one.)
        val at = crossing(end, rising)?.takeIf { if (rising) it < noon else it > noon } ?: end
        val lead = max(0f, (horizonUnder(at) ?: y(at)) - y(at))
        val minute = 1.0 / (24 * 60)
        // The path's pace at its end (px a minute, on the arch's side of the moment) and its way down there.
        val a0 = if (rising) at else at - minute; val a1 = a0 + minute
        val across = abs(x(a1) - x(a0)).toDouble(); val down = abs(y(a1) - y(a0)).toDouble()
        val slope = if (across > 1e-9) down / across else 0.0
        val span = when (SunSink.ruleForTests) {
            SunSink.Rule.TIMED_032 -> {
                val top = -0.8333 + 2 * SunSink.DRAWN_RADIUS_DEG
                // (Where the Sun's centre stands that high: before the moment while it sets, after it while it rises.)
                val from = crossing(if (rising) at + 15 * minute else at - 15 * minute, rising, top, 15 * minute)
                (from?.let { abs(it - at) } ?: (25 * minute)).coerceIn(3 * minute, 25 * minute)
            }
            SunSink.Rule.WINDOW_033A -> {
                // (Round 2: at most 8 reference radii, a sixth of the arch, and no wider than lets the disc go down at the
                // end by a reference radius in 16 minutes.)
                val r0 = SunSink.REF_RADIUS * w.toDouble()
                val depth = r0 + lead
                val third = abs(xSet - xRise) / 6.0
                val fast = r0 / 16.0
                val bySpeed = if (fast > down) 2 * depth * across / (fast - down) else Double.MAX_VALUE
                val window = minOf(8.0 * r0, third, bySpeed)
                (if (across > 1e-6) window / across * minute else 25 * minute).coerceIn(minute, 6 * 60 * minute)
            }
            SunSink.Rule.VISIBLE, SunSink.Rule.ON_PATH, SunSink.Rule.CENTRE -> 0.0
        }
        return Sink(at, lead, rising, across / minute, slope, span)
    }
    private val sinkRise: Sink? = if (risesHere) sink(rise, rising = true) else null
    private val sinkSet: Sink? = if (setsHere) sink(set, rising = false) else null
    private fun sinkOf(fraction: Double): Sink? = if (held(fraction) < noon) sinkRise else sinkSet
    /** (0.33) The sinks' rule, as it was when this arch was made (the tests' before and after). */
    private val rule = SunSink.ruleForTests.let { if (it == SunSink.Rule.CENTRE) SunSink.Rule.ON_PATH else it }   // (16 December 2026: CENTRE draws what is not of the wave as ON_PATH)

    /** (0.31) How high the path stands at the true sunrise or sunset of [fraction]'s half of the day (px; [SunSink]). */
    fun leadAt(fraction: Double): Float = if (onCentre || horizonUnder(fraction) == null) 0f else sinkOf(fraction)?.lead ?: 0f

    /**
     * (16 December 2026) Where this path crosses the horizon under it, in the morning and in the evening (fractions of the
     * day): the day's part of the path is drawn between them, the night's beyond. On a day of the wave drawn for a disc
     * ([sunR] > 0) that is where half the disc is hidden, a little after the true sunrise and before the true sunset; else
     * the arch's own ends ([rise], [set]) as before.
     */
    val dayFrom: Double by lazy { if (onCentre && pathR > 0f) horizonCrossing(rising = true) ?: rise else rise }
    val dayTo: Double by lazy { if (onCentre && pathR > 0f) horizonCrossing(rising = false) ?: set else set }
    private fun horizonCrossing(rising: Boolean): Double? {
        // (Between the true midnight and noon, the path comes up through its horizon once; from noon to the next it goes down once.)
        var lo = if (rising) edgeStart else noon; var hi = if (rising) noon else edgeEnd
        fun over(t: Double) = waveY(t) < waveBase(t)
        if (over(lo) == over(hi)) return null
        val loOver = over(lo)
        repeat(48) { val m = (lo + hi) / 2; if (over(m) == loOver) lo = m else hi = m }
        return (lo + hi) / 2
    }

    /**
     * (0.32) How far a disc of radius [r] px has gone from the path into the horizon at [fraction]: 0 on the path, 1 with
     * its upper edge on the horizon (at the true sunset; and on, under it, until midnight), the other way in the morning.
     * Always 0 where the Sun does not rise or set through the arch's end ([horizonUnder] null). (0.33) [r] is the radius
     * of the Sun as it is seen at the level that draws it ([SunSink]); without it, the real sky's disc.
     */
    fun sinkAt(fraction: Double, r: Float = SunSink.REF_RADIUS.toFloat() * w): Float {
        if (horizonUnder(fraction) == null || r <= 0f) return 0f
        if (rule == SunSink.Rule.ON_PATH || onCentre) {
            // (Round 12) How far into the horizon the disc has gone along the path: 0 its lower edge on it, 1 its upper.
            val h = horizonUnder(fraction)!!
            return ((discY(fraction, r) - (h - r)) / (2 * r)).coerceIn(0f, 1f)
        }
        val s = sinkOf(fraction) ?: return 0f
        val t = held(fraction)
        // (How long before the disc is under, a fraction of the day: more than 0 on the way, 0 or less under.)
        val before = if (t < noon) t - s.at else s.at - t
        if (rule != SunSink.Rule.VISIBLE) return SunSink.k(before / s.span)
        if (before <= 0) return 1f
        val shape = s.shape(r)
        return (shape.depthAt(before * s.across) / shape.depth).toFloat().coerceIn(0f, 1f)
    }

    /** (0.31) Where the centre of a Sun's disc of radius [r] px is drawn at [fraction] of the day ([SunSink]). */
    fun discY(fraction: Double, r: Float): Float {
        // (16 December 2026) On a day of the wave the disc is on its own path, evenly in time, at every moment: the
        // drawn path's own point when [r] is the radius it is drawn for ([sunR]).
        if (onCentre) return waveY(held(fraction), max(r, 0f))
        val y = y(fraction)
        if (horizonUnder(fraction) == null) return y
        if (rule == SunSink.Rule.ON_PATH) return onPath(fraction, r)?.second ?: y
        return SunSink.discY(y, r, leadAt(fraction), sinkAt(fraction, r))
    }

    /** (Round 12) Where the centre of a Sun's disc of radius [r] px is drawn across at [fraction] ([discY]'s partner). */
    fun discX(fraction: Double, r: Float): Float {
        if (onCentre || rule != SunSink.Rule.ON_PATH || horizonUnder(fraction) == null) return x(fraction)
        return onPath(fraction, r)?.first ?: x(fraction)
    }

    /**
     * (Round 12) The arch's own curve at [u] (0 at its start, 1 at its end), carried on past both ends as the same half
     * sine, so that it goes on smoothly under the horizon: no corner where it crosses it.
     */
    private fun archAt(u: Double): Pair<Float, Float> {
        val ub = u.coerceIn(0.0, 1.0).toFloat()
        val base = baseRise + (baseSet - baseRise) * ub
        return (xRise + (xSet - xRise) * u.toFloat()) to (base - (base - arcTopY) * sin(PI * u).toFloat())
    }

    /**
     * (Round 12) The Sun's disc on the path as it rises and sets. The owner, 9 December 2026, again: "The sun during the
     * sunrise and sunset has a weird curved path. I really don't like it ... It's been bothering me for a long time."
     * 0.32 and 0.33's three rounds took the disc off the path near the horizon (it went down on a curve of its own, so
     * that its upper edge met the horizon at the true sunset): the turn was what he saw. Now the disc never leaves the
     * path: it goes down along the arch itself and on, under the horizon, along the arch's own curve carried on ([archAt]),
     * so the land hides it as it goes. The moment stays true: over its last stretch the disc goes a little faster along
     * the path (and comes up a little slower at sunrise), evenly, so that its upper edge is on the horizon exactly at the
     * true sunset and sunrise. Null where the disc is far under the horizon (hidden; the path's own point is used).
     */
    private fun onPath(fraction: Double, r: Float): Pair<Float, Float>? {
        if (!arch || polarDay || set - rise < 1e-9 || r <= 0f) return null
        val t = held(fraction)
        val evening = t >= noon
        val sk = (if (evening) sinkSet else sinkRise) ?: return null
        val h = horizonUnder(sk.at) ?: (if (evening) baseSet else baseRise)
        // (Where the path never goes a whole radius under the horizon, as on the far north's nights in May, the disc
        // stays on it: it fades with the Sun's real height instead.)
        val lead = underBy(sk.at, h + r, evening) ?: run {
            // (Round 12c) A shallow night (a small arch in London's June, the far north): the path never goes a whole
            // radius under the horizon, so the disc cannot set along it. It keeps to the path and, over the last
            // [SINK_MINUTES], sinks straight down under it by what is missing, so its upper edge still meets the horizon
            // at the true moment, and stays that far under the path while the Sun is down (hidden by the land).
            val win = SINK_MINUTES / (24 * 60)
            val ramp = if (evening) smoothstep(sk.at - win, sk.at, t) else 1.0 - smoothstep(sk.at, sk.at + win, t)
            return x(t) to y(t) + (h + r - y(sk.at)).coerceAtLeast(0f) * ramp.toFloat()
        }
        // The disc keeps to the path's own line throughout. Only its pace along it changes: over the last few minutes
        // before the true sunset (the first after the true sunrise) it moves on ahead along the path by [lead], so its
        // upper edge meets the horizon at the true moment, as quickly as the real Sun goes down, not 20 minutes late.
        val win = minOf(2 * lead, SINK_MINUTES / (24 * 60))
        val s = if (evening) smoothstep(sk.at - win, sk.at, t) else 1.0 - smoothstep(sk.at, sk.at + win, t)
        if (s <= 0.0) return x(t) to y(t)
        if (s >= 1.0) { val tau = if (evening) t + lead else t - lead; return x(tau) to y(tau) }
        // (Round 12b, the tests) Within the window the sink is paced by its depth, not by the time along the path: the disc
        // goes on along the path to where the path is as deep as the sink has it by now (the path's own height at the
        // moment, carried by the smoothstep to a radius under the horizon), exactly as the shallow night's straight drop
        // above paces it. Until then the time along the path went by the smoothstep, so what showed of the disc followed
        // the path's shape: where the path stays within a radius of the horizon for hours (London at midsummer on a
        // common phone's arch, a lead of three hours) the disc ran ahead to that nearly level stretch at once and was all
        // but under a minute before the true moment (2 % of it showing; SunSetsGentlyTest locks a twentieth). Now as much
        // of it shows in the last minutes on every path; it never leaves the path, and the ends are as before.
        val target = y(t) + (h + r - y(t)) * s.toFloat()
        var lo = if (evening) t else sk.at - lead
        var hi = if (evening) sk.at + lead else t
        // (The path goes down all evening and comes up all morning: one point is that deep.)
        repeat(36) { val mid = (lo + hi) / 2; if (evening == (y(mid) >= target)) hi = mid else lo = mid }
        val tau = (lo + hi) / 2
        return x(tau) to y(tau)
    }

    /**
     * (Round 12) How long after the true sunset (before the true sunrise, [evening] false) the path's point is [depthY]
     * (px, the disc's centre one radius under the horizon), a fraction of the day, found to a hundredth of a second; null
     * when the path does not go that deep before midnight. Kept for the radii asked.
     */
    private fun underBy(at: Double, depthY: Float, evening: Boolean): Double? {
        val key = depthY * (if (evening) 1f else -1f)
        synchronized(unders) { if (unders.containsKey(key)) return unders[key] }
        val m = 1.0 / (24 * 60 * 4)
        // (Round 12b, the tests: on a day of the wave, as far as its edge, the true midnight, which may come after the
        // clock's (before it, in the morning); until then the evening's search stopped at the clock's midnight and the
        // morning's at its start, so the same night could set one way and rise the other: London in June.)
        val end = if (evening) (if (wave) edgeEnd else 1.0) - at else at - (if (wave) edgeStart else 0.0)
        var k = 0
        var found: Double? = null
        while (k * m <= end) {
            if (y(if (evening) at + k * m else at - k * m) >= depthY) {
                var lo = maxOf(0, k - 1) * m; var hi = k * m
                repeat(30) { val mid = (lo + hi) / 2; if (y(if (evening) at + mid else at - mid) >= depthY) hi = mid else lo = mid }
                found = hi; break
            }
            k++
        }
        synchronized(unders) { if (unders.size > 16) unders.clear(); unders[key] = found }
        return found
    }
    private val unders = HashMap<Float, Double?>()

    private fun smoothstep(a: Double, b: Double, x: Double): Double { val k = ((x - a) / (b - a)).coerceIn(0.0, 1.0); return k * k * (3 - 2 * k) }

    companion object {
        /** Degrees of azimuth across half the screen's width: the widest ordinary day fits (Dubai's June, ±117°). */
        const val HALF_SPAN = 135.0
        /** (Round 12) The minutes over which the Sun moves on ahead along its path to set at the true moment ([onPath]). */
        const val SINK_MINUTES = 4.0
        /**
         * (16 December 2026) How many degrees of the Sun's height a disc's diameter stands for at the horizon, at most
         * ([lift]). (2.8 until 21 December: over a third of the 8° foot ([LIFT_FOOT_DEG] / 3), so on a 28 dp arch in summer
         * the medium and low levels' larger discs outgrew the foot and stayed in the land 45 to 60 minutes; at 2.5 within
         * SunRiseSetSmoothTest's 40 (55 at 45° of latitude or more), for some 0.02 of the crown over 10°: the model.)
         * (22 December 2026: 2.8 again, on a 9° foot, a third of which is 3°, with the discs 0.7 of their old size
         * ([SunDisc.SCALE]). The low level's disc, the largest, is what limits both: at 0.73 it stayed in the land 52 minutes
         * of Dubai's June (SunRiseSetSmoothTest's check 7); at 0.75 on the 8° foot with 2.5°, 94.)
         */
        const val LIFT_DISC_DEG = 2.8
        /**
         * (16 December 2026) The foot of the arch that is bent ([lift]): the lowest degrees of the Sun's apparent height.
         * (8° until 22 December; 9° with the 0.7 discs: Dubai's December crown keeps 0.58 of the arch's height over 10° on
         * the high graphics, 0.54 and 0.51 on the medium and low (the model of [lift]; main's 0.75 before the foot).)
         */
        const val LIFT_FOOT_DEG = 9.0
        /** (16 December 2026) Under the horizon, the degrees over which the path's slope eases from the foot's to the even scale's. */
        const val LIFT_EASE_DEG = 1.0
        /**
         * (16 December 2026) The steepest the foot may be against the even scale (an arch too low for [LIFT_DISC_DEG]): on a
         * 28 dp arch the low graphics' disc (8.4 dp) needs some 35 in Dubai's June, so this only guards a degenerate arch.
         */
        const val LIFT_M_MAX = 60.0
        /** (22 December 2026) The wave's fullness k in S(u) = sin(π·u + k·sin(2π·u)) ([timeWaveY]): 0 a sine. */
        const val WAVE_K = 0.18
        /** (22 December 2026) The most the wave's fullness is raised to where the arch is low ([kFor]): still one rounded dome. */
        const val WAVE_K_MAX = 0.30
        /** (22 December 2026) The minutes in which the horizon covers the disc, at most, by the wave's own slope ([kFor]). */
        const val COVER_MINUTES = 36.0
        /** (22 December 2026) The minutes over which the extra pace by the land fades ([timeWaveY]). */
        const val SINK_TAU_MIN = 5.0
        /**
         * (Design sheets) The wave's fullness to draw instead of [WAVE_K]; null: [WAVE_K]. Snapshot state: a drawing cache
         * that made its geometry while reading it is made again when it changes.
         */
        var waveKForTests: Double? by androidx.compose.runtime.mutableStateOf(null)
        /** (Design sheets) false: the wave of the Sun's height (until 22 December 2026) instead of the wave in time. */
        var timeWaveForTests: Boolean by androidx.compose.runtime.mutableStateOf(true)
        const val MARGIN = 0.03f
        const val EDGE = 0.04f
        const val GAP = 0.03f
        /** (0.27) Fajr and Isha within this share of the room under the horizon; the deep night within [CAP] of it. */
        const val FIT = 0.62f
        const val CAP = 0.88f
        /** (0.27) The seen horizon raises the arch's ends by at most this share of its height. */
        const val MAX_RIM = 0.6f

        /** Monotone cubic (Fritsch–Carlson) through ([x], [y]), [x] and [y] increasing. */
        fun monotoneCubic(x: DoubleArray, y: DoubleArray): (Double) -> Double {
            val n = x.size
            if (n < 2) return { y.firstOrNull() ?: 0.0 }
            val d = DoubleArray(n - 1) { (y[it + 1] - y[it]) / (x[it + 1] - x[it]) }
            val m = DoubleArray(n) { i -> when (i) { 0 -> d[0]; n - 1 -> d[n - 2]; else -> if (d[i - 1] * d[i] <= 0) 0.0 else (d[i - 1] + d[i]) / 2 } }
            for (i in 0 until n - 1) {
                if (d[i] == 0.0) { m[i] = 0.0; m[i + 1] = 0.0; continue }
                val a = m[i] / d[i]; val b = m[i + 1] / d[i]; val s = a * a + b * b
                if (s > 9) { val k = 3 / kotlin.math.sqrt(s); m[i] = k * a * d[i]; m[i + 1] = k * b * d[i] }
            }
            return { v ->
                var i = 0
                while (i < n - 2 && x[i + 1] <= v) i++
                val h = x[i + 1] - x[i]; val t = ((v - x[i]) / h).coerceIn(0.0, 1.0)
                val t2 = t * t; val t3 = t2 * t
                (2 * t3 - 3 * t2 + 1) * y[i] + (t3 - 2 * t2 + t) * h * m[i] + (-2 * t3 + 3 * t2) * y[i + 1] + (t3 - t2) * h * m[i + 1]
            }
        }
    }
}

/**
 * (0.31; 0.32) How the Sun's disc goes down into the horizon and comes up out of it, at every level and over every
 * scenery. The owner, 29 November 2026: on the ocean "when the Sun starts to set it just vanishes into thin air instead of
 * sinking ... stay visible as it goes down, slip gradually below the horizon line (partly hidden while it sinks) until
 * it is fully under, and rise the same way".
 *
 * Until 0.30 the disc's centre rode the path, whose end is on the horizon at Maghrib: at the moment of sunset half the
 * disc still stood over the horizon, and the rule that puts the disc out after sunset (-0.80 to -1.10 degrees, a minute)
 * took that half away where it stood: it vanished instead of going down. The times are right: at the true sunset the
 * Sun's upper edge is on the horizon (-0.83 degrees), so the drawn disc must be just under it then, whole.
 *
 * So the disc leaves the path a few minutes before the true sunset and goes down a little faster than it: its centre
 * goes from the path to [r] + `lead` under it ([k] from 0 to 1), its upper edge reaching the horizon at the true sunset,
 * where the path then stands `lead` px over the horizon (Maghrib's minutes of precaution, [SimpleArch]); the land or the
 * sea in front hides it as it goes, so it slips under the horizon line partly hidden. In the morning the same, the other
 * way. The path, the marks and the times are unchanged; only the disc is drawn lower, by at most its radius and the
 * lead, in the minutes round sunrise and sunset.
 *
 * 0.31 measured the sink by the path's own height (over its last radius, with a smoothstep). The path's ends move slowly
 * (on a phone of 411 x 914 dp the arch is 28 dp high, its end coming down well under a pixel a minute), so the sink took
 * most of an hour and its last pixels, coming down as slowly as the path, some five minutes: the disc seemed gone well
 * before the true sunset (seen on an emulator with a real GPU, 29 November 2026). Since 0.32 it is measured in time
 * ([SimpleArch.sinkAt]): as long as the true Sun takes to go down through the drawn disc's height, its last part as quick
 * as the rest.
 *
 * (0.33) The owner, 30 November 2026, of 0.32: "there's a weird bug where its path seems to be a bit curved just as it
 * rises and sets". Round 2 measured the window in space (up to 8 reference radii of the path's travel across, about an
 * hour on a common phone): gentle, but the medium graphics' white core was under some ten minutes before the true sunset.
 * Round 3 ([Shape]): what sinks is the Sun as it is seen at each level, its upper edge on the horizon at the true sunset,
 * as much of it as can still showing three minutes before (half where the turn allowed lets it), along an even turn of
 * at most [TURN_PER_REF].
 */
/**
 * (16 December 2026) The radius (px) of the Sun's disc each level shows ([SunSink]): what its path is drawn for
 * ([SimpleArch.sunR]), so that the disc of that level is the path's own point and its upper edge meets the horizon at the
 * true sunrise and sunset.
 */
internal object SunDisc {
    /**
     * (16 December 2026, the lead) Every level's disc is drawn 0.6 of its old size, its glare, halo and rays [GLOW] of
     * theirs. The disc was a third of a common phone's 28 dp arch: no path could then keep the arch's rounded crown, sink it
     * at an even pace and show a sixth of it three minutes before the true sunset (the bench's table, 16 December). At 0.6
     * it can; the glow, less reduced, keeps it the strongest light in the sky, larger and brighter than the path's marks.
     * The Moon keeps its size.
     * (22 December 2026, the lead: at 0.6 the Sun was "too easy to miss low in the sky ... a small pale-yellow blob on a
     * yellow sky, right beside the Maghrib mark".) 0.7, the largest the low level's disc can be and still leave the land
     * within SunRiseSetSmoothTest's 40 minutes (0.73: 52), on a 9° foot ([SimpleArch.LIFT_FOOT_DEG]); low in the sky
     * every level now draws it white-hot in a warm bloom ([lowBloom], sky_layer.agsl, scene.frag).
     */
    const val SCALE = 0.7f
    /** (16 December 2026) The glow round the disc, against its old reach ([SCALE]). */
    const val GLOW = 0.8f

    /**
     * (22 December 2026) Low in the sky (golden), the Canvas and low Suns' warm bloom close round the disc, out to this many
     * of its pale disc's radii ([lowBloom]); the GPU and real skies draw theirs in the shader (sky_layer.agsl, scene.frag).
     * The lead, of the 0.6 disc: "a small pale-yellow blob on a yellow sky, right beside the Maghrib mark".
     */
    const val BLOOM_REACH = 3.2f

    /** The bloom round a low Sun at strength [a] (0..1): warm white by the disc, soft orange further out, nothing at its edge. */
    fun lowBloom(a: Float, center: Offset, radius: Float): Brush = Brush.radialGradient(
        0f to Color(0xFFFFF1DA).copy(alpha = 0.85f * a), 0.3f to Color(0xFFFFD39A).copy(alpha = 0.55f * a),
        0.55f to Color(0xFFFFA45C).copy(alpha = 0.22f * a), 1f to Color(0xFFFF9A50).copy(alpha = 0f),
        center = center, radius = radius)

    /** The disc's own colour [c], white-hot as much as the Sun is low ([low], 0..1). */
    fun hot(c: Color, low: Float): Color = lerp(c, Color(0xFFFFFBF2), 0.7f * low.coerceIn(0f, 1f))

    /**
     * The low graphics' pale disc (SimpleSky: (7 + 1.5 dp × golden) × [SCALE]) as it is at the true sunrise and sunset
     * (golden 0.91 at −0.83°): 5.02 dp. Higher up it is smaller (4.2 dp by 11°), so it never stands outside its path's reach.
     */
    const val LOW_DP = 8.37f * SCALE

    /** The disc's radius for a level: [real] the real sky's, [simple] the low graphics', [gpu] the GPU sky's, else the Canvas sky's white core. */
    fun radius(real: Boolean, simple: Boolean, gpu: Boolean, w: Float, density: Float): Float = when {
        real -> (SunSink.DISC_RADIUS * w).toFloat()
        simple -> LOW_DP * density
        gpu -> SunSink.GPU_DISC_DP * density
        else -> SunSink.CORE_DP * density
    }
}

internal object SunSink {
    /** The drawn disc's radius as an angle (scene.frag: 0.0135 rad; the medium and low discs are about as large on a phone). */
    const val DRAWN_RADIUS_DEG = 0.0135 * 180 / Math.PI

    /** (0.33) The reference disc's radius, in screen widths: the real sky's (0.0135 of its focal length, [SunLift.FOCAL]). */
    const val REF_RADIUS = 0.0135 * SunLift.FOCAL

    /** (16 December 2026) The real sky's disc as it is drawn now, in screen widths ([SunDisc.SCALE] of [REF_RADIUS], scene.frag `R`). */
    const val DISC_RADIUS = REF_RADIUS * SunDisc.SCALE

    /**
     * (0.33, round 3) The Sun as it is seen at each level, which is what sinks: its upper edge on the horizon at the true
     * sunset, whatever glow is round it (the lead, 30 November 2026). Measured from the code that draws it:
     * - the high graphics (the real sky): its disc, [REF_RADIUS] of the width (scene.frag `R`, the edge from 0.86 to 1);
     * - the medium graphics on the GPU (Android 13 and later): the disc of [GPU_DISC_DP] (sky_layer.agsl `rd`), the glare
     *   outside it;
     * - the medium graphics on the Canvas (below Android 13): the white core of [CORE_DP] (LivingSky's Sun), inside a
     *   pale disc of 7 to 8.5 dp that, under the medium sky's bright halo, reads as part of the glow;
     * - the low graphics: the pale disc, 7 to 8.5 dp (SimpleSky's Sun: `7 + 1.5 golden`), clear against the low glow.
     */
    const val GPU_DISC_DP = 7.5f * SunDisc.SCALE
    const val CORE_DP = 3.2f   // (16 December 2026: kept; only its pale disc is 0.6 of its size, SunDisc.SCALE)

    /**
     * (0.33) The sinks' rules: round 3's (the visible Sun), and for the tests' before and after round 2's and 0.32's.
     * (16 December 2026) [CENTRE]: on a day of the wave the path is the disc's centre's own ([SimpleArch.waveY]), the disc
     * on it evenly in time; [ON_PATH] (0.36's: the point Sun's path, the disc running on ahead along it over its last
     * [SimpleArch.SINK_MINUTES]) kept for the tests' before and after. Days that are not of the wave (polar days and
     * nights, a day the Sun only rises or only sets) keep [ON_PATH]'s drawing under [CENTRE].
     */
    enum class Rule { CENTRE, ON_PATH, VISIBLE, WINDOW_033A, TIMED_032 }
    /** (0.33) Tests only: which rule an arch made now uses. (16 December 2026: [Rule.CENTRE].) */
    @Volatile internal var ruleForTests = Rule.CENTRE

    /** (0.33) The window is at most this many visible radii of the path's travel across (and a sixth of the arch's width). */
    const val WIDEST = 8.0
    /** (0.33, round 3) This many minutes before the true sunset (after the true sunrise) ... */
    const val CHECK_MINUTES = 3.0
    /**
     * ... at least this share of the visible Sun's height still stands over the horizon (the lead: at least half), where
     * the turn allowed ([TURN_PER_REF]) lets it: on a common phone's arch it does not (about a third shows; the notes).
     */
    const val SHOWN_AT_CHECK = 0.5
    /**
     * (0.33, round 3) The most its direction turns over one reference radius ([REF_RADIUS] of the width) of travel across,
     * degrees: some 10 degrees a dp on a 411 dp phone, 12 on a 360 dp one (SunSetsGentlyTest locks 12 a dp: the lock
     * against a hook, which 0.32's few minutes' dive broke by 3 to 4 times). This, not [SHOWN_AT_CHECK], wins: half of
     * the Sun three minutes before the true sunset would take a turn of 30 to 60 degrees a dp on a common phone's arch,
     * the path's centre being only a pixel or two over the horizon by then.
     */
    const val TURN_PER_REF = 66.0
    /**
     * (0.33, round 3) The visible Sun goes into the horizon no faster than this share of its radius a minute: for the real
     * sky's disc 0.31 degrees a minute, about the true Sun's own pace (0.25), under SunSmoothTest's "no jump" (0.03 degrees
     * in five seconds; 0.5 broke it on a tall phone) and SunSinksTest's (a twelfth of its height in 15 seconds).
     */
    const val MAX_FALL = 0.4

    /**
     * (0.33, round 3) How a visible Sun of radius [r] px leaves the path for the horizon. The owner, 30 November 2026, of
     * 0.32: "there's a weird bug where its path seems to be a bit curved just as it rises and sets"; the lead, of round 2
     * (a window in space of some 50 minutes): the Sun then looks set ten minutes early. So, measured on the Sun that is
     * seen:
     * - it leaves the path tangent to it, and its direction then turns evenly, the same angle over each pixel of its
     *   travel across ([c] radians a px), from the path's own ([th0]) to at most [thEnd] (where it goes down [MAX_FALL]
     *   of its radius a minute), and on straight: the gentlest turn there is for what it has to do (an even turn spreads
     *   it; 0.32's and round 2's (1 − u)² put the most of it where it leaves the path);
     * - its upper edge is on the horizon at the true sunset ([depth] = its radius and the path's height there under the
     *   path), still going down;
     * - [CHECK_MINUTES] before, at least [SHOWN_AT_CHECK] of it still shows: the gentlest turn that keeps that, but never
     *   sharper than [TURN_PER_REF] (then as much shows as that turn allows: the most there can, for an even turn that
     *   stays on the path until it must leave it); the window across ([window], px) [WIDEST] radii at most and a sixth of
     *   the arch (the far north's short days: there the turn may be sharper, as the arch's own top is).
     * Mirrored in the morning. x stays the path's (the screen's x is time while the Sun is dragged).
     */
    class Shape(val r: Float, val depth: Double, private val m: Double, val th0: Double, val c: Double, val thEnd: Double) {
        /** The turn's length across (px), how deep under the path it ends, and the straight part's way down per px across. */
        private val x1 = (thEnd - th0) / c
        private val d1 = deep(x1)
        private val g = kotlin.math.tan(thEnd) - m
        /** The window across (px): from leaving the path to the upper edge on the horizon. */
        val window: Double = if (d1 >= depth) {
            var lo = 0.0; var hi = x1
            repeat(60) { val mid = (lo + hi) / 2; if (deep(mid) < depth) lo = mid else hi = mid }
            (lo + hi) / 2
        } else x1 + (depth - d1) / g

        /** How far under the path the turn has taken it, [x] px across from where it left it. */
        private fun deep(x: Double): Double = kotlin.math.ln(kotlin.math.cos(th0) / kotlin.math.cos(th0 + c * x)) / c - m * x

        /** How far under the path (px) its centre is [d] px of the path's travel across before the true moment. */
        fun depthAt(d: Double): Double {
            if (d >= window) return 0.0
            val x = window - d
            return (if (x <= x1) deep(x) else d1 + g * (x - x1)).coerceIn(0.0, depth)
        }

        companion object {
            /**
             * The sink of a Sun of radius [r] px whose path stands [lead] px over the horizon at the true moment and goes
             * down [m] px a px across there, [perMinute] px across a minute; [over3] px over the horizon [CHECK_MINUTES]
             * before; its window at most [widest] px across; its turn at most [cMax] radians a px across.
             */
            fun solve(r: Float, lead: Double, m: Double, perMinute: Double, over3: Double, widest: Double, cMax: Double): Shape {
                val depth = r + lead
                val pace = max(perMinute, 1e-3)
                val mm = m.coerceIn(0.0, 5.0)
                val th0 = kotlin.math.atan(mm)
                val fall = kotlin.math.atan(MAX_FALL * r / pace)
                val thEnd = max(fall, th0 + 0.2).coerceAtMost(Math.toRadians(88.0))
                val d3 = CHECK_MINUTES * pace
                val target = (2 * SHOWN_AT_CHECK + 0.02) * r
                fun make(lc: Double) = Shape(r, depth, mm, th0, kotlin.math.exp(lc), thEnd)
                // (The larger c, the narrower the window and the more shows: the least c (its log) that does [p].)
                val lo0 = kotlin.math.ln(1e-7); val hi0 = kotlin.math.ln((thEnd - th0) / 0.01)
                fun least(p: (Shape) -> Boolean): Double {
                    if (!p(make(hi0))) return hi0
                    if (p(make(lo0))) return lo0
                    var lo = lo0; var hi = hi0
                    repeat(50) { val mid = (lo + hi) / 2; if (p(make(mid))) hi = mid else lo = mid }
                    return hi
                }
                val half = least { over3 + r - it.depthAt(d3) >= target }
                val narrow = least { it.window <= widest }
                val cap = if (cMax > 0 && cMax.isFinite()) kotlin.math.ln(cMax) else hi0
                // The gentlest even turn that shows half three minutes before, no sharper than allowed; at least as sharp as
                // keeps the window inside the arch.
                return make(max(narrow, min(half, cap)))
            }
        }
    }

    /**
     * How far into its sink the disc is, [u] the time still before its upper edge is under the horizon as a share of the
     * sink's length (1 or more: on the path; 0 or less: under). (1 - u)^2: it leaves the path without a change of speed and
     * goes under the horizon still moving (0.31's smoothstep slowed to the path's own crawl there).
     */
    fun k(u: Double): Float { val v = 1.0 - u.coerceIn(0.0, 1.0); return (v * v).toFloat() }

    /** The disc's centre (y, px, downwards) for the path's point at [pathY]: radius [r], the path [lead] px over the horizon at the true moment, [k] into the sink. */
    fun discY(pathY: Float, r: Float, lead: Float, k: Float): Float = if (r <= 0f) pathY else pathY + (r + lead) * k

    /** How much of a disc of radius [r] centred at [discY] stands over a horizon at [horizonY]: 0 (under) .. 1 (whole). */
    fun seen(discY: Float, horizonY: Float, r: Float): Float = if (r <= 0f) 1f else ((horizonY - (discY - r)) / (2f * r)).coerceIn(0f, 1f)

    /**
     * (0.31, the review) The glow round the disc (its halo and rays, at the medium and low graphics) goes with the disc:
     * whole while half of it or more shows, gone as it goes under. Drawn on, a round halo clipped at the horizon stood
     * there after sunset as a flat-bottomed second Sun.
     */
    fun glow(seen: Float): Float { val t = (seen / 0.5f).coerceIn(0f, 1f); return t * t * (3f - 2f * t) }
}
