package com.noor.app.ui.today

import com.noor.app.sky.HorizonRim
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.31) The Sun goes down into the horizon and comes up out of it (the owner, 29 November 2026: on the ocean "when the
 * Sun starts to set it just vanishes into thin air instead of sinking ... stay visible as it goes down, slip gradually
 * below the horizon line (partly hidden while it sinks) until it is fully under, and rise the same way").
 *
 * For every level's disc (the real sky's, 0.0135 of the focal length; the Canvas and GPU skies', 7 to 8.5 dp), over the
 * level horizon and the seen horizons of the dunes and the green hills, in Dubai and London through the year, setting
 * and rising: the disc is drawn on the path until its last radius; then it is partly under the horizon, less and less of
 * it showing (more and more, rising), with no jump; its upper edge is on the horizon at Maghrib and at Shuruq exactly
 * (the times are the engine's, unchanged); and before Shuruq and after Maghrib it stays under. Where the Sun does not
 * set (a polar day) it does not sink.
 */
class SunSinksTest {
    private fun config(place: GeoPoint, zone: String, profile: String = Profiles.MWL.id) = WatchConfig(point = place, zoneId = zone, placeEn = "x", placeAr = null, fromGps = false,
        profileId = profile, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
        hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)

    private fun scene(place: GeoPoint, zone: String, date: LocalDate, rim: FloatArray?, profile: String = Profiles.MWL.id): SkyScene {
        val day = config(place, zone, profile).day(date)
        val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
        val path = SunPath.of(date, place, ZoneId.of(zone))
        return SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, false, Terrain.DUNES, 1L, 7L,
            latitude = place.latitude, longitude = place.longitude, rim = rim)
    }

    @Test fun theSunSinksIntoTheHorizonAndRisesOutOfIt() {
        val d = 2.625f
        val w = 412 * d; val hy = 318 * d; val ground = 394 * d
        val minute = 1.0 / (24 * 60)
        var cases = 0
        // (0.32) Also on the arch of a common phone (28 dp high, where the text above leaves it no more: its ends come
        // down well under a pixel a minute), where 0.31's sink took most of an hour and its last pixels five minutes.
        for (arc in listOf(237 * d, 290 * d))
        for (rim in listOf<FloatArray?>(null, HorizonRim.DUNES_HIGH, HorizonRim.MEADOW_HIGH))
        for ((place, zone) in listOf(GeoPoint(25.2048, 55.2708) to "Asia/Dubai", GeoPoint(51.5072, -0.1276) to "Europe/London"))
        for (date in listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 11, 29), LocalDate.of(2026, 12, 21))) {
            val s = scene(place, zone, date, rim)
            val g = SkyGeometry(s, w, hy, arc, ground)
            // (0.33 round 3: and the Sun as each level shows it, SunSink: the Canvas sky's white core, the GPU sky's disc.)
            for (r in listOf(0.0135f * SunLift.FOCAL * w, 7f * d, 8.5f * d, SunSink.CORE_DP * d, SunSink.GPU_DISC_DP * d)) for (evening in listOf(true, false)) {
                val at = s.events.first { it.first == if (evening) Prayer.MAGHRIB else Prayer.SHURUQ }.second
                val f0 = s.path.fraction(at)
                val where = "arch ${((hy - arc) / d).toInt()} dp $zone $date rim=${rim != null} r=$r ${if (evening) "Maghrib" else "Shuruq"}"
                val horizon = g.horizonUnder(f0)!!
                // (Round 12b, the owner's wave, 9 December 2026) The times are unchanged, and the path crosses the horizon
                // at the true sunset and sunrise (the upper edge on it, found here by bisection); at the prayer's minute it
                // stands where the Sun then is, off the horizon by no more than the Sun's own height then on the wave's
                // scale (the timetable's rounding to the minute). Until then the arch's end was the prayer, exactly on the
                // horizon, and the disc's upper edge was checked there; it is checked at the true moment, as it should be.
                var lo = f0 - 20 * minute; var hi = f0 + 20 * minute
                repeat(50) { val m = (lo + hi) / 2; if ((s.elevationAt(m) < -0.8333) == evening) hi = m else lo = m }
                val truth = (lo + hi) / 2
                val kw = (hy - arc) / maxOf(0.5, SkyGeometry.apparent(s.path.maxElevation)).toFloat()
                assertEquals("$where: the path on the horizon at the true moment", horizon, g.y(0.0, truth), 0.05f)
                // (22 December 2026, the wave in time: the formula's own height, [TimeWaveSpec]; until then the Sun's apparent height on the arch's scale.)
                assertEquals("$where: the path's point at the prayer", horizon, g.y(0.0, f0), kotlin.math.abs(TimeWaveSpec.y(g, s, f0, 0f, arc) - horizon) + 0.01f)
                // At the true moment the disc's upper edge is on the horizon: all of it under, none of it beyond.
                assertEquals("$where: the upper edge on the horizon", horizon, g.discY(truth, r) - r, 0.5f)
                // Shown: how much of the disc's height stands over the horizon (0..2r), from 60 minutes before the true
                // moment to 10 after (the other way in the morning), every 15 seconds.
                fun shown(f: Double) = (g.horizonUnder(f)!! - (g.discY(f, r) - r)).coerceIn(0f, 2 * r)
                // (From what shows an hour away: on the 28 dp arch the path is then less than a radius over the horizon, so the
                // disc already stands a little into it, on the path; on the tall arch it is whole.)
                var last = shown(truth + (if (evening) -240 else 240) * minute / 4); var partly = 0; var k = -240
                while (k <= 40) {
                    val f = truth + (if (evening) k else -k) * minute / 4
                    val v = shown(f)
                    assertTrue("$where at ${k / 4.0} min: it never comes back up (sinking) ($v after $last)", v <= last + 0.01f)
                    assertTrue("$where at ${k / 4.0} min: no jump (${last - v} px of ${2 * r})", last - v <= 0.08f * 2 * r)
                    if (k < 0 && v > 0.02f * r && v < 1.98f * r) partly++
                    if (k > 0) assertEquals("$where at ${k / 4.0} min: under the horizon", 0f, v, 0.01f)
                    last = v; k++
                }
                // It goes down over minutes, partly hidden: not at a stroke.
                assertTrue("$where: partly under the horizon for at least three minutes ($partly quarter minutes)", partly >= 12)
                // A minute before Maghrib (after Shuruq) part of it still shows (a sliver where the path is slowest at its
                // ends: London at midsummer), and five minutes away more of it.
                assertTrue("$where: a minute away, part of the disc shows", shown(truth + (if (evening) -1 else 1) * minute) > 0f)
                assertTrue("$where: five minutes away, a twentieth of the disc shows", shown(truth + (if (evening) -5 else 5) * minute) > 0.1f * r)
                // Well up in the sky the disc is on the path. (0.33: its window is in space, up to a sixth of the arch's width:
                // on the tall arch in Dubai some two hours of the path's travel; until then an hour and a half. 16 December
                // 2026, SunSink.Rule.CENTRE: each level's path is drawn for its own disc, SkyGeometry(..., sunR = r), and
                // the disc is checked on that path, the one on the screen; the point Sun's path, g's, is no disc's.)
                val high = truth + (if (evening) -240 else 240) * minute
                val drawn = SkyGeometry(s, w, hy, arc, ground, r)
                assertEquals("$where: four hours away, on the path", drawn.y(0.0, high), drawn.discY(high, r), 1e-3f)
                cases++
            }
        }
        assertEquals(2 * 3 * 2 * 4 * 5 * 2, cases)
    }

    /**
     * Where the authority puts Maghrib after the true sunset and Shuruq before the true sunrise (Dubai's IACAD: 2 and 4
     * minutes), the disc goes under at the true sunset and comes up at the true sunrise, not at the prayers: on a real GPU
     * (an emulator, 29 November 2026) the last sliver was otherwise put out two minutes before the path's end.
     */
    @Test fun withMinutesOfPrecautionItSetsAtTheTrueSunset() {
        val d = 2.625f
        val w = 412 * d; val hy = 318 * d; val ground = 394 * d
        val minute = 1.0 / (24 * 60)
        // (0.32) Also on the 28 dp arch of a common phone: the case the lead saw on the painted ocean at the medium
        // graphics (0.31: the disc gone some 6 minutes before the true sunset, its last pixels crawling with the path).
        for (arc in listOf(237 * d, 290 * d))
        for (date in listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 11, 14), LocalDate.of(2026, 12, 21)))
        for (rim in listOf<FloatArray?>(null, HorizonRim.DUNES_HIGH)) {
            val s = scene(GeoPoint(25.2048, 55.2708), "Asia/Dubai", date, rim, Profiles.DUBAI_IACAD.id)
            val g = SkyGeometry(s, w, hy, arc, ground)
            for (r in listOf(0.0135f * SunLift.FOCAL * w, 8.5f * d)) for (evening in listOf(true, false)) {
                val prayer = s.path.fraction(s.events.first { it.first == if (evening) Prayer.MAGHRIB else Prayer.SHURUQ }.second)
                // The true crossing of the upper edge (−0.8333°), found here independently by bisection.
                var lo = prayer - 20 * minute; var hi = prayer + 20 * minute
                repeat(50) { val m = (lo + hi) / 2; if ((s.elevationAt(m) < -0.8333) == evening) hi = m else lo = m }
                val truth = (lo + hi) / 2
                val where = "arch ${((hy - arc) / d).toInt()} dp $date rim=${rim != null} r=$r ${if (evening) "sunset" else "sunrise"}"
                // The precaution is there: Maghrib after the true sunset, Shuruq before the true sunrise.
                assertTrue("$where: the prayer is on the cautious side", if (evening) prayer > truth else prayer < truth)
                fun shown(f: Double) = (g.horizonUnder(f)!! - (g.discY(f, r) - r)).coerceIn(0f, 2 * r)
                assertEquals("$where: the upper edge on the horizon at the true moment", 0f, shown(truth), 0.5f)
                // Between the true moment and the prayer, none of it; before (after, rising) the true moment, some of it.
                var f = truth; while (if (evening) f <= prayer else f >= prayer) { assertEquals("$where: under", 0f, shown(f), 0.5f); f += if (evening) minute / 4 else -minute / 4 }
                assertTrue("$where: a minute before the true moment, part of it shows", shown(truth + (if (evening) -1 else 1) * minute) > 0f)
                assertTrue("$where: three minutes before, more", shown(truth + (if (evening) -3 else 3) * minute) > shown(truth + (if (evening) -1 else 1) * minute))
                // (0.32) And seen in those minutes. (0.33, round 3: the Sun as each level shows it turns no sharper than
                // SunSink.TURN_PER_REF, SunSetsGentlyTest; on a common phone's arch about a third of it shows three minutes
                // before, an eighth a minute before. Kept here: what 0.31 lost (a minute before the true moment at least a
                // pixel of a 3x screen, 0.875 px here, three minutes before more than twice that; 0.31 left two or three
                // pixels for the last five minutes), and a sixth of it three minutes before, a twentieth a minute before.)
                assertTrue("$where: three minutes before, more than twice what a minute before shows", shown(truth + (if (evening) -3 else 3) * minute) >= 2 * shown(truth + (if (evening) -1 else 1) * minute))
                // (26 December 2026, the constant curve, the lead: "The owner's oldest complaint is 'very fast'; if yours is faster
                // than version eight's anywhere in the last ten minutes, take less of it, and rather let the sixth at three
                // minutes go". The curve crosses the horizon at a slant, not steeply, so at no more than the old pace along it less
                // of the disc shows by then: a ninth three minutes before (a fifteenth on a 28 dp arch), a third of that a minute
                // before, half a pixel at the least. It still goes under at the true moment, not before: the checks above.)
                val low = hy - arc < 60 * d
                assertTrue("$where: a minute before, half a pixel shows", shown(truth + (if (evening) -1 else 1) * minute) >= 0.5f)
                assertTrue("$where: three minutes before, a ninth of it shows (a fifteenth on a low arch)", shown(truth + (if (evening) -3 else 3) * minute) >= 2 * r / (if (low) 15 else 9))
                assertTrue("$where: a minute before, a third of that", shown(truth + (if (evening) -1 else 1) * minute) >= 2 * r / (if (low) 46 else 28))
            }
        }
    }

    /** No sunset, no sinking: the midnight Sun stays on the horizon where the path holds it. */
    @Test fun aSunThatDoesNotSetDoesNotSink() {
        val s = scene(GeoPoint(69.6492, 18.9553), "Europe/Oslo", LocalDate.of(2026, 6, 21), null)
        val g = SkyGeometry(s, 1081f, 835f, 622f, 1034f)
        for (i in 0..96) {
            val f = i / 96.0
            assertNull("Tromsø in June at $f", g.horizonUnder(f))
            assertEquals(g.y(0.0, f), g.discY(f, 20f), 1e-3f)
        }
    }

    /**
     * The rule itself (0.32: in time, [SunSink.k]; 0.31 had it in the path's height): on the path while the sink is still
     * ahead (u 1 or more); a radius and the lead under the path once it is done (u 0 or less), its upper edge then on the
     * horizon; smooth as it leaves the path, never turning back, and never quicker than twice the even pace (going under
     * still moving: 0.31's smoothstep came to a crawl there).
     */
    @Test fun theRule() {
        val r = 20f; val lead = 3f; val h = 500f
        assertEquals(0f, SunSink.k(1.0), 0f); assertEquals(0f, SunSink.k(4.0), 0f)
        assertEquals(1f, SunSink.k(0.0), 0f); assertEquals(1f, SunSink.k(-2.0), 0f)
        assertEquals(400f, SunSink.discY(400f, r, lead, SunSink.k(1.5)), 0f)
        // At the moment the path stands `lead` over the horizon (y 500 - lead): the upper edge is on the horizon.
        assertEquals(500f, SunSink.discY(500f - lead, r, lead, SunSink.k(0.0)) - r, 1e-4f)
        var last = SunSink.k(1.0); var u = 1.0
        while (u > -0.2) {
            u -= 0.01
            val v = SunSink.k(u)
            assertTrue(v >= last)
            assertTrue("smooth as it leaves the path", if (u > 0.95) v < 0.01f else true)
            assertTrue("never more than twice the even pace", v - last <= 2 * 0.01f + 1e-5f)
            last = v
        }
        // Going under, still moving: in its last hundredth, nearly twice the even pace.
        assertTrue(SunSink.k(0.0) - SunSink.k(0.01) > 1.9f * 0.01f)
        // (The review) The glow goes under with the disc: whole while half of it shows, none once it is under.
        assertEquals(1f, SunSink.seen(h - 2 * r, h, r), 0f)
        assertEquals(0f, SunSink.seen(h + r, h, r), 0f)
        assertEquals(1f, SunSink.glow(1f), 0f); assertEquals(1f, SunSink.glow(0.5f), 0f); assertEquals(0f, SunSink.glow(0f), 0f)
        var g0 = 0f; var s = 0f
        while (s <= 1f) { val v = SunSink.glow(s); assertTrue(v >= g0); g0 = v; s += 0.01f }
    }
}
