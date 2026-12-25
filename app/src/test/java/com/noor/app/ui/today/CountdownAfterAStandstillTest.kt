package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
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
import kotlin.math.abs

/**
 * (25 December 2026; one picture of a film on an emulator that had stood still) A second that comes while the last one is
 * still rolling (the phone drew nothing in between) stands at once, whole: the digit still on its way out was taken away,
 * and the countdown read "−1:52:0" until the next picture. A second that comes in its time rolls as it did.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class CountdownAfterAStandstillTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val text = mutableStateOf("\u22121:52:00")

    private fun drawn(): IntArray {
        val root = rule.activity.window.decorView; val h = 300
        val bmp = Bitmap.createBitmap(root.width, h, Bitmap.Config.ARGB_8888); root.draw(Canvas(bmp))
        return IntArray(root.width * h).also { bmp.getPixels(it, 0, root.width, 0, 0, root.width, h) }
    }
    /** How many points of the two pictures differ to the eye. */
    private fun differ(a: IntArray, b: IntArray) = a.indices.count { i -> listOf(0, 8, 16).any { abs((a[i] shr it and 255) - (b[i] shr it and 255)) > 12 } }
    /** The next second is given; what follows is seen from the next picture on. */
    private fun give(t: String) { text.value = t; rule.waitForIdle() }
    private fun settled(t: String): IntArray { give(t); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(1500); rule.waitForIdle(); return drawn() }

    @Test fun aSecondAfterAStandstillStandsWhole() {
        rule.mainClock.autoAdvance = false
        rule.setContent { NoorTheme(ThemeMode.DARK) { Box(Modifier.background(Color.Black)) { Countdown(text.value, 72f) } } }
        rule.mainClock.advanceTimeBy(1500)
        val s00 = settled("\u22121:52:00"); val s59 = settled("\u22121:51:59"); val s58 = settled("\u22121:51:58")
        assertTrue("the three are told apart: ${differ(s00, s59)}, ${differ(s59, s58)}", differ(s00, s59) > 500 && differ(s59, s58) > 200)

        // In its time: it rolls.
        settled("\u22121:52:00"); give("\u22121:51:59"); rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeBy(160)
        val half = drawn()
        assertTrue("a second in its time rolls", differ(half, s00) > 200 && differ(half, s59) > 200)

        // While the last one has not rolled, or has only begun to: whole, in the first picture and all that follow.
        val wrong = ArrayList<String>()
        for (gap in listOf(0, 1, 2, 4, 12)) {
            settled("\u22121:52:00")
            give("\u22121:51:59"); repeat(1 + gap) { rule.mainClock.advanceTimeByFrame() }
            give("\u22121:51:58")
            for (k in 1..30) { rule.mainClock.advanceTimeByFrame(); differ(drawn(), s58).let { if (it > 20) wrong += "$gap frames after the last second, picture $k: $it points" } }
        }
        assertEquals(wrong.take(6).joinToString("\n"), 0, wrong.size)

        // And the one after that, in its time, rolls again.
        rule.mainClock.advanceTimeBy(1500); give("\u22121:51:57"); rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeBy(160)
        assertTrue("then they roll again", differ(drawn(), s58) > 200)
    }
}
