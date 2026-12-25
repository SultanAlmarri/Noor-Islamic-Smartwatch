package com.noor.app.ui.location

import android.Manifest
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.core.app.ActivityOptionsCompat
import com.noor.app.NoorApplication
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Night hunt, 25 December 2026; seen on the emulator by "journeys") "Use my current location" and a second "Don't allow"
 * in Android's dialog opened Android's App info at once, over the answer just given. That page is for the next touch,
 * when Android shows no dialog any more (as [com.noor.app.ui.components.rememberPermissionRequest]).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LocationRefusedTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** As Android answers: its dialog twice, each time refused; then "refused" at once, with no dialog. */
    private val android = object : ActivityResultRegistry(), ActivityResultRegistryOwner {
        var dialogs = 0
        override val activityResultRegistry: ActivityResultRegistry get() = this
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            if (dialogs < 2) dialogs++
            val asked = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
            for (p in asked) shadowOf(rule.activity.packageManager).setShouldShowRequestPermissionRationale(p, dialogs == 1)
            @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, asked.associateWith { false } as O)
        }
    }

    @Test fun aSecondNoIsLeftAloneAndTheNextTouchOpensThePage() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) { com.noor.app.ui.components.NoorBackground { LocationScreen(PaddingValues(), onDone = {}) } }
            }
        }
        val button = hasText(rule.activity.getString(com.noor.app.R.string.loc_current)) and hasClickAction()
        rule.waitUntil(30_000) { rule.onAllNodes(button).fetchSemanticsNodes().isNotEmpty() }
        fun touch(): String? {
            rule.onAllNodes(button).onFirst().performClick()
            rule.waitForIdle()
            return shadowOf(rule.activity).nextStartedActivity?.action
        }
        assertNull("the first no", touch())
        assertNull("the second no, in Android's dialog", touch())
        assertEquals("both dialogs were shown", 2, android.dialogs)
        assertEquals("no dialog any more: the page where it can be allowed", Settings.ACTION_APPLICATION_DETAILS_SETTINGS, touch())
    }
}
