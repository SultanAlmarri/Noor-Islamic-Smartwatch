package com.noor.app

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.test.core.app.ActivityScenario
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33 bug hunt) Two quick taps are one: on My sounds, "Import a sound" twice opened the file picker twice, one over
 * the other (every request to Android in the app now goes one at a time, `rememberSingleLauncher`). Here the two taps are delivered before any frame. The app itself, as a phone starts it;
 * Robolectric, no phone. One test method: DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class DoubleTapOnceTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun seen(t: String) = rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun twice(text: String) {
        val click = rule.onAllNodes(hasText(text) and hasClickAction()).onFirst().fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
        rule.runOnUiThread { click(); click() }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
    }

    @Test fun twoQuickTapsAreOne() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication

        // My sounds: "Import a sound" twice opens Android's picker once.
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        Opening.playedInThisProcess = true
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", "adhan/sounds")).use { sc ->
            rule.waitUntil(30_000) { rule.onAllNodes(hasText("Import a sound") and hasClickAction()).fetchSemanticsNodes().isNotEmpty() }
            rule.waitForIdle()
            twice("Import a sound")
            sc.onActivity { a ->
                val shadow = shadowOf(a)
                assertNotNull("the picker did not open", shadow.nextStartedActivityForResult)
                assertNull("the picker opened twice", shadow.nextStartedActivityForResult)
            }
        }
        assertTrue(true)
    }
}
