package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Polish hunt, 16 December 2026) An alarm's page, scrolled down to its Sound row: the Sound page opened, and Back came
 * to the top of the alarm's page (seen on the emulator), not to the row the user had opened. Its Snooze page did the same.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmEditorScrollTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun settle() {
        for (i in 0 until 20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
    }

    private fun top(text: String) = rule.onAllNodes(hasText(text)).onFirst().getUnclippedBoundsInRoot().top

    @Test fun backFromItsSoundOrSnoozePageComesToTheSamePlace() {
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides rule.activity) {
                NoorTheme(ThemeMode.DARK) { AlarmScreen(PaddingValues(top = 28.dp, bottom = 112.dp), 0, {}) }
            }
        }
        settle()
        val topAtFirst = top("Vibration")
        // (The page's own scroll, the container holding its rows, scrolled by its own action: a swipe in its middle
        // lands on the wheels, which scroll by themselves.)
        val page = rule.onAllNodes(hasScrollAction() and hasAnyDescendant(hasText("Vibration"))).onFirst()
        rule.runOnUiThread { page.fetchSemanticsNode().config[SemanticsActions.ScrollBy].action!!(0f, 2000f) }
        settle()
        val scrolled = top("Vibration")
        assertTrue("the page scrolls ($topAtFirst -> $scrolled)", scrolled < topAtFirst - 40.dp)

        for (row in listOf("Sound", "Snooze")) {
            rule.onAllNodes(hasText(row)).onFirst().performClick()
            settle()
            assertTrue("$row's page is open", rule.onAllNodes(hasText("Vibration")).fetchSemanticsNodes().isEmpty())
            rule.runOnUiThread { rule.activity.onBackPressedDispatcher.onBackPressed() }
            settle()
            assertEquals("back from $row's page, the alarm's page is where it was", scrolled.value, top("Vibration").value, 0.5f)
        }
    }
}
