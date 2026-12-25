package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (Bug hunt, 25 December 2026) The calendar by Hijri month, stepped a year at a time to the first or the last year it
 * holds: it went to the same month of that year even where that month lies outside the calendar (January 2021 to
 * December 2035), and showed a month whose every day was grey. It stops at the calendar's first or last month now, as it
 * does when the year is chosen from the list of years.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class HijriYearStepsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var shown by mutableStateOf(LocalDate.of(2021, 9, 15))

    private fun has(text: String) = rule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun touch(text: String) { rule.onAllNodes(hasText(text), useUnmergedTree = true).onFirst().performClick(); rule.waitForIdle() }

    @Test fun aYearsStepStaysInsideTheCalendar() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        rule.setContent { NoorTheme(ThemeMode.DARK) { key(shown) { CalendarPicker(shown, LocalDate.of(2026, 12, 25), 0, f, {}, startHijri = true) } } }
        for ((day, start, arrow, first) in listOf(
            listOf("2021-09-15", "Safar 1443", "Previous", "Jumada al-Ula 1442"),
            listOf("2035-01-20", "Dhu al-Qadah 1456", "Next", "Dhu al-Qadah 1457"),
            listOf("2035-02-20", "Dhu al-Hijjah 1456", "Next", "Dhu al-Qadah 1457"),
        )) {
            shown = LocalDate.parse(day)
            rule.waitForIdle()
            assertTrue("$day is in $start", has(start))
            val year = start.takeLast(4)
            touch(start)
            rule.onAllNodes(hasContentDescription(arrow)).onFirst().performClick()
            rule.waitForIdle()
            // From the year's months to the list of years, and on to the days.
            touch("${first.takeLast(4)} AH")
            rule.onAllNodes(hasText("AH", substring = true), useUnmergedTree = true).onFirst().performClick()
            rule.waitForIdle()
            assertTrue("a year from $start ($year), the calendar shows $first", has(first))
        }
    }
}
