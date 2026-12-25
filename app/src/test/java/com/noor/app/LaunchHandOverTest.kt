package com.noor.app

import android.app.Activity
import android.content.Context
import android.view.FrameMetrics
import android.view.View
import android.view.ViewGroup
import android.view.Window
import android.widget.FrameLayout
import com.noor.app.ui.opening.LaunchHandOver
import com.noor.app.ui.opening.OpeningState
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (25 December 2026) The launch screen handed over about as Android's 2 seconds run out: the app's first frame with the
 * launch screen's copy in it fell into Android's own launch animation and stopped it, and the app stood up to 20 dp too low
 * until it was closed ([LaunchHandOver]). That frame waits until the animation is over; no other frame waits.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LaunchHandOverTest {
    private var now = 10_000L
    private val activity: Activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val decor = FrameLayout(activity)
    private val handOver = LaunchHandOver(decor, activity.window) { now }

    private fun copy(): View {
        val builder = Class.forName("android.window.SplashScreenView\$Builder")
        return builder.getMethod("build").invoke(builder.getConstructor(Context::class.java).newInstance(activity)) as View
    }

    /** Whether a frame is drawn [ms] after the first one began (Android's own question before each: is it to wait?). */
    private fun drawnAt(ms: Long): Boolean { now = 10_000L + ms; return !decor.viewTreeObserver.dispatchOnPreDraw() }

    @Test fun aHandOverInTimeIsDrawnAtOnce() {
        handOver.firstFrame(); (decor as ViewGroup).addView(copy())
        for (ms in longArrayOf(30, 300, 1000, 1700)) assertEquals("at $ms ms", true, drawnAt(ms))
    }

    @Test fun aLateOneWaitsForAndroidsAnimation() {
        handOver.firstFrame(); decor.addView(copy())
        for (ms in longArrayOf(1800, 2000, 2100, 2350, 2700)) assertEquals("at $ms ms", false, drawnAt(ms))
        for (ms in longArrayOf(2800, 3500)) assertEquals("at $ms ms", true, drawnAt(ms))
    }

    @Test fun framesWithoutTheCopyNeverWait() {
        handOver.firstFrame()
        for (ms in longArrayOf(30, 1800, 2100, 2700, 3500)) assertEquals("at $ms ms", true, drawnAt(ms))
    }

    @Test fun aLongFirstFrameIsCountedToItsEnd() {
        assertEquals(0L, LaunchHandOver.held(now = 1_700, began = 0, done = 1_500))
        assertEquals(2_300L, LaunchHandOver.held(now = 2_000, began = 0, done = 1_500))
        assertEquals(1L, LaunchHandOver.held(now = 4_299, began = 0, done = 1_500))
        assertEquals(0L, LaunchHandOver.held(now = 4_300, began = 0, done = 1_500))
    }

    /** (Measured: a first frame begun at 0 was drawn at 1.0 s and the main thread was free again only at 2.2 s.) */
    @Test fun androidCountsFromWhereTheFirstFrameWasDrawn() {
        assertEquals("in time, though 2.5 s after it began", 0L, LaunchHandOver.held(now = 2_500, began = 0, done = 2_200, drawn = 1_000))
        assertEquals(1_000L, LaunchHandOver.held(now = 2_800, began = 0, done = 2_200, drawn = 1_000))
        assertEquals(0L, LaunchHandOver.held(now = 3_800, began = 0, done = 2_200, drawn = 1_000))
    }

    /** What Android's account of that frame says is what counts. */
    @Test fun theFirstFramesOwnAccountIsHeard() {
        handOver.firstFrame(); decor.addView(copy())
        assertEquals("not told yet: from where it began", false, drawnAt(1_800))
        val told = LaunchHandOver::class.java.getDeclaredField("metrics").apply { isAccessible = true }.get(handOver) as Window.OnFrameMetricsAvailableListener
        // (The whole time is the sum of its parts here: it cannot be set itself.)
        val metrics = org.robolectric.shadows.FrameMetricsBuilder()
            .setMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP, 9_990 * 1_000_000L).setMetric(FrameMetrics.UNKNOWN_DELAY_DURATION, 1_010 * 1_000_000L).build()
        told.onFrameMetricsAvailable(activity.window, metrics, 0)
        for (ms in longArrayOf(1_800, 2_700)) assertEquals("drawn at 1000 ms, at $ms ms", true, drawnAt(ms))
        for (ms in longArrayOf(2_800, 3_700)) assertEquals("drawn at 1000 ms, at $ms ms", false, drawnAt(ms))
        assertEquals(true, drawnAt(3_800))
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

    /** Android 12 hides nothing in the app's own frame, and before it the launch screen is the library's. */
    @Test @Config(sdk = [31]) fun olderAndroidsNeverWait() {
        handOver.firstFrame(); decor.addView(copy())
        assertEquals(0L, handOver.toWait())
        for (ms in longArrayOf(300, 2100)) assertEquals("at $ms ms", true, drawnAt(ms))
    }
}
