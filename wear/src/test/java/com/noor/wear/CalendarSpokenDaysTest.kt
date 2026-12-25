package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performScrollToNode
import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.calendar.IslamicEvent
import com.noor.wear.ui.CalendarScreen
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (Bug hunt, 25 December 2026) The watch's calendar told a screen reader "21–30 Ramadan" of the last ten nights in every
 * year, also when Ramadan has 29 days (1448, in 2027), while the dates beside it ended on the 29th.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class CalendarSpokenDaysTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theLastTenNightsEndWithTheMonth() {
        val c = TestConfigs.dubai("en").copy(hijriAdjust = 0)
        var day by mutableStateOf(LocalDate.of(2027, 2, 10))
        rule.setContent { NoorWearTheme(c) { t -> NoorScaffold { key(day) { CalendarScreen(c, t, day) } } } }
        // 1448 (2027): 29 days; 1451 (2030): 30 days, by the same calendar.
        for ((from, year, days) in listOf(Triple(LocalDate.of(2027, 2, 10), 1448, 29), Triple(LocalDate.of(2030, 1, 7), 1451, 30))) {
            assertEquals("Ramadan $year", days, IslamicCalendar.monthLength(year, 9))
            assertEquals(year, IslamicCalendar.upcoming(from, 0).first { it.event == IslamicEvent.LAST_TEN_NIGHTS }.hijri.year)
            day = from
            rule.waitForIdle()
            rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasContentDescription("The last ten nights", substring = true))
            val said = rule.onAllNodes(hasContentDescription("The last ten nights", substring = true)).fetchSemanticsNodes()
                .flatMap { it.config[androidx.compose.ui.semantics.SemanticsProperties.ContentDescription] }.joinToString()
            assertTrue("$year: $said", said.contains("21–$days Ramadan"))
        }
    }
}
