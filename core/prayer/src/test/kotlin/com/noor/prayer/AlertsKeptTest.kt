package com.noor.prayer

import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** (26 December 2026) What was on while every alert was off ([AlertSettings.kept]): how it is stored, and that no reader sounds by it. */
class AlertsKeptTest {
    private val four = setOf(Prayer.FAJR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
    private val off = AlertSettings(enabled = false, device = AlertDevice.BOTH).withEach { p, a -> a.copy(enabled = p in four) }

    @Test fun writtenOnlyWhenThereIsSomethingToKeepAndReadBack() {
        assertFalse("kept" in off.encode(), "nothing new for everyone else")
        val one = off.onlyOne(Prayer.ASR)
        assertEquals(four, one.kept); assertEquals(one, AlertSettings.decode(one.encode()))
        assertEquals("kept=FAJR,ASR,MAGHRIB,ISHA", one.encode().split(';').single { it.startsWith("kept") })
        assertEquals(setOf(Prayer.ISHA), AlertSettings.decode(one.encode().replace(Regex("kept=[^;]*"), "kept=,x,ISHA")).kept, "damaged: what can be read")
    }

    /** The field taken out is what an older version, or a watch, reads: the prayers' own switches say off. */
    @Test fun anOlderVersionAndTheWatchSoundNothingUnasked() {
        for (p in Prayer.entries) {
            val text = off.onlyOne(p).encode()
            for (read in listOf(AlertSettings.decode(text), AlertSettings.decode(text.split(';').filterNot { it.startsWith("kept") }.joinToString(";"))))
                for (d in listOf(AlertDevice.PHONE, AlertDevice.WATCH)) assertEquals(listOf(p), Prayer.entries.filter { read.alertsOn(it, d) }, "$p on $d")
        }
    }

    @Test fun switchedOffAgainAllIsAsItWas() {
        for (p in Prayer.entries) {
            val one = off.onlyOne(p)
            // (Its sound turned to a notification meanwhile: that is kept, it was asked for.)
            val changed = one.changed(p, one.alert(p).copy(mode = AlertMode.NOTIFICATION))
            assertEquals(one.kept, changed.kept)
            val back = changed.changed(p, changed.alert(p).copy(enabled = false))
            assertFalse(back.enabled); assertTrue(back.kept.isEmpty())
            assertEquals(four, Prayer.entries.filter { back.alert(it).enabled }.toSet())
            assertEquals(AlertMode.NOTIFICATION, back.alert(p).mode)
        }
    }

    @Test fun choosingPrayerByPrayerForgetsIt() {
        val two = off.onlyOne(Prayer.ASR).bellNext(Prayer.ISHA)
        assertEquals(listOf(Prayer.ASR, Prayer.ISHA), Prayer.entries.filter { two.alertsOn(it, AlertDevice.PHONE) })
        assertTrue(two.kept.isEmpty())
        // Alerts that were never all off keep nothing: the last one switched off leaves the master switch alone, as before.
        val on = AlertSettings(enabled = true).withEach { p, a -> a.copy(enabled = p == Prayer.ISHA) }
        val none = on.changed(Prayer.ISHA, on.alert(Prayer.ISHA).copy(enabled = false))
        assertTrue(none.enabled); assertEquals(0, Prayer.entries.count { none.alert(it).enabled })
    }
}
