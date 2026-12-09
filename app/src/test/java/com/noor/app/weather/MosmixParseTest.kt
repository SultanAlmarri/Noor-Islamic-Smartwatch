package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * (0.36, fog) Reading DWD's MOSMIX files: two real single-station KMZ files, fetched 9 December 2026 12:10 UTC from
 * opendata.dwd.de with Minhad's User-Agent (MOSMIX_L_LATEST_<id>.kmz, issued 09:00 UTC): Dubai airport (41194, the
 * Gulf: no thunderstorm element missing, the last step's values "-") and Leipzig/Schkeuditz (10469: a real fog chance
 * that evening, and no thunderstorm probability offered at all). Plain JVM: no Android needed.
 */
class MosmixParseTest {
    private fun kmz(name: String) = javaClass.getResourceAsStream("/weather/fog/$name")!!.use { Mosmix.parseKmz(it) }
    private val dubai = kmz("MOSMIX_L_2026120909_41194.kmz")
    private val leipzig = kmz("MOSMIX_L_2026120909_10469.kmz")

    @Test fun readsTheStationAndItsSteps() {
        assertEquals("41194", dubai.station)
        assertEquals("DUBAI", dubai.name)
        assertEquals(25.25, dubai.latitude, 1e-9)
        assertEquals(55.33, dubai.longitude, 1e-9)
        assertEquals(Instant.parse("2026-12-09T09:00:00Z").epochSecond, dubai.issued)
        assertEquals(247, dubai.size)
        assertEquals(Instant.parse("2026-12-09T10:00:00Z").epochSecond, dubai.time[0])
        assertEquals(Instant.parse("2026-12-19T16:00:00Z").epochSecond, dubai.time[246])
        // Hourly steps throughout.
        for (i in 1 until dubai.size) assertEquals(3600L, dubai.time[i] - dubai.time[i - 1])
    }

    @Test fun readsTheValuesInTheirUnits() {
        assertEquals(9800f, dubai.visibility[0], 1e-3f)
        assertEquals(1.0f, dubai.tempError[0], 1e-6f)
        assertEquals(303.55f - 273.15f, dubai.temperature[0], 1e-3f)
        assertEquals(288.45f - 273.15f, dubai.dewPoint[0], 1e-3f)
        assertEquals(0f, dubai.fog[0], 0f)
        // The file's "-" (no value) is NaN.
        assertTrue(dubai.visibility[246].isNaN())
        assertTrue(dubai.fog[246].isNaN())
        // The least visibility of the ten days, and the most fog: 2 % at 03 UTC on the 17th.
        assertEquals(4000f, dubai.visibility.filter { !it.isNaN() }.min(), 0f)
        assertEquals(2f, dubai.fog.filter { !it.isNaN() }.max(), 0f)
        assertEquals(Instant.parse("2026-12-17T03:00:00Z").epochSecond, dubai.time[185])
        assertEquals(2f, dubai.fog[185], 0f)
    }

    @Test fun leipzigHasFogChanceAndNoThunderElement() {
        assertEquals("LEIPZIG/SCHKEUDITZ", leipzig.name)
        assertEquals(22f, leipzig.fog[8], 0f)
        assertEquals(Instant.parse("2026-12-09T18:00:00Z").epochSecond, leipzig.time[8])
        assertEquals(12f, leipzig.lowVisibility.max(), 0f)
        assertFalse(leipzig.offers(leipzig.thunder))
        assertTrue(dubai.offers(dubai.thunder))
    }

    @Test fun stepsCoverTheHourBeforeThem() {
        // 17:30 UTC is in the hour that ends with the 18:00 step.
        assertEquals(8, leipzig.stepOf(Instant.parse("2026-12-09T17:30:00Z").epochSecond))
        assertEquals(8, leipzig.stepOf(Instant.parse("2026-12-09T18:00:00Z").epochSecond))
        assertEquals(-1, leipzig.stepOf(Instant.parse("2026-12-09T08:00:00Z").epochSecond))
        assertEquals(0, leipzig.firstFrom(0L))
    }
}
