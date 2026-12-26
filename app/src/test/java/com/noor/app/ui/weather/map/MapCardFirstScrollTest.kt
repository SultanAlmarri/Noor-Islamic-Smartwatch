package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsNotDisplayed
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.noor.app.ui.weather.LocalWxScroll
import com.noor.app.ui.weather.map.CardWeather.DUBAI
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
import java.util.concurrent.CopyOnWriteArrayList

/**
 * (26 December 2026) The weather page's map card asked for its map only once it was on the screen, and was an empty box on arrival. It asks at the first pull
 * down the page, a screen's third before it is seen; never at the page's opening (which goes back to its top), and never for the page of another place beside.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class MapCardFirstScrollTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Before fun setUp() = CardWeather.setUp(true)
    @After fun clean() = CardWeather.setUp(false)

    @Test fun theMapIsAskedForAtTheFirstPullDownThePage() {
        // (Which place was asked for: the first of the longitudes.)
        val asked = CopyOnWriteArrayList<Double>(); val scroll = ScrollState(300); val beside = GeoPoint(51.5, -0.1)
        WeatherGrids.shared = WeatherGrids(rule.activity.applicationContext) { url, form -> asked += form.substringAfter("longitude=").substringBefore(',').toDouble(); throw UnknownHostException(url) }
        rule.setContent { CompositionLocalProvider(LocalWxScroll provides { scroll.value }) { Column(Modifier.fillMaxSize().verticalScroll(scroll)) {
            Spacer(Modifier.height(1300.dp))
            Box(Modifier.fillMaxWidth()) {
                Box(Modifier.testTag("card")) { WeatherMapCard(DUBAI, CardWeather.units, {}) }
                Box(Modifier.offset(x = 427.dp)) { WeatherMapCard(beside, CardWeather.units, {}) }
            }
            Spacer(Modifier.height(900.dp))
        } } }
        fun rest() { rule.waitForIdle(); Thread.sleep(800); rule.waitForIdle() }
        rest(); assertEquals("asked at the opening", emptyList<Double>(), asked)
        rule.runOnUiThread { scroll.dispatchRawDelta(-300f) }
        rest(); assertEquals("asked while the page went back to its top", 0, scroll.value); assertEquals(emptyList<Double>(), asked)
        rule.runOnUiThread { scroll.dispatchRawDelta(40f) }
        rule.waitForIdle(); rule.onNodeWithTag("card").assertIsNotDisplayed()
        rule.waitUntil(20_000) { asked.isNotEmpty() }
        rest(); assertEquals("only this page's place, once", 1, asked.map { it > 40 }.distinct().size); assertEquals(true, asked.all { it > 40 })
    }
}
