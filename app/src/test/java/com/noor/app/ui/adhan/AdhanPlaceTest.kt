package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.alerts.AlertDevice
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
 * (Journeys J14, 25 December 2026) The Adhan tab scrolled to its foot, "Devices and silent mode" opened, and Back came to
 * the top of the tab (seen on the emulator), not to the row the user had opened. The page it opens starts at its own top
 * each time. As `SettingsPlaceTest` holds it for Settings. One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h480dp-xhdpi")
class AdhanPlaceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle() {
        for (i in 0 until 20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
    }
    private fun nodes(text: String) = rule.onAllNodes(hasText(text))
    private fun top(text: String) = nodes(text).onFirst().getUnclippedBoundsInRoot().top
    private fun shown(text: String) = nodes(text).fetchSemanticsNodes().isNotEmpty()
    private fun scrollTo(row: String, by: Float) {
        val page = rule.onAllNodes(hasScrollAction() and hasAnyDescendant(hasText(row))).onFirst()
        rule.runOnUiThread { page.fetchSemanticsNode().config[SemanticsActions.ScrollBy].action!!(0f, by) }
        settle()
    }
    private fun back() { rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }; settle() }

    @Test fun backFromDevicesComesToTheSamePlace() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone()
            app.container.settings.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE) } }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides rule.activity, LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) { AdhanScreen(PaddingValues(top = 28.dp, bottom = 112.dp), {}, {}, {}, only = 0) }
            }
        }
        val row = "Devices and silent mode"; val on = "My sounds"
        for (i in 0 until 200) { if (shown(row)) break; settle() }
        val first = top(row)
        scrollTo(row, 6000f)
        val scrolled = top(row)
        assertTrue("the tab scrolls ($first -> $scrolled)", scrolled < first - 40.dp)

        nodes(row).onFirst().performClick(); settle()
        assertTrue("its page is open", shown(on) && !shown("Alert history"))
        val head = top(on)
        scrollTo(on, 6000f)
        back()
        assertEquals("back from it, the tab is where it was", scrolled.value, top(row).value, 0.5f)

        // Opened again, the page starts at its own top: only the way back keeps a place.
        nodes(row).onFirst().performClick(); settle()
        assertEquals("the page, opened again, starts at its top", head.value, top(on).value, 0.5f)
    }
}
