package com.noor.app.adhan

import android.graphics.Insets
import android.view.View
import android.view.ViewGroup
import android.view.WindowInsets
import androidx.activity.ComponentActivity
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.test.onNodeWithTag
import com.noor.alerts.AdhanService.Playing
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.ZoneId

/**
 * (26 December 2026) Android hides the navigation bar over the lock screen and shows it once the lock screen has gone, a
 * moment after the ringing window's first frame: Stop, there from that frame, then jumped up by the bar's 48 dp (a film of a
 * real Asr on the Android 14 emulator with its three buttons), and a finger aimed at its middle missed it. Stop stands where
 * it will stand from the first frame on: the window's first one ([EarlyStop]), and the screen's own with its words. One method.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xhdpi")
class StopStandsStillTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    /** The bars as Android tells them (px): the status bar, and a navigation bar of 48 dp, [shown] or hidden, its room known. */
    private fun bars(shown: Boolean): WindowInsets {
        val nav = Insets.of(0, 0, 0, 96); val top = Insets.of(0, 48, 0, 0)
        return WindowInsets.Builder()
            .setInsets(WindowInsets.Type.statusBars(), top).setInsetsIgnoringVisibility(WindowInsets.Type.statusBars(), top).setVisible(WindowInsets.Type.statusBars(), true)
            .setInsets(WindowInsets.Type.navigationBars(), if (shown) nav else Insets.NONE).setInsetsIgnoringVisibility(WindowInsets.Type.navigationBars(), nav)
            .setVisible(WindowInsets.Type.navigationBars(), shown).build()
    }

    @Test fun whetherTheNavigationBarIsThereYetOrNot() {
        val first = EarlyStop(rule.activity) {}
        fun firstAt(shown: Boolean): Pair<Int, Int> {
            first.dispatchApplyWindowInsets(bars(shown))
            first.measure(View.MeasureSpec.makeMeasureSpec(720, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(1600, View.MeasureSpec.EXACTLY))
            first.layout(0, 0, 720, 1600)
            return first.getChildAt(0).let { it.top to it.bottom }
        }
        assertEquals("the window's first Stop: over the lock screen, and once the bar has come", firstAt(true), firstAt(false))

        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(ThemeMode.DARK) {
                    val ui = ringUi(Playing("Wake", "Fajr 5:12 AM · Dubai", 0L, 2, "Snooze 10 min", loop = true, snoozeMinutes = 10), false, ZoneId.of("Asia/Dubai"), RingSky.of(-23.5, false))
                    RingScreen(ui, RingPhase.RINGING, { "5:12" to "AM" }, {}, {}, {}, {})
                }
            }
        }
        rule.waitForIdle()
        fun at(): String = listOf("ring_stop", "ring_words").joinToString { t -> rule.onNodeWithTag(t).fetchSemanticsNode().boundsInRoot.let { "$t ${it.top.toInt()} to ${it.bottom.toInt()}" } }
        val without = at()
        val page = (rule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0) as ViewGroup).getChildAt(0)
        fun at(shown: Boolean): String { rule.runOnUiThread { page.dispatchApplyWindowInsets(bars(shown)) }; rule.waitForIdle(); return at() }
        val there = at(true)
        assertNotEquals("(the bars given here reach the screen)", without, there)
        assertEquals("the screen's own, once the bar has come and while it is hidden", there, at(false))
    }
}
