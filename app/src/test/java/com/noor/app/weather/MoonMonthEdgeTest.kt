package com.noor.app.weather

import com.noor.app.ui.weather.MoonMonth
import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.YearMonth
import java.time.ZoneOffset

/**
 * (Night hunt, 25 December 2026) The Moon's calendar looked for the principal phases from an hour before the month: one that
 * fell in that hour (the last hour of the month before) was marked on this month's day of the same number, so a full Moon
 * of 31 March at 11:20 PM was also marked on 31 April's place or on 31 May. Every mark of five years of months, in
 * every whole-hour zone, is the day its phase falls on. Plain JUnit.
 */
class MoonMonthEdgeTest {
    @Test fun aPhaseIsMarkedOnlyOnItsOwnDay() {
        val wrong = mutableListOf<String>()
        var month = YearMonth.of(2026, 1)
        val end = YearMonth.of(2031, 1)
        // Every principal phase of the years, once.
        val from = month.atDay(1).atStartOfDay(ZoneOffset.UTC).toEpochSecond() - 40 * 86_400.0
        val to = end.atDay(1).atStartOfDay(ZoneOffset.UTC).toEpochSecond() + 86_400.0
        val phases = (0..3).associateWith { k -> buildList { var t = Moon.nextPhase(from, k); while (t < to) { add(t.toLong()); t = Moon.nextPhase(t + 86_400.0, k) } } }
        while (month < end) {
            for (off in -11..12) {
                val zone = ZoneOffset.ofHours(off)
                // Only months with a phase within two hours of their start can go wrong: the rest are the same sum.
                val start = month.atDay(1).atStartOfDay(zone).toEpochSecond()
                if (phases.values.none { l -> l.any { it in start - 7200..start + 7200 } }) continue
                val marked = MoonMonth.of(month, zone, GeoPoint(25.2, 55.3)).principal
                val real = phases.flatMap { (k, l) -> l.map { Instant.ofEpochSecond(it).atZone(zone).toLocalDate() to k } }
                    .filter { YearMonth.from(it.first) == month }.associate { it.first.dayOfMonth to it.second }
                if (marked != real) wrong += "$month UTC$off marked $marked, really $real"
            }
            month = month.plusMonths(1)
        }
        assertEquals("months marked wrongly:\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
