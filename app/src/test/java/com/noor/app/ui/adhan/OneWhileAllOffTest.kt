package com.noor.app.ui.adhan

import com.noor.app.NoorApplication
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config

/**
 * (26 December 2026) With every alert off, one touch of a prayer's bell or switch turned that prayer on and set the others to off: which
 * of them had been on was lost, by one touch and without a word. Now that prayer switched off again leaves everything as it
 * was, and the master switch brings it back. One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneWhileAllOffTest {
    @Test fun oneTouchWhileAllIsOffLosesNothing() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication; val repo = app.container.settings
        val vm = AdhanViewModel(app)
        fun now(): AlertSettings = runBlocking { repo.current() }.alerts
        fun save(a: AlertSettings) = runBlocking { repo.updateAlerts { a } }
        fun does(what: () -> Unit): AlertSettings {
            val before = now(); what()
            for (i in 0 until 200) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); if (now() != before) break; Thread.sleep(10) }
            return now()
        }
        fun on(a: AlertSettings) = Prayer.entries.filter { a.alert(it).enabled }
        fun sounds(a: AlertSettings) = if (a.enabled) on(a) else emptyList()

        // Fajr, Asr (a notification), Maghrib and Isha chosen; Dhuhr and Shuruq not; then everything off.
        val chosen = now().copy(enabled = true).withEach { p, a -> a.copy(enabled = p != Prayer.DHUHR && p != Prayer.SHURUQ) }
            .let { it.with(Prayer.ASR, it.alert(Prayer.ASR).copy(mode = AlertMode.NOTIFICATION)) }
        save(chosen)
        val off = does { vm.setEnabled(false) }
        assertEquals(emptyList<Prayer>(), sounds(off))

        // On the Adhan page: Asr's switch, by mistake. Asr alone, as it was set; switched off again: as before.
        val asr = does { vm.enableOnly(Prayer.ASR) }
        assertEquals(listOf(Prayer.ASR), sounds(asr)); assertEquals(AlertMode.NOTIFICATION, asr.alert(Prayer.ASR).mode)
        val back = does { vm.setPrayer(Prayer.ASR) { it.copy(enabled = false) } }
        assertEquals("nothing sounds", emptyList<Prayer>(), sounds(back))
        assertEquals("the master switch brings back what was chosen", on(chosen), sounds(does { vm.setEnabled(true) }))

        // On Today: Maghrib's bell; and the master switch off and on in between keeps to that one prayer: nobody else is woken.
        does { vm.setEnabled(false) }
        val bell = does { save(now().bellNext(Prayer.MAGHRIB)) }
        assertEquals(listOf(Prayer.MAGHRIB), sounds(bell))
        does { vm.setEnabled(false) }
        assertEquals("off and on again is as before", listOf(Prayer.MAGHRIB), sounds(does { vm.setEnabled(true) }))
        assertEquals(emptyList<Prayer>(), sounds(does { vm.setPrayer(Prayer.MAGHRIB) { it.copy(enabled = false) } }))
        assertEquals(on(chosen), sounds(does { vm.setEnabled(true) }))
    }
}
