package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.app.weather.GridBudget
import com.noor.app.weather.WeatherGrids
import com.noor.prayer.GeoPoint
import com.noor.testing.steadyComposeRule
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

/**
 * (26 December 2026) The weather page's map card stands far down the page. It asked for its map as soon as the page had settled, also when nobody
 * ever scrolled to it. It asks when it is seen, once.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapCardSeenTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    /** (As in MapCardTest: MapLibre's own library, which a computer has not, taken as set up already.) */
    private fun mapSetUp(yes: Boolean) = MapTileLooks::class.java.getDeclaredField("installed").apply { isAccessible = true }.setBoolean(null, yes)
    @Before fun setUp() = mapSetUp(true)
    @After fun clean() { mapSetUp(false); WeatherGrids.shared = null; GridBudget.reset() }

    @Test fun theMapIsAskedForWhenTheCardIsSeen() {
        val asked = AtomicInteger(); val scroll = ScrollState(0)
        WeatherGrids.shared = WeatherGrids(rule.activity.applicationContext) { _, _ -> asked.incrementAndGet(); throw UnknownHostException("api.open-meteo.com") }
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        rule.setContent { Column(Modifier.fillMaxSize().verticalScroll(scroll)) { Spacer(Modifier.height(3000.dp)); WeatherMapCard(GeoPoint(25.2, 55.3), units, {}); Spacer(Modifier.height(900.dp)) } }
        rule.waitForIdle(); Thread.sleep(800); rule.waitForIdle()
        assertEquals("asked for its map, far under the screen", 0, asked.get())
        // (To where the card stands in the middle of the screen, not to the foot, where it would have gone by.)
        rule.runOnUiThread { scroll.dispatchRawDelta(2900 * rule.activity.resources.displayMetrics.density) }
        rule.onNodeWithText(rule.activity.getString(com.noor.app.R.string.wx_map_open), substring = true).assertIsDisplayed()
        rule.waitUntil(20_000) { asked.get() > 0 }
    }
}
