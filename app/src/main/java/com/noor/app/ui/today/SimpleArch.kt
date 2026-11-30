package com.noor.app.ui.today

import com.noor.prayer.Prayer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min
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
internal class SimpleArch(private val scene: SkyScene, private val w: Float, private val horizonY: Float, private val arcTopY: Float, groundY: Float) {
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
            r != null && s != null -> { rise = r; set = s; arch = true; xRise = xOfAcross(p.acrossAt(r)); xSet = xOfAcross(p.acrossAt(s)) }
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
     * (0.27) The arch's own vertical scale (px per degree): its height for the noon Sun's apparent elevation. NaN when
     * there is no arch, or the noon Sun is too low for a scale (under half a degree).
     */
    val kArch: Float = run {
        val noonApp = SkyGeometry.apparent(scene.path.maxElevation)
        if (!arch || noonApp < 0.5) Float.NaN else ((baseRise + baseSet) / 2 - arcTopY) / noonApp.toFloat()
    }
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
    private fun held(fraction: Double): Double = fraction.coerceIn(min(0.0, rise), max(1.0, set))

    /** Screen x of the Sun at [fraction] of the day. */
    fun x(fraction: Double): Float {
        val t = held(fraction)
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
        return if (t < rise) baseRise + depth(t, depRise, kneeMorning) else baseSet + depth(t, depSet, kneeEvening)
    }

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
        val u = ((t - rise) / (set - rise)).toFloat()
        return baseRise + (baseSet - baseRise) * u
    }

    /**
     * (0.32) How the disc goes down into the horizon on one half of the day ([SunSink]): its upper edge goes under the
     * horizon at [at] (the true sunset, or comes over it at the true sunrise: a fraction of the day), where the path still
     * stands [lead] px over that horizon (an authority's minutes of precaution put the arch's end a little further on:
     * Dubai's IACAD, Maghrib 2 minutes after the true sunset and Shuruq 4 before the true sunrise); it leaves the path
     * [span] (a fraction of the day) before that.
     */
    private class Sink(val at: Double, val lead: Float, val span: Double, val rising: Boolean, val px: Double, val py: Double, val tanAngle: Double) {
        /**
         * (0.33) How far across (px, along the screen's x) the disc of radius [r] has gone from the path once it is under
         * ([SunSink.k] = 1): so that, with its depth ([r] + [lead]), the straight part of its sink goes into the horizon at
         * the real Sun's angle ([tanAngle], its tangent), or along the path's own direction where that is steeper. The
         * path moves [px], [py] px per day-fraction there; the straight part adds [SunSink.PACE] / [span] of the offset
         * per day-fraction. At most [SunSink.MAX_ACROSS] of the depth.
         */
        fun across(r: Float): Float {
            if (!tanAngle.isFinite() || tanAngle <= 0.0) return 0f
            // (Where the path itself comes down more steeply than the real Sun, a tall arch far north: on along the path's
            // own direction, with no turn at all, never out from it.)
            val tan = if (abs(px) < 1e-9) tanAngle else max(tanAngle, abs(py) / abs(px))
            val depth = (r + lead).toDouble()
            val k = SunSink.PACE / span
            val way = if (px >= 0) 1.0 else -1.0
            val v = if (!rising) (way * (py + k * depth) / tan - px) / k
                else (px - way * abs(py - k * depth) / tan) / k
            val cap = SunSink.MAX_ACROSS * depth
            return v.coerceIn(-cap, cap).toFloat()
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
     * put out by the true sunset's rule two minutes before the path's end in Dubai, seen on an emulator with a real GPU);
     * its length is the time the true Sun takes to go down (or up) through the height of the disc as it is drawn (about
     * 1.5 degrees: the disc is drawn some three times the real Sun's size): about 7 minutes in Dubai, 10 to 12 in London.
     * Never under 3 minutes nor over 25 (near the poles the Sun skims the horizon for hours).
     */
    private fun sink(end: Double, rising: Boolean): Sink {
        val at = crossing(end, rising)?.takeIf { if (rising) it in end..noon else it in noon..end } ?: end
        val lead = max(0f, (horizonUnder(at) ?: y(at)) - y(at))
        val minute = 1.0 / (24 * 60)
        val top = -0.8333 + 2 * SunSink.DRAWN_RADIUS_DEG
        // (Where the Sun's centre stands that high: before the moment while it sets, after it while it rises.)
        val from = crossing(if (rising) at + 15 * minute else at - 15 * minute, rising, top, 15 * minute)
        val span = (from?.let { abs(it - at) } ?: (25 * minute)).coerceIn(3 * minute, 25 * minute)
        // (0.33) The path's own motion there (px per day-fraction), and the real Sun's angle to the horizon as it crosses
        // it (from the engine's exact positions a minute either side: its change of height over its change of azimuth,
        // the latter as seen at that height). About 90° less the latitude at the equinoxes: 65° in Dubai, 38.5° in London.
        // (On the arch's side of the moment: past it the path turns into its night part.)
        val h = minute
        val a0 = if (rising) at else at - h; val a1 = a0 + h
        val px = (x(a1) - x(a0)) / h; val py = (y(a1) - y(a0)) / h
        val t0 = scene.instantAt(at - h); val t1 = scene.instantAt(at + h)
        val dEl = scene.path.elevationAt(t1) - scene.path.elevationAt(t0)
        var dAz = scene.path.azimuthAt(t1) - scene.path.azimuthAt(t0)
        if (dAz > 180) dAz -= 360.0; if (dAz < -180) dAz += 360.0
        val tan = abs(dEl) / max(abs(dAz) * kotlin.math.cos(Math.toRadians(scene.path.elevationAt(scene.instantAt(at)))), 1e-9)
        return Sink(at, lead, span, rising, px, py, tan)
    }
    private val sinkRise: Sink? = if (risesHere) sink(rise, rising = true) else null
    private val sinkSet: Sink? = if (setsHere) sink(set, rising = false) else null
    private fun sinkOf(fraction: Double): Sink? = if (held(fraction) < noon) sinkRise else sinkSet

    /** (0.31) How high the path stands at the true sunrise or sunset of [fraction]'s half of the day (px; [SunSink]). */
    fun leadAt(fraction: Double): Float = if (horizonUnder(fraction) == null) 0f else sinkOf(fraction)?.lead ?: 0f

    /**
     * (0.32) How far the disc has gone from the path into the horizon at [fraction] ([SunSink.k]): 0 on the path, 1 with
     * its upper edge on the horizon (at the true sunset; and on, under it, until midnight), the other way in the morning.
     * Always 0 where the Sun does not rise or set through the arch's end ([horizonUnder] null).
     */
    fun sinkAt(fraction: Double): Float {
        if (horizonUnder(fraction) == null) return 0f
        val s = sinkOf(fraction) ?: return 0f
        val t = held(fraction)
        // (How long before the disc is under, as a share of the sink: 1 or more on the path, 0 or less under.)
        val before = if (t < noon) t - s.at else s.at - t
        return SunSink.k(before / s.span)
    }

    /**
     * (0.33) Where the centre of a Sun's disc of radius [r] px is drawn across (screen x) at [fraction] of the day: on the
     * path, but going down into the horizon (and coming up out of it) along the real Sun's angle ([Sink.across]).
     */
    fun discX(fraction: Double, r: Float): Float {
        val x = x(fraction)
        if (horizonUnder(fraction) == null || r <= 0f) return x
        val s = sinkOf(fraction) ?: return x
        return x + s.across(r) * sinkAt(fraction)
    }

    /** (0.31) Where the centre of a Sun's disc of radius [r] px is drawn at [fraction] of the day ([SunSink]). */
    fun discY(fraction: Double, r: Float): Float {
        val y = y(fraction)
        if (horizonUnder(fraction) == null) return y
        return SunSink.discY(y, r, leadAt(fraction), sinkAt(fraction))
    }

    companion object {
        /** Degrees of azimuth across half the screen's width: the widest ordinary day fits (Dubai's June, ±117°). */
        const val HALF_SPAN = 135.0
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
 */
internal object SunSink {
    /** The drawn disc's radius as an angle (scene.frag: 0.0135 rad; the medium and low discs are about as large on a phone). */
    const val DRAWN_RADIUS_DEG = 0.0135 * 180 / Math.PI

    /** (0.33) The share of the sink's time in which the disc turns from the path's direction to its straight line. */
    const val TURN = 0.4
    /** (0.33) The even pace of the straight part, so that the whole sink is still done in its time. */
    const val PACE = 1.0 / (1.0 - TURN / 2)
    /**
     * (0.33) The disc goes across from the path, to meet the real Sun's angle, by at most its depth (its radius and the
     * lead): it goes under within that of the path's end, by the prayer's mark. Far north, where the Sun sets at a shallow
     * angle (London in winter, Oslo), the line is then a little steeper than the Sun's, and still straight.
     */
    const val MAX_ACROSS = 1.0
    /** (0.33) How far into its sink ([k]) the disc is when its turn is done: from there to the horizon, one straight line. */
    const val STRAIGHT_FROM = (PACE * TURN / 2).toFloat()

    /**
     * How far into its sink the disc is, [u] the time still before its upper edge is under the horizon as a share of the
     * sink's length (1 or more: on the path; 0 or less: under).
     *
     * (0.33) The disc keeps moving across with the path, so a share that grows evenly in time is a straight line on the
     * screen (the path's own end is straight to a twentieth of a pixel over a sink's few minutes). So: in the first
     * [TURN] of the sink its pace into the horizon grows smoothly from nothing (it leaves the path along it, with no
     * corner), and from there on it is even ([PACE]): the disc goes down into the horizon along one straight, slanted
     * line, as the real Sun does, still moving as it goes under. 0.32 had (1 − u)² all the way: a pace growing to the
     * very end, so the disc bent away from the path more and more steeply, a curve (the owner, 30 November 2026: "its
     * path seems to be a bit curved just as it rises and sets"; `SunSetsStraightTest`).
     */
    fun k(u: Double): Float {
        val v = 1.0 - u.coerceIn(0.0, 1.0)
        if (v >= TURN) return (PACE * (v - TURN / 2)).toFloat().coerceAtMost(1f)
        // (The pace a smoothstep from 0 to PACE over the turn; this is its integral.)
        val w = v / TURN
        return (PACE * TURN * (w * w * w - w * w * w * w / 2)).toFloat()
    }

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
