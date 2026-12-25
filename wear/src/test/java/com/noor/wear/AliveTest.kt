package com.noor.wear

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.wear.ui.Alive
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.LocalAlive
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * 0.38, what moves on the watch: a time is never late for it (whole and in its place from the first picture), it ends and the
 * page is then the page at rest, drawn no more, and with animations off (or the battery saver on) nothing has ever moved.
 */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class AliveTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val config = TestConfigs.dubai()
    private val now = TestConfigs.afternoon

    private fun shot(): Bitmap = Shots.drawView(rule.activity.window.decorView)
    private fun differ(a: Bitmap, b: Bitmap, inside: (Int, Int) -> Boolean = { _, _ -> true }): Int {
        var n = 0
        for (y in 0 until a.height) for (x in 0 until a.width) if (inside(x, y) && a.getPixel(x, y) != b.getPixel(x, y)) n++
        return n
    }
    private fun words() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .mapNotNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.joinToString("")?.let { "$it at ${n.boundsInRoot}" } }

    private fun home(alive: Alive) = rule.setContent {
        CompositionLocalProvider(LocalAlive provides alive) { NoorWearTheme(config) { t -> NoorScaffold { HomeScreen(config, t, { now }, HomeExtras()) } } }
    }

    /** The app is opened: every word stands from the first picture; the ring is on its way, comes to its place in half a second, and stays. */
    @Test fun openingHidesNoTime() {
        rule.mainClock.autoAdvance = false
        home(Alive().apply { on = true; openings = 1 })
        rule.mainClock.advanceTimeBy(64); val first = shot(); val said = words()
        rule.mainClock.advanceTimeBy(700); val rest = shot(); val later = words()
        assertTrue(said.toString(), said.size >= 4)
        assertEquals(said, later)
        // The middle of the screen, where the countdown and its time are (the ring is not in it).
        val w = first.width; val middle = { x: Int, y: Int -> y in (w * 0.40f).toInt()..(w * 0.68f).toInt() && x in (w * 0.10f).toInt()..(w * 0.90f).toInt() }
        assertEquals("the countdown and its time", 0, differ(first, rest, middle))
        assertNotEquals("the ring moved", 0, differ(first, rest))
        rule.mainClock.advanceTimeBy(5_000)
        assertEquals("at rest", 0, differ(rest, shot()))
    }

    /** Without movement the first picture is the last, and it is the one the movement ends at. */
    @Test fun withAnimationsOffNothingMoves() {
        rule.mainClock.autoAdvance = false
        home(Alive().apply { on = false; openings = 1 })
        rule.mainClock.advanceTimeBy(64); val first = shot()
        rule.mainClock.advanceTimeBy(900); val rest = shot()
        assertEquals(0, differ(first, rest))
    }

    /** What a touch causes, here the opening of the app, is over in half a second. */
    @Test fun whatATouchCausesEndsInHalfASecond() {
        rule.mainClock.autoAdvance = false
        lateinit var entrance: androidx.compose.animation.core.Animatable<Float, *>
        rule.setContent {
            CompositionLocalProvider(LocalAlive provides remember { Alive().apply { on = true; openings = 1 } }) {
                entrance = com.noor.wear.ui.rememberEntrance()
            }
        }
        fun millisTo(end: () -> Boolean): Int { var ms = 0; while (!end() && ms < 3_000) { rule.mainClock.advanceTimeBy(16); ms += 16 }; return ms }
        val opening = millisTo { entrance.value == 1f }
        assertTrue("opening $opening ms", opening in 100..500)
    }
}
