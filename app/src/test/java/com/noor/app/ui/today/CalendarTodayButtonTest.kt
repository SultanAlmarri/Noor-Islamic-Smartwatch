package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import com.noor.app.design.RenderHarness
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * (25 December 2026) The calendar's "Go to today", by Gregorian and by Hijri month: not there while today is chosen and its
 * month is on show (it did nothing but close the calendar), there in another month, over the list of months and with
 * another day chosen. Its room is always kept: the calendar is as high with it as without.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w411dp-h1200dp-xhdpi")
class CalendarTodayButtonTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun onlyWhereThereIsSomewhereToGo() {
        val today = LocalDate.of(2026, 12, 25); val button = hasText("Go to today")
        var hijri by mutableStateOf(false); var selected by mutableStateOf(today); var picked: LocalDate? = null
        val h = RenderHarness(rule)
        h.screen = { key(hijri, selected) { Box(Modifier.testTag("calendar")) {
            CalendarPicker(selected, today, 0, Formatter(false, h.settings.numerals, h.settings.timeFormat), { picked = it }, startHijri = hijri)
        } } }
        h.start()
        fun settle() { rule.mainClock.advanceTimeBy(900); rule.waitForIdle() }
        // (Not the unmerged tree: it lists also what is kept from TalkBack.)
        fun there() = rule.onAllNodes(button).fetchSemanticsNodes().size
        fun high() = rule.onNodeWithTag("calendar").fetchSemanticsNode().size.height
        for (by in listOf(false, true)) {
            val name = if (by) "by Hijri month" else "by Gregorian month"
            hijri = by; selected = today; picked = null; settle()
            assertEquals("$name, today chosen, its month on show", 0, there())
            val plain = high()
            // (As high: December 2026 and the Hijri month of that day are compared with themselves, another day chosen.)
            selected = today.minusDays(1); settle()
            assertEquals("$name, yesterday chosen", 1, there())
            assertEquals("$name: as high with the button as without", plain, high())
            selected = today; settle()
            rule.onNode(hasContentDescription("Next")).performClick(); settle()
            assertEquals("$name, the next month", 1, there())
            rule.onNode(button).performClick(); settle()
            assertEquals("$name: the button goes to today", today, picked)
            rule.onNode(hasContentDescription("Previous")).performClick(); settle()
            assertEquals("$name, back at today's month", 0, there())
        }
    }
}
