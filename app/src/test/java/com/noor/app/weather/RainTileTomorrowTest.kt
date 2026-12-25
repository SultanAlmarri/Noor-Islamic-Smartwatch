package com.noor.app.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.Detail
import com.noor.app.ui.weather.DetailPage
import com.noor.app.ui.weather.Opened
import com.noor.app.ui.weather.WeatherCards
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
 * (Night hunt, 25 December 2026) At 4 PM, rain due at 2 PM tomorrow: the note under the hours says so with its day, and the
 * Rain tile and its page said "Likely from 1:00 PM", an hour of today long past; the lowest visibility's hour likewise.
 * Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class RainTileTomorrowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun tomorrowsRainAndHazeSayTomorrow() {
        val x = WxFixture()
        x.set(x.rainChance, x.tomorrow(14), 3, 70f)               // the hour ending at 2 PM: from 1 PM
        x.set(x.visibility, x.tomorrow(6), 1, 3000f)
        val now = x.today(16, 10)
        val r = x.reading(now)
        assertEquals(x.tomorrow(13), r.nextRain)
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        val point = GeoPoint(0.0, -140.0)
        rule.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WeatherCards(r, units, now, point, 0.0, "", null)
                DetailPage(Opened(Detail.RAIN, r.today), r, units, point, 0.0, 0, {}, {}, null, scroll = false)
            }
        }
        rule.waitForIdle()
        fun count(s: String) = rule.onAllNodes(SemanticsMatcher("\"$s\"") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { s in it.text.replace('\u00A0', ' ') } }).fetchSemanticsNodes().size
        val all = count("Likely 1:00 PM"); val withDay = count("Likely 1:00 PM tomorrow – 4:00 PM")
        assertTrue("the tile and the page's line at least (the note too, where it counts the hour the same way): $all", all >= 2)
        assertEquals("each says tomorrow", all, withDay)
        assertEquals("the lowest visibility's day", 1, count("Lowest 3.0 km at 6:00 AM tomorrow"))
    }
}
