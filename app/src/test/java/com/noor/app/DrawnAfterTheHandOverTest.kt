package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.ui.opening.LocalOpening
import com.noor.app.ui.opening.OpeningMode
import com.noor.app.ui.opening.OpeningState
import com.noor.app.ui.opening.OpeningVeil
import com.noor.app.ui.opening.afterHandOver
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) After a start the home screen is made with the first frame but drawn only once the launch screen is
 * handed over: drawing it for the first time, unseen behind the closed veil, took most of the 2 seconds Android gives the app
 * for the hand-over (OpeningState.drawsBehind). Where there is no launch screen it is drawn at once.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class DrawnAfterTheHandOverTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** A red page behind a veil that is there but not shown, so that what is drawn behind it can be seen. */
    private fun page(o: OpeningState) = rule.setContent {
        CompositionLocalProvider(LocalOpening provides o) {
            Box(Modifier.size(40.dp).background(Color.White)) {
                Box(Modifier.size(40.dp).afterHandOver().background(Color.Red))
            }
            Box(Modifier.size(0.dp)) { OpeningVeil(o) }
        }
    }
    /** (Drawn here and now: a picture taken by the rule would wait for frames that this test gives itself.) */
    private fun drawn(): Boolean {
        val v = rule.activity.findViewById<android.view.View>(android.R.id.content)
        val at = (20 * v.resources.displayMetrics.density).toInt()
        val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888)
        rule.runOnUiThread { v.draw(Canvas(b)) }
        return when (val c = b.getPixel(at, at)) { android.graphics.Color.RED -> true; android.graphics.Color.WHITE -> false; else -> throw AssertionError("neither the page nor what is behind it: ${Integer.toHexString(c)}") }
    }

    @Test fun onlyOnceTheLaunchScreenIsHandedOver() {
        rule.mainClock.autoAdvance = false
        val o = OpeningState(); o.cover(); o.begin(OpeningMode.FULL); page(o)
        rule.mainClock.advanceTimeByFrame()
        assertEquals("under the launch screen", false, drawn())
        o.uncover(); rule.mainClock.advanceTimeBy(200)
        assertEquals("the first frame is on the screen", false, drawn())
        o.start(); rule.mainClock.advanceTimeByFrame()
        assertEquals("handed over", true, drawn())
    }

    @Test fun anywayWhereAndroidNeverHandsItOver() {
        rule.mainClock.autoAdvance = false
        val o = OpeningState(); o.cover(); o.begin(OpeningMode.FULL); page(o)
        rule.mainClock.advanceTimeByFrame(); o.uncover(); rule.mainClock.advanceTimeBy(600)
        assertEquals("the opening has begun without it", true, drawn())
    }

    /** The time it waits for the hand-over runs from the first frame's being on the screen, and does not hang on being told so. */
    @Test fun theWaitRunsFromTheFirstFrameOnTheScreen() {
        rule.mainClock.autoAdvance = false
        val o = OpeningState(); o.cover(); o.begin(OpeningMode.FULL); page(o)
        rule.mainClock.advanceTimeByFrame(); o.uncover(shown = false); rule.mainClock.advanceTimeBy(600)
        assertEquals("that frame is still being drawn", false, drawn())
        o.firstFrameShown(); rule.mainClock.advanceTimeBy(300)
        assertEquals("on the screen for 300 ms", false, drawn())
        rule.mainClock.advanceTimeBy(300)
        assertEquals("on the screen for 600 ms", true, drawn())
    }

    @Test fun nothingHangsOnBeingTold() {
        rule.mainClock.autoAdvance = false
        val o = OpeningState(); o.cover(); o.begin(OpeningMode.FULL); page(o)
        rule.mainClock.advanceTimeByFrame(); o.uncover(shown = false); rule.mainClock.advanceTimeBy(1_600)
        assertEquals(true, drawn())
    }

    @Test fun atOnceWithoutALaunchScreen() {
        rule.mainClock.autoAdvance = false
        val o = OpeningState(); o.begin(OpeningMode.FULL, veil = false, now = true); page(o)
        rule.mainClock.advanceTimeByFrame()
        assertEquals("Minhad comes back after a long while", true, drawn())
    }

    @Test fun atOnceWithoutAnOpening() {
        rule.mainClock.autoAdvance = false
        val o = OpeningState(); o.cover(); o.begin(OpeningMode.NONE); page(o)
        rule.mainClock.advanceTimeByFrame()
        assertEquals("the activity was only rebuilt", true, drawn())
    }

    /** The launch screen stays for a page that is still being made, but never for good. */
    @Test fun aPageThatCannotComeDoesNotKeepTheApp() {
        val opening = OpeningState()
        assertEquals("nothing to wait for", false, opening.waitsForPage(5_000))
        opening.pending = 1
        for (at in longArrayOf(6_000, 9_000, 10_999)) assertEquals("at $at", true, opening.waitsForPage(at))
        assertEquals("five seconds later", false, opening.waitsForPage(11_000))
        opening.pending = 0
        assertEquals("the page is there", false, opening.waitsForPage(6_500))
    }
}
