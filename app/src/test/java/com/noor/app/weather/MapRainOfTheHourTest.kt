package com.noor.app.weather

import com.noor.app.ui.weather.map.MapLayer
import com.noor.app.ui.weather.map.valueAtHome
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * (26 December 2026) The rain the service gives is that of a whole hour ("Preceding hour sum", Open-Meteo's documentation, https://open-meteo.com/en/docs,
 * hourly table, "Valid time": the 4 mm written at 4 PM fell from 3 to 4). The map blended it with the next hour's, as it does temperatures: touched
 * at 3:45 PM, "Now" said 1 mm of an hour of 4, and at 2:45 PM, still dry, 3 mm; the place's card under the same map and the weather page gave the hour's own.
 * At every minute: the map's figure at the place, its picture and the page's forecast say the same.
 */
class MapRainOfTheHourTest {
    private val here = GeoPoint(25.0, 55.0)

    @Test fun theMapsRainIsTheHoursRainToItsEnd() {
        // 2, 3, 4, 5, 6 and 7 PM; 4 mm written at 4 PM, 1 mm at 5 PM; the temperature rises by 6 degrees an hour. The same at all four points.
        val x = WxFixture(); val first = x.today(14).epochSecond
        val point = """{"latitude":25.0,"longitude":55.0,"hourly":{"time":[${(0 until 6).joinToString(",") { "${first + it * 3600L}" }}],
            "temperature_2m":[10,16,22,28,34,40],"precipitation":[0,0,4,1,0,0],"cloud_cover":[0,0,0,0,0,0],"wind_speed_10m":[0,0,0,0,0,0],"wind_direction_10m":[0,0,0,0,0,0],"wind_gusts_10m":[0,0,50,20,0,0]}}"""
        val grid = WeatherGrid.parse("[$point,$point,$point,$point]", null, 25.0, 55.0, 1.0, 2, 2, first)
        x.set(x.rain, x.today(16), 1, 4f); x.set(x.rain, x.today(17), 1, 1f)
        val page = x.reading(x.today(14))
        fun at(h: Int, m: Int) = x.today(h, m).epochSecond
        fun map(t: Long) = MapLayer.RAIN.value(grid, here.latitude, here.longitude, grid.hourIndex(t))

        assertEquals("a quarter to three, dry till three", 0f, map(at(14, 45)), 0.001f)
        assertEquals("three sharp", 4f, map(at(15, 0)), 0.001f)
        assertEquals("a quarter to four", 4f, map(at(15, 45)), 0.001f)
        assertEquals("four sharp", 1f, map(at(16, 0)), 0.001f)
        assertEquals("half past five, dry again", 0f, map(at(17, 30)), 0.001f)
        for (m in 0 until 240) {
            val t = first + m * 60L; val said = valueAtHome(MapLayer.RAIN, page, null, here, t)!!
            assertEquals("${Instant.ofEpochSecond(t).atZone(x.zone).toLocalTime()}: touched, and on the place's card", said, map(t), 0.001f)
            assertTrue("${Instant.ofEpochSecond(t).atZone(x.zone).toLocalTime()}: the picture", grid.pointsAt(WeatherGrid.Field.RAIN, grid.hourIndex(t))!!.all { kotlin.math.abs(it - said) < 0.001f })
        }
        // What is given for a moment still runs from one hour to the next.
        assertEquals("19 degrees between 16 and 22", 19f, MapLayer.TEMP.value(grid, here.latitude, here.longitude, grid.hourIndex(at(15, 30))), 0.01f)
        // The strongest gust is an hour's too ("Preceding hour max"); the map does not show it.
        assertEquals("the gusts of the hour from three", 50f, grid.sample(WeatherGrid.Field.GUSTS, here.latitude, here.longitude, grid.hourIndex(at(15, 20))), 0.001f)
    }
}
