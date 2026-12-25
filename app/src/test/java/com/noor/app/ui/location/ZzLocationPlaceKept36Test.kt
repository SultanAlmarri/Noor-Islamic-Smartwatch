package com.noor.app.ui.location

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import com.noor.app.NoorApplication
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.text.Langs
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
 * (Night hunt, 25 December 2026; seen on the emulator by "journeys") Browse by country scrolled down to Belarus, Belarus
 * opened, and Back came to the top of the list; the regions, the cities and the districts lost their place the same way.
 * Each list on the way back is where it was left; one opened again starts at its top. One test method: DataStore is a
 * per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class ZzLocationPlaceKept36Test {
    // (25 December 2026) What the page works out comes back to the main thread, as on a phone (WidgetEditorDesignTest says
    // why). By default it went on in a background thread, and now and then a step was taken there and not drawn: Dubai was
    // touched and its districts did not come (4 of 1,058 times on GitHub's machines, never in as many with this).
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())

    private fun settle() {
        for (i in 0 until 30) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1_500); rule.waitForIdle()
    }
    private fun seen(t: String) = rule.onAllNodesWithText(t).fetchSemanticsNodes().isNotEmpty()
    private fun row(t: String) = rule.onAllNodes(hasText(t) and hasClickAction()).onFirst()
    private fun top(t: String) = row(t).getUnclippedBoundsInRoot().top.value

    /** Scrolls the list on show to [t] and opens it; where it stood. */
    private fun open(t: String): Float {
        rule.waitUntil(60_000) { rule.onAllNodes(hasScrollToNodeAction()).fetchSemanticsNodes().isNotEmpty() }
        settle()
        rule.onAllNodes(hasScrollToNodeAction()).onFirst().performScrollToNode(hasText(t) and hasClickAction()); settle()
        val at = top(t)
        row(t).performClick(); settle()
        return at
    }
    private fun back() { rule.onAllNodes(hasContentDescription("Back")).onFirst().performClick(); settle() }
    private fun backTo(t: String, at: Float, wrong: ArrayList<String>) {
        back()
        if (!seen(t)) wrong += "$t is not on show any more" else if (kotlin.math.abs(top(t) - at) > 1f) wrong += "$t was at $at and is at ${top(t)}"
    }

    @Test fun everyListIsWhereItWasLeft() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val world = runBlocking { app.container.world.places() }
        rule.setContent {
            NoorTheme(com.noor.app.data.ThemeMode.DARK) { com.noor.app.ui.components.NoorBackground { LocationScreen(PaddingValues(), onDone = {}) } }
        }
        rule.waitUntil(30_000) { seen("Browse by country") }
        val wrong = ArrayList<String>()

        // A large country: its regions, a region's cities, and what a city opens (its districts, or the confirmation).
        val big = world.largest("US", 6)
        val region = world.regions("US").filter { r -> r.name.isNotBlank() && big.none { it.admin1Code == r.code } }.maxBy { it.places }
        val towns = world.cities(region).filter { it.population > 0 }
        val town = towns.drop(30).first { t -> towns.count { it.name == t.name } == 1 }
        val regionRow = PlaceText.of(region, Langs.EN); val townRow = PlaceText.of(town, Langs.EN)
        rule.onAllNodesWithText("Browse by country").onFirst().performClick(); settle()
        val country = open("United States")
        val state = open(regionRow)
        val city = open(townRow)
        backTo(townRow, city, wrong)
        backTo(regionRow, state, wrong)
        backTo("United States", country, wrong)

        // The districts of a city (opened from the country's largest cities).
        val dubai = world.search("Dubai", 5).first { it.countryCode == "AE" && !it.neighbourhood }
        val areas = world.areas(dubai)
        val area = areas.drop(25).first { a -> areas.count { it.name == a.name } == 1 }
        open("United Arab Emirates"); open(PlaceText.of(dubai, Langs.EN))
        val areaRow = PlaceText.of(area, Langs.EN)
        backTo(areaRow, open(areaRow), wrong)
        assertEquals("the lists that lost their place", emptyList<String>(), wrong)

        // Opened again, a list starts at its top: only the way back keeps a place.
        back(); back(); back()
        rule.waitUntil(30_000) { seen("Browse by country") }
        rule.onAllNodesWithText("Browse by country").onFirst().performClick(); settle()
        assertTrue("the countries, opened again, start at their top", seen("Afghanistan"))
    }
}
