package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.noor.app.NoorApplication
import com.noor.app.data.WatchNode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.WatchReport
import com.noor.prayer.alerts.AlertDevice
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

/**
 * (Night hunt, 25 December 2026) The prayers' alerts set to ring on the watch alone, and no watch that will: the watch
 * keeps its own settings with its alerts off, or no watch has Minhad at all. Both devices were silent at every prayer and
 * the page said "On your watch". It says so now, on the Adhan tab and on the page where the device is chosen.
 * One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1500dp-hdpi")
class WatchSilenceTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun aChoiceThatLeavesBothDevicesSilentIsSaid() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone(); repo.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE) } }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        val fresh = mutableIntStateOf(0)
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) { NoorBackground { key(fresh.intValue) { AdhanScreen(PaddingValues(), {}, {}, {}) } } }
            }
        }
        val vm = androidx.lifecycle.ViewModelProvider(rule.activity)[AdhanViewModel::class.java]
        fun settle() {
            for (i in 0 until 40) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun <T> set(field: String, value: T) {
            @Suppress("UNCHECKED_CAST")
            (AdhanViewModel::class.java.getDeclaredField(field).apply { isAccessible = true }.get(vm) as MutableStateFlow<T>).value = value
            settle()
        }
        fun shown(text: String) = rule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
        val wrong = mutableListOf<String>()
        fun check(what: String, right: Boolean) { if (!right) wrong += what }

        // (Android's answers as on a phone where everything is allowed: nothing of the phone's to fix.)
        fun allowAll() { settle(); Thread.sleep(500); settle(); set("_readiness", Readiness(notificationsAllowed = true, exactAlarms = true, alarmVolume = 0.7f, fullScreenAllowed = true)) }
        allowAll()
        check("the phone rings: no word of a watch", !shown("No watch with Minhad") && !shown("Will not sound"))

        // 1. No watch at all (this phone has no Wear OS services): said at the moment "Watch" is chosen, on that page.
        rule.onAllNodes(hasText("Devices and silent mode")).onFirst().performClick(); settle()
        check("said before it is chosen", !shown("No watch with Minhad"))
        rule.runOnIdle { vm.setDevice(AlertDevice.WATCH) }; settle()
        check("no watch: not said where the watch is chosen", shown("No watch with Minhad"))
        fresh.intValue++; allowAll()
        check("no watch: not said on the Adhan tab", shown("No watch with Minhad"))
        check("no watch: the card does not say that nothing will sound", shown("Will not sound"))
        // (Both: the phone rings, so nothing is silent.)
        rule.runOnIdle { vm.setDevice(AlertDevice.BOTH) }; settle()
        check("both: the phone rings", !shown("No watch with Minhad") && !shown("Will not sound"))
        rule.runOnIdle { vm.setDevice(AlertDevice.WATCH) }; settle()

        // 2. A watch in reach that keeps its own settings, with its alerts off.
        fun report(own: Boolean, armed: Int) = WatchReport(1, "1", 34, false, 0, null, false, null, 0, notificationsAllowed = true, exactAlarms = true, alertsArmed = armed, usingWatchSettings = own)
        val node = WatchNode("w", "Galaxy Watch5 Pro")
        set("_watches", listOf(WatchAlertState(node, report(own = true, armed = 0))))
        check("own settings, alerts off: not said on the Adhan tab", shown("Galaxy Watch5 Pro uses its own settings"))
        check("own settings, alerts off: the card does not say that nothing will sound", shown("Will not sound"))
        rule.onAllNodes(hasText("Devices and silent mode")).onFirst().performClick(); settle()
        check("own settings, alerts off: not said on the devices' page", shown("Galaxy Watch5 Pro uses its own settings"))
        // Its own settings with alerts on: it rings, by its own choices.
        set("_watches", listOf(WatchAlertState(node, report(own = true, armed = 5))))
        check("own settings, alerts on: it rings", !shown("uses its own settings") && shown("alerts set: 5"))
        // Following the phone: a report older than the choice is no reason to warn.
        set("_watches", listOf(WatchAlertState(node, report(own = false, armed = 0))))
        check("following the phone", !shown("uses its own settings"))
        assertEquals("", wrong.joinToString("\n"))
    }
}
