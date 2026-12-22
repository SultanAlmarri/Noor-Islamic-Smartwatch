package com.noor.app.ui.today

import kotlin.math.PI
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.tanh

/**
 * (22 December 2026) The Sun's path as the lead specified it that day, worked out here on its own, for the tests that
 * until then spelled out the path of the Sun's height (the height on one scale, bent at its foot). The day is one wave in
 * time: u from the true sunrise (0) to the true sunset (1), both found here by bisection on the Sun's height, the centre
 * of a disc of radius r at `base + r − H·S(u) − B·tanh(τ/τ0)` (u = ½ at noon, the morning and the afternoon each over its own half), `S(u) = sin(π·u + k·sin(2π·u))`, H the arch's height for
 * that disc less B, the few tenths of a px by which the last minutes by the land are steeper (τ the time to the nearer
 * true moment, τ0 = SINK_TAU_MIN). The night carries on with the same slope at the horizon, deepest at the true midnights
 * (the screen's edges), in quarter sines raised to the power that keeps that slope where the night is long against the
 * room under the horizon. From the geometry only its inputs ([SkyGeometry.waveSpec]): k, the arch's foot, the room's
 * cap, B.
 */
internal object TimeWaveSpec {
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

    /** The centre's y at [t] for a disc of radius [r] on [g] (a geometry made for that radius), whose arch's top is [arcTop]. */
    fun y(g: SkyGeometry, sc: SkyScene, t: Double, r: Float, arcTop: Float): Float {
        val spec = g.waveSpec
        val (tr, ts) = truths(sc)
        val noon = sc.noonFraction
        val am = noon - tr; val pm = ts - noon
        val tau0 = SimpleArch.SINK_TAU_MIN / 1440.0
        val b = spec.sinkPx
        val h = max(spec.archBase + r - arcTop - b, 1.0)
        val k = spec.k
        val base = g.horizonUnder(t.coerceIn(0.0, 1.0))!!.toDouble()
        if (t in tr..ts) {
            // (Noon at u = ½: the morning and the afternoon each over its own half.)
            val u = if (t <= noon) 0.5 * (t - tr) / am else 0.5 + 0.5 * (t - noon) / pm
            return (base + r - h * sin(PI * u + k * sin(2 * PI * u)) - b * tanh(min(t - tr, ts - t) / tau0)).toFloat()
        }
        val evening = g.edgeEnd - ts; val morning = tr - g.edgeStart
        val (x, half, near) = when {
            t > ts && t <= g.edgeEnd -> Triple((t - ts) / evening, evening, t - ts)
            t > g.edgeEnd -> Triple((tr + 1 - t) / morning, morning, tr + 1 - t)
            t >= g.edgeStart -> Triple((tr - t) / morning, morning, tr - t)
            else -> Triple((t - (ts - 1)) / evening, evening, t - (ts - 1))
        }
        val slopeSet = h * PI * (1 + 2 * k) / (2 * pm); val slopeRise = h * PI * (1 + 2 * k) / (2 * am)
        val slope = if (half == evening) slopeSet else slopeRise
        val depth = min(max(spec.cap - r - b, 1.0), 2 * min(evening * slopeSet, morning * slopeRise) / PI)
        val p = max(1.0, 2 * half * slope / (PI * depth))
        return (base + r + depth * sin(PI / 2 * (1 - (1 - x.coerceIn(0.0, 1.0)).pow(p))) + b * tanh(max(0.0, near) / tau0)).toFloat()
    }
}
