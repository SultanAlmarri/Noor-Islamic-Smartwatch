package com.noor.app.perf

import android.content.Intent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ActivityScenario
import com.noor.app.MainActivity
import com.noor.app.NoorApplication
import com.noor.app.ui.location.LocationViewModel
import com.noor.app.ui.location.TileCache
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33) Typing in the location search (the offline list of places: every name is gone through for each search):
 *
 * - each letter typed starts one search, off the main thread; letters typed faster than a search begins start one
 *   search, for what is in the box at the end;
 * - a letter that changes nothing in what is found (a space after the name) composes no row of the list again: the
 *   rows are compared by what they show (a place equals the same place found again), not by which object carries it.
 *
 * The app itself, opened on its location page. Robolectric: the app's real code, no phone. One test method.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SearchTypingTest {
    @get:Rule(order = 0) val probes = ProbesRule(files = false)
    @get:Rule(order = 1) val rule = createEmptyComposeRule()

    private fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    /** Every text on the screen (for a failure's message). */
    private fun shownTexts(): List<String> {
        fun all(n: SemanticsNode): List<SemanticsNode> = listOf(n) + n.children.flatMap { all(it) }
        return rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().flatMap { all(it) }
            .mapNotNull { it.config.getOrNull(SemanticsProperties.Text)?.joinToString("|") }
    }
    private fun settle(ms: Long = 600) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }

    @Test fun aLetterTypedSearchesOnceOffTheMainThreadAndComposesOnlyWhatChanged() {
        com.noor.app.sky.RealSky.forceOff = true
        Opening.playedInThisProcess = true
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val main = Thread.currentThread()
        /** Each search of the offline list: what was searched for, and whether on the main thread. */
        val searches = java.util.Collections.synchronizedList(ArrayList<Pair<String, Boolean>>())
        LocationViewModel.onOfflineSearch = { q -> searches += q to (Thread.currentThread() === main) }
        val report = StringBuilder()
        try {
            ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", "cities")).use {
                rule.waitUntil(60_000) { rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
                settle(1_500)
                val field = rule.onAllNodes(hasSetTextAction()).onFirst()
                /** Types [letters] in one go, waits for the search of [whole] and for the list to settle; what was composed meanwhile. */
                fun type(letters: String, whole: String): Map<String, Int> {
                    val before = searches.size
                    Compositions.take()
                    field.performTextInput(letters)
                    rule.waitUntil(60_000) { settle(40); searches.size > before && searches.last().first == whole }
                    settle(700)
                    val composed = Compositions.take()
                    assertEquals("\"$letters\" typed: one search, for \"$whole\" (searched for: ${searches.drop(before).map { it.first }})", before + 1, searches.size)
                    assertFalse("the search for \"$whole\" ran on the main thread", searches.last().second)
                    val rows = composed.filterKeys { Compositions.name(it).endsWith(".PlaceItem") }.values.sum()
                    report.append("\"%s\" typed → \"%s\": 1 search off the main thread; composed %d (the app's own %d), of them rows of the list %d\n".format(
                        letters, whole, composed.values.sum(), composed.filterKeys(Compositions::ours).values.sum(), rows))
                    return composed
                }
                // A letter at a time.
                type("d", "d"); type("u", "du"); type("b", "dub"); type("a", "duba"); type("i", "dubai")
                assertTrue("the list shows what was found; the screen shows: " + shownTexts(), seen("Dubai"))
                // A letter that changes nothing in what is found: the same places, found again.
                val same = type(" ", "dubai ")
                val rows = same.filterKeys { Compositions.name(it).endsWith(".PlaceItem") }
                assertEquals("a letter that changed nothing in the list composed its rows again:\n" + describe(rows), 0, rows.values.sum())
                // Three letters before a frame passes (faster than a search begins): one search, for the last of them.
                val before = searches.size
                val insert = field.fetchSemanticsNode().config[SemanticsActions.InsertTextAtCursor].action!!
                rule.runOnUiThread { for (ch in "mar") insert(AnnotatedString(ch.toString())) }
                rule.waitUntil(60_000) { settle(40); searches.size > before }
                settle(1_000)
                assertEquals("three letters typed at once: one search (searched for: ${searches.drop(before).map { it.first }})", before + 1, searches.size)
                assertFalse("that search ran on the main thread", searches.last().second)
                report.append("three letters typed before a frame passed: 1 search, for \"${searches.last().first}\"\n")
            }
        } finally {
            LocationViewModel.onOfflineSearch = null
        }
        PerfReport.write("search-typing", report.toString())
    }
}
