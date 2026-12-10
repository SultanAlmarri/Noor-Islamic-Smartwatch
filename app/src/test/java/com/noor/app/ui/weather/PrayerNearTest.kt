package com.noor.app.ui.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.Instant

/** (10 December 2026) "Warmest around <prayer>" only where a prayer is near the warmest hour. */
class PrayerNearTest {
    private val day = Instant.parse("2026-12-10T00:00:00Z").epochSecond   // midnight in UTC; offsets below in hours
    private fun at(h: Double) = Instant.ofEpochSecond(day + (h * 3600).toLong())
    private val prayers = listOf("Fajr" to at(1.5), "Dhuhr" to at(8.25), "Asr" to at(11.2), "Maghrib" to at(13.55), "Isha" to at(14.9))

    @Test fun aPrayerNearTheMomentIsNamed() {
        assertEquals("Dhuhr", prayerNear(prayers, at(8.0).epochSecond)?.first)
        assertEquals("Asr", prayerNear(prayers, at(12.2).epochSecond)?.first)   // an hour after Asr
    }

    @Test fun noPrayerIsNamedForAMomentFarFromThem() {
        // The emulator's case: the high at midnight local (20:00 UTC the day before), Fajr hours later.
        assertNull(prayerNear(prayers, at(-4.0).epochSecond))
        assertNull(prayerNear(prayers, at(5.0).epochSecond))   // mid-morning, 3 h from Fajr and from Dhuhr
        assertNull(prayerNear(emptyList<Pair<String, Instant>>(), at(8.0).epochSecond))
    }
}
