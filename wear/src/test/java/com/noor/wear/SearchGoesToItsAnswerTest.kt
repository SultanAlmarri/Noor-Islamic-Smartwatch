package com.noor.wear

import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performScrollToNode
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.GazPlace
import com.noor.testing.steadyComposeRule
import com.noor.wear.ui.LocateStatus
import com.noor.wear.ui.LocationScreen
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) After a search the watch's page of places stayed at its top: its title, "Use my location" and "Search for a
 * city" filled the screen, and what had been found, or that nothing had, began below its edge. It looked as if the search had
 * done nothing. The page goes to the answer by itself; opened again, it begins at its top as ever.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class SearchGoesToItsAnswerTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private var results by mutableStateOf<List<GazPlace>?>(null)
    private var searching by mutableStateOf(false)
    private var open by mutableStateOf(true)
    private val birmingham = listOf(
        GazPlace(1, "Birmingham", null, GeoPoint(52.48, -1.9), "GB", "ENG", "England", 1_144_919, "Europe/London"),
        GazPlace(2, "Birmingham", null, GeoPoint(33.52, -86.8), "US", "AL", "Alabama", 200_733, "America/Chicago"),
    )
    private val doha = listOf(GazPlace(3, "Doha", null, GeoPoint(25.29, 51.53), "QA", "01", "Baladiyat ad Dawhah", 344_939, "Asia/Qatar"))
    private val none = "No place found. Try another spelling."

    /** Where the row with [text] stands on the screen, from top to bottom in px; "not there" when it is not. */
    private fun where(text: String): String {
        val n = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().firstOrNull() ?: return "not there"
        val top = n.positionInRoot.y; val h = n.size.height; val screen = rule.activity.window.decorView.height
        return if (top >= 0f && top + h <= screen) "whole" else "from ${top.toInt()} to ${(top + h).toInt()} of $screen"
    }

    private fun answered(with: List<GazPlace>) { searching = true; rule.waitForIdle(); results = with; searching = false; rule.waitForIdle() }
    private fun to(text: String) { rule.onNode(hasScrollToIndexAction()).performScrollToNode(hasText(text, substring = true)); rule.waitForIdle() }

    private fun theAnswerIsSeen() {
        rule.setContent { NoorWearTheme(TestConfigs.dubai("en")) { t -> if (open) LocationScreen(t, LocateStatus.Idle, results, searching, {}, {}, {}) } }
        rule.waitForIdle()
        assertEquals("before any search: at the top", "whole", where("Location"))
        val seen = LinkedHashMap<String, String>()
        answered(birmingham); seen["the first place found"] = where("England")
        to("Hatta"); answered(emptyList()); seen["nothing found"] = where(none)
        to("Hatta"); answered(emptyList()); seen["again nothing found"] = where(none)
        to("Location"); answered(doha); seen["another search"] = where("Doha")
        assertEquals(seen.mapValues { "whole" }, seen)
        // Left and opened again with what was found before: at its top, nothing runs away under the finger.
        open = false; rule.waitForIdle(); open = true; rule.waitForIdle()
        assertEquals("opened again: at the top", "whole", where("Location"))
        assertTrue("and it stays there", rule.onAllNodesWithText("Use my location").fetchSemanticsNodes().isNotEmpty())
    }

    @Test fun onAWatchOf225() = theAnswerIsSeen()
    @Test @Config(sdk = [34], qualifiers = "w192dp-h192dp-round-watch-xhdpi") fun onTheSmallestWatch() = theAnswerIsSeen()
}
