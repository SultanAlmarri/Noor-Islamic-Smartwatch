package com.noor.app.ui.settings

import android.Manifest
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.activity.result.ActivityResultRegistry
import androidx.activity.result.ActivityResultRegistryOwner
import androidx.activity.result.contract.ActivityResultContract
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import androidx.core.app.ActivityOptionsCompat
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.LocationMode
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Journeys, 25 December 2026) "Refresh location now": after the second "Don't allow", said in Android's own dialog, the row
 * said that the access is off and sent its next touch to Android's settings. The same rule as every other place that asks
 * (PermissionRequestTest): only once Android refuses by itself, with no dialog.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h1600dp-xhdpi")
class SettingsRefusalTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** As Android answers: its dialog twice, each time refused; then "refused" at once, with no dialog. */
    private val android = object : ActivityResultRegistry(), ActivityResultRegistryOwner {
        var dialogs = 0; var asked = 0
        override val activityResultRegistry: ActivityResultRegistry get() = this
        override fun <I, O> onLaunch(requestCode: Int, contract: ActivityResultContract<I, O>, input: I, options: ActivityOptionsCompat?) {
            asked++; if (dialogs < 2) dialogs++
            for (p in both) Shadows.shadowOf(rule.activity.packageManager).setShouldShowRequestPermissionRationale(p, dialogs == 1)
            @Suppress("UNCHECKED_CAST") dispatchResult(requestCode, both.associateWith { false } as O)
        }
    }
    private val both = listOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)

    private fun settle() {
        repeat(20) { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
    }

    @Test fun aSecondNoIsNotCalledOff() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setLocationMode(LocationMode.AUTO); app.container.settings.setOnboardingDone() }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides android) {
                NoorTheme(ThemeMode.LIGHT) { SettingsScreen(PaddingValues(top = 28.dp, bottom = 16.dp), {}) }
            }
        }
        val row = hasText(app.getString(R.string.refresh_location)) and hasClickAction()
        val off = hasText(app.getString(R.string.locate_blocked), substring = true)
        for (i in 0 until 200) { settle(); if (rule.onAllNodes(row).fetchSemanticsNodes().isNotEmpty()) break }
        fun touch() { val n = rule.onAllNodes(row).fetchSemanticsNodes().first(); rule.runOnUiThread { n.config[SemanticsActions.OnClick].action!!() }; settle() }
        fun saysOff() = rule.onAllNodes(off, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        touch(); assertTrue("the first dialog came", android.asked == 1); assertFalse("after the first no", saysOff())
        touch(); assertTrue("the second dialog came", android.asked == 2); assertFalse("after the second no, in Android's dialog", saysOff())
        touch(); assertTrue("asked a third time", android.asked == 3); assertTrue("refused by Android itself: the row says where it can be allowed", saysOff())
    }
}
