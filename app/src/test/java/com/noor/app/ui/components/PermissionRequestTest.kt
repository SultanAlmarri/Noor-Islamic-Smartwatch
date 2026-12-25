package com.noor.app.ui.components

import android.Manifest
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.core.app.ActivityOptionsCompat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (Journeys, 25 December 2026) The user's second "Don't allow" opened Android's settings at once (seen on the emulator
 * with the location): the answer had just been given, in Android's own dialog. The page is for the next tap, when
 * Android shows no dialog any more and the tap would otherwise do nothing.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PermissionRequestTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val permission = Manifest.permission.ACCESS_FINE_LOCATION

    /** As Android answers: its dialog twice, each time refused; then "refused" at once, with no dialog. */
    private val android = object : ActivityResultRegistry(), ActivityResultRegistryOwner {
        var dialogs = 0
        override val activityResultRegistry: ActivityResultRegistry get() = this
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            if (dialogs < 2) dialogs++
            shadowOf(rule.activity.packageManager).setShouldShowRequestPermissionRationale(permission, dialogs == 1)
            @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, false as O)
        }
    }

    @Test fun aSecondNoIsLeftAlone_andTheNextTapOpensTheSettings() {
        lateinit var ask: () -> Unit
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) { ask = rememberPermissionRequest(permission, ::appDetailsSettings) }
        }
        fun tap(): String? {
            rule.runOnUiThread { ask() }
            rule.waitForIdle()
            return shadowOf(rule.activity).nextStartedActivity?.action
        }
        assertNull("the first no", tap())
        assertNull("the second no, in Android's dialog", tap())
        assertEquals("both dialogs were shown", 2, android.dialogs)
        assertEquals("no dialog any more: the page where it can be allowed", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, tap())
    }
}
