package com.noor.app.ui.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) The sky at the head of an alarm's page is that of the time the page opens with, and stands still while the
 * wheels turn: not a pixel of it is drawn anew under a finger, and the wheels have every frame to themselves.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class AlarmSkyStandsStillTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    private fun time(): String? = rule.onAllNodesWithTag("alarm_time").fetchSemanticsNodes().firstOrNull()
        ?.config?.getOrElse(SemanticsProperties.Text) { emptyList() }?.joinToString(" ") { it.text }?.takeIf { x -> x.any { it.isDigit() } }

    private fun idle() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle() }

    /** The sky over the time, over its whole width. */
    private fun sky(over: Rect): IntArray {
        val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b))
        val top = (over.top - 27).toInt(); val x = (over.left - 60).toInt()
        return IntArray((v.width - 2 * x) * 24).also { b.getPixels(it, 0, v.width - 2 * x, x, top, v.width - 2 * x, 24) }
    }

    @Test fun theWheelsTurnUnderASkyThatStandsStill() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        rule.setContent {
            CompositionLocalProvider(LocalActivityResultRegistryOwner provides rule.activity) {
                NoorTheme(ThemeMode.DARK) { AlarmScreen(PaddingValues(top = 28.dp, bottom = 112.dp), 0, {}) }
            }
        }
        for (i in 0 until 500) { idle(); if (time() != null) break; Thread.sleep(10) }
        fun settle() = repeat(60) { rule.mainClock.advanceTimeBy(50); idle(); Thread.sleep(8) }
        settle()
        val place = rule.onAllNodesWithTag("alarm_time").fetchSemanticsNodes().first().boundsInRoot
        val before = time(); val opened = sky(place)
        val night = 0xFF0B1226.toInt()
        assertTrue("a sky stands there, not the plain night of the wait", opened.any { kotlin.math.abs((it and 255) - (night and 255)) > 8 })

        // A quarter of an hour before Fajr, in the night; then as long before the sunrise, in the light.
        rule.onAllNodes(hasText("Shuruq")).onFirst().performSemanticsAction(SemanticsActions.OnClick)
        settle()
        assertTrue("the wheel turned: $before, ${time()}", time() != null && time() != before)
        val now = sky(place)
        val other = opened.indices.count { i -> listOf(0, 8, 16).any { kotlin.math.abs((opened[i] shr it and 255) - (now[i] shr it and 255)) > 1 } }
        assertTrue("$other of ${opened.size} points of the sky changed as the wheel turned from $before to ${time()}", other == 0)
    }
}
