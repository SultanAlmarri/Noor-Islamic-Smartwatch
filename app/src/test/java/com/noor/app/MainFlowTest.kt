package com.noor.app

import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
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
 * The app itself, started as a phone starts it (0.14): a first run opens on the welcome behind the launch screen's
 * dissolving veil, on its cover; "Continue" leads to the place's question, and "Choose a city instead" to the location
 * page, which stays. (Before 0.14 the navigation was rebuilt on the home screen the moment the welcome was recorded as
 * done, so that button could never reach the list of ways to choose a place.)
 *
 * 0.33: the location page opens over the welcome, which is not done yet; Back from it with nothing chosen comes back
 * to the place's question; closing it with a city chosen comes back to the welcome at the Adhan's moment, with the
 * chosen city's name in its sky; and "Not now" there ends the welcome on the home screen,
 * recorded as done, with the alerts off. Robolectric: the app's real code and navigation, no phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class MainFlowTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theWelcomeLeadsToTheLocationPageAndBackAndEndsOnTheHomeScreen() {
        com.noor.app.sky.RealSky.forceOff = true
        com.noor.app.ui.today.SkyCompute.synchronous = true
        Opening.playedInThisProcess = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        fun idle(times: Int = 20) = repeat(times) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(100); Thread.sleep(10) }
        ActivityScenario.launch(MainActivity::class.java).use { scenario ->
            // The welcome opens on its cover, which asks for nothing; the place's question is next.
            rule.waitUntil(30_000) { rule.onAllNodesWithText("Continue").fetchSemanticsNodes().isNotEmpty() }
            // A first run is not the home screen's opening: the launch screen only dissolves, once for the process.
            assertTrue(Opening.playedInThisProcess)
            assertTrue("The cover asks for nothing yet", rule.onAllNodesWithText("Use my location").fetchSemanticsNodes().isEmpty())
            // (The cover's button takes a tap once the cover has come in.)
            idle(); rule.waitForIdle()
            rule.onAllNodesWithText("Continue").onFirst().performClick()
            rule.waitUntil(30_000) { rule.onAllNodesWithText("Choose a city instead").fetchSemanticsNodes().isNotEmpty() }
            // (The reason is said on the page itself, before Android is asked: Google Play's prominent disclosure.)
            assertTrue(rule.onAllNodesWithText("Minhad uses your location to work out your prayer times. Your location is never sent to Minhad.").fetchSemanticsNodes().isNotEmpty())
            idle(); rule.waitForIdle()
            rule.onAllNodesWithText("Choose a city instead").onFirst().performClick()
            rule.waitUntil(30_000) { rule.onAllNodesWithText("Browse by country").fetchSemanticsNodes().isNotEmpty() }
            // The location page stays on show, over the welcome, which is not done yet.
            idle(); rule.waitForIdle()
            assertTrue("The location page is still on show", rule.onAllNodesWithText("Browse by country").fetchSemanticsNodes().isNotEmpty())
            assertTrue("The welcome is not done while a city is chosen", !runBlocking { app.container.settings.current().onboardingDone })
            // (0.33 code review) Back from the location page with nothing chosen: the welcome is back at the place's
            // question, still asking (it used to go on to the Adhan, and could end with no place at all).
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            rule.waitUntil(30_000) { idle(2); rule.onAllNodesWithText("Use my location").fetchSemanticsNodes().isNotEmpty() }
            idle(); rule.waitForIdle()
            assertTrue("Back without a city: the place's question again", rule.onAllNodesWithText("Choose a city instead").fetchSemanticsNodes().isNotEmpty())
            assertTrue("…not the Adhan's moment", rule.onAllNodesWithText("Hear the Adhan at each prayer").fetchSemanticsNodes().isEmpty())
            assertTrue("…and the welcome is not done", !runBlocking { app.container.settings.current().onboardingDone })
            rule.onAllNodesWithText("Choose a city instead").onFirst().performClick()
            rule.waitUntil(30_000) { rule.onAllNodesWithText("Browse by country").fetchSemanticsNodes().isNotEmpty() }
            idle(); rule.waitForIdle()
            // A city chosen (as the location page records it), and the page closed: the welcome is back, at the Adhan's
            // moment, with the city's name in its sky.
            runBlocking { app.container.settings.setManualCity("dxb") }
            scenario.onActivity { it.onBackPressedDispatcher.onBackPressed() }
            rule.waitUntil(30_000) { idle(2); rule.onAllNodesWithText("Hear the Adhan at each prayer").fetchSemanticsNodes().isNotEmpty() }
            rule.waitUntil(30_000) { idle(2); rule.onAllNodesWithText("Dubai", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }
            idle(); rule.waitForIdle()
            // "Not now" leaves the alerts off and ends the welcome on the home screen, recorded as done.
            rule.onAllNodesWithText("Not now").onFirst().performClick()
            rule.waitUntil(30_000) { idle(2); rule.onAllNodesWithText("Fajr").fetchSemanticsNodes().isNotEmpty() }
            assertTrue("Not now leaves the alerts off", !runBlocking { app.container.settings.current().alerts.enabled })
            for (i in 0 until 400) {
                if (runBlocking { app.container.settings.current().onboardingDone }) break
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); Thread.sleep(25)
            }
            assertTrue(runBlocking { app.container.settings.current().onboardingDone })
            idle(); rule.waitForIdle()
            assertTrue("The home screen is on show, for the chosen city", rule.onAllNodesWithText("Fajr").fetchSemanticsNodes().isNotEmpty() && rule.onAllNodesWithText("Dubai", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty())
            assertTrue("The welcome is gone", rule.onAllNodesWithText("Hear the Adhan at each prayer").fetchSemanticsNodes().isEmpty())
        }
    }
}
