package com.noor.app.ui.today

import com.noor.app.sky.Biome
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
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.sin

/**
 * (0.27) The green hills: the Sun's path rises and sets on the horizon that is seen, the hills' crest, at the medium and
 * the high graphics (the owner, 28 November 2026: "the sun path ... It's like totally covered in the terrain. I don't
 * feel like it's aligned with the horizon"). [HorizonRim]'s arrays are the sceneries' own skylines (recomputed here from
 * the pictures' files as `tools/medium/rim.py` does); the ends of the path stand on them at their x; the shape is still
 * the one half-sine arch to the arch's top; every other scenery keeps the true horizon.
 */
class HorizonRimTest {
    private fun skyline(file: String): List<Double> {
        val text = File(file).readText()
        val body = Regex("\"skyline\"\\s*:\\s*\\[([^\\]]*)\\]").find(text)!!.groupValues[1]
        return body.split(',').map { it.trim().toDouble() }
    }

    /** As tools/medium/rim.py: 41 steps across, each the mean within 4 % of the width either side. */
    private fun resample(sky: List<Double>): FloatArray {
        val n = sky.size
        return FloatArray(41) { i ->
            val u = i / 40.0
            val a = maxOf(0, ((u - 0.04) * n).toInt()); val b = minOf(n, ((u + 0.04) * n).toInt() + 1)
            sky.subList(a, b).average().toFloat()
        }
    }

    @Test fun theRimsAreTheSceneriesOwnSkylines() {
        val medium = resample(skyline("src/main/assets/medium/meadow/meta.json").map { maxOf(0.0, it - PaintedLand.dropOf("meadow")) })
        // (0.30) The real sky's skyline in the picture's order (its first strip on the left, as the renderer draws it:
        // SunSkylineTest); until 0.29 it was reversed here and in rim.py, and MEADOW_HIGH stood mirrored.
        val high = resample(skyline("src/main/assets/sky2/land/meadow/land.json").map { maxOf(0.0, it) * SunLift.FOCAL })
        val dunes = resample(skyline("src/main/assets/sky2/land/dunes/land.json").map { maxOf(0.0, it) * SunLift.FOCAL })
        for (i in 0 until 41) {
            assertEquals("medium $i", medium[i], HorizonRim.MEADOW_MEDIUM[i], 1e-4f)
            assertEquals("high $i", high[i], HorizonRim.MEADOW_HIGH[i], 1e-4f)
            assertEquals("dunes high $i", dunes[i], HorizonRim.DUNES_HIGH[i], 1e-4f)
        }
        assertEquals(HorizonRim.MEADOW_HIGH, HorizonRim.of(Biome.MEADOW, high = true))
        assertEquals(HorizonRim.MEADOW_MEDIUM, HorizonRim.of(Biome.MEADOW, high = false))
        // (0.30) The dunes' far crest at the high graphics (the medium graphics' dunes are drawn from their own ridges).
        assertEquals(HorizonRim.DUNES_HIGH, HorizonRim.of(Biome.DUNES, high = true))
        assertNull(HorizonRim.of(Biome.DUNES, high = false))
        for (b in Biome.entries) if (b != Biome.MEADOW && b != Biome.DUNES) { assertNull(b.name, HorizonRim.of(b, true)); assertNull(b.name, HorizonRim.of(b, false)) }
        // Between its steps, a straight line.
        assertEquals((HorizonRim.MEADOW_HIGH[20] + HorizonRim.MEADOW_HIGH[21]) / 2, HorizonRim.at(HorizonRim.MEADOW_HIGH, 20.5f / 40), 1e-6f)
    }

    @Test fun thePathRisesAndSetsOnTheHillsCrest() {
        val report = StringBuilder()
        for ((place, zone) in listOf(GeoPoint(25.2048, 55.2708) to "Asia/Dubai", GeoPoint(51.5072, -0.1276) to "Europe/London"))
        for (date in listOf(LocalDate.of(2026, 6, 21), LocalDate.of(2026, 11, 18), LocalDate.of(2026, 12, 21)))
        for (rim in listOf(HorizonRim.MEADOW_MEDIUM, HorizonRim.MEADOW_HIGH, HorizonRim.DUNES_HIGH)) {
            val config = WatchConfig(point = place, zoneId = zone, placeEn = "x", placeAr = null, fromGps = false,
                profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
                hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
            val day = config.day(date)
            val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
            val path = SunPath.of(date, place, ZoneId.of(zone))
            val plain = SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, false, Terrain.HILLS, 1L, 7L,
                latitude = place.latitude, longitude = place.longitude)
            val scene = plain.copy(rim = rim)
            val d = 2.625f
            val w = 412 * d; val hy = 318 * d; val arc = 237 * d; val ground = 394 * d
            val g = SkyGeometry(scene, w, hy, arc, ground)
            val g0 = SkyGeometry(plain, w, hy, arc, ground)
            val r = path.fraction(events.toMap().getValue(Prayer.SHURUQ)); val s = path.fraction(events.toMap().getValue(Prayer.MAGHRIB))
            // The ends: where they were across, on the crest at that x (unless held to keep [SimpleArch.MAX_RIM] of the arch).
            // (Round 12b, the owner's wave, 9 December 2026) The path crosses the crest at the true sunrise and sunset (the
            // upper edge on it, found here by bisection); the marks, at the prayers' minutes, stand where the Sun then is,
            // off the crest by no more than the Sun's own height then on the wave's scale. Until then the arch's ends were
            // the marks, exactly on the crest.
            val k = g.kArch
            val crests = ArrayList<Float>()
            for ((f, rising) in listOf(r to true, s to false)) {
                val x = g.x(f)
                assertEquals(g0.x(f), x, 0.01f)
                var lo = f - 30.0 / 1440; var hi = f + 30.0 / 1440
                repeat(60) { val m = (lo + hi) / 2; if ((scene.elevationAt(m) < -0.8333) == rising) lo = m else hi = m }
                // (26 December 2026: the crest where the Sun truly rises and sets, always the same two places; until then at the marks'
                // x, a minute's way beside them.)
                val crest = hy - minOf(HorizonRim.at(rim, g.x((lo + hi) / 2) / w) * w, SimpleArch.MAX_RIM * (hy - arc))
                crests += crest
                assertTrue("over the true horizon", crest < hy)
                assertEquals("on the crest at the true ${if (rising) "sunrise" else "sunset"}", crest, g.y(0.0, (lo + hi) / 2), 0.01f)
                val app = SkyGeometry.apparent(scene.elevationAt(f)).toFloat()
                // (22 December 2026, the wave in time: the formula's own height, [TimeWaveSpec]; until then the Sun's apparent height on the arch's scale.)
                assertEquals("the mark by the crest", crest, prayerMark(scene, g, f).y, kotlin.math.abs(TimeWaveSpec.y(g, scene, f, 0f, arc) - crest) + 0.01f)
            }
            // The shape: the Sun's own height over the seen horizon, which passes smoothly and one way from the one end's
            // crest to the other's through the day; one scale, noon's height the arch's, noon at the arch's top.
            assertEquals("the scale", (g.horizonUnder(scene.noonFraction)!! - arc) / SkyGeometry.apparent(path.maxElevation).toFloat(), g.kArch, 1e-3f * g.kArch)
            assertEquals("noon at the arch's top", arc, g.y(0.0, scene.noonFraction), 0.01f)
            var u = 0.0; var lastBase = crests[0]
            while (u <= 1.0001) {
                val f = r + u * (s - r)
                val base = g.horizonUnder(f)!!
                assertTrue("the horizon one way at $u", (base - lastBase) * (crests[1] - crests[0]) >= -1e-3f)
                assertTrue("the horizon between the ends at $u", base >= minOf(crests[0], crests[1]) - 1e-3f && base <= maxOf(crests[0], crests[1]) + 1e-3f)
                val app = SkyGeometry.apparent(scene.elevationAt(f)).toFloat()
                // (22 December 2026, the wave in time: the formula's own height, [TimeWaveSpec]; until then the Sun's apparent height on the arch's scale.)
                if (app >= 0) assertEquals("shape at $u", TimeWaveSpec.y(g, scene, f, 0f, arc), g.y(scene.elevationAt(f), f), 0.01f)
                else assertTrue("under the seen horizon at $u, as the Sun is", g.y(scene.elevationAt(f), f) >= base)
                lastBase = base; u += 0.05
            }
            // Fajr and Isha under the ends, as deep under them as the Sun is (the night's own test checks how deep).
            assertTrue(prayerMark(scene, g, path.fraction(events.toMap().getValue(Prayer.ISHA))).y > g.y(0.0, s))
            report.append(String.format("%s %s %s: ends %.0f and %.0f dp over the true horizon, the arch %.0f dp tall\n", zone, date,
                if (rim === HorizonRim.MEADOW_HIGH) "high  " else if (rim === HorizonRim.DUNES_HIGH) "dunes " else "medium", (hy - g.y(0.0, r)) / d, (hy - g.y(0.0, s)) / d, (minOf(g.y(0.0, r), g.y(0.0, s)) - arc) / d))
        }
        println(report)
    }
}
