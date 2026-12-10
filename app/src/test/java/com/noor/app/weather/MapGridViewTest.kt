package com.noor.app.weather

import com.noor.app.ui.weather.map.MapLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.pow

/**
 * (Map round 13, the owner, 10 December 2026: "zoomed out, the weather only covers a square around my location".) The
 * grid follows the view: whatever is on screen, out to the whole world, is covered, coarse far out and fine close in,
 * never more points at once than Open-Meteo's free service takes in a minute; across the date line too.
 */
class MapGridViewTest {
    /** The view of a 412 × 900 dp phone map at [zoom] around [lat],[lon], as the map screen reads it. */
    private fun view(lat: Double, lon: Double, zoom: Double): DoubleArray {
        val world = 512.0 * 2.0.pow(zoom)
        val lonSpan = 412.0 / world * 360.0
        val my = MapLayer.mercY(lat.coerceIn(-85.0, 85.0)); val dy = 900.0 / world * 2 * PI
        return doubleArrayOf(MapLayer.latOfMercY(my - dy / 2), lon - lonSpan / 2, MapLayer.latOfMercY(my + dy / 2), lon + lonSpan / 2)
    }

    private fun grid(r: WeatherGrid.Region, value: (Double, Double) -> Float): WeatherGrid {
        val v = FloatArray(r.rows * r.cols) { i -> value(r.south + (i / r.cols) * r.step, r.west + (i % r.cols) * r.step) }
        return WeatherGrid(r.south, r.west, r.step, r.rows, r.cols, longArrayOf(0L), mapOf(WeatherGrid.Field.TEMP to v), 0L)
    }

    @Test fun theWholeWorldIsCoveredWithinOneMinutesShare() {
        val r = WeatherGrid.Region.around(-85.0, -180.0, 85.0, 180.0)
        assertTrue("${r.points} points", r.points <= WeatherGrid.Region.MAX_POINTS)
        assertEquals(360.0, r.east - r.west, 1e-9)
        assertTrue(r.south <= -80.0 && r.north >= 80.0)
    }

    @Test fun everyViewIsCoveredAtEveryZoom() {
        var lastStep = Double.MAX_VALUE
        for (zoom in listOf(0.0, 0.8, 1.5, 2.5, 3.5, 4.5, 5.2, 6.5, 8.0, 9.5, 10.5)) {
            var stepHere = 0.0
            for ((lat, lon) in listOf(25.2 to 55.3, 51.5 to -0.1, -33.9 to 151.2, 64.1 to -21.9, 0.0 to 179.0, -54.8 to -68.3)) {
                val v = view(lat, lon, zoom)
                val r = WeatherGrid.Region.around(v[0], v[1], v[2], v[3])
                assertTrue("zoom $zoom at $lat,$lon: ${r.points} points", r.points <= WeatherGrid.Region.MAX_POINTS)
                assertTrue(r.step >= 0.1 - 1e-9)
                val g = grid(r) { _, _ -> 20f }
                assertTrue("zoom $zoom at $lat,$lon: the grid serves its own view", g.serves(v[0], v[1], v[2], v[3], r.step))
                // Every place on screen has a value: corners, middle, edges (up to ±85°, the map's edge, or the coarse
                // lattice's last row short of the poles).
                val reach = minOf(84.9, Math.floor(90.0 / r.step + 1e-9) * r.step)
                for (fy in listOf(0.0, 0.5, 1.0)) for (fx in listOf(0.0, 0.25, 0.5, 0.75, 1.0)) {
                    val la = (v[0] + (v[2] - v[0]) * fy).coerceIn(-reach, reach); val lo = v[1] + (v[3] - v[1]) * fx
                    assertFalse("zoom $zoom at $lat,$lon: nothing at $la,$lo", g.sample(WeatherGrid.Field.TEMP, la, lo, 0f).isNaN())
                }
                if (lat == 25.2) stepHere = r.step
            }
            // Closer in, the points come closer together (or stay).
            assertTrue("zoom $zoom: $stepHere after $lastStep", stepHere <= lastStep + 1e-9)
            lastStep = stepHere
        }
        assertEquals("close in, as fine as the forecast allows", 0.1, lastStep, 1e-9)
    }

    @Test fun acrossTheDateLine() {
        // A view from 170° E to 170° W (190° on the map's unbroken longitudes).
        val r = WeatherGrid.Region.around(-10.0, 170.0, 10.0, 190.0)
        val g = grid(r) { _, lon -> (((lon % 360.0) + 360.0) % 360.0).toFloat() }
        // A touch at 175° W (as the map gives it) reads the grid's 185°.
        assertEquals(g.sample(WeatherGrid.Field.TEMP, 0.0, 185.0, 0f), g.sample(WeatherGrid.Field.TEMP, 0.0, -175.0, 0f), 1e-3f)
        assertEquals(185f, g.sample(WeatherGrid.Field.TEMP, 0.0, -175.0, 0f), 0.5f)
        // Moved on past the line, the camera says −178°: the same grid still serves, laid a turn of the Earth west.
        assertTrue(g.serves(-5.0, -188.0, 5.0, -172.0, r.step))
        assertEquals(-360.0, g.lonShiftFor(-180.0), 1e-9)
        assertEquals(0.0, g.lonShiftFor(178.0), 1e-9)
        // A grid that does not reach a view does not serve it, nor a coarser one a closer look.
        assertFalse(g.serves(-5.0, 100.0, 5.0, 120.0, r.step))
        assertFalse(g.serves(-5.0, 175.0, 5.0, 180.0, r.step / 4))
    }

    @Test fun theFreeServicesLimitsAreKept() {
        GridBudget.reset()
        val t = 1_000_000_000L
        assertEquals(true, GridBudget.tryTake("h", 300, t))
        // A second view within the minute waits (its share would pass 540 a minute)...
        assertNull(GridBudget.tryTake("h", 300, t + 10_000))
        // ...and goes once the minute has passed.
        assertEquals(true, GridBudget.tryTake("h", 300, t + 60_000))
        // Another service has its own count.
        assertEquals(true, GridBudget.tryTake("other", 300, t + 60_000))
        // Past an hour's share nothing more is asked until it frees.
        var now = t + 120_000; var taken = 600
        while (taken + 300 <= GridBudget.PER_HOUR) { assertEquals(true, GridBudget.tryTake("h", 300, now)); taken += 300; now += 61_000 }
        assertEquals(false, GridBudget.tryTake("h", 300, now))
        assertEquals(true, GridBudget.tryTake("h", 300, t + 3_600_000L + 61_000))
        GridBudget.reset()
    }

    /**
     * (Seen on the emulator, 10 December 2026: zoomed out from a city, the layer was a small square for some 20 seconds,
     * until the view's own grid came.) While the view's own is fetched, the widest grid on hand that covers the view is
     * shown in its place; once the view's own covers it, that is shown.
     */
    @Test fun aWiderGridStandsInWhileTheViewsOwnIsFetched() {
        val world = grid(WeatherGrid.Region.around(-85.0, -180.0, 85.0, 180.0)) { _, _ -> 20f }
        val city = grid(WeatherGrid.Region.around(24.9, 55.0, 25.5, 55.6)) { _, _ -> 25f }
        val gulf = view(25.2, 55.3, 5.5)
        val street = view(25.2, 55.3, 11.0)
        assertTrue(com.noor.app.ui.weather.map.shownGrid(city, world, gulf, false) === world)
        assertTrue(com.noor.app.ui.weather.map.shownGrid(city, world, street, false) === city)
        assertTrue(com.noor.app.ui.weather.map.shownGrid(city, null, gulf, false) === city)
        assertNull(com.noor.app.ui.weather.map.shownGrid(null, world, gulf, false))
        // (The air's layer needs the air's fields: a wide grid without them does not stand in.)
        assertTrue(com.noor.app.ui.weather.map.shownGrid(city, world, gulf, true) === city)
    }
}
