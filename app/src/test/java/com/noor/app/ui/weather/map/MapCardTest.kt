package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.app.weather.GridBudget
import com.noor.app.weather.WeatherGrids
import com.noor.prayer.GeoPoint
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

/**
 * (Night hunt, 25 December 2026) The weather page's map card, opened without a connection, was an empty dark box for as long
 * as the page lived: it asked for its picture once. It asks again a minute later, as long as the page is on the screen.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapCardTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    /** (The map's lists and tiles bring in MapLibre's own library, which a computer has not: taken as set up already.) */
    private fun mapSetUp(yes: Boolean) = MapTileLooks::class.java.getDeclaredField("installed").apply { isAccessible = true }.setBoolean(null, yes)
    @Before fun setUp() = mapSetUp(true)
    @After fun clean() { mapSetUp(false); WeatherGrids.shared = null; GridBudget.reset() }

    @Test fun aCardWithoutItsPictureAsksAgain() {
        val asked = AtomicInteger()
        WeatherGrids.shared = WeatherGrids(rule.activity.applicationContext) { _, _ -> asked.incrementAndGet(); throw UnknownHostException("api.open-meteo.com") }
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        rule.setContent { WeatherMapCard(GeoPoint(25.2, 55.3), units, {}) }
        rule.waitUntil(20_000) { asked.get() > 0 }
        Thread.sleep(500); rule.waitForIdle()
        val first = asked.get()
        rule.mainClock.advanceTimeBy(30_000); Thread.sleep(300); rule.waitForIdle()
        assertEquals("not at once", first, asked.get())
        rule.mainClock.advanceTimeBy(35_000)
        rule.waitUntil(20_000) { asked.get() > first }
        assertTrue(asked.get() > first)
    }
}
