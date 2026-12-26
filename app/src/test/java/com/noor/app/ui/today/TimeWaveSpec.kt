package com.noor.app.ui.today

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.tanh

/**
 * The Sun's path as it was asked for, worked out here on its own, for the tests that measure the drawn one against it.
 * (Until 22 December 2026 they spelled out the path of the Sun's height; until 26 December a sine made fuller by the day's
 * length. The owner, 26 December: "I don't want this changing throughout the year or changing when I'm changing my location.
 * No, it should be constant.")
 *
 * One curve for every day: a cosine over the whole width, noon at its top in the middle, the true midnights at its bottom at
 * the edges, cut by the horizon at 22 % and 78 % of the width. The centre of a disc of radius r stands at
 * `base + r − A·(cos(2π(u − ½)) − c) / (1 − c)`, c = cos(2π·0.28), A the arch for that disc (noon's centre at the arch's top).
 * Along it, u is even in time over the morning, over the afternoon and over each half of the night, between the true sunrise
 * and sunset (found here by bisection on the Sun's height), but for the minutes on either side of the horizon. By day (tanh, 25
 * minutes) the disc goes a ninth of its radius a minute there where the even pace is slower, and up to 0.131 of it where its
 * lower edge would else be longer than 39.5 minutes in the land; by night (tanh, 10 minutes) it takes up the day's pace, by at
 * most half of the night's side. From the geometry only its width and the horizon under the path.
 */
internal object TimeWaveSpec {
    private const val CUT = 0.22
    private const val TAU = 25.0 / 1440
    private const val DUSK = 10.0 / 1440
    private val c = cos(2 * PI * (0.5 - CUT))

    /** The curve's height at [u] of the width, in shares of the arch. */
    fun height(u: Double): Double = (cos(2 * PI * (u - 0.5)) - c) / (1 - c)
    /** Its steepest (shares of the arch for the whole width), at a quarter of the width. */
    val steepest: Double = 2 * PI / (1 - c)

    /** The true sunrise and sunset (the upper edge on the horizon, apparent height 0) round [noon], by bisection. */
    fun truth(sc: SkyScene, noon: Double, evening: Boolean): Double {
        var lo = if (evening) noon else noon - 0.5; var hi = if (evening) noon + 0.5 else noon
        repeat(60) { val m = (lo + hi) / 2; if ((SkyGeometry.apparent(elev(sc, m)) >= 0.0) == !evening) hi = m else lo = m }
        return (lo + hi) / 2
    }

    /** The Sun's height at [t], also past the day's ends (the night before and after, a little lower or higher by the day's drift). */
    private fun elev(sc: SkyScene, t: Double): Double {
        if (t in 0.0..1.0) return sc.elevationAt(t)
        val drift = sc.elevationAt(1.0) - sc.elevationAt(0.0)
        return if (t < 0.0) sc.elevationAt(t + 1.0) - drift else sc.elevationAt(t - 1.0) + drift
    }
    private var last: Pair<SkyScene, Pair<Double, Double>>? = null
    /** The true sunrise and sunset of [sc]'s wave (the last scene's kept). */
    @Synchronized fun truths(sc: SkyScene): Pair<Double, Double> {
        last?.let { if (it.first === sc) return it.second }
        val v = truth(sc, sc.noonFraction, false) to truth(sc, sc.noonFraction, true)
        last = sc to v
        return v
    }

    /** The arch for a disc of radius [r] on [g], whose top is [arcTop]: from the horizon's middle height, a radius under it, up. */
    private fun arch(g: SkyGeometry, tr: Double, ts: Double, r: Float, arcTop: Float): Double =
        max((g.horizonUnder(tr.coerceIn(0.0, 1.0))!! + g.horizonUnder(ts.coerceIn(0.0, 1.0))!!) / 2.0 + r - arcTop, 1.0)

    /** Where along the width (0 midnight, ½ noon, 1 midnight) a disc of radius [r] is at [t]. */
    fun across(g: SkyGeometry, sc: SkyScene, t: Double, r: Float, arcTop: Float): Double {
        val (tr, ts) = truths(sc); val noon = sc.noonFraction
        val evening = t >= noon
        val half = if (evening) ts - noon else noon - tr
        val night = 0.5 - half
        val day = 0.5 - CUT
        // How far ahead by day: from the longer half's own pace to the pace asked at the horizon, in shares of the width a day.
        val long = max(ts - noon, noon - tr); val a = arch(g, tr, ts, r, arcTop)
        val px = kotlin.math.hypot(g.w.toDouble(), a * 2 * PI * kotlin.math.sin(2 * PI * day) / (1 - c))
        fun paced(radii: Double) = max(0.0, (radii * r * 1440 / px - day / long) / (1 / TAU - tanh(long / TAU) / long))
        fun gone(far: Double, whole: Double, width: Double, ahead: Double, tau: Double) = width * far / whole + ahead * (tanh(far / tau) - tanh(whole / tau) * far / whole)
        var ahead = if (r <= 0f) 0.0 else paced(1.0 / 9)
        // (Its lower edge clear of the horizon in 39.5 minutes: the lead for it by bisection, held to 0.131 of the radius a minute.)
        val clear = 39.5 / 1440
        if (r > 0f && long >= 2 * clear) {
            var lo = ahead; var hi = max(ahead, paced(0.131))
            if (a * height(CUT + gone(clear, long, day, lo, TAU)) < 2 * r) {
                repeat(50) { val m = (lo + hi) / 2; if (a * height(CUT + gone(clear, long, day, m, TAU)) < 2 * r) lo = m else hi = m }
                ahead = (lo + hi) / 2
            }
        }
        // By night: so far ahead (or behind) that the pace at the horizon is the day's.
        val pace = day / half + ahead * (1 / TAU - tanh(half / TAU) / half)
        val aheadNight = minOf((pace - CUT / night) / (1 / DUSK - tanh(night / DUSK) / night), CUT / 2)
        // From noon's side, the same either way: u = 1 − CUT at the sunset, CUT at the sunrise.
        val far = if (evening) t - ts else tr - t
        val v = if (far <= 0) CUT + gone(-far, half, day, ahead, TAU) else CUT - gone(far, night, CUT, aheadNight, DUSK)
        return if (evening) 1 - v else v
    }

    /** The centre's y at [t] for a disc of radius [r] on [g] (a geometry made for that radius), whose arch's top is [arcTop]. */
    fun y(g: SkyGeometry, sc: SkyScene, t: Double, r: Float, arcTop: Float): Float {
        val (tr, ts) = truths(sc)
        val base = g.horizonUnder(t.coerceIn(0.0, 1.0))!!.toDouble()
        return (base + r - arch(g, tr, ts, r, arcTop) * height(across(g, sc, t, r, arcTop))).toFloat()
    }
}
