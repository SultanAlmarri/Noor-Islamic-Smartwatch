package com.noor.prayer

import com.noor.prayer.authority.Timetable
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

/**
 * 0.33: a configuration keeps the days it has worked out ([WatchConfig.day]); the watch asks for the same three days
 * once a minute. The kept days must be exactly the days worked out afresh, at every place, season, rule and change of
 * clock, and the schedule built on them exactly the same.
 */
class WatchConfigDaysTest {
    private fun config(lat: Double, lon: Double, zone: String, profile: String, rule: HighLatitudeRule = HighLatitudeRule.ANGLE_BASED,
                       offsets: Map<Prayer, Int> = emptyMap(), official: Timetable? = null) = WatchConfig(
        point = GeoPoint(lat, lon, 10.0), zoneId = zone, placeEn = "x", placeAr = null, fromGps = false, profileId = profile,
        asrSchool = null, highLatitudeRule = rule, offsets = offsets, hijriAdjust = 0, language = "", arabicDigits = false,
        use24h = false, updatedAtEpochMs = 1L, official = official,
    )

    private val places = listOf(
        config(25.2048, 55.2708, "Asia/Dubai", Profiles.DUBAI_IACAD.id, offsets = mapOf(Prayer.ISHA to 2)),
        config(51.5074, -0.1278, "Europe/London", Profiles.MWL.id),
        config(59.9139, 10.7522, "Europe/Oslo", Profiles.MWL.id, HighLatitudeRule.ONE_SEVENTH),
        config(-33.8688, 151.2093, "Australia/Sydney", Profiles.MWL.id),
        config(40.7128, -74.0060, "America/New_York", Profiles.MWL.id),
        config(25.2048, 55.2708, "Asia/Dubai", Profiles.DUBAI_IACAD.id,
            official = Timetable.parse("iacad_dubai", "2026-11-04,05:09,06:25,12:05,15:14,17:40,18:55\n2026-11-05,05:10,06:25,12:05,15:14,17:39,18:55")),
    )

    /** Through a whole year (both changes of clock where there are any), asked twice, in and out of order. */
    @Test fun keptDaysAreTheDaysWorkedOutAfresh() {
        for (c in places) {
            var d = LocalDate.of(2026, 1, 1)
            while (d.year == 2026) {
                val kept = c.day(d)
                // A copy starts with nothing kept: its day is worked out afresh.
                val fresh = c.copy().day(d)
                assertEquals(fresh, kept, "${c.zoneId} $d")
                assertSame(kept, c.day(d), "asked again: the same day")
                // Every instant the schedule reads from it.
                for (p in Prayer.entries) assertEquals(fresh.instant(p), kept.instant(p))
                d = d.plusDays(1)
            }
        }
    }

    /** The schedule the face and the home screen show, minute by minute across midnight and both changes of clock. */
    @Test fun theScheduleIsTheSame() {
        val london = places[1]
        val starts = listOf(
            ZonedDateTime.of(2026, 3, 28, 22, 0, 0, 0, ZoneId.of("Europe/London")),
            ZonedDateTime.of(2026, 10, 24, 22, 0, 0, 0, ZoneId.of("Europe/London")),
            ZonedDateTime.of(2026, 6, 20, 23, 30, 0, 0, ZoneId.of("Europe/London")),
        )
        for (start in starts) {
            var t: Instant = start.toInstant()
            val end = t.plus(Duration.ofHours(30))
            while (t.isBefore(end)) {
                val a = london.state(t)
                val b = london.copy().state(t)
                assertEquals(b, a, "$t")
                t = t.plusSeconds(60)
            }
        }
        // And the timelines of the tiles and complications.
        for (c in places) {
            val now = ZonedDateTime.of(2026, 11, 4, 3, 0, 0, 0, c.zone).toInstant()
            assertEquals(c.copy().events(now, 3), c.events(now, 3))
            assertEquals(c.copy().events(now, 3), c.events(now, 3))
        }
    }

    /** What it saves: a minute's schedule after the first is read from the kept days (measured on this computer). */
    @Test fun aMinutesScheduleIsCheap() {
        val c = places[0]
        val t0 = ZonedDateTime.of(2026, 11, 16, 0, 0, 0, 0, c.zone).toInstant()
        repeat(50) { c.copy().state(t0) } // warm up
        val minutes = 600
        // (0.35) The best of five runs of each: the two differ by a millisecond or two, and one run alone could be
        // slowed by whatever else this computer was doing (a busy build machine measured kept 7 ms, fresh 6 ms once).
        var fresh = Long.MAX_VALUE; var kept = Long.MAX_VALUE
        repeat(5) {
            var s = System.nanoTime()
            for (i in 0 until minutes) c.copy().state(t0.plusSeconds(60L * i))
            fresh = minOf(fresh, System.nanoTime() - s)
            s = System.nanoTime()
            for (i in 0 until minutes) c.state(t0.plusSeconds(60L * i))
            kept = minOf(kept, System.nanoTime() - s)
        }
        println("WatchConfigDaysTest: $minutes minutes' schedules: worked out afresh ${fresh / 1_000_000} ms, from the kept days ${kept / 1_000_000} ms")
        assertTrue(kept < fresh, "kept $kept ns, fresh $fresh ns")
    }
}
