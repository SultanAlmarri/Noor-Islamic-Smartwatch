package com.noor.app.sky

import com.noor.app.ui.today.SceneLayout
import com.noor.app.ui.today.SkyLook
import com.noor.app.ui.today.SkyScene
import com.noor.app.ui.today.SkyView
import com.noor.app.ui.today.Terrain
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs

/**
 * (25 December 2026) The glow round the horizon the Sun went down behind stays where it is when the light on the clouds
 * changes from the Sun's to the Moon's, six degrees under the horizon. It went over to the Moon's side with it: the middle
 * of a cloudy evening sky lost a fifth of its brightness from one minute to the next, and so before every sunrise.
 */
class SunsGlowKeepsItsSideTest {
    private val events = listOf(Prayer.FAJR to 5 * 60, Prayer.DHUHR to 12 * 60 + 20, Prayer.ASR to 15 * 60, Prayer.MAGHRIB to 18 * 60, Prayer.ISHA to 20 * 60)

    @Test fun theGlowNeverChangesSidesAtAStroke() {
        // Dubai today; London, Helsinki and Reykjavik at midsummer, whose nights keep their glow over midnight; Sydney.
        for ((place, zone, date) in listOf(
            Triple(GeoPoint(25.2048, 55.2708), "Asia/Dubai", LocalDate.of(2026, 12, 25)), Triple(GeoPoint(51.5074, -0.1278), "Europe/London", LocalDate.of(2026, 6, 21)),
            Triple(GeoPoint(60.17, 24.94), "Europe/Helsinki", LocalDate.of(2026, 6, 21)), Triple(GeoPoint(64.15, -21.94), "Atlantic/Reykjavik", LocalDate.of(2026, 6, 21)), Triple(GeoPoint(-33.87, 151.21), "Australia/Sydney", LocalDate.of(2026, 12, 25)),
        )) for (moon in listOf(2, 9, 16, 23)) for (rtl in listOf(false, true)) check(place, ZoneId.of(zone), date, moon, rtl)
    }

    private fun check(place: GeoPoint, zone: ZoneId, first: LocalDate, moon: Int, rtl: Boolean) {
        val biome = Biome.DUNES; val year = SkyDirector.yearPhase(first.atTime(12, 0).atZone(zone).toInstant(), place.latitude < 0)
        val weather = SkyDirector.weather(7L, biome, year)
        var before: RealSkyFrame? = null; var elBefore = 0.0; var crossed = 0
        for (date in listOf(first, first.plusDays(1))) {
            val path = SunPath.of(date, place, zone)
            val scene = SkyScene(
                path, events.map { (p, m) -> p to date.atStartOfDay(zone).plusMinutes(m.toLong()).toInstant() }, now = path.start.plusSeconds(36_000), next = Prayer.DHUHR,
                hijriDay = moon, southernHemisphere = place.latitude < 0, terrain = Terrain.of(biome), latitude = place.latitude, longitude = place.longitude,
            )
            val view = SkyView(scene, 1080f, 2340f, 2.625f, SceneLayout(cloudTop = 0.22f, arcTop = 0.25f, horizon = 0.39f, ground = 0.47f), rtl)
            for (m in 0..1439) {
                val d = m / 1440.0; val el = scene.elevationAt(d)
                val now = RealSkyFrame.of(scene, view, SkyLook.at(scene, view, d), biome, weather, year, d, scene.instantAt(d), 1080f, 2340f,
                    textBottom = 500f, panelTop = 1100f, panelRadius = 40f, lightGlass = false, tint = floatArrayOf(1f, 1f, 1f, 0f),
                    fade = 1f, busy = true, still = false, lapse = 0f)
                before?.let { was ->
                    if ((elBefore < -6) != (el < -6)) crossed++
                    // (In a night with the Sun itself for its light, its side as well.)
                    if (elBefore > -6 && el > -6) assertTrue("$place $date, minute $m, the Sun at $el: the light's side ${was.landLight.dir[0]} to ${now.landLight.dir[0]}",
                        abs(was.landLight.dir[0] - now.landLight.dir[0]) < 0.08f)
                    for ((what, a, b) in listOf(Triple("land", was.landLight.glow, now.landLight.glow), Triple("clouds", was.cloudLight.glow, now.cloudLight.glow)))
                        for (k in 0..1) assertTrue("$place $date, day $moon of the moon, right to left $rtl, minute $m, the Sun at $el: the glow on the $what, side $k, ${a[k]} to ${b[k]}",
                            abs(a[k] - b[k]) < 0.06f)
                }
                before = now; elBefore = el
            }
        }
        assertTrue("the light changed over at $place ($crossed times)", crossed >= 3 || place.latitude > 60)
    }
}
