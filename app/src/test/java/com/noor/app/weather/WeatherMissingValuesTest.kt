package com.noor.app.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText

import androidx.compose.ui.test.performClick
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WeatherCards
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Bug hunt) A forecast with values missing (Open-Meteo's nulls, read as NaN): no gusts, no wind direction, no humidity,
 * no daily lows and a day without its high. Float.NaN.roundToInt() throws, and the weather page closed the app where
 * such a value was rounded for display; the same rounding in the reading stopped the alerts' check. Here the reading is
 * worked out, the alerts are looked for, and the whole weather page is composed, with an hour's details opened.
 * Robolectric; one test (the page reads the app's settings, kept in DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class WeatherMissingValuesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun missingValuesNeitherCloseThePageNorStopTheAlerts() {
        val x = WxFixture()
        x.gusts.fill(Float.NaN); x.windFrom.fill(Float.NaN); x.humidity.fill(Float.NaN); x.low.fill(Float.NaN)
        x.high[2] = Float.NaN   // tomorrow's high: today against tomorrow
        x.set(x.wind, x.today(13), 3, 45f)   // a strong wind, to be alerted with no gusts given
        x.set(x.rainChance, x.today(15), 3, 70f)
        val now = x.today(9, 10)
        val r = x.reading(now)

        // the reading
        assertTrue(r.humidity.isNaN()); assertTrue(r.gusts.isNaN()); assertTrue(r.windFrom.isNaN())
        r.line(); r.days(); r.columns(30)
        assertTrue(r.insights().none { it is WeatherReading.Insight.Tomorrow })
        // the alerts
        val found = WeatherAlerts.find(r)
        assertEquals(listOf(AlertKind.RAIN, AlertKind.WIND), found.map { it.kind })
        assertEquals(45f, found.last().value)

        // the numbers: a missing value is a dash
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        assertEquals("–", units.speed(Float.NaN)); assertEquals("–", units.temp(Float.NaN)); units.t(Float.NaN)

        // the page, and an hour's details (humidity, gusts, the wind's direction)
        rule.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                // (A point far out at sea: no weather station near, so nothing is fetched.)
                WeatherCards(r, units, now, GeoPoint(0.0, -140.0), 0.0, "", null)
            }
        }
        rule.waitForIdle()
        // (The hours' first column says "Now"; other parts of the page say it too: each is tried until the hour opens.)
        val nows = rule.onAllNodesWithText("Now", substring = true).fetchSemanticsNodes().size
        for (k in 0 until nows) {
            if (rule.onAllNodesWithText("Clouds").fetchSemanticsNodes().isNotEmpty()) break
            runCatching { rule.onAllNodesWithText("Now", substring = true)[k].performClick() }
            rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
        }
        assertTrue("an hour's details opened (of $nows)", rule.onAllNodesWithText("Clouds").fetchSemanticsNodes().isNotEmpty())
    }
}
