package com.noor.prayer.authority

import com.noor.prayer.CalculationProfile
import com.noor.prayer.Prayer
import com.noor.prayer.PrayerDay
import com.noor.prayer.UserAdjustments
import java.time.LocalDate
import java.time.ZoneId

/**
 * An authority's own published times (minutes after local midnight for Fajr, Shuruq, Dhuhr, Asr, Maghrib, Isha),
 * used as published for the dates it covers.
 * Text format (UTF-8): `date,fajr,shuruq,dhuhr,asr,maghrib,isha` per line, 24-hour `HH:MM`; `#` lines are comments.
 */
class Timetable(val id: String, private val days: Map<LocalDate, IntArray>) {
    val first: LocalDate? = days.keys.minOrNull()
    val last: LocalDate? = days.keys.maxOrNull()
    val size: Int get() = days.size

    operator fun contains(date: LocalDate) = date in days

    fun minutes(date: LocalDate): IntArray? = days[date]

    /**
     * 0.22: equal when they hold the same times (the arrays compared by content). Until then a timetable was equal only
     * to itself, so a [com.noor.prayer.WatchConfig] carrying one never equalled the same settings worked out again: the
     * phone re-sent the watch its settings, re-armed its alerts and redrew its notification and widgets at every change
     * of any setting, and the watch took every arrival as new and redrew all its tiles and complications.
     */
    override fun equals(other: Any?): Boolean = other is Timetable && other.id == id && other.days.size == days.size &&
        days.all { (d, m) -> other.days[d]?.contentEquals(m) == true }

    override fun hashCode(): Int = 31 * id.hashCode() + days.entries.sumOf { (d, m) -> d.hashCode() xor m.contentHashCode() }

    /** The published day as a [PrayerDay], with the user's personal minute offsets on top. */
    fun day(date: LocalDate, zone: ZoneId, profileId: String, user: UserAdjustments = UserAdjustments()): PrayerDay? {
        val m = days[date] ?: return null
        val minutes = LinkedHashMap<Prayer, Int?>()
        val seconds = LinkedHashMap<Prayer, Double>()
        Prayer.entries.forEachIndexed { i, p ->
            minutes[p] = m[i] + (user.minuteOffsets[p] ?: 0)
            seconds[p] = m[i] * 60.0
        }
        return PrayerDay(date, zone, profileId, seconds, minutes)
    }

    /**
     * 0.35 (bug hunt): the published day for a user who may have chosen another Asr school than the authority's. A table
     * is published for its method's school ([profile]'s, Standard for every table Minhad carries); until 0.34 a chosen
     * Hanafi Asr was ignored on every day a table covered (Dubai, Singapore): the times showed "Hanafi" beside the
     * table's Standard Asr, about an hour early, and the tile, complications and alerts followed it. Where the user's
     * school differs ([asrCalculated]), Asr is the engine's for that school on that day ([calculated], the same day
     * worked out by the engine with the same method and the user's choices); the other five times stay the table's.
     */
    fun day(date: LocalDate, zone: ZoneId, profile: CalculationProfile, user: UserAdjustments, calculated: () -> PrayerDay): PrayerDay? {
        val published = day(date, zone, profile.id, user) ?: return null
        if (!asrCalculated(profile, user)) return published
        val engine = calculated()
        // (The engine gives Asr wherever there is a table: these are tropical and subtropical places.)
        val asr = engine.minutes[Prayer.ASR] ?: return published
        return published.copy(
            seconds = published.seconds + (Prayer.ASR to engine.seconds.getValue(Prayer.ASR)),
            minutes = LinkedHashMap(published.minutes).apply { put(Prayer.ASR, asr) },
        )
    }

    /**
     * 0.35: a copy whose Asr is [asr]'s minute for each day where it gives one and it stays between that day's Dhuhr and
     * Maghrib (the weeks the phone sends the watch, so that a watch app from before 0.35, which does not apply the user's
     * Asr school to a table, shows the same Asr as the phone).
     */
    fun withAsr(asr: (LocalDate) -> Int?): Timetable = Timetable(id, days.mapValues { (d, m) ->
        val a = asr(d)
        if (a == null || a <= m[2] || a >= m[4]) m else m.copyOf().also { it[3] = a }
    })

    /** A copy holding only the dates in [from]..[to] (for sending a short window to the watch). */
    fun window(from: LocalDate, to: LocalDate) = Timetable(id, days.filterKeys { it in from..to })

    /** The dates it has times for (25 December 2026). */
    val dates: Set<LocalDate> get() = days.keys

    /** Only the days [keep] wants (25 December 2026). */
    fun only(keep: (LocalDate) -> Boolean) = Timetable(id, days.filterKeys(keep))

    /** This table and [newer]'s days: [newer]'s where both have one (25 December 2026). */
    operator fun plus(newer: Timetable) = Timetable(id, days + newer.days)

    /** (25 December 2026: in plain digits whatever the phone's language; until then in the phone's own, Arabic ones in Egypt.) */
    fun encode(): String = days.toSortedMap().entries.joinToString("\n") { (d, m) ->
        d.toString() + "," + m.joinToString(",") { "%02d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) }
    }

    companion object {
        /** True when the user chose an Asr school other than the one [profile]'s published tables follow (see [day]). */
        fun asrCalculated(profile: CalculationProfile, user: UserAdjustments): Boolean =
            user.asrSchool != null && user.asrSchool != profile.asrSchool

        /**
         * A time in full, "5:04" or "20:24". (25 December 2026) "20:2", the end of a file cut off while it was written,
         * was read as 20:02: the last day of the table had a wrong Isha. That line is left out now, and its day calculated.
         * (Any script's digits, as before: a table written until then may hold a phone's own, see [encode].)
         */
        private val TIME = Regex("""(\p{Nd}{1,2}):(\p{Nd}{2})""")

        fun parse(id: String, text: String): Timetable = Timetable(id, text.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && it[0].isDigit() }
            .mapNotNull { line ->
                runCatching {
                    val c = line.split(',')
                    val values = c.subList(1, 7).map { t -> TIME.matchEntire(t.trim())!!.groupValues.let { it[1].toInt() * 60 + it[2].toInt() } }
                    require(values.zipWithNext().all { (a, b) -> a < b }) { "times out of order" }
                    LocalDate.parse(c[0].trim()) to values.toIntArray()
                }.getOrNull()
            }.toMap())
    }
}
