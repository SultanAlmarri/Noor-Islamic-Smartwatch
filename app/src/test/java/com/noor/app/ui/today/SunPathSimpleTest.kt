package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.sin

/**
 * (0.23) The default Sun's path ([SimpleArch]): the same shape everywhere and every day (a half sine from sunrise to
 * sunset, its top at the arch's top at the middle of the day), its ends where the Sun really rises and sets on one fixed
 * scale (half the width = 135° of azimuth from the noon Sun's; checked against the Astronomical Almanac, not the app's
 * SPA), the Sun moving evenly in time, the way it really moves (right to left facing north); dragging through the whole
 * day; polar day and polar night without NaN.
 * (Round 12b, the owner's wave, 9 December 2026: the day with a sunrise and a sunset is now one wave across the screen,
 * midnight to midnight, the Sun's own height on one scale; its checks are restated below, the rest kept.)
 */
class SunPathSimpleTest {
    private data class Case(val name: String, val point: GeoPoint, val zone: String, val date: LocalDate, val north: Boolean)

    private val cases = listOf(
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 11, 18), false),
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 6, 21), false),
        Case("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 12, 21), false),
        Case("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh", LocalDate.of(2026, 5, 27), false),
        Case("Makkah", GeoPoint(21.4225, 39.8262), "Asia/Riyadh", LocalDate.of(2026, 6, 21), true),
        Case("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", LocalDate.of(2026, 6, 21), true),
        Case("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney", LocalDate.of(2026, 12, 21), true),
        Case("Oslo", GeoPoint(59.9139, 10.7522), "Europe/Oslo", LocalDate.of(2026, 6, 21), false),
        Case("Oslo", GeoPoint(59.9139, 10.7522), "Europe/Oslo", LocalDate.of(2026, 12, 21), false),
        Case("Tromso", GeoPoint(69.6492, 18.9553), "Europe/Oslo", LocalDate.of(2026, 6, 21), false),
        Case("Tromso", GeoPoint(69.6492, 18.9553), "Europe/Oslo", LocalDate.of(2026, 12, 21), false),
    )
    private val sizes = listOf(floatArrayOf(412f, 400f, 318f, 237f, 2.625f), floatArrayOf(360f, 252f, 202f, 150f, 2f))

    private fun scene(c: Case): SkyScene {
        val config = WatchConfig(point = c.point, zoneId = c.zone, placeEn = c.name, placeAr = null, fromGps = false,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = config.day(c.date)
        val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
        val path = SunPath.of(c.date, c.point, ZoneId.of(c.zone))
        // (0.27: the one path.)
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, c.point.latitude < 0, Terrain.HILLS, 1L, 7L,
            latitude = c.point.latitude, longitude = c.point.longitude)
    }

    private fun almanacAz(t: Instant, lat: Double, lon: Double): Double {
        val r = PI / 180
        val n = t.epochSecond / 86400.0 + 2440587.5 - 2451545.0
        val g = (357.528 + 0.9856003 * n) * r
        val lam = (280.460 + 0.9856474 * n + 1.915 * sin(g) + 0.020 * sin(2 * g)) * r
        val eps = (23.439 - 0.0000004 * n) * r
        val ra = atan2(kotlin.math.cos(eps) * sin(lam), kotlin.math.cos(lam))
        val dec = kotlin.math.asin(sin(eps) * sin(lam))
        val h = ((18.697374558 + 24.06570982441908 * n) * 15.0 + lon) * r - ra
        val phi = lat * r
        val az = atan2(sin(h), kotlin.math.cos(h) * sin(phi) - kotlin.math.tan(dec) * kotlin.math.cos(phi)) / r + 180.0
        return ((az % 360) + 360) % 360
    }
    private fun wrap(a: Double): Double { var x = a % 360.0; if (x > 180) x -= 360; if (x <= -180) x += 360; return x }

    @Test fun theSameShapeEverywhereWithRealEnds() {
        val report = StringBuilder()
        for (c in cases) for (sz in sizes) {
            val s = scene(c)
            val d = sz[4]
            val w = sz[0] * d; val hy = sz[2] * d; val arc = sz[3] * d; val ground = sz[1] * d - 6 * d
            val g = SkyGeometry(s, w, hy, arc, ground)
            val label = "${c.name} ${c.date} ${sz[0]}dp"
            // (26 December 2026, the owner: "I don't want this ... changing when I'm changing my location": always from left to
            // right; until then the other way where the noon Sun stands in the north.)
            assertEquals("$label travel", 1, g.travel); assertEquals("$label faces north", c.north, g.facingNorth)
            val rise = s.events.firstOrNull { it.first == Prayer.SHURUQ }?.second
            val set = s.events.firstOrNull { it.first == Prayer.MAGHRIB }?.second
            fun yAt(f: Double) = g.y(s.elevationAt(f), f)
            if (rise != null && set != null) {
                val r = s.path.fraction(rise); val e = s.path.fraction(set)
                // (Round 12b, the owner's wave, 9 December 2026) Until then a fixed half sine from Shuruq to Maghrib, its ends
                // at the real azimuths on a fixed scale (half the width 135°). Now one wave across the whole screen: across,
                // time, evenly, the true midnight at both edges and noon in the middle; up, the Sun's own apparent height
                // (its upper edge's) on one scale, the arch's ([SkyGeometry.kArch]): noon at the arch's top, the horizon
                // crossed at the true sunrise and sunset. Locked here against the day's own samples, every 3 minutes of the
                // daylight and half an hour either side; and noon, the wave's middle, against the almanac.
                assertTrue("$label a day of the wave", g.wave)
                val noon = s.noonFraction
                assertEquals("$label noon at the arch's top", arc, yAt(noon), 0.01f)
                assertEquals("$label noon in the middle", w / 2, g.x(noon), 0.01f)
                assertEquals("$label the true midnight at the edge the Sun comes from", if (g.travel > 0) 0f else w, g.x(g.edgeStart), 0.01f)
                assertEquals("$label the next true midnight at the other edge", if (g.travel > 0) w else 0f, g.x(g.edgeEnd), 0.01f)
                assertEquals("$label the edges half a day from noon", 1.0, g.edgeEnd - g.edgeStart, 1e-12)
                val k = g.kArch
                assertEquals("$label one scale: noon's apparent height is the arch's", (hy - arc) / SkyGeometry.apparent(s.path.maxElevation).toFloat(), k, 1e-3f * k)
                var f = r - 0.02
                while (f <= e + 0.02) {
                    // Across, the constant curve's own pace (26 December 2026; until then the screen's width a day, evenly).
                    assertEquals("$label its pace at $f", w / 2 + g.travel * (TimeWaveSpec.across(g, s, f, 0f, arc) - 0.5).toFloat() * w, g.x(f), 0.05f)
                    val app = SkyGeometry.apparent(s.elevationAt(f))
                    // (22 December 2026, the wave in time: the formula's own height, [TimeWaveSpec]; until then the Sun's apparent height on the arch's scale.)
                    if (app >= 0) assertEquals("$label the path's own height at $f", TimeWaveSpec.y(g, s, f, 0f, arc), yAt(f), 0.01f)
                    else assertTrue("$label under the horizon at $f, as the Sun is", yAt(f) >= hy)
                    f += 3.0 / 1440
                }
                // The horizon crossed at the true sunrise and sunset (the upper edge on it, -0.8333°), found here by bisection,
                // and always at the same two places of the screen (26 December 2026).
                for ((near, rising) in listOf(r to true, e to false)) {
                    var lo = near - 30.0 / 1440; var hi = near + 30.0 / 1440
                    repeat(60) { val m = (lo + hi) / 2; if ((s.elevationAt(m) < -0.8333) == rising) lo = m else hi = m }
                    assertEquals("$label on the horizon at the true ${if (rising) "sunrise" else "sunset"}", hy, yAt((lo + hi) / 2), 0.01f)
                    assertEquals("$label its place across", w / 2 + g.travel * (if (rising) -0.28f else 0.28f) * w, g.x((lo + hi) / 2), 0.05f)
                }
                // The almanac (independent of the app's SPA) has the Sun due south (north) at the wave's middle: within the
                // scene's six-minute samples (its noon is its highest sample) and the almanac's own minute.
                val facing = if (c.north) 0.0 else 180.0
                val transit = (0..2000).map { r + it * (e - r) / 2000 }.minBy { abs(wrap(almanacAz(s.instantAt(it), c.point.latitude, c.point.longitude) - facing)) }
                assertEquals("$label noon where the almanac has it", transit, noon, 4.0 / 1440)
                assertTrue("$label the Sun's way", (g.x(e) - g.x(r)) * g.travel > 0f)
                if (sz[1] == 400f) report.append(String.format("%-7s %s sunrise %.0f dp, sunset %.0f dp from the middle, from %s; %.2f dp a degree\n", c.name, c.date,
                    (g.x(r) - w / 2) / d, (g.x(e) - w / 2) / d, if (c.north) "north" else "south", k / d))
            }
            // The marks: Shuruq and Maghrib on the horizon, Fajr and Isha under it, on screen; Dhuhr near the top.
            for ((pr, t) in s.events) {
                val m = prayerMark(s, g, s.path.fraction(t))
                assertTrue("$label $pr on screen", m.x >= 0f && m.x <= w && m.y.isFinite())
                when (pr) {
                    // (Round 12b) Where the Sun is at the prayer's minute: on the horizon but for the Sun's own height
                    // then (the timetable's rounding to the minute), on the wave's scale.
                    Prayer.SHURUQ, Prayer.MAGHRIB -> {
                        // (22 December 2026, the wave in time: the formula's own height, [TimeWaveSpec]; until then the Sun's apparent height on the arch's scale.)
                        val off = abs(TimeWaveSpec.y(g, s, s.path.fraction(t), 0f, arc) - hy)
                        assertEquals("$label $pr", hy, m.y, off + 0.01f)
                    }
                    Prayer.FAJR, Prayer.ISHA -> if (rise != null) assertTrue("$label $pr under the horizon", m.y > hy + 2 * d)
                    Prayer.DHUHR -> if (rise != null && set != null) assertTrue("$label Dhuhr near the top ${(m.y - arc) / d}dp", m.y - arc < 0.02f * (hy - arc))
                    else -> {}
                }
            }
            // Polar night: under the horizon all day; polar day: never under it.
            if (rise == null && set == null) {
                val upAllDay = s.path.minElevation > -0.8333
                var f = 0.0
                while (f <= 1.0) {
                    if (upAllDay) assertTrue("$label polar day at $f", yAt(f) <= hy + 0.01f)
                    else assertTrue("$label polar night at $f", yAt(f) > hy)
                    f += 0.01
                }
            }
            // Dragging the Sun's way through the whole day, minute by minute; no NaN, no jump.
            var lastX = g.dragX(0.0); var lastSun = g.x(0.0)
            var f = 1.0 / 1440
            while (f <= 1.0) {
                val dx = g.dragX(f); val sx = g.x(f); val sy = yAt(f)
                assertTrue("$label NaN at $f", dx.isFinite() && sx.isFinite() && sy.isFinite())
                assertTrue("$label drag runs the Sun's way at ${f * 24}h", (dx - lastX) * g.travel > 0f)
                assertTrue("$label jump at ${f * 24}h", abs(sx - lastSun) < 0.05f * w)
                assertEquals("$label drag inverse at ${f * 24}h", f, g.fractionAt(dx), 2e-4)
                lastX = dx; lastSun = sx; f += 1.0 / 1440
            }
        }
        println(report)
    }
}
