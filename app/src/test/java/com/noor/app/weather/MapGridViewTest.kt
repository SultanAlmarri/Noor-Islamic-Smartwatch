package com.noor.app.weather

import com.noor.app.ui.weather.map.MapLayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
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

    /**
     * (Map round 15, the owner, 11 December 2026: "It still doesn't load the whole world. When I click on a specific weather
     * setting, I should be able to see the entire world with that weather setting.") The cause: a view of the whole world
     * asked for a grid whose rows reached the poles (−90° and 90°), where the map's projection is infinite, and its
     * picture's every pixel came out clear. Now the picture stops at the map's edge (±85.05°), and the world's own grid
     * (under every view) is asked within one minute's share; its picture, widened round the Earth, has weather in every
     * pixel, for every layer drawn from points.
     */
    @Test fun everyLayerCoversTheWholeWorldZoomedOut() {
        val r = WeatherGrid.Region.world()
        assertTrue("${r.points} points", r.points <= GridBudget.PER_MINUTE)
        assertEquals(360.0, r.east - r.west, 1e-9)
        // The old cause, kept as a case: a lattice to the poles still gives a whole picture.
        val poles = WeatherGrid.Region.around(-85.0, -180.0, 85.0, 180.0, 720)
        assertTrue("the case reaches the poles: ${poles.south}..${poles.north}", poles.south <= -90.0 + 1e-9 && poles.north >= 90.0 - 1e-9)
        for (reg in listOf(r, poles)) {
            val n = reg.rows * reg.cols
            fun f(v: (Double, Double) -> Float) = FloatArray(n) { i -> v(reg.south + (i / reg.cols) * reg.step, reg.west + (i % reg.cols) * reg.step) }
            val g = WeatherGrid(reg.south, reg.west, reg.step, reg.rows, reg.cols, longArrayOf(0L), mapOf(
                WeatherGrid.Field.TEMP to f { la, _ -> (30 - abs(la) / 2).toFloat() },
                // (Clouds of 60 to 100 %: a clear sky is drawn clear, as it should be.)
                WeatherGrid.Field.CLOUD to f { _, lo -> (80 + 20 * kotlin.math.sin(Math.toRadians(lo))).toFloat() },
                WeatherGrid.Field.WIND_U to f { _, _ -> 5f }, WeatherGrid.Field.WIND_V to f { _, _ -> 3f },
                WeatherGrid.Field.RAIN to f { _, _ -> 2f }, WeatherGrid.Field.DUST to f { _, _ -> 300f },
                WeatherGrid.Field.AQI to f { _, _ -> 80f }), 0L)
            val wide = g.widened(150.0)
            // Widened, it reaches the map's top and bottom and runs past a turn of the Earth each way.
            assertTrue(MapLayer.southOf(wide) <= -MapLayer.MAP_EDGE + 1e-9 && MapLayer.northOf(wide) >= MapLayer.MAP_EDGE - 1e-9)
            assertTrue(wide.west <= -330.0 && wide.east >= 330.0)
            for (l in MapLayer.entries) {
                val (px, w, h) = MapLayer.colours(wide, l, 0f, 512)
                val clear = px.count { (it ushr 24) == 0 }
                assertTrue("$l over ${reg.south}..${reg.north}: ${w}x$h", w > 0 && h > 0)
                assertEquals("$l over ${reg.south}..${reg.north}: clear pixels", 0, clear)
            }
        }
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
        // More than a minute's share at once is refused, not left waiting for ever (map round 15).
        GridBudget.reset()
        assertEquals(false, GridBudget.tryTake("h", GridBudget.PER_MINUTE + 1, t))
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
