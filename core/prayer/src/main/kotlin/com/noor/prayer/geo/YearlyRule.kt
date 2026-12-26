package com.noor.prayer.geo

import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/**
 * A summer time that comes back every year, as POSIX writes it and IANA's compiled files end with it: "EET-2EEST,M4.5.5/0,M10.5.4/24",
 * two hours ahead of UTC, a third from the last Friday of April at 0:00 to the last Thursday of October at 24:00, each by the
 * clock before the change. (The hours may be before the day or after it: Greenland's -1, Gaza's 50.)
 */
internal class YearlyRule private constructor(standardSeconds: Int, summerSeconds: Int, private val begins: Day, private val ends: Day) {
    val standard: ZoneOffset = ZoneOffset.ofTotalSeconds(standardSeconds)
    private val summer: ZoneOffset = ZoneOffset.ofTotalSeconds(summerSeconds)

    /** The [week]th [day] of [month] (5: the last), [seconds] after its 0:00. */
    private class Day(val month: Int, val week: Int, val day: DayOfWeek, val seconds: Int) {
        fun at(year: Int, before: ZoneOffset): Instant {
            val first = LocalDate.of(year, month, 1)
            val d = if (week == 5) first.with(TemporalAdjusters.lastInMonth(day)) else first.with(TemporalAdjusters.dayOfWeekInMonth(week, day))
            return Instant.ofEpochSecond(d.toEpochDay() * 86400 + seconds - before.totalSeconds)
        }
    }

    /** The two changes of [year], the earlier first, and what the clock is ahead of UTC from each. */
    fun changes(year: Int): List<Pair<Instant, ZoneOffset>> =
        listOf(begins.at(year, standard) to summer, ends.at(year, summer) to standard).sortedBy { it.first }

    companion object {
        private const val NAME = "(?:[A-Za-z]{3,}|<[^>]+>)"
        private val RULE = Regex("$NAME([-+]?[0-9:]+)$NAME([-+]?[0-9:]+)?,M([0-9]+)\\.([0-9])\\.([0-9])(?:/([-+]?[0-9:]+))?,M([0-9]+)\\.([0-9])\\.([0-9])(?:/([-+]?[0-9:]+))?")

        fun read(rule: String): YearlyRule {
            val g = requireNotNull(RULE.matchEntire(rule)) { rule }.groupValues
            val standard = -seconds(g[1])
            fun day(i: Int) = Day(g[i].toInt(), g[i + 1].toInt(), if (g[i + 2] == "0") DayOfWeek.SUNDAY else DayOfWeek.of(g[i + 2].toInt()), if (g[i + 3].isEmpty()) 7200 else seconds(g[i + 3]))
            return YearlyRule(standard, if (g[2].isEmpty()) standard + 3600 else -seconds(g[2]), day(3), day(7))
        }
        private fun seconds(s: String): Int {
            val p = s.trimStart('+', '-').split(':').map { it.toInt() }
            return (if (s.startsWith("-")) -1 else 1) * (p[0] * 3600 + p.getOrElse(1) { 0 } * 60 + p.getOrElse(2) { 0 })
        }
    }
}
