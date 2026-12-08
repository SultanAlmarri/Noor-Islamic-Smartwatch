package com.noor.app.adhan

import android.view.KeyEvent
import android.view.animation.AnimationUtils
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AdhanService
import com.noor.alerts.AdhanService.Playing
import com.noor.app.R
import com.noor.prayer.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.ExternalResource
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.35, the owner: "if I turn off my alarm, I should be able to use my phone's screen immediately. I would hate to have
 * a delay just for animation to play.") The real ringing activity over what the service says is sounding: a tap on
 * Stop stops the sound and asks for the window to close in that same tap, before another frame; a volume key does the
 * same for the Adhan, and snoozes an alarm that has Snooze (the screen then says until when for a moment and goes by
 * itself, and the key is taken: the volume does not change); the window's exit is 250 ms at most and nothing in the screen waits for it. One method (one
 * DataStore per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingLeavesAtOnceTest {
    private val adhan = Playing("Time for Asr", "3:14 PM · Dubai", System.currentTimeMillis(), prayer = Prayer.ASR)
    private val alarm = Playing("25 minutes before Fajr", "Fajr 5:12 AM · Dubai", System.currentTimeMillis(), 2, "Snooze 10 min", loop = true, snoozeMinutes = 10)

    private fun sounding(p: Playing?) {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<Playing?>).value = p
    }

    /** What sounds is told before the screen is opened (the rule opens it). */
    @get:Rule(order = 0) val nowSounding = object : ExternalResource() {
        override fun before() {
            sounding(adhan)
            // (The screen's own clocks run for ever while it is in sight: this test drives time itself, below.)
            android.provider.Settings.Global.putFloat(RuntimeEnvironment.getApplication().contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        }
        override fun after() = sounding(null)
    }
    @get:Rule(order = 1) val rule = createAndroidComposeRule<AdhanAlertActivity>()

    @Test fun stopLeavesAtOnce() {
        val app = RuntimeEnvironment.getApplication()
        // (Its clock ticks every second for ever: time is the test's.)
        rule.mainClock.autoAdvance = false
        repeat(10) { rule.mainClock.advanceTimeBy(100) }
        assertTrue("the screen is up", rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isNotEmpty())
        rule.mainClock.advanceTimeBy(TAP_GUARD_MS + 100)
        while (shadowOf(app).nextStartedService != null) Unit
        assertFalse(rule.activity.isFinishing)
        rule.onNodeWithTag("ring_stop").performClick()
        // In the tap itself: no frame has been let pass.
        assertTrue("the window is asked to close in the tap itself", rule.activity.isFinishing)
        assertEquals("and the sound to stop", AdhanService.ACTION_STOP, shadowOf(app).nextStartedService?.action)
        // The window's own exit, the only motion after Stop: short.
        val exit = AnimationUtils.loadAnimation(app, R.anim.ring_leave)
        assertTrue("the exit is ${exit.duration} ms", exit.duration in 1..250)

        // A volume key, the Adhan ringing: it stops and the window closes in the key's own handling, and the key is taken.
        val adhanScreen = ActivityScenario.launch(AdhanAlertActivity::class.java)
        adhanScreen.onActivity { a ->
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            while (shadowOf(app).nextStartedService != null) Unit
            assertTrue("the key is the screen's", a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_DOWN)))
            assertTrue("a volume key closes the screen at once", a.isFinishing)
            assertEquals(AdhanService.ACTION_STOP, shadowOf(app).nextStartedService?.action)
            assertTrue("its release is taken too", a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_VOLUME_DOWN)))
        }

        // An alarm with Snooze: a volume key snoozes it (the screen stays, to say until when, without holding the phone).
        sounding(alarm)
        val alarmScreen = ActivityScenario.launch(AdhanAlertActivity::class.java)
        alarmScreen.onActivity { a ->
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            while (shadowOf(app).nextStartedService != null) Unit
            assertTrue(a.dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_VOLUME_UP)))
            assertEquals("a volume key snoozes an alarm that has Snooze", AdhanService.ACTION_SNOOZE, shadowOf(app).nextStartedService?.action)
            assertFalse("and does not stop it", a.isFinishing)
            // (0.35 review) The service snoozes it (the sound stops): the screen says until when for a moment, and goes.
            sounding(null)
            org.robolectric.shadows.ShadowLooper.idleMainLooper(1, java.util.concurrent.TimeUnit.SECONDS)
            assertFalse("\"Snoozed until\" is said for a moment", a.isFinishing)
            // (Its wait may be kept by the looper's clock or by the real one: both are let run, five seconds at most.)
            val give = System.currentTimeMillis() + 5_000
            while (!a.isFinishing && System.currentTimeMillis() < give) {
                org.robolectric.shadows.ShadowLooper.idleMainLooper(100, java.util.concurrent.TimeUnit.MILLISECONDS); Thread.sleep(20)
            }
            assertTrue("then the screen goes by itself: nothing is left for a second tap", a.isFinishing)
        }
    }
}
