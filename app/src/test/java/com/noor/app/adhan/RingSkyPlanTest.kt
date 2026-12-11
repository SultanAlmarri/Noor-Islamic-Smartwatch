package com.noor.app.adhan

import com.noor.app.sky.RingClouds
import com.noor.app.ui.today.SunPaths
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/** (0.37) The ringing screen's scene: where it faces, the day's sunrise and sunset it stands its Sun on, its clouds. */
class RingSkyPlanTest {
    private val dubai = GeoPoint(25.2048, 55.2708)
    private val zone = ZoneId.of("Asia/Dubai")
    private val day = LocalDate.of(2026, 12, 11)

    @Test
    fun itFacesTheSunNearTheHorizon() {
        val path = SunPaths.of(day, dubai, zone)
        val events = RingSkyPlan.sunEvents(path, day, zone)
        assertEquals(listOf(Prayer.SHURUQ, Prayer.MAGHRIB), events.map { it.first })
        // Sunrise and sunset in Dubai on 11 December are near 6:55 and 17:30 (to a few minutes).
        val rise = events[0].second.atZone(zone).toLocalTime(); val set = events[1].second.atZone(zone).toLocalTime()
        assertTrue("sunrise $rise", rise.hour == 6 && rise.minute in 45..59)
        assertTrue("sunset $set", set.hour == 17 && set.minute in 20..40)
        // The Sun's upper edge on the horizon at both (refraction included).
        for ((_, t) in events) assertEquals(-0.8333, path.elevationAt(t), 0.02)
        // Maghrib's Adhan, the Sun just under: the view faces it, the moment itself in the middle.
        val maghrib = events[1].second.plusSeconds(120)
        assertEquals(path.fraction(maghrib), RingSkyPlan.facing(path, events, maghrib)!!, 1e-9)
        // Fajr's, the Sun some 18° under: the scenery's own view.
        val fajr = day.atTime(5, 30).atZone(zone).toInstant()
        assertTrue(path.elevationAt(fajr) < -RingSkyPlan.FACE_SUN)
        assertNull(RingSkyPlan.facing(path, events, fajr))
        // Dhuhr's: high, the scenery's own view; just after sunrise: faces it.
        assertNull(RingSkyPlan.facing(path, events, day.atTime(12, 20).atZone(zone).toInstant()))
        assertNotNull(RingSkyPlan.facing(path, events, events[0].second.plusSeconds(600)))
        // Within 12° either side, and only there.
        for (m in 0 until 24 * 60 step 7) {
            val t = day.atStartOfDay(zone).plusMinutes(m.toLong()).toInstant()
            assertEquals("at $t", abs(path.elevationAt(t)) <= RingSkyPlan.FACE_SUN, RingSkyPlan.facing(path, events, t) != null)
        }
    }

    @Test
    fun aDayWithoutSunriseOrSunsetKeepsItsOwnView() {
        val tromso = GeoPoint(69.6492, 18.9553); val oslo = ZoneId.of("Europe/Oslo")
        val path = SunPaths.of(day, tromso, oslo)
        val events = RingSkyPlan.sunEvents(path, day, oslo)
        assertTrue("the polar night has no sunrise or sunset", events.isEmpty())
        assertNull(RingSkyPlan.facing(path, events, day.atTime(12, 0).atZone(oslo).toInstant()))
    }

    @Test
    fun theCloudsAreTheBestOfTheirAmount() {
        val glow = RingClouds.lightOf(-3.0)
        assertEquals(RingClouds.Light.GLOW, glow)
        assertEquals(RingClouds.Light.DAY, RingClouds.lightOf(40.0))
        assertEquals(RingClouds.Light.NIGHT, RingClouds.lightOf(-20.0))
        // Maghrib's look (the owner's choice, set AO): a veil high and in the middle, the low clouds as the day has them.
        for (s in listOf("hi_ripples", "hi_wisps", "hi_mixed", "hi_sprays", "hi_veil")) assertEquals("hi_veil", RingClouds.pick(glow, 0, s))
        for (s in listOf("mi_bands", "mi_sheet", "mi_patches", "mi_veil")) assertEquals("mi_veil", RingClouds.pick(glow, 1, s))
        for (s in listOf("lo_scattered", "lo_towers", "lo_congestus", "lo_front", "lo_broken")) assertEquals("broken, lit from under", "lo_broken", RingClouds.pick(glow, 2, s))
        for (s in listOf("lo_few", "lo_overcast", "lo_overcast_breaks", "lo_storm", "lo_cb_far", "lo_cb_line"))
            assertEquals("a few stay a few, a closed sky closed, a storm a storm", s, RingClouds.pick(glow, 2, s))
        for (s in listOf("lo_scattered", "lo_towers", "lo_congestus")) assertEquals("by day and night the weather's own", s, RingClouds.pick(RingClouds.Light.DAY, 2, s))
        // Never ripples, bands or patches; the sheet only away from the hour of colour.
        for (light in RingClouds.Light.entries) {
            assertTrue(RingClouds.pick(light, 0, "hi_ripples") != "hi_ripples")
            assertTrue(RingClouds.pick(light, 1, "mi_bands") != "mi_bands")
            assertTrue(RingClouds.pick(light, 1, "mi_patches") != "mi_patches")
        }
        assertEquals("mi_sheet", RingClouds.pick(RingClouds.Light.DAY, 1, "mi_sheet"))
        // Every set it picks is one the phone has.
        val clouds = (File("src/main/assets/sky2/clouds").takeIf { it.isDirectory } ?: File("app/src/main/assets/sky2/clouds")).list()!!.toSet()
        for (light in RingClouds.Light.entries) for (level in 0..2) for (s in clouds.filter { it.startsWith(listOf("hi_", "mi_", "lo_")[level]) })
            assertTrue("$light $level $s", RingClouds.pick(light, level, s) in clouds)
    }
}
