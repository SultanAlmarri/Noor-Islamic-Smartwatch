package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** (Night hunt, 25 December 2026) The map's grids that failed without a connection are asked for again once it is back. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AskAgainOnlineTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theConnectionBackTheyAreAskedForAgain() {
        rule.mainClock.autoAdvance = false
        var online by mutableStateOf(true); var lacking = false; var asked = 0
        rule.setContent { AskAgainOnline(online, { lacking }) { asked++ } }
        rule.mainClock.advanceTimeBy(60_000); assertEquals("nothing lacking, nothing asked", 0, asked)
        lacking = true
        rule.mainClock.advanceTimeBy(60_000); assertEquals("a failure with a connection is not this one's", 0, asked)
        online = false; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(60_000); assertEquals("not without a connection", 0, asked)
        online = true; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(2_000); assertEquals("back", 1, asked)
        rule.mainClock.advanceTimeBy(20_000); assertEquals("once more, the names not there yet", 2, asked)
        rule.mainClock.advanceTimeBy(300_000); assertEquals("not for ever", 2, asked)
        online = false; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(1_000)
        online = true; androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(2_000); lacking = false
        rule.mainClock.advanceTimeBy(300_000); assertEquals("had: no more", 3, asked)
    }
}
