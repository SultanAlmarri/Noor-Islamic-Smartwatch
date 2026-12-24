package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.NoorApplication
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.PrayerAlarm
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

/**
 * (Night hunt, 25 December 2026) What TalkBack says at each switch of the Adhan tab, the alarms' list and an alarm's page:
 * the six prayers' switches, an alarm's and those of its Sound, Vibration and Snooze stood beside their row, not in it, and
 * had no name ("On, switch"): nobody who cannot see the row could tell which prayer they were turning off.
 * One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h2600dp-hdpi")
class SwitchNamesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var page by mutableStateOf<(@Composable () -> Unit)?>(null)

    @Test fun everySwitchSaysWhatItTurns() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone()
            repo.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE)
                .withAlarm(PrayerAlarm(0, Prayer.FAJR, 25, false, label = "Wake")).withAlarm(PrayerAlarm(0, Prayer.DHUHR, 30, true, enabled = false)) }
        }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) { NoorTheme(com.noor.app.data.ThemeMode.DARK) { NoorBackground { key(page) { page?.invoke() } } } }
        }
        fun settle() {
            for (i in 0 until 40) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun open(p: @Composable () -> Unit) { page = p; settle(); Thread.sleep(300); settle() }
        /** What TalkBack reads as a node's name: its description, or else the text merged into it. */
        fun name(n: SemanticsNode): String = n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString(" ")?.takeIf { it.isNotBlank() }
            ?: n.config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }.orEmpty()
        fun switches(): List<SemanticsNode> = rule.onAllNodes(isToggleable()).fetchSemanticsNodes()
        val wrong = mutableListOf<String>()
        fun check(what: String, right: Boolean) { if (!right) wrong += what }

        open { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0) }
        val tab = switches().map(::name)
        check("the Adhan tab: ${tab.count { it.isBlank() }} of ${tab.size} switches without a name", tab.size >= 7 && tab.none { it.isBlank() })
        for (p in listOf("Fajr", "Shuruq", "Asr", "Maghrib", "Isha")) check("no switch is named $p: $tab", tab.any { it == p })
        // (And it does what it says: Asr's switch, touched as TalkBack touches it, turns Asr off, and Asr alone.)
        switches().firstOrNull { name(it) == "Asr" }?.let { asr ->
            rule.runOnIdle { asr.config[SemanticsActions.OnClick].action!!.invoke() }; settle()
            val a = runBlocking { repo.current().alerts }
            check("Asr's switch turned off ${Prayer.entries.filter { !a.alert(it).enabled }}", !a.alert(Prayer.ASR).enabled && a.alert(Prayer.FAJR).enabled && a.alert(Prayer.MAGHRIB).enabled)
        }

        open { AdhanScreen(PaddingValues(), {}, {}, {}, only = 1) }
        val alarms = switches().map(::name)
        check("the alarms: ${alarms.count { it.isBlank() }} of ${alarms.size} switches without a name", alarms.size >= 2 && alarms.none { it.isBlank() })
        check("the alarm Wake: $alarms", alarms.any { "Wake" in it && "25 min before Fajr" in it })
        check("the alarm without a name: $alarms", alarms.any { "30 min after" in it })

        val fajr = runBlocking { repo.current().alerts.alarms.first { it.label == "Wake" }.id }
        open { AlarmScreen(PaddingValues(), fajr, {}) }
        val editor = switches().map(::name)
        check("an alarm's page: ${editor.count { it.isBlank() }} of ${editor.size} switches without a name", editor.isNotEmpty() && editor.none { it.isBlank() })
        assertEquals("", wrong.joinToString("\n"))
    }
}
