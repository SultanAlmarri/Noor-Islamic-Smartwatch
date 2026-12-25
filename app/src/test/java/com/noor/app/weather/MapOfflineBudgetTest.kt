package com.noor.app.weather

import android.app.Application
import com.noor.app.ui.weather.map.MapTileLooks.Failure
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.net.SocketTimeoutException
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

/**
 * (Night hunt, 25 December 2026, seen on the emulator) In airplane mode the map's Dust layer said "The weather service is
 * busy": every grid asked for was counted as Open-Meteo's calls, though none reached it, and a few looks at the map spent
 * its share of the hour. The connection back, the map went on saying so for up to an hour. Robolectric (the files kept).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapOfflineBudgetTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private fun counted() = MapCallBudget.shared(app).used(System.currentTimeMillis())
    private val offline: (String, String) -> String = { url, _ -> throw UnknownHostException(url) }

    @Before @After fun clean() { GridBudget.reset(); HostBackoff.reset(); ForecastGate.forTests = null }

    @Test fun whatNeverReachedOpenMeteoIsNotCounted() = runBlocking {
        val before = counted(); val grids = WeatherGrids(app, offline)
        // The map moved about without a connection: ten views, each its own grid with the air.
        for (k in 0 until 10) {
            assertNull(grids.get(WeatherGrid.Region(-40.0 + 6 * k, 40.0, 1.0, 14, 14), true))
            assertEquals("view $k", Failure.OFFLINE, grids.failure)
        }
        assertEquals(before, counted())
        for (host in listOf(WeatherGrids.FORECAST_HOST, WeatherGrids.AIR_HOST))
            assertEquals("nor of the minute's share, $host", true, GridBudget.tryTake(host, GridBudget.PER_MINUTE, System.currentTimeMillis()))
    }

    /** A silence after asking is counted, and so is the whole of a grid of which one part was answered. */
    @Test fun whatMayHaveReachedItStaysCounted() = runBlocking {
        val before = counted().first
        assertNull(WeatherGrids(app) { _, _ -> throw SocketTimeoutException("timeout") }.get(WeatherGrid.Region(10.0, 40.0, 1.0, 5, 5), false))
        assertEquals(before + 25, counted().first)
        val n = AtomicInteger()
        val one = WeatherGrids(app) { url, _ -> if (n.getAndIncrement() == 0) "[]" else throw UnknownHostException(url) }
        assertNull(one.get(WeatherGrid.Region(-20.0, 40.0, 1.0, 14, 14), false))
        assertEquals(before + 25 + 196, counted().first)
    }

    /** The pause after a refusal holds, whatever is given back. */
    @Test fun aRefusalsPauseHolds() = runBlocking {
        ForecastGate.forTests = RateGate(RateGate.MemoryStore())
        val asked = AtomicInteger(); val r = WeatherGrid.Region(10.0, 60.0, 1.0, 5, 5)
        assertNull(WeatherGrids(app) { _, _ -> asked.incrementAndGet(); throw WeatherGrids.HttpRefused(429, WeatherGrids.FORECAST_HOST, 3600) }.get(r, false))
        assertEquals(1, asked.get())
        val later = WeatherGrids(app) { url, _ -> asked.incrementAndGet(); throw UnknownHostException(url) }
        assertNull(later.get(r, false))
        assertEquals("nothing is asked in the hour it was told to wait", 1, asked.get())
        assertTrue(later.retryAtMs > System.currentTimeMillis() + 3_000_000L)
    }
}
