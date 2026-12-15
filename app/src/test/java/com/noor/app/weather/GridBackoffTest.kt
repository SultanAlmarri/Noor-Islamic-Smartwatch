package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Test

/**
 * (Map round 17) Open-Meteo refusing for asking too much (HTTP 429): the app waits as it is told, or a wait doubling from
 * 5 s, never asks again sooner, starts again after a success; and meanwhile the map keeps the last grid it had.
 */
class GridBackoffTest {
    @Test fun refusalsWaitDoublingUpToTheCapAndASuccessStartsAgain() {
        val b = Backoff(baseMs = 5_000, maxMs = 60_000)
        assertEquals(0L, b.waitMs(0))
        assertEquals(5_000L, b.refused(0, null))
        assertEquals(5_000L, b.waitMs(0)); assertEquals(1_000L, b.waitMs(4_000)); assertEquals(0L, b.waitMs(5_000))
        assertEquals(10_000L, b.refused(5_000, null))
        assertEquals(20_000L, b.refused(15_000, null))
        assertEquals(40_000L, b.refused(35_000, null))
        assertEquals(60_000L, b.refused(75_000, null))
        assertEquals(60_000L, b.refused(135_000, null))
        b.ok()
        assertEquals(5_000L, b.refused(200_000, null))
    }

    @Test fun theServicesRetryAfterIsHonoured() {
        val b = Backoff(baseMs = 5_000, maxMs = 60_000)
        assertEquals(90_000L, b.refused(0, 90))
        assertEquals(90_000L, b.waitMs(0))
        // A shorter wait later never shortens the one already set.
        b.refused(1_000, 2)
        assertEquals(89_000L, b.waitMs(1_000))
        // No more than an hour, whatever it says.
        assertEquals(3_600_000L, Backoff().refused(0, 100_000))
    }

    @Test fun theMapAndTheForecastShareOneWaitAndCountARefusalOnce() {
        var now = 1_000_000L
        val gate = RateGate(RateGate.MemoryStore(), clock = { now }, jitter = { 0.0 })
        // The forecast refused: the map waits as long, though its own services have not refused it.
        gate.refused(600_000L)
        assertEquals(600_000L, OpenMeteoShare.waitMs(0L, gate))
        assertEquals(600_000L, OpenMeteoShare.waitMs(5_000L, gate))
        // A refusal the map is told the same of while the forecast already waits is not counted again.
        assertEquals(false, OpenMeteoShare.refused(gate, 300L))
        now += 600_000L
        assertEquals(0L, OpenMeteoShare.waitMs(0L, gate))
        // The minute's share (a short wait, or none) stays the map's own: the forecast keeps asking.
        assertEquals(false, OpenMeteoShare.refused(gate, 10L))
        assertEquals(false, OpenMeteoShare.refused(gate, null))
        assertEquals(0L, gate.waitMs())
        // The hour's share spent, told to the map: the forecast waits too, once.
        assertEquals(true, OpenMeteoShare.refused(gate, 3_600L))
        assertEquals(3_600_000L, gate.waitMs())
        assertEquals(false, OpenMeteoShare.refused(gate, 3_600L))
        // An answer ends it for both.
        gate.answered()
        assertEquals(0L, OpenMeteoShare.waitMs(0L, gate))
    }

    @Test fun eachServiceWaitsOnItsOwn() {
        HostBackoff.reset()
        HostBackoff.of(WeatherGrids.FORECAST_HOST).refused(System.currentTimeMillis(), 30)
        assertEquals(0L, HostBackoff.of(WeatherGrids.AIR_HOST).waitMs(System.currentTimeMillis()))
        HostBackoff.reset()
    }

    private fun grid(south: Double, west: Double, step: Double, rows: Int, cols: Int, air: Boolean): WeatherGrid {
        val n = rows * cols
        val f = mutableMapOf(
            WeatherGrid.Field.TEMP to FloatArray(n) { 20f }, WeatherGrid.Field.CLOUD to FloatArray(n) { 50f },
            WeatherGrid.Field.WIND_U to FloatArray(n) { 1f }, WeatherGrid.Field.WIND_V to FloatArray(n) { 1f },
            WeatherGrid.Field.RAIN to FloatArray(n) { 0f })
        if (air) { f[WeatherGrid.Field.DUST] = FloatArray(n) { 100f }; f[WeatherGrid.Field.AQI] = FloatArray(n) { 50f } }
        return WeatherGrid(south, west, step, rows, cols, longArrayOf(0L), f, 0L)
    }

    @Test fun refusedTheMapKeepsTheLastGridItHadForThePlace() {
        val view = WeatherGrid.Region(10.0, 40.0, 2.0, 10, 10)
        val world = grid(-84.0, -180.0, 12.0, 15, 31, air = true)
        val fine = grid(6.0, 36.0, 2.0, 16, 16, air = true)
        val fineNoAir = grid(6.0, 36.0, 2.0, 16, 16, air = false)
        val elsewhere = grid(-40.0, -80.0, 2.0, 10, 10, air = true)
        // The finest that covers the place.
        assertSame(fine, WeatherGrids.staleFor(listOf(world, elsewhere, fine), view, air = true))
        // The dust and the air need a grid with them.
        assertSame(world, WeatherGrids.staleFor(listOf(world, fineNoAir), view, air = true))
        assertSame(fineNoAir, WeatherGrids.staleFor(listOf(world, fineNoAir), view, air = false))
        assertNull(WeatherGrids.staleFor(listOf(elsewhere), view, air = false))
    }

    @Test fun anOldGridKeptMeanwhileIsAskedForAgainOnceAllowed() {
        // (The map asks again for a grid no longer fresh: the one kept while Open-Meteo asked it to wait.)
        val g = grid(6.0, 36.0, 2.0, 16, 16, air = true)
        assertEquals(true, WeatherGrids.fresh(g, nowS = 60))
        assertEquals(false, WeatherGrids.fresh(g, nowS = WeatherGrids.keepFor(2.0) + 1))
        // A wait longer than the map sits out is not sat out: the old grid is shown instead.
        assertEquals(true, Backoff().refused(0, 3600) > WeatherGrids.WAIT_IN_PLACE_MS)
    }
}
