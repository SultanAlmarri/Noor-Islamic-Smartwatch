package com.noor.app.ui.today

import com.noor.app.sky.HorizonRim
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.30) The Sun is seen down to the moment it sets and from the moment it rises (the owner, 29 November 2026: "when it
 * sets, or when it starts setting or rising, it just disappears, which is weird ... It should be visible all the way down
 * until it fully sets, and from the beginning when it is rising").
 */
class SunSetsInSightTest {
    /** The disc (medium and low graphics) is whole until the moment of sunset and gone a minute after it; never at a stroke. */
    @Test fun theDiscIsWholeUntilSunset() {
        for (el in listOf(30.0, 6.0, 2.0, 1.0, 0.5, 0.2, 0.0, -0.4, -0.7, -0.8)) assertEquals("disc at $el°", 1f, sunDiscShown(el), 1e-6f)
        assertEquals(0f, sunDiscShown(-1.1), 1e-6f)
        assertEquals(0f, sunDiscShown(-5.0), 1e-6f)
        var last = 0f; var el = -1.2
        while (el <= -0.75) { val v = sunDiscShown(el); assertTrue(v >= last); assertTrue("no jump at $el", v - last < 0.15f); last = v; el += 0.01 }
        // Its glow whole until half a degree from setting, fading after the disc (the air's afterglow).
        for (e in listOf(10.0, 1.0, -0.5)) assertEquals(1f, sunGlowShown(e), 1e-6f)
        assertTrue(sunGlowShown(-1.1) > 0.5f)
        assertEquals(0f, sunGlowShown(-2.5), 1e-6f)
    }

    private val land = listOf(File("src/main/assets/sky2/land"), File("app/src/main/assets/sky2/land")).first { it.isDirectory }
    private fun skyline(id: String): FloatArray {
        val body = Regex("\"skyline\"\\s*:\\s*\\[([^\\]]*)\\]").find(File(land, "$id/land.json").readText())!!.groupValues[1]
        return body.split(',').map { it.trim().toFloat() }.toFloatArray()
    }

    /** The moment [path]'s Sun crosses [el] in the morning or the evening. */
    private fun crossing(path: SunPath, el: Double, morning: Boolean): Instant {
        var lo = path.start.epochSecond + if (morning) 0 else 12 * 3600L; var hi = lo + 12 * 3600L
        repeat(50) { val m = (lo + hi) / 2; if ((path.elevationAt(Instant.ofEpochSecond(m)) < el) == morning) lo = m else hi = m }
        return Instant.ofEpochSecond((lo + hi) / 2)
    }

    /**
     * The high graphics over the dunes and the green hills: their ends on the land that is drawn (HorizonRim), so in the
     * last minutes before Maghrib and the first after Shuruq the land hides at most half of the disc (until 0.29 the dunes'
     * crest, a few dp, hid it whole and the Sun was gone as it began to set), and at Maghrib itself part of it still shows.
     */
    @Test fun overTheDunesAndTheHillsTheSunSetsOnTheLand() {
        val report = StringBuilder()
        for ((id, rim) in listOf("dunes" to HorizonRim.DUNES_HIGH, "meadow" to HorizonRim.MEADOW_HIGH)) {
            val sky = skyline(id)
            for ((place, zone) in listOf(GeoPoint(25.2048, 55.2708) to "Asia/Dubai", GeoPoint(51.5072, -0.1276) to "Europe/London"))
            for (date in listOf(LocalDate.of(2026, 3, 20), LocalDate.of(2026, 6, 21), LocalDate.of(2026, 11, 4), LocalDate.of(2026, 12, 21))) {
                val config = WatchConfig(point = place, zoneId = zone, placeEn = "x", placeAr = null, fromGps = false,
                    profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
                    hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
                val day = config.day(date)
                val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
                val path = SunPath.of(date, place, ZoneId.of(zone))
                val scene = SkyScene(path, events, path.start.plusSeconds(12 * 3600), Prayer.DHUHR, 10, false, Terrain.DUNES, 1L, 7L,
                    latitude = place.latitude, longitude = place.longitude, rim = rim)
                // The home screen of a 412 dp phone (xxhdpi), as HorizonRimTest; the real sky's disc.
                val d = 2.625f
                val w = 412 * d; val hy = 318 * d; val arc = 237 * d; val ground = 394 * d
                val g = SkyGeometry(scene, w, hy, arc, ground)
                val disc = 0.0135f * SunLift.FOCAL * w
                for (morning in listOf(true, false)) for (el in listOf(2.0, 1.0, 0.3, -0.4, -0.8)) {
                    val f = path.fraction(crossing(path, el, morning))
                    val x = g.x(f); val y = g.y(scene.elevationAt(f), f)
                    val top = SunLift.skylineY(sky, x, w, hy, rtl = false)
                    val hidden = sunHidden(y, top, disc, scene.elevationAt(f))
                    if (el >= 0.3) assertTrue("$id $zone $date ${if (morning) "rising" else "setting"} at $el°: the land hides the disc (centre ${y - top} px under it)", y - top <= 0.35f * disc)
                    assertTrue("$id $zone $date at $el°: the whole disc is under the land", y - disc < top)
                    if (el == -0.8) report.append(String.format("%s %s %s %s: at sunset the disc's centre %.1f px over the land (disc %.0f px), ring %.2f\n",
                        id, zone, date, if (morning) "rise" else "set ", top - y, disc, hidden))
                }
            }
        }
        println(report)
    }
}
