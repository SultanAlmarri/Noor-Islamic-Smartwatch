package com.noor.app.adhan

import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.dp
import com.noor.alerts.AdhanService.Playing
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId

/**
 * (0.37) The ringing screen's motion, and its still version. With the phone's animations on, the screen opens on its
 * entrance (from 0), its stars come out and twinkle and the Adhan's rings of light rise from the Earth's edge; with
 * "Remove animations" (Android's animator duration scale 0, [LocalAmbientMotion] false) it is the still picture: everything
 * in place from the first frame, nothing that moves by itself, no clock running. And the two buttons of the Adhan are
 * real buttons: Stop and "Hide and keep playing", each named, a button to a screen reader, 48 dp at the least.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class RingMotionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun movingAndStill() {
        val dubai = ZoneId.of("Asia/Dubai")
        // Isha by night: stars, and the Adhan's light.
        val isha = ringUi(Playing("Time for Isha", "7:02 PM · Dubai", 0L, prayer = Prayer.ISHA), false, dubai, RingSky.of(-24.0, true), "Makkah", adhan = true)
        var motion by mutableStateOf(false)
        var case by mutableStateOf(1)
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides motion) {
                NoorTheme(ThemeMode.DARK) {
                    if (case == 1) RingScreen(isha, RingPhase.RINGING, { "7:02" to "PM" }, {}, {}, {}, {}, progress = { 0.2f }, remaining = { "2:30" })
                }
            }
        }
        rule.waitForIdle()

        // ---- Still ("Remove animations") ----
        assertEquals("still: the entrance is over before the first frame", 1f, RingDebug.enterAtStart)
        assertTrue("still: no twinkling stars", rule.onAllNodesWithTag("ring_stars").fetchSemanticsNodes().isEmpty())
        assertTrue("still: no rings of light", rule.onAllNodesWithTag("ring_ripples").fetchSemanticsNodes().isEmpty())
        val ticks = RingDebug.ticks
        rule.mainClock.advanceTimeBy(3000); rule.waitForIdle()
        assertEquals("still: nothing moves by itself", ticks, RingDebug.ticks)

        // ---- The buttons ----
        rule.mainClock.advanceTimeBy(TAP_GUARD_MS + 100); rule.waitForIdle()
        for (tag in listOf("ring_stop", "ring_hide")) {
            val n = rule.onNodeWithTag(tag)
            assertEquals("$tag is a button", Role.Button, n.fetchSemanticsNode().config.getOrNull(SemanticsProperties.Role))
            val b = n.getUnclippedBoundsInRoot()
            assertTrue("$tag is 48 dp high at least (${b.bottom - b.top})", b.bottom - b.top >= 47.9.dp)
            assertTrue("$tag is 48 dp wide at least", b.right - b.left >= 48.dp)
        }
        rule.onNodeWithTag("ring_stop").assert(hasText("Stop"))
        rule.onNodeWithTag("ring_hide").assert(hasText("Hide and keep playing"))
        // Stop leads: the larger of the two.
        val stop = rule.onNodeWithTag("ring_stop").getUnclippedBoundsInRoot(); val hide = rule.onNodeWithTag("ring_hide").getUnclippedBoundsInRoot()
        assertTrue("Stop is the larger button", (stop.bottom - stop.top) > (hide.bottom - hide.top) && (stop.right - stop.left) > (hide.right - hide.left))

        // ---- Moving ----
        motion = true; case = 2; rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        RingDebug.enterAtStart = -1f
        case = 1; rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
        assertEquals("moving: the screen opens on its entrance", 0f, RingDebug.enterAtStart)
        assertTrue("moving: the stars twinkle", rule.onAllNodesWithTag("ring_stars").fetchSemanticsNodes().isNotEmpty())
        assertTrue("moving: the Adhan's rings of light", rule.onAllNodesWithTag("ring_ripples").fetchSemanticsNodes().size == 3)
        val before = RingDebug.ticks
        rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
        assertTrue("moving: the picture is alive", RingDebug.ticks > before)
    }
}
