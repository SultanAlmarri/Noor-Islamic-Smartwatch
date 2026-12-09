package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.36 bug hunt) One point the service gave nothing for (NaN) must not leave a clear disc on the weather map: around it
 * the map reads the points that are there. Only where the service gave nothing at all is there nothing to draw.
 */
class WeatherGridGapTest {
    private fun grid(values: FloatArray) = WeatherGrid(24.0, 54.0, 0.5, 5, 5, longArrayOf(0L), mapOf(WeatherGrid.Field.DUST to values), 0L)

    @Test fun oneMissingPointLeavesNoHole() {
        val v = FloatArray(25) { 100f }
        v[2 * 5 + 2] = Float.NaN   // the middle point
        val g = grid(v)
        // Every place around the missing point, on a fine sweep, reads the dust there (100), never nothing.
        var lat = 24.5
        while (lat <= 25.5) {
            var lon = 54.5
            while (lon <= 55.5) {
                val d = g.sample(WeatherGrid.Field.DUST, lat, lon, 0f)
                assertFalse("NaN at $lat $lon", d.isNaN())
                assertEquals("at $lat $lon", 100f, d, 0.5f)
                lon += 0.05
            }
            lat += 0.05
        }
    }

    @Test fun nothingWhereTheServiceGaveNothing() {
        val g = grid(FloatArray(25) { Float.NaN })
        assertTrue(g.sample(WeatherGrid.Field.DUST, 25.0, 55.0, 0f).isNaN())
    }
}
