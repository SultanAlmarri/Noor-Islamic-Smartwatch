package com.noor.app.adhan

import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.SunPath
import com.noor.prayer.geo.dayIn
import java.time.Instant
import java.time.ZoneId

/**
 * (0.35) The ringing screen's sky for the moment [t] at [point] (in [zone]): the Sun's height and whether it is after
 * noon, how far the afternoon has gone, and the Moon where it is up. All of it from the app's own astronomy (SPA for the
 * Sun, Meeus for the Moon), nothing from the prayer's name. A few tens of milliseconds: worked out off the main thread.
 */
internal fun ringSkyAt(t: Instant, point: GeoPoint, zone: ZoneId): RingSky {
    val e = SunPath.elevation(t, point)
    val evening = SunPath.elevation(t.plusSeconds(600), point) < e
    val afternoon = if (evening) afternoonAt(t, point, zone) else -1f
    val moon = runCatching { RingMoon.of(Moon.at(t, point), point.latitude) }.getOrNull()
    // (16 December 2026) And the scene's own sky of the moment, for under the scene (RingBase).
    val base = runCatching { RingBase.of(e) }.getOrNull()
    return RingSky.of(e, evening, afternoon, moon).copy(base = base)
}

/**
 * How far the afternoon of [t]'s day has gone at [t]: 0 at the Sun's highest, 1 at sunset (its upper edge on the
 * horizon, with the usual refraction: 0.833 degrees down). Below 0 when it cannot be said (a day without a sunset).
 */
internal fun afternoonAt(t: Instant, point: GeoPoint, zone: ZoneId): Float {
    val path = SunPath.of(t.dayIn(zone), point, zone)
    val samples = path.samples
    if (samples.size < 2) return -1f
    val top = samples.indices.maxByOrNull { samples[it].second } ?: return -1f
    var set = -1.0
    for (i in top until samples.size - 1) {
        val (f0, e0) = samples[i]; val (f1, e1) = samples[i + 1]
        if (e0 >= SUNSET && e1 < SUNSET) { set = f0 + (f1 - f0) * (e0 - SUNSET) / (e0 - e1); break }
    }
    val noon = samples[top].first
    if (set <= noon) return -1f
    return ((path.fraction(t) - noon) / (set - noon)).toFloat().coerceIn(0f, 1f)
}

private const val SUNSET = -0.833
