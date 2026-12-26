package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onLast
import com.noor.app.NoorApplication
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * (26 December 2026) What Android allows is known a moment after the page opened for the first time: the card "what needs
 * fixing" then pushed everything under it down at one stroke. It opens there and the page gives way, within 450 ms; it closes
 * so; it stands there from the first frame where it is known; and with "Remove animations" nothing slides.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1200dp-hdpi")
class FixCardComesCalmlyTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private var fresh by mutableIntStateOf(0)
    private var alarms by mutableStateOf(false)
    private var motion by mutableStateOf(true)

    @Test fun thePageGivesWayToTheCard() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone()
            repo.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE).withAlarm(PrayerAlarm(0, Prayer.FAJR, 25, false, label = "Wake")) }
        }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        val vm = AdhanViewModel(app)
        @Suppress("UNCHECKED_CAST")
        val ready = AdhanViewModel::class.java.getDeclaredField("_readiness").apply { isAccessible = true }.get(vm) as MutableStateFlow<Readiness>
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides motion, LocalActivityResultRegistryOwner provides rule.activity) {
                NoorTheme(ThemeMode.DARK) { key(fresh) { AdhanScreen(PaddingValues(), {}, {}, {}, only = if (alarms) 1 else 0, vm = vm) } }
            }
        }
        val fine = Readiness(); val refused = Readiness(notificationsAllowed = false)
        fun idle() { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle() }
        /** (The model asks Android itself as the page opens: its answer is waited for, then the test's own stands.) */
        fun rest(r: Readiness?) { rule.mainClock.autoAdvance = true; repeat(40) { if (r != null) ready.value = r; idle(); Thread.sleep(10) }; rule.mainClock.advanceTimeBy(1500); idle(); rule.mainClock.autoAdvance = false }
        // (The last of them, the row in the list: between Fajr and Dhuhr the card at the top names Dhuhr too, "Next: Dhuhr 12:22 PM", until it
        // says that nothing will sound. The first one was then once the card's line and once the row, 215 dp apart.)
        fun top(what: String) = rule.onAllNodes(hasText(what, substring = true), useUnmergedTree = true).onLast().getUnclippedBoundsInRoot().top.value

        val wrong = mutableListOf<String>()
        for (page in listOf(false, true)) {
            rule.runOnUiThread { alarms = page; fresh++ } // (which of the two it shows, a page asks as it opens)
            val name = if (page) "alarms" else "Adhan"; val mark = if (page) "Wake" else "Dhuhr"
            /** The mark's place in every frame after Android's answer turned to [to]. */
            fun frames(to: Readiness): List<Float> {
                val from = top(mark)
                rule.runOnUiThread { ready.value = to }
                return listOf(from) + (1..40).map { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeBy(16, ignoreFrameDuration = true); top(mark) }
            }
            rule.runOnUiThread { motion = true }; rest(fine)
            for ((what, to) in listOf("comes" to refused, "goes" to fine)) {
                val at = frames(to); val way = abs(at.last() - at.first())
                println("the card on the $name page $what: ${at.joinToString(" ") { "%.0f".format(it) }}")
                if (way < 40f) wrong += "$name: the card that $what moves nothing: $at"
                val step = at.zipWithNext { a, b -> abs(b - a) }.max()
                if (step > way * 0.35f) wrong += "$name: as the card $what the page jumps ${step.toInt()} of ${way.toInt()} dp in one frame"
                val end = at.indexOfFirst { abs(it - at.last()) < 0.5f } * 16
                if (end > 450) wrong += "$name: the card $what for $end ms"
            }
            rule.runOnUiThread { motion = false }; rest(fine)
            val still = frames(refused)
            if (still.drop(3).any { abs(it - still.last()) > 0.5f }) wrong += "$name: slides with \"Remove animations\": $still"
            // (Known as the page opens: there from the first frame. Known is here what this Android itself answers, that the
            // notifications are refused: the model asks again as the page opens.)
            rule.runOnUiThread { motion = true }; rest(fine); val without = top(mark)
            rule.runOnUiThread { fresh++ }; rest(null)
            val rests = top(mark)
            if (abs(rests - without) < 40f) wrong += "$name: no card by this Android's own answer: $without, $rests"
            rule.runOnUiThread { fresh++ }; Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame()
            val opened = (1..30).map { top(mark).also { rule.mainClock.advanceTimeByFrame() } }
            if (opened.any { abs(it - rests) > 0.5f }) wrong += "$name: known already, it still slides as the page opens: $opened, at rest $rests"
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
