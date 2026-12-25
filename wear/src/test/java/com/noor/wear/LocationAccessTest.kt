package com.noor.wear

import android.Manifest
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import com.noor.wear.ui.NoorWearNav
import com.noor.wear.ui.WearViewModel
import org.junit.Assert.assertEquals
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
 * (0.37) The first start without a phone, with the location refused for good (Android no longer shows its dialog): the
 * gold button, "Location is off / Allow it, or choose a city", opens Minhad's page in the watch's settings, where it can
 * be allowed. Until 0.36 it did nothing.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class LocationAccessTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Whether Android still shows its dialog after a first refusal (its "rationale"). */
    private fun rationale(shown: Boolean) =
        shadowOf(rule.activity.packageManager).setShouldShowRequestPermissionRationale(Manifest.permission.ACCESS_COARSE_LOCATION, shown)

    @Test fun refusedForGoodLeadsToTheSettings() {
        var requests = 0
        var answered: () -> Unit = {}
        val refuses = object : ActivityResultRegistryOwner {
            override val activityResultRegistry = object : ActivityResultRegistry() {
                @Suppress("UNCHECKED_CAST")
                override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
                    requests++
                    answered()
                    dispatchResult(requestCode, (input as Array<String>).associateWith { false } as O)
                }
            }
        }
        val vm = WearViewModel(RuntimeEnvironment.getApplication())
        rule.setContent { CompositionLocalProvider(LocalActivityResultRegistryOwner provides refuses) { NoorWearNav(vm, null) {} } }
        fun text(id: Int) = rule.activity.getString(id)
        rule.waitUntil(10_000) { rule.onAllNodesWithText(text(R.string.use_my_location), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
        fun opened(): String? = shadowOf(rule.activity).nextStartedActivity?.action
        fun touch(label: Int) { rule.onNodeWithText(text(label), useUnmergedTree = true).performClick(); rule.waitForIdle() }

        // The dialog, refused: the button says so, and nothing else opens. Android would show it once more.
        answered = { rationale(true) }
        touch(R.string.use_my_location)
        assertTrue("Android was asked", requests > 0)
        rule.onNodeWithText(text(R.string.location_denied), useUnmergedTree = true).assertExists()
        assertEquals("the first refusal", null, opened())
        // The dialog a second time, refused again: the user's own answer, so nothing opens; from now on Android shows none.
        answered = { rationale(false) }
        touch(R.string.location_denied_title)
        assertEquals("the second refusal", null, opened())
        // No dialog any more: the button leads to where it can be allowed.
        answered = {}
        touch(R.string.location_denied_title)
        assertEquals("refused for good", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened())
        touch(R.string.location_denied_title)
        assertEquals("and each time after", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, opened())
    }
}
