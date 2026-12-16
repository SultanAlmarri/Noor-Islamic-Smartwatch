package com.noor.app.ui.today

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Dp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Polish hunt, 16 December 2026) The home countdown in Arabic-Indic digits read "− ١ ٦ : ٤ ٩": every digit stood in a
 * slot made for the widest (٣, 617 units in Plex, which has no tabular Arabic-Indic digits), and ١ and ٠ are 254.
 * Now the room is kept for the block, not for each digit: the hours and minutes stand close together at the end of a box
 * of fixed width, the seconds close after their colon at the start of theirs. Through every second and every minute the
 * block keeps its width and place (no jitter, the owner's 29 November complaint; HomeSteadyDesignTest), and the digits
 * read as numbers. Western digits are unchanged. Writes a strip of renders to build/design/countdown_ticks.png.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CountdownSpacingTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSecondsTickInPlaceAndTheMinutesStandTogether() {
        val text = mutableStateOf("")
        rule.setContent { NoorTheme(ThemeMode.DARK) { Box(Modifier.background(Color.Black)) { Countdown(text.value, 96f) } } }
        fun width(t: String): Dp {
            text.value = t; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
            return rule.onNodeWithTag("countdown").getUnclippedBoundsInRoot().let { it.right - it.left }
        }
        fun bounds(t: String) = run { text.value = t; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle(); rule.onNodeWithTag("countdown").getUnclippedBoundsInRoot() }
        val ar = "٠١٢٣٤٥٦٧٨٩"
        // Every second of a minute: the same width and the same place, Arabic-Indic and Western.
        for (digits in listOf(ar, "0123456789")) {
            val first = bounds("−${digits[1]}${digits[6]}:${digits[0]}${digits[0]}")
            for (s in 0..59) {
                val b = bounds("−${digits[1]}${digits[6]}:${digits[s / 10]}${digits[s % 10]}")
                assertEquals("$digits second $s: left", first.left.value, b.left.value, 0.5f)
                assertEquals("$digits second $s: right", first.right.value, b.right.value, 0.5f)
            }
        }
        // Every minute of an hour too (the hours and minutes change once a minute): the same width and place.
        for (digits in listOf(ar, "0123456789")) {
            val first = bounds("−${digits[3]}:${digits[0]}${digits[0]}:${digits[4]}${digits[9]}")
            for (m in 0..59) {
                val b = bounds("−${digits[3]}:${digits[m / 10]}${digits[m % 10]}:${digits[4]}${digits[9]}")
                assertEquals("$digits minute $m: left", first.left.value, b.left.value, 0.5f)
                assertEquals("$digits minute $m: right", first.right.value, b.right.value, 0.5f)
            }
        }
        // Western digits are tabular in Plex: unchanged, every number the same width.
        assertEquals(width("−11:49").value, width("−33:49").value, 0.5f)

        // The seconds stand straight after their colon, as close to it as the minutes stand before it: in slots of
        // their own ":٤١" read ":  ٤١" (٤ is 469 units in a slot of 617) and ":١٠" far more.
        val frames = ArrayList<android.graphics.Bitmap>()
        fun ink(t: String): List<IntRange> {
            text.value = t; rule.mainClock.advanceTimeBy(2_000); rule.waitForIdle()
            // (The Compose view drawn into a bitmap, then the countdown's bounds cut out: captureToImage waits for a
            // frame Robolectric does not report.)
            val n = rule.onNodeWithTag("countdown").fetchSemanticsNode().boundsInRoot
            val view = rule.activity.findViewById<android.view.ViewGroup>(android.R.id.content).getChildAt(0)
            val whole = android.graphics.Bitmap.createBitmap(view.width, view.height, android.graphics.Bitmap.Config.ARGB_8888)
            view.draw(android.graphics.Canvas(whole))
            val b = android.graphics.Bitmap.createBitmap(whole, n.left.toInt().coerceAtLeast(0), n.top.toInt().coerceAtLeast(0),
                (n.right - n.left).toInt().coerceAtMost(whole.width - n.left.toInt().coerceAtLeast(0)), (n.bottom - n.top).toInt().coerceAtMost(whole.height - n.top.toInt().coerceAtLeast(0)))
            frames += b
            val cols = (0 until b.width).map { x -> (0 until b.height).any { y -> val c = b.getPixel(x, y); android.graphics.Color.red(c) > 200 && android.graphics.Color.alpha(c) > 200 || android.graphics.Color.red(c) in 110..200 && android.graphics.Color.blue(c) > 110 } }
            val runs = ArrayList<IntRange>(); var start = -1
            cols.forEachIndexed { x, on -> if (on && start < 0) start = x; if (!on && start >= 0) { runs += start until x; start = -1 } }
            if (start >= 0) runs += start until cols.size
            return runs
        }
        for (t in listOf("−٣:٣٣:٤١", "−٣:٣٣:١٠", "−٣:١٦:٠٠", "−١:١٠:٠١", "−3:33:41")) {
            val r = ink(t)
            assertEquals("$t: one run of ink per character ($r)", t.length, r.size)
            val colon = t.lastIndexOf(':')
            val before = r[colon].first - r[colon - 1].last
            val after = r[colon + 1].first - r[colon].last
            assertTrue("$t: the seconds stand $after px after the colon, the minutes $before px before it", after <= before * 1.5f + 4)
            // And the minutes' two digits stand together, as close as the minutes stand to the colon after them; and
            // the hour as close to its colon (in slots, ":١٠" read ": ١  ٠").
            val minutes = r[colon - 1].first - r[colon - 2].last
            assertTrue("$t: the minutes' digits stand $minutes px apart, the minutes $before px before the colon", minutes <= before * 1.5f + 4)
            val hour = r[2].first - r[1].last
            assertTrue("$t: the hour stands $hour px before its colon, the minutes $before px before theirs", hour <= before * 1.5f + 4)
        }
        // A strip of one second's ticks, Arabic-Indic then Western, to look at.
        frames.clear()
        for (digits in listOf(ar, "0123456789")) for (sec in 45 downTo 38) ink("−${digits[3]}:${digits[3]}${digits[3]}:${digits[sec / 10]}${digits[sec % 10]}")
        val w = frames.maxOf { it.width }; val h = frames.sumOf { it.height }
        val strip = android.graphics.Bitmap.createBitmap(w, h, android.graphics.Bitmap.Config.ARGB_8888)
        val canvas = android.graphics.Canvas(strip); var y = 0f
        for (f in frames) { canvas.drawBitmap(f, 0f, y, null); y += f.height }
        java.io.File("build/design").mkdirs()
        java.io.FileOutputStream("build/design/countdown_ticks.png").use { strip.compress(android.graphics.Bitmap.CompressFormat.PNG, 100, it) }
    }
}
