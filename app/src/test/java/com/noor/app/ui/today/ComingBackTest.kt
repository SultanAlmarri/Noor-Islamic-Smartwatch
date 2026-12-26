package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.activity.ComponentDialog
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isSelected
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Schedule
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (26 December 2026) A first-time user opened "Coming days" from the calendar, and Back came to the home screen: the
 * calendar had to be opened again. Back comes to the calendar the days were opened from, as it was left there.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h891dp-xhdpi")
class ComingBackTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val entry = hasTestTag("coming_entry"); private val coming = hasTestTag("coming")
    private fun there(m: SemanticsMatcher) = rule.onAllNodes(m, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    /** The calendar shows [name]'s months (the choice in the switch; its word is inside it). */
    private fun by(name: String) = rule.onAllNodes(hasText(name) and isSelected()).fetchSemanticsNodes().isNotEmpty()
    private fun settle() { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }

    @Test fun backFromTheComingDaysComesToTheCalendar() {
        com.noor.app.sky.RealSky.forceOff = true
        SkyCompute.synchronous = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val s = RenderHarness.DUBAI; val day = LocalDate.of(2026, 12, 26)
        val now = ZonedDateTime.of(day, LocalTime.of(21, 0), ZoneId.of("Asia/Dubai")).toInstant()
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val cache = DayCache(app.container.timetables)
        val u = TodayUi(s, place, profile, PrayerProvider.authority(s, place), now, Schedule.state(now, place.zone) { cache.get(s, place, profile, it) }, day, refreshing = false, lastRefresh = null)
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { a ->
                a.setContent { NoorTheme(ThemeMode.DARK) { NoorBackground {
                    TodayContent(u, PaddingValues(top = 28.dp, bottom = 112.dp), { cache.resolved(s, place, profile, it) }, {}, {}, {}, calendarOpenInitially = true, onOpenTimetable = {})
                } } }
            }
            rule.waitUntil(30_000) { there(entry) }; settle()
            rule.onAllNodes(hasText("Hijri")).onFirst().performClick(); settle()
            assertTrue("the calendar by Hijri month", by("Hijri"))

            rule.onNode(entry).performScrollTo().performClick()
            rule.waitUntil(10_000) { there(coming) }; settle()
            scenario.onActivity { (ShadowDialog.getLatestDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
            rule.waitUntil(10_000) { !there(coming) }; settle()
            assertTrue("Back from the coming days: the calendar is gone", there(entry))
            assertTrue("the calendar is not as it was left, by Hijri month", by("Hijri"))

            // And Back once more leaves it.
            scenario.onActivity { (ShadowDialog.getShownDialogs().last { it.isShowing } as ComponentDialog).onBackPressedDispatcher.onBackPressed() }
            rule.waitUntil(10_000) { !there(entry) }
        }
    }
}
