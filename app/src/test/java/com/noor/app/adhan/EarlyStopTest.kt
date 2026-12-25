package com.noor.app.adhan

import android.app.KeyguardManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AdhanService
import com.noor.alerts.AdhanService.Playing
import com.noor.prayer.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (25 December 2026) The ringing window over the lock screen opens on the colour of the moment, and the screen is composed
 * over it later (on the Android 14 emulator just restarted: the window 2.5 s after the sound, Stop at 11.7 s, a touch at 3 s
 * where Stop stands without effect). Stop is there with the window's first frame, seen and at work: a tap on it stops the
 * sound and closes the window; one in its first moments, beside it, or that slides off it does not; and once the screen's
 * own Stop has come in, it alone is there. One method (one DataStore per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class EarlyStopTest {
    @get:Rule val rule = createEmptyComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()

    private fun sounding(p: Playing?) {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<Playing?>).value = p
    }

    /** The whole window as it is now, drawn. */
    private fun picture(a: AdhanAlertActivity): Bitmap {
        val v = a.window.decorView
        return Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
    }

    /** A finger down at [x], [y] and up at [toY], as Android sends it. */
    private fun tap(a: AdhanAlertActivity, x: Float, y: Float, toY: Float = y) {
        val t = SystemClock.uptimeMillis()
        fun send(action: Int, at: Float, after: Long) = MotionEvent.obtain(t, t + after, action, x, at, 0).also { a.dispatchTouchEvent(it); it.recycle() }
        send(MotionEvent.ACTION_DOWN, y, 0)
        if (toY != y) send(MotionEvent.ACTION_MOVE, toY, 30)
        send(MotionEvent.ACTION_UP, toY, 60)
    }

    private fun stopAsked(): Boolean { var asked = false; while (true) { val i = shadowOf(app).nextStartedService ?: return asked; if (i.action == AdhanService.ACTION_STOP) asked = true } }
    private fun early(a: AdhanAlertActivity): View? = a.window.decorView.findViewWithTag("early_stop")

    @Test fun stopIsThereFromTheWindowsFirstFrame() {
        shadowOf(app.getSystemService(KeyguardManager::class.java)).setKeyguardLocked(true)
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        sounding(Playing("Time for Fajr", "5:39 AM · Dubai", System.currentTimeMillis(), prayer = Prayer.FAJR))
        rule.mainClock.autoAdvance = false
        try {
            val screen = ActivityScenario.launch(AdhanAlertActivity::class.java)
            // Before the screen is composed over the window (its clock has not moved yet).
            assertTrue("the screen's own Stop is not there yet", rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isEmpty())
            screen.onActivity { a ->
                val w = a.window.decorView.width; val h = a.window.decorView.height; val dp = a.resources.displayMetrics.density
                // Where Stop stands: 28 dp and the group's 6 over the foot, 76 dp high, 24 dp from each side.
                val x = w / 2f; val y = h - (28 + 6 + 38) * dp
                val gold = picture(a).getPixel((w * 0.2f).toInt(), y.toInt())
                assertTrue("Stop is seen: gold at its place, not ${Integer.toHexString(gold)}", Color.red(gold) > 200 && Color.green(gold) in 150..225 && Color.blue(gold) in 80..160)
                stopAsked()

                tap(a, x, y)
                assertFalse("a touch in its first moments does nothing", stopAsked() || a.isFinishing)
                SystemClock.sleep(TAP_GUARD_MS + 50)
                tap(a, x, y - 70 * dp)
                assertFalse("nor one above it", stopAsked() || a.isFinishing)
                tap(a, x, y, toY = y - 70 * dp)
                assertFalse("nor one that slides off it", stopAsked() || a.isFinishing)
                tap(a, x, y)
                assertTrue("a tap on it stops the sound", stopAsked())
                assertTrue("and closes the window at once", a.isFinishing)
            }

            // Another ring, not touched: the screen is composed, and its own Stop takes over.
            val again = ActivityScenario.launch(AdhanAlertActivity::class.java)
            again.onActivity { a -> assertTrue("there again", early(a) != null) }
            val deadline = System.currentTimeMillis() + 10_000
            var gone = false
            while (!gone && System.currentTimeMillis() < deadline) {
                rule.mainClock.advanceTimeBy(100); rule.waitForIdle(); Thread.sleep(20)
                again.onActivity { a ->
                    gone = early(a) == null
                    if (gone) assertTrue("it went only once the screen's own Stop was there", rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isNotEmpty())
                }
            }
            assertTrue("the first Stop gave way to the screen's own", gone)
            stopAsked()
            rule.onNodeWithTag("ring_stop").performClick()
            assertTrue("which stops the sound", stopAsked())

            // Nothing sounds any more when the window opens: no Stop for it.
            sounding(null)
            ActivityScenario.launch(AdhanAlertActivity::class.java).onActivity { a -> assertNull(early(a)) }
        } finally { sounding(null) }
    }
}
