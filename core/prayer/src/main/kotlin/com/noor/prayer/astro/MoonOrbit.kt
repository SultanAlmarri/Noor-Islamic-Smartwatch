package com.noor.prayer.astro

import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.startIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.floor

/**
 * (0.36, the weather's Moon page) The Moon's distance through its month and its highest point in a day, from [Moon]'s own
 * ephemeris (Meeus 47, tested against JPL's DE421 to 60 km in distance): the perigee and apogee are found on the
 * computed distance itself (not Meeus 50's mean-orbit series), so they agree with the distance the page shows.
 */
object MoonOrbit {
    /** The distance between the centres of the Earth and the Moon at [unixSeconds] (km): the one almanacs give for perigee and apogee. */
    fun distanceKm(unixSeconds: Double): Double {
        val dT = SolarPosition.deltaT(1970 + floor(unixSeconds / 31_556_952.0).toInt())
        val sun = SolarPosition.geocentric(unixSeconds, dT)
        return Moon.geocentric(sun.jd + dT / 86400.0, sun).distanceKm
    }

    /** A perigee or an apogee: its moment (unix seconds) and the distance then (km). */
    class Apsis(val unixSeconds: Double, val distanceKm: Double, val perigee: Boolean) {
        val instant: Instant get() = Instant.ofEpochMilli((unixSeconds * 1000).toLong())
    }

    /**
     * The first perigee ([perigee] true) or apogee after [unixSeconds]: the distance sampled every three hours over the
     * next 35 days (an anomalistic month is 27.55 days), the first turn found, then narrowed to a few seconds.
     * (Bug hunt, 9 Dec 2026) The samples start a step before [unixSeconds], and a turn narrowed to a moment not after it
     * is passed over: a turn less than half a step ahead was missed (the first sample was already the lower), and the
     * next month's was given as the next.
     */
    fun next(unixSeconds: Double, perigee: Boolean): Apsis {
        val step = 3 * 3600.0
        val sign = if (perigee) 1.0 else -1.0
        fun g(t: Double) = sign * distanceKm(t)
        var a = unixSeconds - step; var ga = g(a)
        var b = unixSeconds; var gb = g(b)
        var t = b + step
        while (t < unixSeconds + 35 * 86400.0) {
            val gt = g(t)
            // A minimum of g between a and t: b lower than both neighbours (a turn of the distance).
            if (gb <= ga && gb <= gt) refine(a, t, perigee, ::g).let { if (it.unixSeconds > unixSeconds) return it }
            a = b; ga = gb; b = t; gb = gt; t += step
        }
        return refine(a, t, perigee, ::g)
    }

    /** The last perigee or apogee at or before [unixSeconds]. */
    fun previous(unixSeconds: Double, perigee: Boolean): Apsis {
        val n = next(unixSeconds - 32 * 86400.0, perigee)
        val m = next(n.unixSeconds + 3600.0, perigee)
        return if (m.unixSeconds <= unixSeconds) m else n
    }

    /** Golden-section search for the minimum of [g] between [lo] and [hi] (a single turn there). */
    private fun refine(lo0: Double, hi0: Double, perigee: Boolean, g: (Double) -> Double): Apsis {
        val r = 0.6180339887498949
        var lo = lo0; var hi = hi0
        var x1 = hi - r * (hi - lo); var x2 = lo + r * (hi - lo)
        var g1 = g(x1); var g2 = g(x2)
        while (hi - lo > 5.0) {
            if (g1 < g2) { hi = x2; x2 = x1; g2 = g1; x1 = hi - r * (hi - lo); g1 = g(x1) }
            else { lo = x1; x1 = x2; g1 = g2; x2 = lo + r * (hi - lo); g2 = g(x2) }
        }
        val t = (lo + hi) / 2
        return Apsis(t, distanceKm(t), perigee)
    }

    /**
     * The moment the Moon stands highest in the local day [date] at [zone] (its upper transit, or the day's highest moment
     * if the transit falls in the next day), with its altitude (deg): sampled every 20 minutes, then narrowed to a few seconds.
     */
    fun highest(date: LocalDate, zone: ZoneId, point: GeoPoint): Pair<Instant, Double> {
        val a = date.startIn(zone).epochSecond.toDouble()
        val b = date.plusDays(1).startIn(zone).epochSecond.toDouble()
        fun alt(t: Double) = Moon.at(t, point.latitude, point.longitude, point.elevationM).altitude
        var best = a; var bestAlt = alt(a)
        var t = a
        while (t <= b) { val v = alt(t); if (v > bestAlt) { bestAlt = v; best = t }; t += 1200.0 }
        var lo = maxOf(a, best - 1200.0); var hi = minOf(b, best + 1200.0)
        while (hi - lo > 5.0) {
            val m1 = lo + (hi - lo) / 3; val m2 = hi - (hi - lo) / 3
            if (alt(m1) < alt(m2)) lo = m1 else hi = m2
        }
        val tt = (lo + hi) / 2
        return Instant.ofEpochMilli((tt * 1000).toLong()) to alt(tt)
    }
}
