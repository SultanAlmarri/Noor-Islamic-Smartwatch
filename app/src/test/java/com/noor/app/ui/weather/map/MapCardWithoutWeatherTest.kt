package com.noor.app.ui.weather.map

import android.graphics.Color
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import com.noor.app.R
import com.noor.app.ui.weather.map.CardWeather.DUBAI
import com.noor.app.weather.WeatherGrids
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.CompletableDeferred
import org.junit.After
import org.junit.Assert.assertNotEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.net.UnknownHostException
import java.util.concurrent.atomic.AtomicInteger

/** (26 December 2026) No weather for the map card at all: it says so and why, and the word goes by itself when the weather comes. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi", application = android.app.Application::class)
class MapCardWithoutWeatherTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    @Before fun setUp() = CardWeather.setUp(true)
    @After fun clean() = CardWeather.setUp(false)

    @Test fun theCardSaysWhyItHasNoWeatherUntilItComes() {
        // (A minute apart: the service refuses, the connection is gone, the weather comes.)
        val phase = AtomicInteger()
        CardMap.draw = { _, _, _, _, _, _ -> CompletableDeferred<Nothing?>().await() }
        WeatherGrids.shared = WeatherGrids(rule.activity.applicationContext) { url, form -> when (phase.get()) {
            0 -> throw WeatherGrids.HttpRefused(503, WeatherGrids.FORECAST_HOST)
            1 -> throw UnknownHostException(url)
            else -> CardWeather.answer(form)
        } }
        rule.setContent { Box(Modifier.testTag("card")) { WeatherMapCard(DUBAI, CardWeather.units, {}) } }
        val busy = rule.activity.getString(R.string.wx_busy); val none = rule.activity.getString(R.string.wx_map_failed)
        fun stands(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
        rule.waitUntil(20_000) { stands(busy) }
        rule.onNodeWithText(busy, substring = true).assertIsDisplayed()
        phase.set(1); rule.mainClock.advanceTimeBy(61_000)
        rule.waitUntil(20_000) { stands(none) }
        rule.mainClock.advanceTimeBy(1_000); rule.onNodeWithText(none, substring = true).assertIsDisplayed(); rule.onNodeWithText(busy, substring = true).assertDoesNotExist()
        phase.set(2); rule.mainClock.advanceTimeBy(61_000)
        rule.waitUntil(20_000) { !stands(none) }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        val b = CardWeather.box(rule)
        assertNotEquals("the weather stands", Color.rgb(0x14, 0x1E, 0x30), CardWeather.shot(rule).getPixel((b.left + b.width * 0.8f).toInt(), (b.top + b.height * 0.2f).toInt()))
        for (w in listOf(R.string.wx_map_no_ground, R.string.wx_map_failed, R.string.wx_busy)) rule.onNodeWithText(rule.activity.getString(w), substring = true).assertDoesNotExist()
    }
}
