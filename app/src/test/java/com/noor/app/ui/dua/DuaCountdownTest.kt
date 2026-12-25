package com.noor.app.ui.dua

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.adhan.untilRing
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * (Journeys, 25 December 2026) The countdown on the page Times of du'a, and the time to the next alarm, count as the home
 * screen does (Countdowns.timeLeft): the moment less what the phone's clock shows. The du'a page ran a second short of it,
 * and in the last second before an alarm its page said "Alarm in 0 minutes".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DuaCountdownTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun itIsTheMomentLessTheClock() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        val end = Instant.parse("2026-12-25T01:39:00Z")
        var now by mutableStateOf(end)
        rule.setContent { NoorTheme(ThemeMode.LIGHT) { Countdown(end, { now }, f) } }
        for ((clock, left) in listOf("2026-12-25T01:28:04.400Z" to "10:56", "2026-12-25T01:28:04Z" to "10:56", "2026-12-25T01:38:59.900Z" to "00:01", "2026-12-25T01:39:00Z" to "00:00")) {
            now = Instant.parse(clock); rule.waitForIdle()
            val said = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).fetchSemanticsNodes().single().config[SemanticsProperties.ContentDescription].single()
            assertEquals("at $clock", left, said)
        }
        assertEquals("the last second before an alarm", 0L to 1L, f.hoursMinutes(untilRing(Instant.parse("2026-12-25T01:38:59.200Z"), end)))
        assertEquals("a minute before it", 0L to 1L, f.hoursMinutes(untilRing(Instant.parse("2026-12-25T01:38:00.050Z"), end)))
    }
}
