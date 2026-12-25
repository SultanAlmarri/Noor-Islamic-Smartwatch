package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.Medallion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.alerts.Bell
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) How the head card's bell changes ([rememberLivingBell]): the slash draws itself from its upper end to
 * its lower one within 300 ms and goes back the same way; a touch in the middle turns it round where it is; it stands
 * finished as the page opens, and at once with Android's "Remove animations". At rest it is the plain sign, dot for dot.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class LivingBellTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var bell by mutableStateOf(Bell.SOUND)
    private var motion by mutableStateOf(true)
    private var shown by mutableStateOf(true)
    private val side = 112

    /** The living bell on its seal (0), and the four plain signs beside it. */
    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalAmbientMotion provides motion) {
            NoorTheme(com.noor.app.data.ThemeMode.DARK) { if (shown) Row {
                Medallion(rememberLivingBell(bell))
                Bell.entries.forEach { Medallion(rememberVectorPainter(bellSign(it))) }
            } }
        }
    }
    private fun seals(): List<IntArray> {
        val v = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        return (0..Bell.entries.size).map { i -> IntArray(side * side).also { b.getPixels(it, 0, side, i * side, 0, side, side) } }
    }
    private fun living() = seals()[0]
    private fun plain(b: Bell) = seals()[1 + b.ordinal]
    /** How many dots differ, in the upper left half and in the lower right one. */
    private fun differ(a: IntArray, b: IntArray): Pair<Int, Int> {
        var up = 0; var low = 0
        for (i in a.indices) if (a[i] != b[i]) { if (i % side + i / side < side) up++ else low++ }
        return up to low
    }

    @Test fun atRestItIsThePlainSign() {
        for (b in Bell.entries) { bell = b; if (b == Bell.SOUND) show(); rule.waitForIdle(); assertArrayEquals("$b", plain(b), living()) }
    }

    @Test fun theSlashDrawsItselfAndGoesBack() {
        show(); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        for ((from, to) in listOf(Bell.SOUND to Bell.OFF, Bell.OFF to Bell.SOUND, Bell.SOUND to Bell.SILENT)) {
            bell = to
            val steps = (1..20).map { rule.mainClock.advanceTimeBy(16); living() }
            val old = plain(from); val new = plain(to)
            assertFalse("$from to $to: it is there at once", steps[0].contentEquals(new))
            assertTrue("$from to $to: it takes longer than 300 ms", steps[18].contentEquals(new))
            assertTrue("$from to $to: ${steps.map { differ(it, new) }.distinct().size} pictures on the way", steps.map { differ(it, new) }.distinct().size >= 6)
            // (It travels: to a struck bell the upper half is done first, back from one the lower half.)
            val half = steps.first { s -> differ(s, old).let { it.first + it.second } > 0 && differ(s, new).let { (up, low) -> if (to != Bell.SOUND) up * 5 < low else low * 5 < up } }
            assertFalse(half.contentEquals(new))
        }
    }

    @Test fun turnedRoundInTheMiddleItGoesBackFromThere() {
        show(); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        bell = Bell.OFF
        repeat(7) { rule.mainClock.advanceTimeBy(16) }
        val middle = living(); val on = plain(Bell.SOUND); val off = plain(Bell.OFF)
        assertFalse(middle.contentEquals(on)); assertFalse(middle.contentEquals(off))
        bell = Bell.SOUND
        val back = (1..20).map { rule.mainClock.advanceTimeBy(16); differ(living(), on).let { it.first + it.second } }
        val start = differ(middle, on).let { it.first + it.second }
        assertTrue("no jump: $start, then $back", back[0] in 1..(start * 3 / 2))
        assertTrue("$back", back.last() == 0)
    }

    @Test fun aStruckBellThatStaysStruckFillsIn() {
        bell = Bell.OFF; show(); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        bell = Bell.SILENT
        repeat(6) { rule.mainClock.advanceTimeBy(16) }
        val middle = living()
        assertFalse(middle.contentEquals(plain(Bell.OFF))); assertFalse(middle.contentEquals(plain(Bell.SILENT)))
        repeat(16) { rule.mainClock.advanceTimeBy(16) }
        assertArrayEquals(plain(Bell.SILENT), living())
    }

    @Test fun finishedAsThePageOpensAndWithoutAnimations() {
        bell = Bell.OFF; shown = false; show(); rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        shown = true; repeat(2) { rule.mainClock.advanceTimeByFrame() }
        assertArrayEquals("as the page opens", plain(Bell.OFF), living())
        motion = false; repeat(2) { rule.mainClock.advanceTimeByFrame() }
        bell = Bell.SOUND; repeat(2) { rule.mainClock.advanceTimeByFrame() }
        assertArrayEquals("without animations", plain(Bell.SOUND), living())
    }
}
