package com.noor.app

import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33 bug hunt) Two quick taps act once. The page being left is still on screen while it slides out, and a second tap
 * that lands on it acted again: Back tapped twice on a page opened over Settings popped Settings too (and from a page
 * opened from Today, Today itself: an empty screen); a row tapped twice opened its page twice, so the first Back seemed
 * to do nothing. Here the two taps are delivered before any frame, the closest two taps can be. The app itself, driven
 * through its real pages (Settings → About Minhad → Privacy policy). Robolectric, no phone. One test method: DataStore
 * is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class DoubleTapNavigationTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun twoQuickTapsActOnce() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = true
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        ActivityScenario.launch(MainActivity::class.java).use {
            fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
            fun settle() { rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle() }
            fun waitFor(text: String) { rule.waitUntil(30_000) { seen(text) }; settle() }
            fun waitGone(text: String) { rule.waitUntil(30_000) { !seen(text) }; settle() }
            fun tap(text: String) { rule.onAllNodes(hasText(text)).onFirst().scrollClearOfTabBar(rule).performClick(); settle() }
            /** Two taps on [node] before the screen changes. */
            fun doubleTap(node: SemanticsNodeInteraction) {
                val click = node.fetchSemanticsNode().config[SemanticsActions.OnClick].action!!
                rule.runOnUiThread { click(); click() }
                settle()
            }
            fun back() = rule.onAllNodes(hasContentDescription("Back")).onFirst()

            rule.waitUntil(30_000) { rule.onAllNodes(hasText("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().isNotEmpty() }
            rule.onAllNodes(hasText("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst().performClick(); settle()
            waitFor("About Minhad")
            tap("About Minhad"); waitFor("Privacy policy")

            // Back, twice at once, on the privacy policy: back on About (Settings), not on Today.
            tap("Privacy policy"); waitFor("The short version")
            doubleTap(back())
            waitGone("The short version")
            assertTrue("two taps on Back left About Minhad (Settings) as well", seen("Privacy policy"))

            // The privacy policy's row, twice at once: one page, so one Back leaves it.
            rule.onAllNodes(hasText("Privacy policy") and hasClickAction()).onFirst().scrollClearOfTabBar(rule)
            doubleTap(rule.onAllNodes(hasText("Privacy policy") and hasClickAction()).onFirst())
            waitFor("The short version")
            back().performClick(); settle()
            runCatching { rule.waitUntil(10_000) { !seen("The short version") } }
            settle()
            assertTrue("the row's two taps opened the page twice: one Back did not leave it", !seen("The short version") && seen("Privacy policy"))
        }
    }
}
