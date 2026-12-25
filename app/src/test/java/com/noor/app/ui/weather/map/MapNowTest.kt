package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (Night hunt, 25 December 2026) The weather map's "Now" was the moment it first opened, for as long as it lived: left
 * open, or in the app put away and taken up again hours later, it showed that afternoon's rain, clouds and temperatures as
 * "Now" in the evening. Robolectric; one test.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapNowTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun nowMovesOnWithTheClock() {
        val opened = 1_798_200_000L
        var clock = opened
        var moving by mutableStateOf(false)
        var now = 0L
        rule.setContent { now = rememberMapNow(moving) { clock } }
        rule.waitForIdle()
        assertEquals(opened, now)
        fun wait(seconds: Long) { rule.mainClock.advanceTimeBy(seconds * 1000); rule.waitForIdle() }
        // A few minutes: the same pictures, nothing to ask again.
        clock = opened + 300; wait(130); assertEquals("five minutes on", opened, now)
        // Put away for four hours and taken up again.
        rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED)
        clock = opened + 4 * 3600
        rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED)
        rule.waitForIdle(); wait(1)
        assertEquals("taken up again after four hours", opened + 4 * 3600, now)
        // Left open: a quarter of an hour later at the latest it has moved on, but never under a finger or Play.
        rule.runOnIdle { moving = true }; wait(1); clock += 3600; wait(130)
        assertEquals("not while the moment moves", opened + 4 * 3600, now)
        rule.runOnIdle { moving = false }; wait(2)
        assertEquals("once it rests", opened + 5 * 3600, now)
        clock += 900; wait(61); assertEquals("left open", opened + 5 * 3600 + 900, now)
        // The phone's clock set back: now is now.
        clock = opened; wait(61); assertEquals(opened, now)
    }
}
