package com.noor.prayer.dua

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.PrayerDay
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.27) The times when du'a is answered that can be put on a clock (أوقات الإجابة), from the day's prayer times. Only
 * times with an authentic basis (sahih or hasan by recognised Sunni scholars, checked twice: docs/DUA_TIMES.md) are
 * here; the evidence itself is shown by the app. The night runs from Maghrib to the next Fajr, as the scholars define it
 * for the hadith of the descent (Bukhari 1145, Muslim 758).
 */
enum class DuaTime {
    /** The last third of the night, Maghrib to Fajr: until Fajr. */
    LAST_THIRD,
    /** Friday, from Asr until Maghrib (the last hour after Asr). */
    FRIDAY_AFTER_ASR,
    /** The Day of Arafah (9 Dhu al-Hijjah), Fajr to Maghrib. */
    ARAFAH,
    /** The nights of the last ten of Ramadan (the 21st to the 29th), Maghrib to Fajr. */
    LAST_TEN_NIGHT,
    /** A day of Ramadan's fast, Fajr to Maghrib (the fasting person until he breaks his fast). */
    FASTING,
}

/** One time of du'a, [start] to [end]. [night] is the Hijri day of the night, for the last ten (21..29); 0 otherwise. */
data class DuaWindow(val kind: DuaTime, val start: Instant, val end: Instant, val night: Int = 0) {
    fun contains(t: Instant): Boolean = !t.isBefore(start) && t.isBefore(end)
    fun left(t: Instant): Duration = Duration.between(t, end)
}

/**
 * The night's marks: Maghrib, midnight (the end of Isha's preferred time, Muslim 612), the last third, and Fajr; and
 * the prayer of Dawud (Bukhari 1131, Muslim 1159: "he slept half the night, stood a third of it and slept a sixth"):
 * asleep until [midnight], standing from [midnight] to [dawudEnd] (five sixths of the night), asleep again until Fajr.
 */
data class NightMarks(val maghrib: Instant, val midnight: Instant, val lastThird: Instant, val fajr: Instant, val dawudEnd: Instant) {
    /** Dawud's standing: the third of the night after its first half. */
    val dawudStart: Instant get() = midnight
}

object DuaTimes {
    /** The night that begins at [evening]'s Maghrib and ends at [morning]'s Fajr; null where either does not occur. */
    fun night(evening: PrayerDay, morning: PrayerDay): NightMarks? {
        val m = evening.instant(Prayer.MAGHRIB) ?: return null
        val f = morning.instant(Prayer.FAJR) ?: return null
        if (!f.isAfter(m)) return null
        val len = Duration.between(m, f)
        return NightMarks(m, m.plus(len.dividedBy(2)), f.minus(len.dividedBy(3)), f, f.minus(len.dividedBy(6)))
    }

    /**
     * The windows that touch the span from yesterday to the day after tomorrow, soonest first: what is under way at
     * [now] and what comes next. [compute] gives a civil day's prayer times; [hijriAdjust] is the user's Hijri setting.
     */
    fun windows(now: Instant, zone: ZoneId, hijriAdjust: Int, compute: (LocalDate) -> PrayerDay): List<DuaWindow> {
        val today = now.atZone(zone).toLocalDate()
        val days = (-1..2).map { today.plusDays(it.toLong()) }.associateWith(compute)
        val out = ArrayList<DuaWindow>()
        for (d in today.minusDays(1)..today.plusDays(1)) {
            val day = days.getValue(d)
            val next = days.getValue(d.plusDays(1))
            val n = night(day, next)
            if (n != null) {
                out += DuaWindow(DuaTime.LAST_THIRD, n.lastThird, n.fajr)
                // The night of the 21st begins at Maghrib on the 20th: the night's Hijri day is the next civil day's.
                val h = HijriDate.of(d.plusDays(1), hijriAdjust)
                if (h.month == 9 && h.day in 21..29) out += DuaWindow(DuaTime.LAST_TEN_NIGHT, n.maghrib, n.fajr, night = h.day)
            }
            val fajr = day.instant(Prayer.FAJR); val asr = day.instant(Prayer.ASR); val maghrib = day.instant(Prayer.MAGHRIB)
            val hd = HijriDate.of(d, hijriAdjust)
            if (d.dayOfWeek == DayOfWeek.FRIDAY && asr != null && maghrib != null && maghrib.isAfter(asr)) out += DuaWindow(DuaTime.FRIDAY_AFTER_ASR, asr, maghrib)
            if (fajr != null && maghrib != null && maghrib.isAfter(fajr)) {
                if (hd.month == 12 && hd.day == 9) out += DuaWindow(DuaTime.ARAFAH, fajr, maghrib)
                if (hd.month == 9) out += DuaWindow(DuaTime.FASTING, fajr, maghrib)
            }
        }
        return out.filter { it.end.isAfter(now) }.sortedWith(compareBy({ it.start }, { it.kind.ordinal })).distinct()
    }

    /** The windows under way at [now], the one ending soonest first. */
    fun active(now: Instant, zone: ZoneId, hijriAdjust: Int, compute: (LocalDate) -> PrayerDay): List<DuaWindow> =
        windows(now, zone, hijriAdjust, compute).filter { it.contains(now) }.sortedBy { it.end }

    private operator fun LocalDate.rangeTo(other: LocalDate): List<LocalDate> =
        generateSequence(this) { it.plusDays(1) }.takeWhile { !it.isAfter(other) }.toList()
}
