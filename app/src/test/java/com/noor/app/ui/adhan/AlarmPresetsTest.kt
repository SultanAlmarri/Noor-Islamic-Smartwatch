package com.noor.app.ui.adhan

import com.noor.prayer.Prayer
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
}
