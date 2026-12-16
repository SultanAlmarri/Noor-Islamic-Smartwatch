package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Polish hunt, 16 December 2026) The home countdown in Arabic-Indic digits read "− ١ ٦ : ٤ ٩": every digit stood in a
 * slot made for the widest (٣, 617 units in Plex, which has no tabular Arabic-Indic digits), and ١ and ٠ are 254.
 * Now only the seconds keep their slots: at every tick the block keeps its width and place (no jitter, the owner's
 * 29 November complaint), while the minutes and hours take their own widths. Western digits are unchanged.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CountdownSpacingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSecondsTickInPlaceAndTheMinutesStandTogether() {
        val text = mutableStateOf("")
        rule.setContent { NoorTheme(ThemeMode.DARK) { Countdown(text.value, 96f) } }
        fun width(t: String): Dp {
            text.value = t; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
            return rule.onNodeWithTag("countdown").getUnclippedBoundsInRoot().let { it.right - it.left }
        }
        fun bounds(t: String) = run { text.value = t; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle(); rule.onNodeWithTag("countdown").getUnclippedBoundsInRoot() }
        val ar = "٠١٢٣٤٥٦٧٨٩"
        // Every second of a minute: the same width and the same place, Arabic-Indic and Western.
        for (digits in listOf(ar, "0123456789")) {
            val first = bounds("−${digits[1]}${digits[6]}:${digits[0]}${digits[0]}")
            for (s in 0..59) {
                val b = bounds("−${digits[1]}${digits[6]}:${digits[s / 10]}${digits[s % 10]}")
                assertEquals("$digits second $s: left", first.left.value, b.left.value, 0.5f)
                assertEquals("$digits second $s: right", first.right.value, b.right.value, 0.5f)
            }
        }
        // Arabic-Indic minutes take their own widths: "١١" is narrower than "٣٣"; the slots made them equal.
        val narrow = width("−١١:٤٩"); val wide = width("−٣٣:٤٩")
        assertTrue("١١ ($narrow) narrower than ٣٣ ($wide)", wide.value - narrow.value > 20f)
        // Western digits are tabular in Plex: unchanged, every number the same width.
        assertEquals(width("−11:49").value, width("−33:49").value, 0.5f)
    }
}
