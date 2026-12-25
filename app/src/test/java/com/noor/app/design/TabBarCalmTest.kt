package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.Routes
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
 * (The living app, A3) The pane of light goes to the tab that is chosen and stops there: it does not swing past it and back (it
 * went up to five pixels too far, and was at rest only after 400 ms), and it is there within 300 ms, also from the last tab to
 * the first. Read from the drawn bar, frame by frame.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class TabBarCalmTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun thePaneGoesThereAndStops() {
        val h = RenderHarness(rule).apply { tabRoute = Routes.SETTINGS; screen = {} }
        h.start()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        val tabs = rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes().map { it.boundsInWindow }
        assertEquals("the bar's tabs", Routes.bar.size, tabs.size)
        // A line through the pane above the signs, within the bar's own bright edge: nothing else is drawn on it.
        val dp = rule.density.density
        val y = (tabs.minOf { it.top } + 3 * dp).toInt()
        val from = (tabs.minOf { it.left } + 9 * dp).toInt(); val to = (tabs.maxOf { it.right } - 9 * dp).toInt()

        fun pane(): Pair<Int, Int> {
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            val reds = (from until to).map { android.graphics.Color.red(bmp.getPixel(it, y)) }
            val half = (reds.min() + reds.max()) / 2
            assertTrue("the pane is seen on the line", reds.max() - reds.min() > 12)
            return from + reds.indexOfFirst { it > half } to from + reds.indexOfLast { it > half }
        }

        for ((was, goes) in listOf(Routes.SETTINGS to Routes.PRAYERS, Routes.PRAYERS to Routes.QIBLA, Routes.QIBLA to Routes.ADHAN, Routes.ADHAN to Routes.SETTINGS)) {
            val start = pane()
            h.tabRoute = goes
            val way = (1..60).map { rule.mainClock.advanceTimeByFrame(); pane() }
            val rest = way.last()
            val right = rest.first > start.first
            assertTrue("$was to $goes: the pane moves", abs(rest.first - start.first) > 100)
            val past = way.maxOf { if (right) it.second - rest.second else rest.first - it.first }
            assertTrue("$was to $goes: the pane goes $past px past its place and comes back", past <= 1)
            val there = way.indexOfLast { abs(it.first - rest.first) > 1 } + 2
            assertTrue("$was to $goes: at rest only after ${there * 16} ms", there * 16 <= 300)
        }
    }
}
