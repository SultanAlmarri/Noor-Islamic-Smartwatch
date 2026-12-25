package com.noor.wear

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performRotaryScrollInput
import androidx.compose.ui.test.performTouchInput
import com.noor.prayer.Prayer
import com.noor.prayer.dhikr.TasbihState
import com.noor.wear.ui.Alive
import com.noor.wear.ui.HomeExtras
import com.noor.wear.ui.HomeScreen
import com.noor.wear.ui.LocalAlive
import com.noor.wear.ui.NoorScaffold
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.TasbihControls
import com.noor.wear.ui.TasbihScreen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate

/**
 * 0.38, what moves on the watch: a time is never late for it (whole and in its place from the first picture), it ends and the
 * page is then the page at rest, drawn no more, and with animations off (or the battery saver on) nothing has ever moved.
 */
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
@OptIn(ExperimentalTestApi::class, ExperimentalComposeUiApi::class)
class AliveTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val config = TestConfigs.dubai()
    private val day = LocalDate.of(2026, 12, 25)
    private var now by mutableStateOf(TestConfigs.afternoon)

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
        // The middle of the screen, where the countdown and its time are (the sign beside the name and the ring are not in it).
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
        // A prayer comes in: its successor stands in the next picture.
        val maghrib = config.state(TestConfigs.afternoon).today.instant(Prayer.MAGHRIB)!!
        now = maghrib.minusSeconds(1); Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(1_500)
        now = maghrib.plusSeconds(1); Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(1_100); val next = shot()
        rule.mainClock.advanceTimeBy(900)
        assertEquals("the next prayer", 0, differ(next, shot()))
    }

    /** A prayer comes in while the page is looked at: from the first picture of it a reader (and TalkBack) finds the next prayer's words, once. */
    @Test fun theNextPrayerIsSaidAtOnce() {
        rule.mainClock.autoAdvance = false
        home(Alive().apply { on = true; openings = 1 })
        val maghrib = config.state(TestConfigs.afternoon).today.instant(Prayer.MAGHRIB)!!
        now = maghrib.minusSeconds(1); Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(1_500)
        fun spoken() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.ContentDescription)).fetchSemanticsNodes()
            .flatMap { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }.filter { "Isha" in it || "Maghrib" in it }.take(1)
        assertTrue(spoken().toString(), spoken().single().contains("Maghrib"))
        now = maghrib.plusSeconds(1); Snapshot.sendApplyNotifications()
        var waited = 0
        while (spoken().single().contains("Maghrib") && waited < 1_200) { rule.mainClock.advanceTimeBy(16); waited += 16 }
        assertTrue("$waited ms", waited <= 1_040)
        assertTrue(spoken().toString(), spoken().single().contains("Isha"))
        rule.mainClock.advanceTimeBy(1_000); val rest = shot()
        rule.mainClock.advanceTimeBy(3_000)
        assertEquals("at rest", 0, differ(rest, shot()))
    }

    /** The page turned away: the sky and the far dune stand back while the near dune goes with it; turned back, the picture is the one before. */
    @Test fun theSkyStandsBackAndComesHome() {
        rule.mainClock.autoAdvance = false
        var away by mutableStateOf(0f)
        val night = com.noor.wear.ui.WatchSky.stops(-20.0, true)
        rule.setContent { com.noor.wear.ui.SkyBackdrop(night, androidx.compose.ui.Modifier.fillMaxSize(), away = { away }) }
        rule.mainClock.advanceTimeBy(64); val home = shot(); val h = home.height
        away = 100f; Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(64); val back = shot()
        assertNotEquals("the sky", 0, differ(home, back) { _, y -> y < h * 0.66f })
        assertEquals("the near dune", 0, differ(home, back) { _, y -> y > h * 0.90f })
        away = 0f; Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(64)
        assertEquals("home again", 0, differ(home, shot()))
    }

    /** The two movements a touch causes, opening the app and turning to the day's times, are over in half a second. */
    @Test fun whatATouchCausesEndsInHalfASecond() {
        rule.mainClock.autoAdvance = false
        lateinit var entrance: androidx.compose.animation.core.Animatable<Float, *>; lateinit var light: androidx.compose.animation.core.Animatable<Float, *>
        var away by mutableStateOf(false)
        rule.setContent {
            CompositionLocalProvider(LocalAlive provides remember { Alive().apply { on = true; openings = 1 } }) {
                entrance = com.noor.wear.ui.rememberEntrance(); light = com.noor.wear.ui.rememberDayLight(away)
            }
        }
        fun millisTo(end: () -> Boolean): Int { var ms = 0; while (!end() && ms < 3_000) { rule.mainClock.advanceTimeBy(16); ms += 16 }; return ms }
        val opening = millisTo { entrance.value == 1f }
        assertEquals("the signs wait until they are turned to", 0f, light.value, 0f)
        away = true; Snapshot.sendApplyNotifications()
        val turning = millisTo { light.value == 1f }
        assertTrue("opening $opening ms", opening in 100..500)
        assertTrue("turning to the day's times $turning ms", turning in 100..500)
    }

    /** The crown let go between two counts: the bead goes back, and the picture is the one before the crown was touched. */
    @Test fun aBeadNeverStaysHalfWay() {
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAlive provides Alive().apply { on = true; openings = 1 }) {
                NoorWearTheme(config) { t -> NoorScaffold { TasbihScreen(TasbihState(count = 11, day = day, today = 11), t, TasbihControls(today = { day })) } }
            }
        }
        rule.mainClock.advanceTimeBy(800); val before = shot()
        val click = android.view.ViewConfiguration.get(rule.activity).scaledVerticalScrollFactor * 0.9f
        rule.onNode(androidx.compose.ui.test.isFocused()).performRotaryScrollInput { rotateToScrollVertically(click * 0.5f) }; Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(250); assertNotEquals("the bead goes with the crown", 0, differ(before, shot()))
        rule.mainClock.advanceTimeBy(1_500); assertEquals("the bead is back", 0, differ(before, shot()))
        // A count: over in less than half a second, and still after it.
        rule.onRoot().performTouchInput { click() }; Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeBy(1_500); val counted = shot()
        assertNotEquals(0, differ(before, counted))
        rule.mainClock.advanceTimeBy(3_000); assertEquals("at rest", 0, differ(counted, shot()))
    }
}
