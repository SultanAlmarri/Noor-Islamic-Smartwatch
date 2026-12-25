package com.noor.app.ui.settings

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
import com.noor.app.ui.theme.NoorTheme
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
 * (Journeys, 25 December 2026) Settings scrolled down to "Language & numerals", that page opened, and Back came to the
 * top of Settings (seen on the emulator), not to the row the user had opened: so did every page Settings keeps inside
 * itself (Prayer times, Countdown notification, About). Widgets and the others that open over it kept the place.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class SettingsPlaceTest {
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

    @Test fun backFromItsPagesComesToTheSamePlace() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides rule.activity) {
                NoorTheme(ThemeMode.DARK) { SettingsScreen(PaddingValues(top = 28.dp, bottom = 112.dp), {}) }
            }
        }
        for (i in 0 until 200) { if (shown("About Minhad")) break; settle() }
        val first = top("About Minhad")
        scrollTo("About Minhad", 4000f)
        val scrolled = top("About Minhad")
        assertTrue("Settings scrolls ($first -> $scrolled)", scrolled < first - 40.dp)

        for ((row, on) in listOf("Language & numerals" to "Time format", "About Minhad" to "Privacy policy")) {
            nodes(row).onFirst().performClick(); settle()
            assertTrue("$row's page is open", shown(on) && !shown("Widgets"))
            back()
            assertEquals("back from $row, Settings is where it was", scrolled.value, top("About Minhad").value, 0.5f)
        }

        // A page opened again starts at its own top: only the way back keeps a place.
        nodes("About Minhad").onFirst().performClick(); settle()
        val head = top("Privacy policy")
        scrollTo("Privacy policy", 4000f)
        back()
        nodes("About Minhad").onFirst().performClick(); settle()
        assertEquals("About, opened again, starts at its top", head.value, top("Privacy policy").value, 0.5f)
    }
}
