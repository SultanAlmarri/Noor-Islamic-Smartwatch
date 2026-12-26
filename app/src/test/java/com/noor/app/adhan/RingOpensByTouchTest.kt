package com.noor.app.adhan

import android.content.Intent
import android.view.View
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AdhanService
import com.noor.alerts.AdhanService.Playing
import com.noor.app.MainActivity
import com.noor.app.widget.Widgets
import com.noor.prayer.Prayer
import com.noor.testing.steadyEmptyComposeRule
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
 * (26 December 2026) A touch on the notice of an Adhan or an alarm that is sounding opens the ringing screen (`NoticeOpensTheAppTest`). On a
 * phone in use, with no picture of its scene ready: it is there at once, as over the lock screen, with a Stop in its first frame, and does not
 * wait out of sight for its scene (up to five seconds), as it may where Android opens it by itself. Back leaves the sound on. Where the sound
 * ended under the finger, what its notice opens once it is over opens: Today, an alarm's the app as it was left. One method (one DataStore per
 * process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingOpensByTouchTest {
    @get:Rule val rule = steadyEmptyComposeRule()
    private val app get() = RuntimeEnvironment.getApplication()

    private fun sounding(p: Playing?) {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<Playing?>).value = p
    }
    private fun opened(touched: Boolean, alarm: Boolean = false) = ActivityScenario.launch<AdhanAlertActivity>(Intent(app, AdhanAlertActivity::class.java)
        .apply { if (touched) { putExtra("com.noor.alerts.TOUCHED", true); putExtra("com.noor.alerts.ALARM", alarm) } })
    private fun stop(a: AdhanAlertActivity): View? = a.window.decorView.findViewWithTag("early_stop")
    private fun stopAsked(): Boolean { var asked = false; while (true) { val i = shadowOf(app).nextStartedService ?: return asked; if (i.action == AdhanService.ACTION_STOP) asked = true } }

    @Test fun atOnceWithStopAndTheAppOnceItIsOver() {
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        rule.mainClock.autoAdvance = false
        try {
            for (p in listOf(Playing("Time for Dhuhr", "12:18 PM \u00b7 Dubai", System.currentTimeMillis(), prayer = Prayer.DHUHR),
                Playing("25 minutes before Fajr", "Fajr 5:12 AM \u00b7 Dubai", System.currentTimeMillis(), 2, "Snooze 10 min", loop = true, snoozeMinutes = 10))) {
                sounding(p)
                opened(touched = false).onActivity { a -> assertEquals("${p.title}, opened by Android: out of sight until its scene is whole", 0f, a.window.attributes.alpha, 0f) }
                opened(touched = true).onActivity { a ->
                    assertEquals("${p.title}, touched: in sight at once", 1f, a.window.attributes.alpha, 0f)
                    assertTrue("${p.title}, touched: Stop is there", stop(a) != null)
                    stopAsked()
                    a.onBackPressedDispatcher.onBackPressed()
                    assertTrue("${p.title}: Back leaves the screen", a.isFinishing)
                    assertFalse("${p.title}: and the sound goes on", stopAsked())
                }
            }
            // The sound ended under the finger.
            sounding(null)
            for ((alarm, page) in listOf(false to "HOME", true to null)) {
                while (shadowOf(app).nextStartedActivity != null) Unit
                val gone = opened(touched = true, alarm = alarm)
                assertEquals("nothing is left of the ringing screen", androidx.lifecycle.Lifecycle.State.DESTROYED, gone.state)
                val i = generateSequence { shadowOf(app).nextStartedActivity }.lastOrNull { it.component?.className == MainActivity::class.java.name }
                assertTrue("alarm $alarm: the app opens", i != null)
                assertEquals("alarm $alarm: the page", page, i!!.getStringExtra(Widgets.EXTRA_OPEN))
                val back = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP
                assertEquals("alarm $alarm: the home screen that is there", back, i.flags and back)
            }
            // Opened by Android with nothing sounding: as it was, no page of the app comes.
            opened(touched = false).onActivity { a -> assertNull(stop(a)) }
            assertNull(shadowOf(app).nextStartedActivity?.takeIf { it.component?.className == MainActivity::class.java.name })
        } finally { sounding(null) }
    }
}
