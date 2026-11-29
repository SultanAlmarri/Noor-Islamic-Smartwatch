package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/** The home screen's scene logic: which land a place gets, and the geometry the drag-the-sun gesture relies on. */
class LivingSkyTest {
    private val dubai = ZoneId.of("Asia/Dubai")
    private val date = LocalDate.of(2026, 11, 4)
    private val path = SunPath.of(date, GeoPoint(25.2048, 55.2708), dubai)

    private fun at(h: Int, m: Int) = ZonedDateTime.of(date.atTime(h, m), dubai).toInstant()

    private val scene = SkyScene(
        path,
        events = listOf(Prayer.FAJR to at(5, 9), Prayer.SHURUQ to at(6, 25), Prayer.DHUHR to at(12, 5), Prayer.ASR to at(15, 14), Prayer.MAGHRIB to at(17, 40), Prayer.ISHA to at(18, 55)),
        now = at(15, 29), next = Prayer.MAGHRIB, hijriDay = 24, southernHemisphere = false, terrain = Terrain.DUNES,
    )

    @Test fun aridCountriesGetDunesAndOthersHills() {
        listOf("AE", "ae", "SA", "QA", "OM", "EG", "MA").forEach { assertEquals(it, Terrain.DUNES, Terrain.of(it)) }
        listOf("TR", "GB", "MY", "SG", "ID", "PS", "LB").forEach { assertEquals(it, Terrain.HILLS, Terrain.of(it)) }
        assertEquals(Terrain.HILLS, Terrain.of(null))
    }

    /** Dragging finds the moment under the finger: the inverse of the dragging axis (0.23: never mirrored). */
    @Test fun fractionAtInvertsTheDraggingAxis() {
        val g = SkyGeometry(scene, 1080f, 900f, 700f, 1100f)
        var f = 0.02
        while (f < 0.98) {
            assertEquals("f=$f", f, g.fractionAt(g.dragX(f)), 1e-4)
            // (Outside the tropics' poleward-noon days the dragging axis is the path itself.)
            assertEquals("f=$f", g.x(f), g.dragX(f), 0.5f)
            f += 0.01
        }
    }

    /** (0.23) The Sun moves left to right in Dubai (facing south), whatever the app's language: the scene has none. */
    @Test fun timeRunsTheWayTheSunMoves() {
        val g = SkyGeometry(scene, 1080f, 900f, 700f, 1100f)
        assertEquals(1, g.travel)
        assertTrue(g.x(0.3) < g.x(0.7))
    }

    /**
     * The Sun's path is the same over every scenery (0.20: no lift onto each skyline; 0.27: only a seen horizon given
     * with the scene, [SkyScene.rim], raises its ends): one half-sine arch from sunrise to sunset, symmetrical in time
     * about the middle of the day, rising all morning and falling all afternoon. (0.23 to 0.26 checked the real path
     * here; it was removed in 0.27.)
     */
    @Test fun theSunsPathIsTheSameOverEveryScenery() {
        val g = SkyGeometry(scene, 1080f, 900f, 700f, 1100f)
        for (t in Terrain.entries) {
            val other = SkyGeometry(scene.copy(terrain = t), 1080f, 900f, 700f, 1100f)
            var f = 0.0
            while (f <= 1.0) { assertEquals(g.x(f), other.x(f), 0f); assertEquals(g.y(scene.elevationAt(f), f), other.y(scene.elevationAt(f), f), 0f); f += 0.05 }
        }
        val rise = path.fraction(at(6, 25)); val set = path.fraction(at(17, 40))
        val mid = (rise + set) / 2
        fun pt(f: Double) = g.x(f) to g.y(scene.elevationAt(f), f)
        val top = pt(mid)
        assertEquals(700f, top.second, 0.01f)
        var dt = 0.01
        while (mid - dt > rise) {
            val (xa, ya) = pt(mid - dt); val (xb, yb) = pt(mid + dt)
            assertEquals("height at ±$dt", ya, yb, 0.01f)
            // (Evenly in time across, between ends at the real azimuths of sunrise and sunset: equal steps either side.)
            assertEquals("width at ±$dt", top.first - xa, xb - top.first, 0.5f)
            dt += 0.02
        }
        var f = rise; var last = pt(f).second
        while (f < set) {
            val y = pt(f).second
            if (f < mid - 0.002) assertTrue("rising at $f", y <= last + 0.01f) else if (f > mid + 0.002) assertTrue("falling at $f", y >= last - 0.01f)
            assertTrue(abs(y - last) < 6f)
            last = y; f += 5.0 / 1440
        }
    }

    /**
     * (0.20) The real sky's skyline gives the top of the land at a point of the screen, as the renderer draws it. (0.30:
     * the picture as it is, its first strip on the left; until 0.29 this test held the reversed reading, and the ring for
     * a hidden Sun stood on the wrong side: SunSkylineTest checks the reading against the pictures themselves.)
     */
    @Test fun theSkylineGivesTheTopOfTheLand() {
        val sky = FloatArray(360) { if (it < 180) 0.1f else 0.0f }   // land on the picture's first half only
        // Left to right, the picture's first strip is on the left of the screen: land on the left.
        assertEquals(500f - 0.1f * SunLift.FOCAL * 1000f, SunLift.skylineY(sky, 100f, 1000f, 500f, rtl = false), 0.01f)
        assertEquals(500f, SunLift.skylineY(sky, 900f, 1000f, 500f, rtl = false), 0.01f)
        // A mirrored scene (none since 0.23): land on the right.
        assertEquals(500f - 0.1f * SunLift.FOCAL * 1000f, SunLift.skylineY(sky, 900f, 1000f, 500f, rtl = true), 0.01f)
        // No skyline: the level horizon.
        assertEquals(500f, SunLift.skylineY(null, 300f, 1000f, 500f, rtl = false), 0f)
    }

    /** Sunrise and sunset sit on the horizon line; the middle of the day is the top of the arch. */
    @Test fun sunriseAndSunsetSitOnTheHorizon() {
        val g = SkyGeometry(scene, 1080f, 900f, 700f, 1100f)
        for (t in listOf(at(6, 25), at(17, 40))) { val f = path.fraction(t); assertEquals(900f, g.y(scene.elevationAt(f), f), 0.01f) }
        val f = path.fraction(at(12, 2))
        assertTrue(g.y(scene.elevationAt(f), f) <= g.y(scene.elevationAt(0.4), 0.4))
    }

    /** The binary search used while drawing gives the same curve as reading the samples one by one. */
    @Test fun interpolationMatchesTheSamples() {
        val samples = path.samples
        samples.forEach { (f, el) -> assertEquals(el, interpolate(samples, f), 1e-9) }
        val i = samples.size / 3
        val mid = (samples[i].first + samples[i + 1].first) / 2
        assertEquals((samples[i].second + samples[i + 1].second) / 2, interpolate(samples, mid), 1e-9)
    }

    /** The scrubbed moment reads back as a clock time on the right day. */
    @Test fun instantAtMapsFractionsToClockTimes() {
        val noonish = scene.instantAt(path.fraction(at(12, 5)))
        assertTrue(abs(noonish.epochSecond - at(12, 5).epochSecond) <= 1)
        assertEquals(date, scene.instantAt(0.0).atZone(dubai).toLocalDate())
    }

    @Test fun lightFollowsTheSun() {
        val night = lightAt(-40.0, evening = true)
        val golden = lightAt(1.0, evening = true)
        val noon = lightAt(60.0, evening = false)
        assertEquals(1f, night.night, 1e-3f)
        assertTrue(golden.golden > 0.9f)
        assertTrue(noon.day > 0.99f && noon.golden < 0.01f && noon.night < 0.01f)
        assertTrue("dawn mist", lightAt(-1.0, evening = false).mist > lightAt(-1.0, evening = true).mist)
    }
}
