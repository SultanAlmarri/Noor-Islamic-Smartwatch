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
     * with the scene, [SkyScene.rim], raises its ends), rising all morning and falling all afternoon. (0.23 to 0.26
     * checked the real path here; it was removed in 0.27.) (Round 12b, the owner's wave, 9 December 2026: until then one
     * half-sine arch from sunrise to sunset, symmetrical about the middle of the prayers' day. Now one wave: its top, the
     * arch's, at the Sun's noon in the middle of the screen; across, evenly in time either side of noon; up, the Sun's own
     * height, so its two sides differ only as the real Sun's do, its declination moving through the day.)
     */
    @Test fun theSunsPathIsTheSameOverEveryScenery() {
        val g = SkyGeometry(scene, 1080f, 900f, 700f, 1100f)
        for (t in Terrain.entries) {
            val other = SkyGeometry(scene.copy(terrain = t), 1080f, 900f, 700f, 1100f)
            var f = 0.0
            while (f <= 1.0) { assertEquals(g.x(f), other.x(f), 0f); assertEquals(g.y(scene.elevationAt(f), f), other.y(scene.elevationAt(f), f), 0f); f += 0.05 }
        }
        val rise = path.fraction(at(6, 25)); val set = path.fraction(at(17, 40))
        val mid = scene.noonFraction
        fun pt(f: Double) = g.x(f) to g.y(scene.elevationAt(f), f)
        val top = pt(mid)
        assertEquals(700f, top.second, 0.01f)
        assertEquals(540f, top.first, 0.01f)
        val (tr, ts) = TimeWaveSpec.truths(scene)
        var dt = 0.01
        while (mid - dt > rise && mid + dt < set) {
            val (xa, ya) = pt(mid - dt); val (xb, yb) = pt(mid + dt)
            // As high either side as the real Sun is, on the arch's scale: apart by no more than the real Sun's two sides.
            // (22 December 2026, the wave in time: the formula's own height, [TimeWaveSpec]; until then the Sun's apparent height on the arch's scale.)
            val real = abs(TimeWaveSpec.y(g, scene, mid - dt, 0f, 700f) - TimeWaveSpec.y(g, scene, mid + dt, 0f, 700f))
            assertEquals("height at ±$dt", ya, yb, real + 0.01f)
            // Evenly in time across, the morning over its side of the arch and the afternoon over its own (26 December 2026, the
            // constant curve; until then equal steps either side): as far from noon as the time is a share of that half day.
            assertEquals("width at -$dt", 0.28 * dt / (mid - tr) * 1080, (top.first - xa).toDouble(), 0.01)
            assertEquals("width at +$dt", 0.28 * dt / (ts - mid) * 1080, (xb - top.first).toDouble(), 0.01)
            dt += 0.02
        }
        // (22 December 2026, the wave in time; 26 December, the constant curve) No jump: no 5-minute step more than the
        // formula's own steepest ([TimeWaveSpec], over the shorter half day), plus a hundredth of a px. Until then under 6 px, a third more than the Sun's height's own steepest there (some 4.5 px).
        val steepest = (900f - 700f) * TimeWaveSpec.steepest * 0.28 / minOf(scene.noonFraction - tr, ts - scene.noonFraction) * 5.0 / 1440
        var f = rise; var last = pt(f).second
        while (f < set) {
            val y = pt(f).second
            if (f < mid - 0.002) assertTrue("rising at $f", y <= last + 0.01f) else if (f > mid + 0.002) assertTrue("falling at $f", y >= last - 0.01f)
            assertTrue("a step of ${abs(y - last)} px at $f (the formula's steepest $steepest)", abs(y - last) <= steepest + 0.01)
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
        // (Round 12b, the owner's wave, 9 December 2026) The path crosses the horizon at the true sunrise and sunset (the
        // upper edge on it, found here by bisection); at this scene's given minutes (6:25 and 17:40, a few minutes off the
        // true ones) it stands where the Sun then is, off the horizon by no more than the Sun's own height on the arch's
        // scale. Until then the arch's ends were the given minutes, on the horizon whatever the Sun did.
        for ((t, rising) in listOf(at(6, 25) to true, at(17, 40) to false)) {
            val f = path.fraction(t)
            var lo = f - 30.0 / 1440; var hi = f + 30.0 / 1440
            repeat(60) { val m = (lo + hi) / 2; if ((scene.elevationAt(m) < -0.8333) == rising) lo = m else hi = m }
            val truth = (lo + hi) / 2
            assertEquals("at the true ${if (rising) "sunrise" else "sunset"}", 900f, g.y(scene.elevationAt(truth), truth), 0.01f)
            // (22 December 2026, the wave in time: the formula's own height, [TimeWaveSpec]; until then the Sun's apparent height on the arch's scale.)
            assertEquals("at the given minute", 900f, g.y(scene.elevationAt(f), f), abs(TimeWaveSpec.y(g, scene, f, 0f, 700f) - 900f) + 0.01f)
        }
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
