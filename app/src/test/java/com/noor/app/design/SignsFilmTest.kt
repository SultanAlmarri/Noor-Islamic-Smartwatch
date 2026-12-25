package com.noor.app.design

import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import com.noor.app.NoorApplication
import com.noor.app.Routes
import com.noor.app.ui.components.alive.DayLight
import com.noor.app.ui.adhan.AdhanScreen
import com.noor.prayer.Prayer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (A2, A3) The light through the six signs as Adhan is opened, and each tab chosen once: every frame, to be looked at (build/design/film_*). */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SignsFilmTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun film() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.updateAlerts { it.copy(enabled = true) } }
        val h = RenderHarness(rule).apply { ambient = true; tabRoute = Routes.bar.first() }
        val turn = mutableIntStateOf(0)
        h.screen = { pad -> key(turn.intValue) { if (turn.intValue > 0) AdhanScreen(pad, {}, {}, {}) } }
        h.start()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
        // Each tab chosen once, 24 frames of it.
        for (look in 0..2) {
            com.noor.app.TabLight.look = look
            repeat(3) { rule.mainClock.advanceTimeByFrame() }
            for (r in Routes.bar.drop(1) + Routes.bar.first()) {
                h.tabRoute = r
                repeat(26) { h.frame("film_tabs${look}_${Routes.bar.indexOf(r)}_%02d".format(it)) }
            }
        }
        // Adhan opened: the frames from the first one on which its list stands.
        turn.intValue++
        var waited = 0
        while (rule.onAllNodesWithText("Fajr").fetchSemanticsNodes().isEmpty() && waited++ < 400) {
            Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame(); Thread.sleep(8)
        }
        repeat(42) { h.frame("film_adhan_%02d".format(it)) }
        rule.mainClock.autoAdvance = true
    }

    /** The day in order, within half a second, and nothing of it before and after. */
    @Test fun theLightGoesFromFajrToIsha() {
        assertTrue(DayLight.MS in 450..500)
        for (i in Prayer.entries.indices) { assertEquals(0f, DayLight.of(i, 0f), 0f); assertEquals(0f, DayLight.of(i, 1f), 0f) }
        val brightest = Prayer.entries.indices.map { i -> (0..480).maxBy { DayLight.of(i, it / 480f) } }
        assertEquals("one after the other", brightest.sorted().distinct(), brightest)
    }
}
