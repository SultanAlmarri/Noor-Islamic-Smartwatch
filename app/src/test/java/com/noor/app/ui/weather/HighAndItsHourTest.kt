package com.noor.app.ui.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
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
 * (Night hunt, 25 December 2026) The temperature's page said "a high of 24° at 2:00 PM" over a 2 PM of 23°: the day's own high beside
 * the warmest hour's time. An hour is named only with its own figure; the day's high and low stay those of the list of days.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h3200dp-hdpi")
class HighAndItsHourTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var reading by mutableStateOf<WeatherReading?>(null)

    private fun texts(): List<String> {
        rule.waitForIdle(); rule.mainClock.advanceTimeBy(1_200); rule.waitForIdle()
        return rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text.replace('\u202f', ' ') } }
    }
    private fun made(high: Float, low: Float, warmest: Float = 23.4f, coolest: Float = 14.2f) = WxFixture().let { x ->
        x.temperature.fill((warmest + coolest) / 2); x.set(x.temperature, x.today(14), 1, warmest); x.set(x.temperature, x.today(5), 1, coolest)
        x.high[1] = high; x.low[1] = low; x.reading(x.today(9, 10))
    }

    @Test fun anHourIsNamedOnlyWithItsOwnFigure() {
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false); val day = WxFixture().day
        rule.setContent {
            NoorTheme(ThemeMode.DARK) {
                reading?.let { r -> key(r) { Box(Modifier.width(360.dp)) { DetailPage(Opened(Detail.TEMP, day), r, units, GeoPoint(25.2048, 55.2708), 255.0, 0, {}, {}, {}, scroll = false) } } }
            }
        }
        // The day's own high (23.6, shown 24°) falls between two hours: 2 PM is 23°.
        reading = made(high = 23.6f, low = 14.2f)
        val apart = texts(); val said = apart.single { it.contains("high of") }; val under = apart.filter { it == "at 2:00 PM" || it == "at 5:00 AM" }
        assertEquals("under Highest and Lowest; the day in words: $said", listOf("at 5:00 AM"), under)
        assertTrue("the day's high, and no hour with it: $said", said.contains("A high of 24° and a low of 14°.") && !said.contains("2:00 PM"))
        // The same figure: the hour is named, as before.
        reading = made(high = 23.4f, low = 14.2f)
        val same = texts(); val told = same.single { it.contains("high of") }
        assertTrue(told, told.contains("14° at 5:00 AM") && told.contains("23° at 2:00 PM"))
        assertEquals("and stands under Highest", 1, same.count { it == "at 2:00 PM" })
        // Below zero as well (its figure is written with marks of direction).
        reading = made(high = 1.3f, low = -3.2f, warmest = 1.4f, coolest = -3.4f)
        val cold = texts().single { it.contains("high of") }
        assertTrue(cold, cold.contains("5:00 AM") && cold.contains("2:00 PM"))
    }
}
