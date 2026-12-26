package com.noor.prayer.geo

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (26 December 2026) A place's clock ([clockIn] and the few beside it) says what java.time says from the phone's own zone data, in
 * every zone there is: through 2026 to 2030 every three hours, and round each change of the clocks from 2020 to 2037 every five
 * minutes, on both sides of it and in the hour that comes twice or is skipped.
 */
class PlaceClockTest {
    private val zones = ZoneId.getAvailableZoneIds().sorted().map { ZoneId.of(it) } + ZoneOffset.UTC + ZoneOffset.ofHoursMinutes(5, 45) + ZoneOffset.ofHours(-11)
    private var asked = 0L

    private fun moment(t: Instant, z: ZoneId) {
        val was = t.atZone(z)
        assertEquals(was.toLocalDateTime(), t.clockIn(z)) { "the clock in $z at $t" }
        assertEquals(was.toLocalDate(), t.dayIn(z)) { "the day in $z at $t" }
        assertEquals(was.offset, z.offsetAt(t)) { "$z from UTC at $t" }
        assertEquals(z.rules.isDaylightSavings(t), z.onSummerTime(t)) { "summer time in $z at $t" }
        asked++
    }

    private fun hour(l: LocalDateTime, z: ZoneId) {
        assertEquals(l.atZone(z).toInstant(), l.momentIn(z)) { "$l on the clock in $z" }
        assertEquals(z.rules.getOffset(l), z.offsetAt(l)) { "$z from UTC at $l by its clock" }
        asked++
    }

    private fun day(d: LocalDate, z: ZoneId) { assertEquals(d.atStartOfDay(z).toInstant(), d.startIn(z)) { "$d begins in $z" }; asked++ }

    private fun assertEquals(a: Any?, b: Any?, what: () -> String) = assertTrue(a == b, "${if (a == b) "" else what()}: $b, java.time says $a")

    @Test fun `every zone, every three hours of five years`() {
        val from = Instant.parse("2026-01-01T00:00:00Z")
        for (z in zones) {
            for (i in 0 until 5 * 365 * 8 + 16) from.plusSeconds(i * 10_800L + i % 61).let { t -> moment(t, z); hour(t.atOffset(ZoneOffset.UTC).toLocalDateTime(), z) }
            for (d in 0 until 5 * 365 + 2) day(LocalDate.of(2026, 1, 1).plusDays(d.toLong()), z)
        }
        println("PLACE CLOCK ${zones.size} zones, $asked questions")
    }

    @Test fun `round every change of the clocks`() {
        val to = Instant.parse("2038-01-01T00:00:00Z"); var changes = 0
        for (z in zones) {
            var t = z.rules.nextTransition(Instant.parse("2020-01-01T00:00:00Z"))
            while (t != null && t.instant < to) {
                changes++
                for (s in listOf(-1L, 0L, 1L)) { moment(t.instant.plusSeconds(s), z); hour(t.dateTimeBefore.plusSeconds(s), z); hour(t.dateTimeAfter.plusSeconds(s), z) }
                for (m in -30..30) { moment(t.instant.plusSeconds(m * 300L), z); hour(t.dateTimeBefore.plusMinutes(m * 5L), z) }
                for (d in -1L..1L) day(t.dateTimeBefore.toLocalDate().plusDays(d), z)
                // The same hour some days on, into the hour that comes twice or not at all, and out of it.
                for (n in listOf(-3L, -1L, 0L, 1L, 40L)) for (m in -9..9) t.instant.minus(Duration.ofDays(n)).plusSeconds(m * 600L).let { a ->
                    assertEquals(a.atZone(z).plusDays(n).toInstant(), a.daysOn(n, z)) { "$n days on from $a in $z" }; asked++
                }
                t = z.rules.nextTransition(t.instant)
            }
        }
        assertTrue(changes > 5_000, "$changes changes of the clocks")
        println("PLACE CLOCK $changes changes, $asked questions")
    }

    @Test fun `a clock that is changed every year and one that is not`() {
        val now = Instant.parse("2026-12-26T00:00:00Z")
        for (z in zones) assertEquals(z.rules.nextTransition(now) != null && z.rules.transitionRules.isNotEmpty(), z.changesEveryYear(now)) { "changes every year: $z" }
        assertTrue(ZoneId.of("Europe/Berlin").changesEveryYear(now)); assertTrue(!ZoneId.of("Asia/Dubai").changesEveryYear(now))
        assertTrue(ZoneId.of("Europe/Berlin").onSummerTime(Instant.parse("2027-07-01T00:00:00Z")))
    }
}
