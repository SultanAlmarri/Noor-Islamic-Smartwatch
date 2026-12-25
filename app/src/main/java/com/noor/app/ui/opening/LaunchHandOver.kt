package com.noor.app.ui.opening

import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.FrameMetrics
import android.view.ViewGroup
import android.view.ViewTreeObserver
import android.view.Window
import androidx.core.view.children

/**
 * (25 December 2026) The launch screen's hand-over, when it comes late. Android waits [ANDROID_WAITS_MS] from the app's first
 * frame for the app to take the launch screen over, then plays its own launch animation: the app's window starts 20 dp
 * lower and slides up, moved step by step along with the frames of Android's launch window. From Android 13 the first
 * frame the app draws with the launch screen's copy in it hides that window (ActivityThread,
 * syncTransferSplashscreenViewTransaction): drawn in the middle of the animation it stops the steps, and the app stays
 * where the last one put it, a black band over it, until it is closed.
 *
 * So a frame with the copy in it is not drawn while that animation may be running: it waits until the animation is over
 * ([held]). The app's own first frame, the same dusk and mark, is what the animation uncovers meanwhile. A hand-over in
 * time, as nearly every one is, meets nothing here.
 */
internal class LaunchHandOver(private val decor: ViewGroup, private val window: Window? = null, private val clock: () -> Long = SystemClock::uptimeMillis) : ViewTreeObserver.OnPreDrawListener {
    /** The first real frame: when its drawing began, and when the main thread was done with it. */
    private var began = 0L
    private var done = 0L
    /** When it was drawn whole, by Android's own account of it: from here Android counts. 0 until told. */
    private var drawn = 0L
    private var metrics: Window.OnFrameMetricsAvailableListener? = null

    /** The first real frame has been drawn. */
    val running: Boolean get() = began != 0L

    /** To be called as the app's first real frame is let onto the screen. */
    fun firstFrame() {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || began != 0L) return
        began = clock(); done = began
        decor.handler?.postAtFrontOfQueue { done = clock() }
        decor.viewTreeObserver.addOnPreDrawListener(this)
        val told = Window.OnFrameMetricsAvailableListener { _, m, _ ->
            if (drawn == 0L) drawn = (m.getMetric(FrameMetrics.INTENDED_VSYNC_TIMESTAMP) + m.getMetric(FrameMetrics.TOTAL_DURATION)) / 1_000_000L
            com.noor.app.ThrowStart.say("told: drawn at ${drawn} by metrics, now ${SystemClock.uptimeMillis()}"); forgetMetrics()
        }
        // (Asynchronous: heard before the next frame's work, which would otherwise come first.)
        window?.addOnFrameMetricsAvailableListener(told, Handler.createAsync(Looper.getMainLooper()))
        metrics = told
    }

    private fun forgetMetrics() { metrics?.let { runCatching { window?.removeOnFrameMetricsAvailableListener(it) } }; metrics = null }

    /** How long the hand-over has still to wait: 0 when it may go on. */
    fun toWait(): Long = if (began == 0L || com.noor.app.ThrowStart.nohold) 0L else held(clock(), began, done, drawn)

    /** The launch screen has been taken away: from here on every frame is drawn. */
    fun over() { decor.viewTreeObserver.removeOnPreDrawListener(this); forgetMetrics() }

    override fun onPreDraw(): Boolean {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU || clock() >= (if (drawn > 0L) drawn else done) + ANDROID_WAITS_MS + AFTER_MS) { over(); return true }
        return toWait() == 0L || decor.children.none { it is android.window.SplashScreenView }
    }

    companion object {
        /** Android's own limit: ActivityRecord.TRANSFER_SPLASH_SCREEN_TIMEOUT, the same from Android 12 to 16. */
        const val ANDROID_WAITS_MS = 2000L
        /** A frame drawn this shortly before the limit may be told to Android only after it (the word goes out a frame later). */
        const val BEFORE_MS = 250L
        /** Android's animation: 83 ms and 266 ms long (SystemUI's starting_window_app_reveal_*), begun a moment after the limit. */
        const val AFTER_MS = 800L

        /**
         * The wait in ms at [now], until Android's animation is over. Android counts from the moment the first frame was
         * [drawn]; as long as that is not known (0), from somewhere between when it [began] and when it was [done].
         */
        fun held(now: Long, began: Long, done: Long, drawn: Long = 0L): Long {
            val earliest = if (drawn > 0L) drawn else began
            val latest = if (drawn > 0L) drawn else done
            return if (now < earliest + ANDROID_WAITS_MS - BEFORE_MS) 0L else maxOf(0L, latest + ANDROID_WAITS_MS + AFTER_MS - now)
        }
    }
}
