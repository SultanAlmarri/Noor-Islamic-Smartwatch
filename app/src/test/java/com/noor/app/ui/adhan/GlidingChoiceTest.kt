package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * (25 December 2026) A choice of several ([Segmented], [SmallSegmented]): its gold pane glides to what was chosen. Measured
 * from the picture, frame by frame: it sets off at the next frame, is there within 300 ms, never swings past its place,
 * turns round where it is, is right in Arabic, and simply stands there with "Remove animations", as the page opens and when
 * the page is laid out anew.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h200dp-xhdpi")
class GlidingChoiceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var chosen by mutableStateOf("a")
    private var arabic by mutableStateOf(false)
    private var motion by mutableStateOf(true)
    private var wide by mutableIntStateOf(300)
    private val wrong = mutableListOf<String>()

    /** From where to where the gold reaches at [y] dp (px); null: there is none. */
    private fun gold(y: Int): Pair<Int, Int>? {
        val v = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        val xs = (0 until b.width).filter { x -> b.getPixel(x, y * 2).let { android.graphics.Color.alpha(it) > 200 && android.graphics.Color.red(it) - android.graphics.Color.blue(it) > 60 } }
        return if (xs.isEmpty()) null else xs.first() to xs.last()
    }
    private fun change(f: () -> Unit) = rule.runOnUiThread { f(); Snapshot.sendApplyNotifications() }
    private fun frames(n: Int, y: Int) = (1..n).map { rule.mainClock.advanceTimeBy(16); gold(y) }
    private fun near(a: Pair<Int, Int>?, b: Pair<Int, Int>?) = a != null && b != null && abs(a.first - b.first) <= 1 && abs(a.second - b.second) <= 1

    @Test fun thePaneGlidesToTheChosenOne() {
        val of = listOf("a" to "Whole", "b" to "Short", "c" to "None")
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides motion, LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) { Column(Modifier.width(wide.dp)) {
                    Box(Modifier.height(60.dp)) { Segmented(of, chosen, {}) }
                    Box(Modifier.height(60.dp)) { SmallSegmented(of, chosen, {}) }
                } }
            }
        }
        // (A line of the picture above the words: the pane alone, without its rounded corners.)
        for ((what, y) in listOf("Segmented" to 9, "SmallSegmented" to 68)) for (ar in listOf(false, true)) {
            val name = "$what${if (ar) ", Arabic" else ""}"
            fun still(c: String): Pair<Int, Int>? { change { motion = false; chosen = c }; repeat(4) { rule.mainClock.advanceTimeBy(16) }; return gold(y).also { change { motion = true }; repeat(4) { rule.mainClock.advanceTimeBy(16) } } }
            change { arabic = ar; wide = 300 }; repeat(40) { rule.mainClock.advanceTimeBy(16) }
            val a = still("a"); val c = still("c"); still("a")
            if (a == null || c == null || (a.first < c.first) == ar) { wrong += "$name: the pane at the first $a, at the last $c"; continue }

            change { chosen = "c" }
            val way = frames(30, y)
            val to = if (ar) -1 else 1
            val there = way.indexOfFirst { near(it, c) }
            if (way.any { it == null }) wrong += "$name: the pane is gone on the way: $way"
            else {
                val left = way.map { it!!.first }
                if (there < 0 || there > 18) wrong += "$name: there after ${if (there < 0) "more than 480" else "${(there + 1) * 16}"} ms"
                if (there in 0..3) wrong += "$name: it does not glide"
                if (left.any { (it - c.first) * to > 1 }) wrong += "$name: swings past its place by ${left.maxOf { (it - c.first) * to } / 2f} dp"
                if (left.zipWithNext().any { (p, q) -> (q - p) * to < -1 }) wrong += "$name: goes back on the way: $left"
            }
            // Turned round on the way: from where it is.
            still("a"); change { chosen = "c" }
            val half = frames(6, y).last()
            change { chosen = "a" }
            val back = frames(24, y)
            if (half != null && back[0] != null && abs(back[0]!!.first - half.first) > abs(c.first - a.first) / 3) wrong += "$name: jumps as it turns round: $half, then ${back[0]}"
            if (!near(back[19], a)) wrong += "$name: not back after 320 ms: ${back[19]}"
            // Without animations, and when the page is laid out anew, it is in its place.
            change { motion = false; chosen = "c" }
            if (!near(frames(2, y).last(), c)) wrong += "$name: glides with \"Remove animations\""
            change { motion = true }; frames(2, y)
            if (what == "Segmented") {
                change { wide = 200 }
                val narrow = frames(2, y).last(); val later = frames(40, y).last()
                if (!near(narrow, later)) wrong += "$name: glides as the page is laid out anew: $narrow, then $later"
            }
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
