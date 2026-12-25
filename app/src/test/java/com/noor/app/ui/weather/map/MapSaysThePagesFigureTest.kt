package com.noor.app.ui.weather.map

import com.noor.app.weather.WeatherGrid
import com.noor.app.weather.WxFixture
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * (Night hunt, 25 December 2026) "Your place 24°" on the map at 2 PM, and 23° at 2 PM on the page the map was opened from: the
 * card read the map's own coarse grid. It says the place's own forecast, hour by hour, as the page does.
 */
class MapSaysThePagesFigureTest {
    private val here = GeoPoint(25.2048, 55.2708)

    @Test fun theCardSaysWhatThePageSays() {
        val x = WxFixture(); val now = x.today(10, 20); val two = x.today(14)
        x.set(x.temperature, two, 1, 23.4f); x.set(x.wind, two, 1, 18f); x.set(x.dust, two, 1, 41f)
        // (The rain of 2 to 3 PM is written at 3 PM.)
        x.set(x.rain, x.today(15), 1, 1.2f)
        val r = x.reading(now)
        val hours = LongArray(6) { x.today(12).epochSecond + it * 3600L }
        fun all(v: Float) = FloatArray(6 * 9) { v }
        val grid = WeatherGrid(24.0, 54.0, 1.0, 3, 3, hours, mapOf(WeatherGrid.Field.TEMP to all(24.2f), WeatherGrid.Field.WIND_U to all(12f), WeatherGrid.Field.WIND_V to all(0f),
            WeatherGrid.Field.RAIN to all(0.1f), WeatherGrid.Field.CLOUD to all(70f), WeatherGrid.Field.DUST to all(55f), WeatherGrid.Field.AQI to all(80f)), now.epochSecond)
        fun said(l: MapLayer, t: Long = two.epochSecond) = valueAtHome(l, r, grid, here, t)!!
        assertEquals("the temperature of the page's 2 PM", 23.4f, said(MapLayer.TEMP), 0.01f)
        assertEquals("the wind", 18f, said(MapLayer.WIND), 0.01f)
        assertEquals("the rain from 2 to 3", 1.2f, said(MapLayer.RAIN), 0.01f)
        assertEquals("the dust", 41f, said(MapLayer.DUST), 0.01f)
        assertEquals("the air", 30f, said(MapLayer.AIR), 0.01f)
        assertEquals("the clouds are the map's own", 70f, said(MapLayer.CLOUDS), 0.01f)
        // Past the forecast's end the grid still speaks; without either, nothing is said.
        assertEquals(24.2f, said(MapLayer.TEMP, x.time.last() + 7200), 0.01f)
        assertEquals(55f, said(MapLayer.DUST, x.time.last() + 7200), 0.01f)
        assertEquals("the grid not here yet: the page's figure all the same", 23.4f, valueAtHome(MapLayer.TEMP, r, null, here, two.epochSecond)!!, 0.01f)
        assertNull(valueAtHome(MapLayer.CLOUDS, r, null, here, two.epochSecond))
    }
}
