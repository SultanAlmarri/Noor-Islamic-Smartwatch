package com.noor.app.ui.today

import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2

/**
 * (25 December 2026) The medium graphics' night looks one way. The home sky faces the noon Sun: south in Dubai, north
 * in Sydney; its Moon and its brightest stars were drawn so, but its Milky Way and its faint stars always faced south,
 * so under a southern sky they were those of the other half of it, behind the person, and turned the other way through
 * the night.
 */
class StarsFaceTheMoonTest {
    @Test fun theWholeNightFacesTheNoonSun() {
        for ((name, point, zone) in listOf(
            Triple("Dubai", GeoPoint(25.2048, 55.2708), "Asia/Dubai"), Triple("Sydney", GeoPoint(-33.8688, 151.2093), "Australia/Sydney"),
            Triple("Cape Town", GeoPoint(-33.9249, 18.4241), "Africa/Johannesburg"), Triple("Oslo", GeoPoint(59.9139, 10.7522), "Europe/Oslo"),
        )) {
            val path = SunPath.of(LocalDate.of(2026, 7, 15), point, ZoneId.of(zone))
            val at = path.start.plusSeconds(22 * 3600)
            val scene = SkyScene(path, emptyList(), at, Prayer.FAJR, 1, point.latitude < 0, Terrain.DUNES, 3L, 5L, latitude = point.latitude, longitude = point.longitude)
            val view = SkyView(scene, 1080f, 1055f, 2.625f, SceneLayout(cloudTop = 0.70f, arcTop = 0.72f, horizon = 0.80f, ground = 0.98f), false)
            // Where the noon Sun stands: the middle of the view.
            val noon = path.azimuthAt(scene.instantAt(scene.noonFraction))
            val middle = if (abs(noon - 180.0) < 90.0) 180.0 else 0.0
            val axes = NightSky.axes(scene, view, at)
            // (26 December 2026, the picture always goes from left to right: facing north it is the mirror image, the stars with the Sun and the Moon.)
            val side = if (middle == 0.0) -1 else 1
            fun bearing(v: FloatArray) = (middle + side * Math.toDegrees(atan2(v[0].toDouble(), v[2].toDouble()))).mod(360.0)
            assertEquals("$name: the Sun goes from left to right", 1, view.geometry.travel)
            // The celestial pole lies due north, as high as the latitude.
            assertTrue("$name: the celestial pole at ${bearing(axes.celZ)}", bearing(axes.celZ).let { it < 0.5 || it > 359.5 })
            assertEquals(name, point.latitude, Math.toDegrees(asin(axes.celZ[1].toDouble())), 1e-3)
            // And the heart of the Milky Way where the same sum puts it as a star of the picture of the brightest ones.
            val star = NightSky.view(266.40499, -28.93617, point.latitude, NightSky.gmst(at) + point.longitude, middle)
            for (k in 0..2) assertEquals("$name, the Milky Way's centre", if (k == 0) side * star[k] else star[k], axes.galC[k].toDouble(), 1e-5)
        }
    }
}
