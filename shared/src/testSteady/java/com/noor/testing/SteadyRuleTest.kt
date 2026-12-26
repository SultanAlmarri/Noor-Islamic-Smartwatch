package com.noor.testing

import android.view.View
import androidx.activity.ComponentActivity
import androidx.compose.foundation.text.BasicText
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.onNodeWithText
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.concurrent.CopyOnWriteArrayList

/**
 * (26 December 2026) Several times a week one of a thousand tests failed with "Only the original thread that created a
 * view hierarchy can touch its views", another one each time, and a full check of 25 minutes was lost. Here the fault is
 * made on purpose: a page that waits for a background thread and then touches its view. With Compose's own rule it goes
 * on in that background thread; with [steadyComposeRule] it comes back to the main one.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SteadyRuleTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private val main = Thread.currentThread()

    @Test fun aPageGoesOnInTheMainThreadAfterItsWaits() {
        val background = CopyOnWriteArrayList<Thread>(); val wentOn = CopyOnWriteArrayList<Thread>(); var refused: Throwable? = null
        var said by mutableStateOf("-"); var done = false
        // (The window itself is asked for a new layout, where every page's own request ends: it is the one that refuses.)
        fun touch(view: View) { wentOn += Thread.currentThread(); try { view.rootView.parent.requestLayout() } catch (e: Throwable) { refused = refused ?: e } }
        rule.setContent {
            val view = LocalView.current
            LaunchedEffect(Unit) {
                withContext(Dispatchers.IO) { background += Thread.currentThread(); Thread.sleep(30) }
                touch(view)
                flow { repeat(5) { Thread.sleep(5); background += Thread.currentThread(); emit(it) } }.flowOn(Dispatchers.IO).collect { said = "$it"; touch(view) }
                done = true
            }
            BasicText(said)
        }
        rule.waitUntil(10_000) { rule.waitForIdle(); done }
        assertTrue("nothing was done in the background: this test proves nothing", background.isNotEmpty() && background.none { it === main })
        assertNull("the view refused: $refused", refused)
        assertEquals(6, wentOn.size)
        for (t in wentOn) assertSame("went on in ${t.name}", main, t)
        rule.onNodeWithText("4").assertIsDisplayed()
    }

    /** On the main thread nothing waits for its turn: what an effect does stands before the next line runs, as with Compose's own rule. */
    @Test fun onTheMainThreadWorkGoesOnAtOnce() {
        val order = mutableListOf<String>()
        val gate = kotlinx.coroutines.CompletableDeferred<Unit>()
        rule.setContent { LaunchedEffect(Unit) { order += "waits"; gate.await(); order += "goes on" } }
        rule.runOnIdle { order += "before"; gate.complete(Unit); order += "after" }
        assertEquals(listOf("waits", "before", "goes on", "after"), order)
    }

    /** A test that only waits for a value steps the clock and never lets the main thread idle: the work is taken up all the same, and only once. */
    @Test fun aWaitThatOnlyStepsTheClockGetsThere() {
        val wentOn = CopyOnWriteArrayList<Thread>()
        rule.setContent { LaunchedEffect(Unit) { withContext(Dispatchers.IO) { Thread.sleep(200) }; wentOn += Thread.currentThread() } }
        rule.waitUntil(5_000) { wentOn.isNotEmpty() }
        rule.waitForIdle()
        assertEquals(1, wentOn.size); assertSame(main, wentOn[0])
    }

    @Test fun everyTestTakesItsRuleHere() {
        val root = File("src/test/java"); assertTrue("the tests are not here", root.isDirectory)
        val old = Regex("\\b(createAndroidComposeRule|createComposeRule|createEmptyComposeRule|run\\w*ComposeUiTest)\\b|\\bAndroidComposeTestRule\\s*\\(")
        val files = root.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("no test takes the steady rule: does this test still look in the right place?", files.any { "steadyComposeRule<" in it.readText() })
        val offenders = files.filter { old.containsMatchIn(it.readText()) }.map { it.invariantSeparatorsPath }
        assertTrue("these take Compose's own rule, whose work can go on in a background thread (use steadyComposeRule or steadyEmptyComposeRule):\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }
}
