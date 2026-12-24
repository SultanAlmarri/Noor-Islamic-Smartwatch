package com.noor.app.ui.components

import androidx.activity.ComponentActivity
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * (25 December 2026) A page that says "now" (the Moon's) says it at once when the phone is taken up again. Its half
 * minutes were counted on the phone's own waking time, which stands still while it sleeps: left open at ten in the
 * evening and looked at again at six, the Moon page went on showing "Today, 10:00 PM", the Moon high where it had
 * been, for up to half a minute.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MomentNowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun backAfterANightItIsNow() {
        var clock = Instant.parse("2026-12-25T18:00:00Z")
        var shown: Instant? = null
        rule.setContent { shown = momentNow(30_000) { clock } }
        rule.waitForIdle()
        assertEquals(clock, shown)
        // While it is looked at, every half minute.
        clock = clock.plusSeconds(31)
        rule.mainClock.advanceTimeBy(31_000); rule.waitForIdle()
        assertEquals("half a minute on", clock, shown)
        // The screen off for eight hours, in which no time passes for the app; then on again.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        clock = clock.plusSeconds(8 * 3600)
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.mainClock.advanceTimeBy(200); rule.waitForIdle()
        assertEquals("taken up again", clock, shown)
    }
}
