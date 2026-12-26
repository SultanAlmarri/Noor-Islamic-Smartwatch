package com.noor.app.ui.adhan

import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** (10 December 2026) The empty Alarms tab's suggestions reach the editor through negative ids, and only those. */
class AlarmPresetsTest {
    @Test fun eachSuggestionComesBackFromItsId() {
        AlarmPresets.ALL.forEachIndexed { i, p -> assertEquals(p, AlarmPresets.of(AlarmPresets.idOf(i))) }
        assertEquals(Prayer.FAJR, AlarmPresets.of(-1)!!.prayer)
        assertEquals(30, AlarmPresets.of(-1)!!.minutes)
    }

    @Test fun savedAlarmsAndANewOneAreNotSuggestions() {
        assertNull(AlarmPresets.of(0))
        assertNull(AlarmPresets.of(3))
        assertNull(AlarmPresets.of(-(AlarmPresets.ALL.size + 1)))
    }

    /** (26 December 2026) "Reminder before" on a prayer's own page: a new alarm for that prayer, a notification only. */
    @Test fun everyPrayerHasItsReminder() {
        for (p in Prayer.entries) assertEquals(PrayerAlarm(PrayerAlarm.MAX, p, 15, after = false, sound = AlarmSound.NOTIFICATION), AlarmPresets.of(AlarmPresets.reminder(p)))
        assertNull(AlarmPresets.of(AlarmPresets.reminder(Prayer.ISHA) - 1))
    }
}
