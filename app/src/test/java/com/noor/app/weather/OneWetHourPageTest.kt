package com.noor.app.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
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
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Night hunt, 25 December 2026) The pages of OneWetHourTest's storm, written at 16:00 only (Open-Meteo's documentation,
 * hourly table, "Valid time": the hour before): the note, the Rain tile, the hour opened, the Rain page and the Wind page
 * all say 3 PM. Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class OneWetHourPageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyPageSaysTheSameHour() {
        val x = WxFixture()
        x.set(x.rainChance, x.today(16), 1, 80f); x.set(x.rain, x.today(16), 1, 4f); x.set(x.code, x.today(16), 1, 95); x.set(x.gusts, x.today(16), 1, 70f)
        val now = x.today(9, 10)
        val r = x.reading(now)
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        val point = GeoPoint(0.0, -140.0)
        rule.setContent {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                WeatherCards(r, units, now, point, 0.0, "", null)
                DetailPage(Opened(Detail.RAIN, r.today), r, units, point, 0.0, 0, {}, {}, null, scroll = false)
                DetailPage(Opened(Detail.WIND, r.today), r, units, point, 0.0, 0, {}, {}, null, scroll = false)
            }
        }
        rule.waitForIdle()
        fun count(s: String) = rule.onAllNodes(SemanticsMatcher("\"$s\"") { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { s in it.text.replace('\u00A0', ' ') } }).fetchSemanticsNodes().size
        assertEquals("the note, the tile and the Rain page", 3, count("Likely 3:00 PM – 4:00 PM"))
        assertEquals("nothing likely from another hour", 3, count("Likely "))
        assertEquals("the Rain page's sentence", 1, count("most likely at 3:00 PM"))
        assertEquals("the Wind page's sentence", 1, count("Gusts reach 70 km/h at 3:00 PM"))
        // The hour opened.
        val shares = count("80%")
        // (By its own action: the column stands past the screen's edge.)
        rule.onAllNodes(hasText("3 PM") and hasClickAction())[0].performSemanticsAction(SemanticsActions.OnClick)
        rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
        assertEquals("3 PM opened", 1, count("3:00 PM · Thunder"))
        assertEquals("its chance of rain", shares + 1, count("80%"))
    }
}
