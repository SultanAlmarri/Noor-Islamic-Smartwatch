package com.noor.app.perf

import android.content.Intent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasScrollAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeDown
import androidx.compose.ui.test.swipeUp
import androidx.test.core.app.ActivityScenario
import com.noor.app.MainActivity
import com.noor.app.NoorApplication
import com.noor.app.ui.opening.Opening
import kotlinx.coroutines.runBlocking
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.annotation.experimental.LazyApplication

/**
 * (0.33) A walk through the whole phone app that measures, and asserts nothing: the app's start, the home screen, a
 * second passing, a scroll, each tab's first and second opening, each page opened by itself, a list scrolled, a place
 * searched for. For each step: the main thread's own CPU time and the time on the clock (a desktop JVM's: they compare
 * two builds on the same machine, they say nothing of a phone), how many composable functions ran (exact), and the
 * files the main thread touched (exact). Written to app/build/perf/walk.txt. The locks are in the tests beside it.
 * Robolectric: the app's real code, no phone, no GPU (nothing is drawn: composition, measuring and layout only).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
@LazyApplication(LazyApplication.LazyLoad.ON)
class AppWalkPerfTest {
    @get:Rule(order = 0) val probes = ProbesRule()
    @get:Rule(order = 1) val rule = createEmptyComposeRule()

    private val cpu = MainThreadCpu()
    private val out = StringBuilder()

    private fun <T> step(name: String, detail: Boolean = false, fromTheStart: Boolean = false, block: () -> T): T {
        if (!fromTheStart) { Compositions.take(); MainThreadFiles.take() }
        val w = System.nanoTime(); val c = cpu.nanos()
        val r = block()
        val worked = (cpu.nanos() - c) / 1e6; val wall = (System.nanoTime() - w) / 1e6
        val composed = Compositions.take(); val files = MainThreadFiles.take()
        val ours = composed.filterKeys(Compositions::ours)
        out.append("%-44s main CPU %8.1f ms | clock %8.1f ms | composed %5d (the app's own %4d, %3d different) | files on the main thread: the app's %d, libraries' %d\n"
            .format(name, worked, wall, composed.values.sum(), ours.values.sum(), ours.size, MainThreadFiles.ours(files).size, files.size - MainThreadFiles.ours(files).size))
        files.groupingBy { it.toString() }.eachCount().forEach { (t, n) -> out.append("      $n × $t\n") }
        if (detail) out.append(describe(composed)).append('\n')
        return r
    }

    private fun seen(text: String) = rule.onAllNodesWithText(text, substring = true).fetchSemanticsNodes().isNotEmpty()
    private fun settle(ms: Long = 1_000) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }
    private fun tab(name: String) = rule.onAllNodes(hasText(name) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).onFirst()

    @Test fun walk() {
        // (What was measured is written even if a step fails: the steps before it stand.)
        try { walkThrough() } finally { PerfReport.write("walk", out.toString()) }
    }

    /** A step that may fail without ending the walk (a page that changed, a list that does not scroll): noted, and on. */
    private fun attempt(name: String, block: () -> Unit) {
        try { block() } catch (e: Throwable) { out.append("!! $name: ${e.javaClass.simpleName}: ${e.message?.lineSequence()?.firstOrNull()}\n") }
    }

    private fun walkThrough() {
        com.noor.app.sky.RealSky.forceOff = true
        Opening.playedInThisProcess = false
        val app = step("the app starts (Application.onCreate)", fromTheStart = true) { RuntimeEnvironment.getApplication() as NoorApplication }
        out.append("      (the app's start was watched from before it began: ${MainThreadFiles.sawTheAppStart})\n")
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        Thread.sleep(1_500)   // (the followers of the settings, off the main thread)

        var home: ActivityScenario<MainActivity>? = step("the home screen, from the launch to its first frame", detail = true) {
            ActivityScenario.launch(MainActivity::class.java).also {
                rule.waitUntil(60_000) { rule.onAllNodes(hasText("Settings") and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().isNotEmpty() && seen("Maghrib") }
            }
        }
        var activity: java.lang.ref.WeakReference<android.app.Activity>? = null
        home!!.onActivity { activity = java.lang.ref.WeakReference(it) }
        step("the home screen settles (the opening, 4 s of frames)") { settle(4_000) }
        attempt("the home screen's moves") {
        for (i in 1..3) step("a second passes on the home screen ($i)", detail = true) { Thread.sleep(1_100); rule.waitForIdle() }
        step("the home screen: 1 s of frames, nothing touched", detail = true) { settle(1_000) }
        step("the home page scrolled up", detail = true) { rule.onAllNodes(isRoot()).onFirst().performTouchInput { swipeUp(startY = height * 0.8f, endY = height * 0.3f, durationMillis = 300) }; settle(600) }
        step("the home page scrolled back", detail = true) { rule.onAllNodes(isRoot()).onFirst().performTouchInput { swipeDown(startY = height * 0.3f, endY = height * 0.8f, durationMillis = 300) }; settle(600) }
        step("the next day (the arrow)", detail = true) { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Next day")).onFirst().performClick(); settle(800) }
        step("back to today (the arrow)") { rule.onAllNodes(androidx.compose.ui.test.hasContentDescription("Previous day")).onFirst().performClick(); settle(800) }
        }

        for (round in 1..2) for (t in listOf("Qibla", "Adhan", "Settings", "Today")) attempt("tab $t") {
            step("tab $t (${if (round == 1) "first" else "second"} opening)", detail = round == 2) { tab(t).performClick(); settle(700) }
            if (round == 2 && t != "Today") {
                step("  $t: 1 s of frames, nothing touched", detail = true) { settle(1_000) }
                step("  $t scrolled") {
                    runCatching { rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(durationMillis = 300) } }; settle(600)
                }
            }
        }
        home!!.close()
        home = null
        // Whether the activity, with every page that was composed in it, is let go once it is closed (nothing of the app
        // keeps hold of it). Robolectric keeps some of its own references for a while: "no" here is not yet a leak.
        attempt("the activity let go") {
            var gone = false
            for (i in 1..20) {
                System.gc(); System.runFinalization(); Thread.sleep(50)
                org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle()
                if (activity?.get() == null) { gone = true; break }
            }
            out.append("the home activity was let go after it was closed (tabs visited, pages opened): ${if (gone) "yes" else "not within a second (Robolectric may hold it)"}\n")
        }

        // Each page by itself (the debug builds' direct route): its first opening in a process already warm.
        for (route in listOf("cities", "adhan/library", "adhan/history", "adhan/sounds", "adhan/prayer/FAJR", "adhan/voice/ALL", "adhan/alarm/0", "timetable/now",
            "dua", "moon", "scenery", "widgets", "settings/privacy", "watch", "watch/guide", "watch/studio")) attempt("page $route") {
            val s = step("page $route opens") {
                ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", route)).also { settle(1_500) }
            }
            try {
                step("  $route scrolled", detail = route == "timetable/now") {
                    runCatching { rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(durationMillis = 300) } }; settle(600)
                }
                if (route == "cities") attempt("the countries") {
                    step("  cities: Browse by country opens") { rule.onAllNodes(hasText("Browse by country")).onFirst().performClick(); rule.waitUntil(60_000) { seen("Afghanistan") }; settle(600) }
                    step("  the countries scrolled", detail = true) { rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(durationMillis = 300) }; settle(600) }
                    step("  the countries scrolled again") { rule.onAllNodes(hasScrollAction()).onFirst().performTouchInput { swipeUp(durationMillis = 300) }; settle(600) }
                }
            } finally {
                s.close()
            }
        }

        // The search: one letter at a time, as it is typed.
        attempt("the search") {
        val search = ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra("noor.route", "cities")).also { settle(1_500) }
        var typed = ""
        for (ch in "dubai") {
            typed += ch
            step("the search: \"$typed\" typed", detail = typed.length == 3) {
                rule.onAllNodes(hasSetTextAction()).onFirst().performTextInput(ch.toString())
                val began = System.nanoTime()
                rule.waitUntil(60_000) { settle(50); typed.length < 2 || seen("Dubai") || (System.nanoTime() - began) > 3e9 }
                settle(300)
            }
        }
        search.close()
        }
    }
}
