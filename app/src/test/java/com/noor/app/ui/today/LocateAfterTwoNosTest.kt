package com.noor.app.ui.today

import android.Manifest
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import androidx.lifecycle.viewmodel.compose.viewModel
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (25 December 2026) The home screen's locate button, with the location refused: a second "Don't allow", said in Android's
 * own dialog, opened the page of locations over the home screen, as if Android had refused by itself. That page is for the
 * next tap, when Android shows no dialog any more (as everywhere: ui/components/Permissions.kt).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocateAfterTwoNosTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** As Android answers: its dialog twice, each time refused; then "refused" at once, with no dialog. */
    private val android = object : ActivityResultRegistry(), ActivityResultRegistryOwner {
        var dialogs = 0
        override val activityResultRegistry: ActivityResultRegistry get() = this
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            if (dialogs < 2) dialogs++
            for (p in both) shadowOf(rule.activity.packageManager).setShouldShowRequestPermissionRationale(p, dialogs == 1)
            @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, both.associateWith { false } as O)
        }
    }
    private val both = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    @Test fun thePageOfLocationsIsForTheNextTap() {
        lateinit var locate: LocateActions
        var opened = 0
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) { locate = rememberLocate(viewModel<TodayViewModel>()) { opened++ } }
        }
        fun tap(): Int { rule.runOnUiThread { locate.tap() }; rule.waitForIdle(); return opened }
        assertEquals("the first no", 0, tap())
        assertEquals("the second no, in Android's dialog", 0, tap())
        assertEquals("both dialogs were shown", 2, android.dialogs)
        assertEquals("no dialog any more: the page where a city can be chosen", 1, tap())
    }
}
