package com.noor.app.adhan

import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AdhanService
import com.noor.alerts.AdhanService.Playing
import com.noor.prayer.Prayer
import kotlinx.coroutines.flow.MutableStateFlow
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneId

/**
 * (0.38, the owner, 15 Dec: "Why are you displaying the phone time? ... Just display the prayer time.") A prayer's
 * ringing screen up some minutes after the prayer's time says the prayer's time ("12:17 PM · Dubai"), never the phone's
 * clock: until 0.37 it gave the clock and then the prayer's time ("8:52 PM · Dhuhr 8:51 PM · Dubai").
 *
 * Here: the real screen, opened as Android opens it, for Dhuhr seven minutes ago; every text on it is read. One method
 * (one DataStore per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingShowsPrayerTimeTest {
    @get:Rule val rule = createEmptyComposeRule()

    private fun sounding(p: Playing?) {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as MutableStateFlow<Playing?>).value = p
    }

    /** "h:mm" at [ms], as the screen writes a time in the app's first settings (12 hours, Western digits). */
    private fun hm(ms: Long, zone: ZoneId): String = Instant.ofEpochMilli(ms).atZone(zone).let { "${(it.hour + 11) % 12 + 1}:${"%02d".format(it.minute)}" }

    @Test fun thePrayersScreenSaysThePrayersTimeNeverTheClock() {
        val app = RuntimeEnvironment.getApplication()
        android.provider.Settings.Global.putFloat(app.contentResolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 0f)
        val now = System.currentTimeMillis()
        // Dhuhr seven minutes ago, on the minute (as an alert's time is).
        val dhuhr = (now - 7 * 60_000L) / 60_000L * 60_000L
        sounding(Playing("Time for Dhuhr", "${hm(dhuhr, ZoneId.systemDefault())} PM · Dubai", dhuhr, prayer = Prayer.DHUHR))
        try {
            ActivityScenario.launch(AdhanAlertActivity::class.java)
            rule.mainClock.autoAdvance = false
            fun texts(): List<String> =
                rule.onAllNodes(SemanticsMatcher("any text") { n -> n.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
                    .fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
            // (Its settings and sky are read on other threads: up to ten seconds of real time for the screen to come.)
            val deadline = System.currentTimeMillis() + 10_000
            do {
                rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
                if (rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isNotEmpty() && texts().any { ':' in it }) break
                Thread.sleep(20)
            } while (System.currentTimeMillis() < deadline)
            val shown = texts()
            // The zone the screen uses: the app's place, or the phone's own when none is set; the clock is checked in both.
            val zones = listOf(ZoneId.systemDefault(), ZoneId.of("Asia/Dubai"))
            val clockNow = zones.flatMap { z -> listOf(hm(now, z), hm(System.currentTimeMillis(), z)) }.toSet()
            assertTrue("the screen came up with a time on it: $shown", rule.onAllNodesWithTag("ring_stop").fetchSemanticsNodes().isNotEmpty() && shown.any { ':' in it })
            assertTrue("the prayer's own time is on the screen: $shown", zones.any { z -> shown.any { hm(dhuhr, z) in it } })
            for (c in clockNow) assertFalse("the phone's clock ($c) is not on a prayer's screen: $shown", shown.any { t -> Regex("(?<![0-9])${Regex.escape(c)}(?![0-9])").containsMatchIn(t) })
        } finally {
            sounding(null)
        }
    }
}
