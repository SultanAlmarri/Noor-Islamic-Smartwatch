package com.noor.app.ui.location

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import com.noor.app.NoorApplication
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33 bug hunt; 0.32's "found, not fixed") The location page keeps its place when Android rebuilds the screen (a
 * language changed in Android's settings while it is open, the app ended in the background): until 0.32 it went back to
 * its first list. The page itself through a save and restore of its state, and every kind of step through its text
 * form: brought back the same with the world list loaded, and kept up to the step before one that needs the list when
 * it is not (the app was ended), and the confirmation only while its place is there. One test method: DataStore is a
 * per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class LocationStepsRestoreTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theWayIsKept() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val world = runBlocking { app.container.world.places() }

        // Every kind of step, through its text and back.
        val dubai = world.search("Dubai", 5).first { it.countryCode == "AE" && !it.neighbourhood }
        val region = world.regions("AE").first { it.largest != null }
        val steps = listOf(
            LocStep.Home, LocStep.Countries, LocStep.Regions("AE"), LocStep.Cities("AE", region), LocStep.Cities("BH"),
            LocStep.Areas(dubai, world.areas(dubai).take(5)), LocStep.MapPick(GeoPoint(25.2, 55.27), 13.5), LocStep.MapPick(null, 2.5),
            LocStep.Confirm,
        )
        for (s in steps) assertEquals(s, LocSteps.decode(LocSteps.encode(s), world))
        val text = steps.map(LocSteps::encode)
        assertEquals(steps, LocSteps.restore(text, world, confirmable = true))
        // The confirmation without its place: up to the step before.
        assertEquals(steps.dropLast(1), LocSteps.restore(text, world, confirmable = false))
        // The world list not loaded (the app was ended): up to the first step that names its places.
        assertEquals(steps.take(3), LocSteps.restore(text, null, confirmable = true))
        assertEquals(listOf(LocStep.Home), LocSteps.restore(listOf("?"), world, confirmable = true))

        // The page itself: Browse by country, then the screen rebuilt: still the countries.
        val tester = StateRestorationTester(rule)
        tester.setContent {
            NoorTheme(com.noor.app.data.ThemeMode.DARK) {
                com.noor.app.ui.components.NoorBackground { LocationScreen(PaddingValues(), onDone = {}) }
            }
        }
        fun seen(t: String) = rule.onAllNodesWithText(t, substring = true).fetchSemanticsNodes().isNotEmpty()
        rule.waitUntil(30_000) { seen("Browse by country") }
        rule.onAllNodesWithText("Browse by country").onFirst().performClick()
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.waitUntil(30_000) { seen("Find a country") }
        tester.emulateSavedInstanceStateRestore()
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        assertTrue("the location page went back to its first list", seen("Find a country"))

        // Two quick taps on "Use these coordinates": one confirmation, so one Back leaves it (until 0.32 a second one
        // stayed, "Finding the place's name…" for ever).
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Back")).onFirst().performClick()
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.waitUntil(30_000) { seen("Browse by country") && !seen("Find a country") }
        rule.onAllNodes(androidx.compose.ui.test.hasSetTextAction()).onFirst().performTextInput("21.42250, 39.82620")
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.waitUntil(30_000) { seen("Use these coordinates") }
        val use = rule.onAllNodes(androidx.compose.ui.test.hasText("Use these coordinates") and androidx.compose.ui.test.hasClickAction()).onFirst()
            .fetchSemanticsNode().config[androidx.compose.ui.semantics.SemanticsActions.OnClick].action!!
        rule.runOnUiThread { use(); use() }
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.waitUntil(30_000) { seen("Confirm the location") }
        rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Back")).onFirst().performClick()
        rule.mainClock.advanceTimeBy(1_000); rule.waitForIdle()
        rule.waitUntil(10_000) { seen("Use these coordinates") || seen("Finding the place") }
        assertTrue("a second confirmation was left after Back", seen("Use these coordinates") && !seen("Confirm the location"))
    }
}
