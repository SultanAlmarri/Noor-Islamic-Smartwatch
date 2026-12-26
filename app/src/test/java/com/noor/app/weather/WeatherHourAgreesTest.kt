package com.noor.app.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performSemanticsAction
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WeatherCards
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Night hunt, 25 December 2026) The hour opened in the hours said "Clouds 100%" under a clear sky's sign, and the Clouds
 * tile under it 40%: the hour gave the model's bare total (thin high cloud counted in full), everything else the cloud as
 * it is seen (WeatherReading.coverAt). And its UV was the nearest hour's where the tile's runs between the hours. The
 * same moment has one figure on the page. Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class WeatherHourAgreesTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun theOpenedHourSaysWhatTheTilesSay() {
        val x = WxFixture()
        x.cloud.fill(100f); x.cloudHigh.fill(100f)                 // cirrus from edge to edge: 40% as seen
        x.set(x.uv, x.today(11), 1, 5.4f)                          // 3 for the hour to ten, 5.4 for the hour to eleven, each at its hour's middle: 5 at 10:20
        val now = x.today(10, 20)
        val r = x.reading(now)
        assertEquals(40f, r.coverAt(now.epochSecond), 0.01f); assertEquals(5f, r.uv, 0.01f)
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        rule.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { WeatherCards(r, units, now, GeoPoint(0.0, -140.0), 0.0, "", null) } }
        rule.waitForIdle()
        fun count(s: String) = rule.onAllNodesWithText(s).fetchSemanticsNodes().size
        val whole = count("100%"); val seen = count("40%"); val fives = count("5")
        rule.onAllNodes(hasText("Now") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
        // (Its own line, "10:20 AM · Clear", stands nowhere else on the page.)
        assertEquals("the hour opened", 1, rule.onAllNodesWithText("10:20 AM · ", substring = true).fetchSemanticsNodes().size)
        assertEquals("no total of the bare model", whole, count("100%"))
        assertEquals("the cloud as seen", seen + 1, count("40%"))
        assertEquals("the UV of this moment, as its tile's", fives + 1, count("5"))
    }
}
