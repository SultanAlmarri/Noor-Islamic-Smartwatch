package com.noor.app.ui.weather.map

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import com.noor.app.ui.weather.map.CardWeather.DUBAI
import com.noor.app.weather.WeatherGrids
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger

/**
 * (26 December 2026) An hour after the last look the weather page's map card asked for its weather anew and was an empty box until it came, though the phone
 * held a forecast of this very hour. That one stands meanwhile. One whose hours are over is no weather of now, and stays away.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class MapCardShowsWhatThePhoneHasTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private val slow = CountDownLatch(1)
    @Before fun setUp() = CardWeather.setUp(true)
    @After fun clean() { slow.countDown(); CardWeather.setUp(false) }

    @Test fun theForecastOnThePhoneStandsWhileTheNewestIsOnItsWay() {
        val app = rule.activity.applicationContext; var visit by mutableIntStateOf(0); var ago = 5; val drawn = AtomicInteger()
        CardMap.draw = { _, _, _, _, _, _ -> drawn.incrementAndGet(); CompletableDeferred<Nothing?>().await() }
        // The first look, five hours ago: its forecast is kept on the phone.
        WeatherGrids.shared = WeatherGrids(app) { _, form -> CardWeather.answer(form, ago) }
        rule.setContent { key(visit) { Box(Modifier.testTag("card")) { WeatherMapCard(DUBAI, CardWeather.units, {}) } } }
        rule.waitUntil(20_000) { drawn.get() == 1 }
        val kept = File(app.filesDir, "weather/grids").listFiles()!!.single { it.name.endsWith(".json") }
        fun aged(hours: Int) { val o = JSONObject(kept.readText()); kept.writeText(o.put("fetchedAt", System.currentTimeMillis() / 1000 - hours * 3600L).toString()); kept.setLastModified(System.currentTimeMillis() - hours * 3_600_000L) }
        val b = CardWeather.box(rule); val dark = Color.rgb(0x14, 0x1E, 0x30)
        fun there() = CardWeather.shot(rule).getPixel((b.left + b.width * 0.8f).toInt(), (b.top + b.height * 0.2f).toInt())
        // The next look: the newest is asked for, and does not come yet.
        val asked = AtomicInteger()
        // (Three looks in one minute are more points than a minute's share of the free service: each begins with a whole one.)
        fun look() { com.noor.app.weather.GridBudget.reset(); WeatherGrids.shared = WeatherGrids(app) { _, _ -> asked.incrementAndGet(); slow.await(); throw java.io.IOException("late") }; rule.runOnUiThread { visit++ }
            rule.waitForIdle(); rule.waitUntil(20_000) { asked.get() > 0 }; Thread.sleep(500); rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle() }
        aged(5); look()
        assertNotEquals("the forecast of five hours ago holds this hour, and stands", dark, there())
        assertEquals("its coasts wait for the newest", 1, drawn.get())
        // Three days later: its hours are over.
        val old = JSONObject(kept.readText()); val shifted = old.getString("forecast").replace(Regex("\"time\":\\[([0-9,]+)\\]")) { m -> "\"time\":[" + m.groupValues[1].split(',').joinToString(",") { (it.toLong() - 60 * 3600L).toString() } + "]" }
        assertTrue(shifted != old.getString("forecast")); kept.writeText(old.put("forecast", shifted).toString()); aged(65)
        asked.set(0); look()
        assertEquals("a forecast whose hours are over is not shown as now", dark, there())
    }
}
