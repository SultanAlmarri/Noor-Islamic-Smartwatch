package com.noor.app.ui.adhan

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.test.core.app.ActivityScenario
import com.noor.app.MainActivity
import com.noor.app.NoorApplication
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33 bug hunt) Save tapped twice on a new alarm made two alarms: each tap saved the draft as a new alarm (a new one
 * has no number until it is saved) before the page had gone, and both rang. The editor, opened as the app opens it
 * (the debug route "adhan/alarm/0"), its Save delivered twice before any frame. Robolectric, no phone. One test method:
 * DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class AlarmDoubleSaveTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun saveTwiceMakesOneAlarm() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val intent = Intent(app, MainActivity::class.java).putExtra("noor.route", "adhan/alarm/0")
        ActivityScenario.launch<MainActivity>(intent).use {
            val save = hasText("Save") and hasClickAction()
            rule.waitUntil(30_000) { rule.onAllNodes(save).fetchSemanticsNodes().isNotEmpty() }
            rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
            val click = rule.onAllNodes(save).onFirst().fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
            rule.runOnUiThread { click(); click() }
            rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
            // The saves run in the app's own scope: wait until the first is written.
            rule.waitUntil(10_000) { runBlocking { app.container.settings.current().alerts.alarms.isNotEmpty() } }
            Thread.sleep(500); rule.waitForIdle()
            assertEquals("Save tapped twice made more than one alarm", 1, runBlocking { app.container.settings.current().alerts.alarms.size })
        }
    }
}
