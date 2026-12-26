package com.noor.app.adhan

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onAllNodesWithText
import com.noor.alerts.AlertScheduler
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.text.Langs
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration
import java.time.ZoneId

/**
 * (26 December 2026) The first alarm of all opened on a bare sky, its scene a second or more later: only an Adhan's screen was laid
 * out ahead ([RingLayoutProbe]), and where an alarm's stands was known once one had been on the screen. An alarm's is laid out ahead
 * too, with the words, the place and the Snooze it will ring with. One method.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class AlarmLaidOutAheadTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private fun until(seconds: Int, done: () -> Boolean) { repeat(seconds * 20) { if (done()) return; shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); Thread.sleep(25) } }

    @Test fun withTheWordsItWillRingWith() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setRealWeather(false) }
        until(20) { AlertScheduler.lockedConfig(app) != null }
        val config = AlertScheduler.lockedConfig(app)
        assertNotNull("(the settings reached the alerts)", config)

        val at = System.currentTimeMillis() + 10 * 60_000L
        var tried = false
        app.container.scope.launch(Dispatchers.Main) { runCatching { RingLayoutProbe.measure(app, app, "ALARM", AppSettings(), at) }; tried = true }
        until(20) { tried }
        val why = RingLayoutProbe.lastWhy
        assertFalse("the first alarm's screen is laid out ahead; it says: $why", why.startsWith("only a") || why == "the alarm's words are not known" || why == "not tried" || why == "no ringing window measured yet")

        // What is laid out: that alarm's own screen.
        val says = AlertScheduler.alarmAhead(app, config!!, at)!!
        val holder = RingLayoutProbe.Holder()
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                ProbeScreen(null, at, ZoneId.of("Asia/Dubai"), config.place(Langs.EN), AppSettings().numerals, AppSettings().timeFormat,
                    RingPicture.Shape(null, null, named = false, words = false), RingPicture.Bars(1080, 2400, 420, 0, 136, 0, 126), holder, says)
            }
        }
        rule.waitForIdle()
        for (words in listOf(says.title, says.snoozeLabel!!)) assertEquals("\"$words\" stands on it", 1, rule.onAllNodesWithText(words).fetchSemanticsNodes().size)
        val laid = holder.read()
        assertTrue("its land and its words have their places (${laid.horizon}, ${laid.foot})", laid.horizon in 0.3f..0.95f && laid.foot in 0.05f..0.6f)
    }
}
