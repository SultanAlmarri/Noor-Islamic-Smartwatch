package com.noor.app.weather

import android.app.Application
import com.noor.app.ui.weather.map.CardWeather
import com.noor.app.ui.weather.map.MapTileLooks.Failure
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.net.UnknownHostException

/**
 * (26 December 2026) The map's weather holds two days of hours. When no newer one could be had, the last was given out however old it was, and its last hour
 * stood on the map as now: three days on, the temperature of the day before yesterday. It is given out as long as it holds this hour.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OldGridIsNotNowTest {
    private val app: Application get() = RuntimeEnvironment.getApplication()
    private val r = WeatherGrid.Region(24.0, 54.0, 1.0, 3, 3)
    @Before @After fun clean() { GridBudget.reset(); HostBackoff.reset(); ForecastGate.forTests = null }

    /** The grid had [ago] hours ago, as the phone keeps it; and then no connection. */
    private fun had(ago: Int): WeatherGrid? = runBlocking {
        assertNotNull(WeatherGrids(app) { _, form -> CardWeather.answer(form, ago) }.get(r, false))
        val f = File(app.filesDir, "weather/grids").listFiles()!!.single { it.name.endsWith(".json") }
        f.writeText(JSONObject(f.readText()).put("fetchedAt", System.currentTimeMillis() / 1000 - ago * 3600L).toString()); f.setLastModified(System.currentTimeMillis() - ago * 3_600_000L)
        val now = WeatherGrids(app) { url, _ -> throw UnknownHostException(url) }
        now.get(r, false).also { if (it == null) assertEquals(Failure.OFFLINE, now.failure) }.also { f.delete() }
    }

    @Test fun aGridWhoseHoursAreOverIsNotGivenOutAsNow() {
        assertNotNull("thirty hours on it still tells of this hour", had(30))
        assertNotNull("in its last hour too", had(WeatherGrids.HOURS - 1))
        assertNull("its hours are over", had(WeatherGrids.HOURS + 2))
    }
}
