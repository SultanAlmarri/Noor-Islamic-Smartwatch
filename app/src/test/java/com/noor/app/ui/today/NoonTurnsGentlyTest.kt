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
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * (25 December 2026) The morning becomes the afternoon by degrees, and one day the next. Whether a moment is morning or
 * evening was a yes or no that turned over in the one frame of solar noon (and back at the clock's midnight): in the
 * medium graphics the painted land's light then jumped from the left to the right (all of it in a London winter, a fifth
 * of it in Dubai's December), the mist went at a stroke in the far north, and the low graphics' horizon changed colour.
 */
class NoonTurnsGentlyTest {
    private class Place(val name: String, val point: GeoPoint, val zone: String)

    private val places = listOf(
        Place("dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai"),
        Place("london", GeoPoint(51.5072, -0.1276), "Europe/London"),
        Place("oslo", GeoPoint(59.9139, 10.7522), "Europe/Oslo"),
        Place("reykjavik", GeoPoint(64.1466, -21.9426), "Atlantic/Reykjavik"),
        Place("sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney"),
    )

    private fun scene(p: Place, date: LocalDate): SkyScene {
        val zone = ZoneId.of(p.zone)
        val cfg = WatchConfig(point = p.point, zoneId = p.zone, placeEn = "x", placeAr = null, fromGps = false,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = cfg.day(date)
        val path = SunPath.of(date, p.point, zone)
        return SkyScene(path, Prayer.entries.mapNotNull { pr -> day.instant(pr)?.let { pr to it } }, path.start.plusSeconds(10 * 3600), Prayer.ASR, 14,
            p.point.latitude < 0, Terrain.SEA, 3L, 5L, latitude = p.point.latitude, longitude = p.point.longitude)
    }

    /** Everything on show that knows morning from evening, by name, 0..1. */
    private fun seen(s: SkyScene, view: SkyView, f: Double): Map<String, Float> {
        val el = s.elevationAt(f)
        val out = HashMap<String, Float>()
        for ((name, w) in PaintedLand.shares(el, s.eveningShare(f))) out["the land's $name"] = (out["the land's $name"] ?: 0f) + w
        out["the mist"] = SkyLook.at(s, view, f).mist
        val l = lightAt(el, s.eveningShare(f))
        out["the horizon's red"] = l.horizon.red; out["the horizon's green"] = l.horizon.green; out["the horizon's blue"] = l.horizon.blue
        out["the low sky's mist"] = l.mist
        return out
    }

    @Test fun nothingTurnsOverAtNoonNorAtMidnight() {
        val problems = ArrayList<String>()
        for (p in places) for (date in listOf(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 6, 20), LocalDate.of(2026, 3, 20))) {
            val s = scene(p, date); val next = scene(p, date.plusDays(1))
            fun view(x: SkyScene) = SkyView(x, 1080f, 1055f, 2.625f, SceneLayout(cloudTop = 0.70f, arcTop = 0.72f, horizon = 0.80f, ground = 0.98f), false)
            val v = view(s); val vn = view(next)
            fun compare(a: Map<String, Float>, b: Map<String, Float>, most: Float, where: String) {
                for (k in a.keys + b.keys) { val d = abs((a[k] ?: 0f) - (b[k] ?: 0f)); if (d > most) problems += "${p.name} $date $where: $k by $d" }
            }
            var before = seen(s, v, 0.0)
            for (m in 1..1440) { val now = seen(s, v, m / 1440.0); compare(before, now, 0.08f, "%02d:%02d".format(m / 60, m % 60)); before = now }
            compare(before, seen(next, vn, 0.0), 0.02f, "into the next day")
        }
        assertTrue("${problems.size} jumps\n" + problems.take(40).joinToString("\n"), problems.isEmpty())
    }

    @Test fun theMorningIsMorningAndTheEveningEvening() {
        // By the time the Sun rises, and from when it sets, it is wholly the one or the other, but where the whole day
        // is only a few hours long.
        for (p in places) for (date in listOf(LocalDate.of(2026, 12, 21), LocalDate.of(2026, 6, 20))) {
            val s = scene(p, date)
            val at = s.events.associate { (pr, t) -> pr to s.path.fraction(t) }
            assertEquals("${p.name} $date sunrise", 0f, s.eveningShare(at.getValue(Prayer.SHURUQ)), 0.03f)
            assertEquals("${p.name} $date sunset", 1f, s.eveningShare(at.getValue(Prayer.MAGHRIB)), 0.03f)
            assertEquals("${p.name} $date noon", 0.5f, s.eveningShare(s.noonFraction), 1e-3f)
        }
        // The lights are the same as ever on either side, and always a whole.
        for (e in -30..80) {
            for (evening in listOf(false, true)) {
                val (pair, t) = PaintedLand.weights(e.toDouble(), evening)
                val shares = PaintedLand.shares(e.toDouble(), if (evening) 1f else 0f).toMap()
                assertEquals(1f - t, shares[pair.first] ?: 0f, 2e-3f); assertEquals(t, shares[pair.second] ?: 0f, 2e-3f)
            }
            for (share in listOf(0f, 0.2f, 0.5f, 0.9f, 1f)) assertEquals(1f, PaintedLand.shares(e.toDouble(), share).sumOf { it.second.toDouble() }.toFloat(), 3e-3f)
        }
    }
}
