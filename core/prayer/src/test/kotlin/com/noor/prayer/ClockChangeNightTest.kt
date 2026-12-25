package com.noor.prayer

import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (25 December 2026) The night the clocks change, from about 61 N up: a Fajr (or the Isha of the evening before) that comes before
 * the change was shown on the clock in force after it, an hour out ("02:58" in Tromso on 28 March 2027, an hour that
 * night does not have). [PrayerDay.instant], which the alarms and the countdown follow, was right and is not touched.
 */
class ClockChangeNightTest {
    private fun day(d: LocalDate, lat: Double, lon: Double, zone: String) = PrayerEngine.compute(d, GeoPoint(lat, lon), ZoneId.of(zone), Profiles.MWL)
    private fun wall(d: PrayerDay, p: Prayer) = d.instant(p)?.atZone(d.zone)?.toLocalTime()?.let { it.hour * 60 + it.minute }

    @Test fun tromsoAndNuuk() {
        val tromso = day(LocalDate.of(2027, 3, 28), 69.6489, 18.9551, "Europe/Oslo")
        assertEquals(1 * 60 + 58, tromso.clock[Prayer.FAJR])
        assertEquals(tromso.minutes - Prayer.FAJR, tromso.clock - Prayer.FAJR)
        val nuuk = day(LocalDate.of(2026, 3, 28), 64.1835, -51.7216, "America/Nuuk")
        assertEquals(1, nuuk.clock.getValue(Prayer.ISHA)!! % 1440) // 00:01
    }

    /** Not the far north alone: the southernmost town of the app's list it reaches from 2026 to 2030, in the year the change comes latest in March. */
    @Test fun finlandsSouthCoast() {
        val hamina = day(LocalDate.of(2030, 3, 31), 60.5697, 27.1979, "Europe/Helsinki")
        assertEquals(2 * 60 + 58, hamina.clock[Prayer.FAJR])
        assertEquals(hamina.minutes - Prayer.FAJR, hamina.clock - Prayer.FAJR)
        // The year before, the change comes on 25 March: Fajr is after it there, and nothing differs.
        val earlier = day(LocalDate.of(2029, 3, 25), 60.5697, 27.1979, "Europe/Helsinki")
        assertEquals(earlier.minutes, earlier.clock)
    }

    @Test fun everywhereElseAndEveryOtherDayAsBefore() {
        val places = listOf(Triple(69.6489, 18.9551, "Europe/Oslo"), Triple(64.1835, -51.7216, "America/Nuuk"), Triple(67.8558, 20.2253, "Europe/Stockholm"),
            Triple(51.5074, -0.1278, "Europe/London"), Triple(25.2048, 55.2708, "Asia/Dubai"), Triple(40.7128, -74.006, "America/New_York"),
            Triple(-31.5553, 159.0821, "Australia/Lord_Howe"), Triple(-33.8688, 151.2093, "Australia/Sydney"), Triple(33.5731, -7.5898, "Africa/Casablanca"))
        val moved = ArrayList<String>()
        for ((lat, lon, zone) in places) {
            var d = LocalDate.of(2024, 1, 1)
            while (d.year < 2030) {
                val x = day(d, lat, lon, zone)
                for (p in Prayer.entries) {
                    assertEquals(wall(x, p), x.clock[p]?.let { Math.floorMod(it, 1440) }, "$zone $d $p")
                    if (x.clock[p] != x.minutes[p]) moved += "$zone $d $p"
                }
                d = d.plusDays(1)
            }
        }
        // One night a year at most, and of these places the three in the north alone.
        assertTrue(moved.isNotEmpty() && moved.all { it.startsWith("Europe/Oslo") || it.startsWith("America/Nuuk") || it.startsWith("Europe/Stockholm") }, "$moved")
        assertTrue(moved.groupBy { it.substringBefore('-') }.values.all { it.size <= 1 }, "$moved")
    }
}
