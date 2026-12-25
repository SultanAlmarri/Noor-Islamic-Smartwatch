package com.noor.wear

import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import com.noor.wear.ui.HealthAccess
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.37) "Allow heart rate and steps" on the watch's face page, once Android no longer asks (refused for good): it opens
 * Minhad's page in the watch's settings. Until 0.36 it did nothing at all with a language chosen for Minhad (always so
 * once the phone has sent its settings): the page looked for its activity in the context of the chosen language, which
 * is not one (the same as was mended for the other permissions in 0.32).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class HealthAccessTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun refusedForGoodLeadsToTheSettings() {
        var requests = 0
        // Android's answer once it no longer shows its dialog: refused, at once.
        val refuses = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    requests++
                    dispatchResult(requestCode, false)
                }
            }
        }
        var visit by mutableStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides refuses) {
                NoorWearTheme(TestConfigs.dubai("en")) { _ -> key(visit) { HealthAccess() } }
            }
        }
        val label = rule.activity.getString(R.string.health_allow)
        fun opened(): String? = shadowOf(rule.activity).nextStartedActivity?.action
        // The first refusal says nothing more (the dialog may only have been closed); after that the button leads on.
        rule.onNodeWithText(label, useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertTrue("Android was asked", requests > 0)
        assertEquals(null, opened())
        rule.onNodeWithText(label, useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertEquals("the second touch", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened())
        // On a later visit to the page too, from the first touch.
        visit++; rule.waitForIdle()
        rule.onNodeWithText(label, useUnmergedTree = true).performClick(); rule.waitForIdle()
        assertEquals("a later visit", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened())
    }
}
