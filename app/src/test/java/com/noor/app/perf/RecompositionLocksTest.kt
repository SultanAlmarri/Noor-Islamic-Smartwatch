package com.noor.app.perf

import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import com.noor.app.MainActivity
import com.noor.app.NoorApplication
import com.noor.app.ui.opening.Opening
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
 * (0.33) Only what changes is composed again. Counted exactly: every composable function whose body runs is named by
 * the Compose compiler's own marker ([Compositions]); one that is skipped is not.
 *
 * 0. The home screen arriving composes each row of its three days' lists of times once.
 * 1. A second passing on the home screen composes the countdown, once, and the line that counts ("in 2 h 5 min"), with
 *    the sky's own moment (the Sun moves with the clock since 0.32); never the day's times, their rows, the date bar,
 *    the place, the sky's header, the tab bar or the app's frame.
 * 2. A tab opened again composes its page once, twice at most (where its state arrives a moment after it), and never
 *    while it rests; the tab bar composes the two tabs that changed, not every tab at every frame of the change. (Settings, until 0.32, was composed whole a second time as it came to rest, at every opening: its
 *    count is in the report, app/build/perf/recomposition-locks.txt; it is once unless the machine is so slow that the
 *    page takes more than a second to arrive.)
 * 3. A list scrolled composes the rows that come into sight, each once, and none while it rests: the month's timetable,
 *    the countries.
 *
 * The app itself, through its real pages. Robolectric: the app's real code and Compose's real runtime, no phone (what
 * is counted is the same on a phone; how long it takes is not measured here). One test method: DataStore is one per
 * process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class RecompositionLocksTest {
    @get:Rule(order = 0) val probes = ProbesRule(files = false)
    @get:Rule(order = 1) val rule = createEmptyComposeRule()

    private fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun settle(ms: Long = 700) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    private fun tab(name: String) = rule.onAllNodes(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst()
    /** How many times the composable function called [function] (its last name) ran. */
    private fun Map<String, Int>.of(function: String) = filterKeys { Compositions.name(it).substringAfterLast('.') == function }.values.sum()

    @Test fun onlyWhatChangesIsComposedAgain() {
        com.noor.app.sky.RealSky.forceOff = true
        Opening.playedInThisProcess = true
        com.noor.app.ui.location.TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val report = StringBuilder()

        // (Not across a minute's turn, when the whole home screen does change.)
        while (java.time.LocalTime.now().second !in 2..35) Thread.sleep(200)
        Compositions.take()
        ActivityScenario.launch(MainActivity::class.java).use {
            rule.waitUntil(60_000) { rule.onAllNodes(hasText("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().isNotEmpty() && seen("Maghrib") }
            settle(4_000)

            // ---- 0. The home screen as it arrives: each row of the three days' lists (the day on show, and yesterday's
            // and tomorrow's either side) is composed once. Until 0.32 all of them were composed twice over in the first
            // frames (the graphics level was worked out, and written down, while the screen was being composed, which
            // composed it again) and a third time a second later (the lists had read the clock once, for the gold line's
            // first place).
            val arriving = Compositions.take()
            val rows = arriving.of("TimelineRow")
            report.append("The home screen arriving: %d rows of the day's times composed (18 rows: three days of six); composables run in all %d (the app's own %d)\n".format(
                rows, arriving.values.sum(), arriving.filterKeys(Compositions::ours).values.sum()))
            assertTrue("the home screen arriving composed no row of the day's times (the count is wrong)", rows >= 6)
            // (18 when each is composed once; 24 allowed here, the day on show once more: twice over, as 0.32, is 36.)
            assertTrue("the home screen arriving composed $rows rows of the day's times: more than once each (18)", rows <= 24)

            // ---- 1. Seconds passing on the home screen (not across a minute's turn, when the whole screen does change).
            while (java.time.LocalTime.now().second !in 3..50) Thread.sleep(200)
            rule.waitForIdle()
            Compositions.take()
            Thread.sleep(2_300); rule.waitForIdle()
            val seconds = Compositions.take().filterKeys(Compositions::ours)
            report.append("Two seconds on the home screen composed (the app's own):\n").append(describe(seconds)).append('\n')
            assertTrue("the countdown did not tick: nothing was measured\n" + describe(seconds), seconds.of("LiveCountdown") >= 1)
            // (2.3 seconds hold three ticks at most. Until 0.32 the countdown was composed twice at each.)
            assertTrue("the countdown was composed ${seconds.of("LiveCountdown")} times in 2.3 seconds: more than once a second", seconds.of("LiveCountdown") <= 3)
            val never = listOf("TodayContent", "SkyHeader", "Timeline", "TimelineRow", "DateBar", "PlaceRow", "PrayerTitle", "DayArrow", "NoorTabBar", "Tab", "AppFrame", "NoorRoot",
                "SkyBackdrop", "NoorBackground")
            val again = seconds.filterKeys { Compositions.name(it).substringAfterLast('.') in never }
            assertEquals("A second passing on the home screen composed again what did not change:\n" + describe(again), 0, again.values.sum())

            // ---- 2. The tabs: each opened once (its first opening), then again.
            // (The Qibla's page is first composed without its place, which arrives a moment later: one more.)
            val pages = listOf(Triple("Qibla", "QiblaScreen", 3), Triple("Adhan", "AdhanScreen", 2), Triple("Settings", "SettingsScreen", 2), Triple("Today", "TodayContent", 2))
            for ((t, _, _) in pages) { tab(t).performClick(); settle(900) }
            for ((t, page, most) in pages) {
                Compositions.take()
                // (0.35) After a garbage collection, as a phone has them at any moment: until 0.35 the Today and Qibla
                // tabs' painters were held only weakly (painterResource), and a collection between two changes of tab
                // gave each a new painter, so both were composed again for nothing (this lock failed now and then).
                System.gc(); Thread.sleep(50); System.gc()
                tab(t).performClick(); settle(900)
                val composed = Compositions.take()
                val times = composed.of(page)
                report.append("Tab %s opened again: its page (%s) composed %d time(s); composables run in all %d (the app's own %d)\n".format(
                    t, page, times, composed.values.sum(), composed.filterKeys(Compositions::ours).values.sum()))
                assertTrue("tab $t opened again: its page ($page) was not composed at all (the count is wrong)", times >= 1)
                assertTrue("tab $t opened again: its page ($page) was composed $times times", times <= most)
                // The tab bar: the tab left and the tab chosen, once each (until 0.32 at every frame of their colours' glide).
                val tabs = composed.of("Tab")
                report.append("   the tab bar's tabs composed %d time(s)\n".format(tabs))
                assertTrue("tab $t opened again: the tab bar's tabs were composed $tabs times (two changed)", tabs <= 4)
                // At rest, nothing of the page is composed again (the home screen has its seconds: counted above).
                if (t != "Today") {
                    Compositions.take(); settle(1_000)
                    val rest = Compositions.take().of(page)
                    assertEquals("tab $t at rest: its page ($page) was composed again", 0, rest)
                }
            }
        }

        // ---- 3. Lists scrolled.
        // The month's timetable: its day rows.
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", "timetable/now")).use {
            fun tables() = rule.onAllNodes(SemanticsMatcher("a month's table") { it.config.getOrNull(SemanticsProperties.TestTag)?.startsWith("timetable/") == true })
            rule.waitUntil(60_000) { settle(100); tables().fetchSemanticsNodes().isNotEmpty() }
            settle(2_000)
            // (The month on show: the table whose middle is on the screen; its neighbours stand ready either side.)
            val root = rule.onAllNodes(androidx.compose.ui.test.isRoot()).onFirst().fetchSemanticsNode().boundsInRoot
            val shown = tables().fetchSemanticsNodes().first { it.boundsInRoot.center.x in root.left..root.right }
            val table = rule.onNode(SemanticsMatcher.expectValue(SemanticsProperties.TestTag, shown.config[SemanticsProperties.TestTag]))
            Compositions.take(); settle(1_000)
            assertEquals("the timetable at rest composed its days again", 0, Compositions.take().of("DayRow"))
            // (A month has at most 31 days; each comes into sight once. Rows composed again at every frame of the scroll
            // would be hundreds.)
            for (way in listOf("down the month", "back up")) {
                table.performTouchInput { if (way == "back up") swipeDown(durationMillis = 300) else swipeUp(durationMillis = 300) }; settle(4_000)
                val rows = Compositions.take().of("DayRow")
                report.append("The month's timetable scrolled %s: %d day rows composed\n".format(way, rows))
                assertTrue("the timetable scrolled $way composed $rows day rows: more than the days that came into sight", rows <= 31)
                settle(1_000)
                assertEquals("the timetable at rest after its scroll composed its days again", 0, Compositions.take().of("DayRow"))
            }
        }
        // The countries (some 250 rows).
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", "cities")).use {
            rule.waitUntil(60_000) { settle(100); seen("Browse by country") }
            settle(1_000)
            rule.onAllNodes(hasText("Browse by country")).onFirst().performClick()
            rule.waitUntil(60_000) { settle(100); seen("Afghanistan") }
            settle(1_000)
            val list = rule.onAllNodes(androidx.compose.ui.test.hasScrollAction() and androidx.compose.ui.test.hasAnyDescendant(hasText("Afghanistan"))).onFirst()
            Compositions.take(); settle(1_000)
            assertEquals("the countries at rest composed their rows again", 0, Compositions.take().of("PlaceRow"))
            list.performTouchInput { swipeUp(durationMillis = 300) }; settle(4_000)
            val rows = Compositions.take().of("PlaceRow")
            report.append("The countries scrolled once: %d rows composed\n".format(rows))
            assertTrue("the countries scrolled once: no row came into sight (the count is wrong)", rows >= 1)
            assertTrue("the countries scrolled once composed $rows rows: more than came into sight", rows <= 120)
            settle(1_000)
            assertEquals("the countries at rest after their scroll composed their rows again", 0, Compositions.take().of("PlaceRow"))
        }
        PerfReport.write("recomposition-locks", report.toString())
    }
}
