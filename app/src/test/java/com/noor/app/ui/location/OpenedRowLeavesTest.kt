package com.noor.app.ui.location

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import com.noor.app.NoorApplication
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.concurrent.CountDownLatch

/**
 * (25 December 2026) Browse by country: a place touched in a list opens its districts, which are worked out in the
 * background. The work was the row's own: a row that left the list meanwhile (the search cleared, the list scrolled) took
 * the answer with it, the place did not open, and the page counted it as still opening: no place on it could be opened
 * any more until the page was left. The touch is answered now whatever becomes of its row.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class OpenedRowLeavesTest {
    // (What the page works out comes back to the main thread, as on a phone: WidgetEditorDesignTest says why.)
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())

    private fun settle() {
        for (i in 0 until 30) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
    }
    private fun seen(t: String) = rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun wait(t: String) = rule.waitUntil(30_000) { seen(t) }
    private fun tap(t: String) { rule.onAllNodes(hasText(t) and hasClickAction()).onFirst().performClick(); rule.waitForIdle() }
    /** Whether [t] comes within some seconds. */
    private fun comes(t: String): Boolean = runCatching { rule.waitUntil(8_000) { seen(t) } }.isSuccess

    @Test fun aTouchedPlaceOpensThoughItsRowIsGone() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.world.places() }
        rule.setContent {
            NoorTheme(com.noor.app.data.ThemeMode.DARK) { com.noor.app.ui.components.NoorBackground { LocationScreen(PaddingValues(), onDone = {}) } }
        }
        wait("Browse by country"); tap("Browse by country"); wait("Afghanistan"); settle()
        tap("United Arab Emirates"); wait("EMIRATES"); settle()

        // Dubai found by its name, touched while the phone is busy, and the search cleared before its districts are there.
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement("dubai"); rule.waitUntil(30_000) { !seen("EMIRATES") }; settle()
        val go = CountDownLatch(1)
        repeat(4 * Runtime.getRuntime().availableProcessors().coerceAtLeast(2)) { CoroutineScope(Dispatchers.Default).launch { go.await() } }
        Thread.sleep(200)
        tap("Dubai")
        rule.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement(""); rule.waitForIdle()
        rule.waitUntil(10_000) { seen("EMIRATES") }
        go.countDown()
        val answered = comes("Areas of Dubai")
        // (The page answers the next touch in any case.)
        val next = answered || run { tap("Dubai"); comes("Areas of Dubai") }
        assertEquals("the touched place opened, and the page still answers", true to true, answered to next)
    }
}
