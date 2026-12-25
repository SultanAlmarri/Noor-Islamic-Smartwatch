package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (25 December 2026) The calendar by Hijri month turns as it does by Gregorian month: the next month comes in from the
 * side its arrow is on (in a right-to-left language the left) while the old one goes out on the other. It jumped.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class HijriMonthSlidesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var shown by mutableStateOf(Triple(true, false, 0))

    private fun left(day: String): Float? = rule.onAllNodes(hasContentDescription(day, substring = true)).fetchSemanticsNodes().firstOrNull()?.positionInRoot?.x

    @Test fun theMonthsSlide() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        val today = LocalDate.of(2026, 12, 25)
        rule.setContent {
            NoorTheme(ThemeMode.DARK) {
                key(shown) {
                    CompositionLocalProvider(LocalLayoutDirection provides if (shown.second) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                        CalendarPicker(today, today, 0, f, {}, startHijri = shown.first)
                    }
                }
            }
        }
        // A day in the middle of the month on show, and one in the month before and after it, by either calendar.
        val days = mapOf(true to listOf("15 Jumada al-Akhirah 1448", "15 Rajab 1448", "15 Sha"), false to listOf("15 November 2026", "15 December 2026", "15 January 2027"))
        val wrong = mutableListOf<String>()
        var n = 0
        for (hijri in listOf(false, true)) for (rtl in listOf(false, true)) for (later in listOf(true, false)) {
            val label = "${if (hijri) "Hijri" else "Gregorian"}, ${if (rtl) "right to left" else "left to right"}, ${if (later) "the next month" else "the month before"}"
            rule.mainClock.autoAdvance = true
            shown = Triple(hijri, rtl, ++n)
            rule.waitForIdle()
            val old = days.getValue(hijri)[1]; val new = days.getValue(hijri)[if (later) 2 else 0]
            val rest = left(old)
            if (rest == null) { wrong += "$label: $old is not on show"; continue }
            rule.mainClock.autoAdvance = false
            rule.onAllNodes(hasContentDescription(if (later) "Next" else "Previous")).onFirst().performClick()
            // (The touch's change is told to the page when the main thread is idle; the clock stands still for that.)
            rule.waitForIdle()
            repeat(6) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
            val goes = left(old); val comes = left(new)
            rule.mainClock.autoAdvance = true
            rule.waitForIdle()
            val there = left(new)
            println("SLIDE $label: $old $rest -> $goes, $new $comes -> $there")
            if (there == null) { wrong += "$label: $new does not come"; continue }
            if (goes == null || comes == null) { wrong += "$label: it jumps"; continue }
            val fromRight = later != rtl
            if (if (fromRight) comes <= there else comes >= there) wrong += "$label: $new comes from the wrong side ($comes to $there)"
            if (if (fromRight) goes >= rest else goes <= rest) wrong += "$label: $old goes to the wrong side ($rest to $goes)"
            if (left(old) != null) wrong += "$label: $old stays"
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
