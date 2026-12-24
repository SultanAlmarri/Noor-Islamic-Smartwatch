package com.noor.app.weather

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WeatherCards
import com.noor.app.ui.weather.WxUnits
import com.noor.app.ui.weather.dayTime
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Night hunt, 25 December 2026) Dust is followed as long as it lasts, for up to two and a half days, and rain to the
 * forecast's end; but every time past midnight was called "tomorrow": dust in the air now until Friday at 3 PM was "until
 * 3:00 PM tomorrow", a day short. A day later than tomorrow is said by its name. Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LaterThanTomorrowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aDayLaterThanTomorrowIsSaidByItsName() {
        val x = WxFixture(); val friday = x.day.plusDays(2)       // Wednesday 9 December 2026 is today
        val now = x.today(10, 30)
        val tomorrow = { s: String -> "$s tomorrow" }; val later = { d: java.time.DayOfWeek, s: String -> "$d $s" }
        assertEquals("FRIDAY 3:00 PM", dayTime("3:00 PM", x.at(friday, 15), now, x.zone, tomorrow, now, later))
        assertEquals("3:00 PM tomorrow", dayTime("3:00 PM", x.tomorrow(15), now, x.zone, tomorrow, now, later))
        // A window from tomorrow to the day after: its end is not "tomorrow" again.
        assertEquals("FRIDAY 3:00 PM", dayTime("3:00 PM", x.at(friday, 15), x.tomorrow(12), x.zone, tomorrow, now, later))

        val app = RuntimeEnvironment.getApplication()
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        fun words(from: java.time.Instant, until: java.time.Instant, ongoing: Boolean, at: java.time.Instant = now) =
            WeatherAlertWords.body(app, WxAlert(AlertKind.DUST, from, until, ongoing, 120f), units, x.zone, at).replace('\u202F', ' ')
        assertEquals("In the air now, until Fri 3:00 PM", words(now, x.at(friday, 15), true))
        assertEquals("In the air now, until 3:00 PM tomorrow", words(now, x.tomorrow(15), true))
        assertEquals("In the air 4:00 PM – Fri 3:00 PM", words(x.today(16), x.at(friday, 15), false))
        // Both ends on days of their own: each says its day. On one day, it is said once, after its end.
        assertEquals("In the air 1:00 PM tomorrow – Fri 3:00 PM", words(x.tomorrow(13), x.at(friday, 15), false, x.today(23)))
        assertEquals("In the air 1:00 PM – 3:00 PM tomorrow", words(x.tomorrow(13), x.tomorrow(15), false, x.today(23)))

        // The page: dusty from now to Friday at 3 PM.
        x.set(x.dust, x.today(9), 24 + 24 + 6, 120f)
        rule.setContent { Column(Modifier.verticalScroll(rememberScrollState())) { WeatherCards(x.reading(now), units, now, GeoPoint(0.0, -140.0), 0.0, "", null) } }
        rule.waitForIdle()
        assertEquals("not a day short", 0, rule.onAllNodesWithText("In the air now, until 3:00 PM tomorrow").fetchSemanticsNodes().size)
        assertTrue(rule.onAllNodesWithText("In the air now, until Fri 3:00 PM").fetchSemanticsNodes().isNotEmpty())
    }
}
