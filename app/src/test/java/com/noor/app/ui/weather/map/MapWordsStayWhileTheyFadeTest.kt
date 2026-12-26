package com.noor.app.ui.weather.map

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.testing.steadyComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** (26 December 2026) "The weather service is busy" was over: while its capsule faded out, for a third of a second, it said "No connection". */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapWordsStayWhileTheyFadeTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun theCapsuleFadesOutWithItsOwnWords() {
        var status by mutableStateOf<MapStatus?>(MapStatus.BUSY)
        rule.setContent { Box(Modifier.fillMaxSize()) { MapLoading(status, motion = true, topPad = 20.dp) } }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        val busy = rule.activity.getString(R.string.wx_busy); val offline = rule.activity.getString(R.string.wx_map_offline)
        rule.onNodeWithText(busy).assertExists()
        rule.mainClock.autoAdvance = false
        rule.runOnUiThread { status = null; Snapshot.sendApplyNotifications() }
        // (Frame by frame: the change is taken up, then the fade runs.)
        repeat(9) { rule.mainClock.advanceTimeByFrame() }
        rule.onNodeWithTag(MapTags.STATUS).assertExists("still fading")
        rule.onNodeWithText(offline).assertDoesNotExist()
        rule.onNodeWithText(busy).assertExists()
        rule.mainClock.advanceTimeBy(1_000)
        rule.onNodeWithTag(MapTags.STATUS).assertDoesNotExist()
    }
}
