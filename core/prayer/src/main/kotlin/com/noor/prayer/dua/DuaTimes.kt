package com.noor.prayer.dua

import com.noor.prayer.HijriDate
import com.noor.prayer.HijriMonth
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
    /** The nights of the last ten of Ramadan (the 21st to the last, the 29th or the 30th), Maghrib to Fajr. */
    LAST_TEN_NIGHT,
    /** A day of Ramadan's fast, Fajr to Maghrib (the fasting person until he breaks his fast). */
    FASTING,
}

/** One time of du'a, [start] to [end]. [night] is the Hijri day of the night, for the last ten (21..30); 0 otherwise. */
data class DuaWindow(val kind: DuaTime, val start: Instant, val end: Instant, val night: Int = 0) {
    fun contains(t: Instant): Boolean = !t.isBefore(start) && t.isBefore(end)
    fun left(t: Instant): Duration = Duration.between(t, end)
}

/**
 * The night's marks: Maghrib, midnight (the end of Isha's preferred time, Muslim 612), the last third, and Fajr; and
 * the prayer of Dawud (Bukhari 1131, Muslim 1159: "he slept half the night, stood a third of it and slept a sixth"):
 * asleep until [midnight], standing from [midnight] to [dawudEnd] (five sixths of the night), asleep again until Fajr.
 * [isha] (0.35) is the evening's Isha, where it occurs: the prayer of Dawud's sleep begins after it ([dawud]).
 */
data class NightMarks(val maghrib: Instant, val midnight: Instant, val lastThird: Instant, val fajr: Instant, val dawudEnd: Instant, val isha: Instant? = null) {
    /** Dawud's standing: the third of the night after its first half. */
    val dawudStart: Instant get() = midnight

    /**
     * (0.35) The prayer of Dawud tonight, counted as [count] says (docs/DUA_TIMES.md 3.4, and the two independent
     * studies in docs/research/035_DAWUD_NIGHT_A.md and _B.md):
     * - [DawudCount.MAGHRIB] (the default): the night's half and sixths are counted from Maghrib, as Ibn Baz (fatwa 11275)
     *   and Ibn 'Uthaymin count them ("he sleeps after Isha until the middle of the night"): the standing is the night's
     *   fourth and fifth sixths, and the sleep before it begins after Isha (nobody holds that one sleeps at sunset).
     * - [DawudCount.ISHA]: the other recognised view (al-'Abbad, Sharh Sunan Abi Dawud; islamqa 194615): the night from
     *   Isha to Fajr is the one halved and divided in sixths.
     * Where Isha does not occur (or not before Fajr) both are the first; where Isha falls after midnight, the sleep is
     * shown from Maghrib.
     */
    fun dawud(count: DawudCount): DawudPlan {
        val i = isha?.takeIf { it.isAfter(maghrib) && it.isBefore(fajr) }
        if (count == DawudCount.ISHA && i != null) {
            val len = Duration.between(i, fajr)
            return DawudPlan(i, i.plus(len.dividedBy(2)), fajr.minus(len.dividedBy(6)), fajr, DawudCount.ISHA)
        }
        return DawudPlan(i?.takeIf { it.isBefore(midnight) } ?: maghrib, midnight, dawudEnd, fajr, DawudCount.MAGHRIB)
    }
}

/** (0.35) How the prayer of Dawud's night is counted ([NightMarks.dawud]). */
enum class DawudCount { MAGHRIB, ISHA }

/**
 * (0.35) The prayer of Dawud on one night: asleep from [sleepFrom] (after Isha) until [standFrom], standing until
 * [standTo], asleep again until [fajr]; [count] is the reckoning actually used (Maghrib where Isha is missing).
 */
data class DawudPlan(val sleepFrom: Instant, val standFrom: Instant, val standTo: Instant, val fajr: Instant, val count: DawudCount)

object DuaTimes {
    /** The night that begins at [evening]'s Maghrib and ends at [morning]'s Fajr; null where either does not occur. */
    fun night(evening: PrayerDay, morning: PrayerDay): NightMarks? {
        val m = evening.instant(Prayer.MAGHRIB) ?: return null
        val f = morning.instant(Prayer.FAJR) ?: return null
        if (!f.isAfter(m)) return null
        val len = Duration.between(m, f)
        return NightMarks(m, m.plus(len.dividedBy(2)), f.minus(len.dividedBy(3)), f, f.minus(len.dividedBy(6)), evening.instant(Prayer.ISHA))
    }

    /**
     * The windows that touch the span from yesterday to the day after tomorrow, soonest first: what is under way at
     * [now] and what comes next. [compute] gives a civil day's prayer times; [hijriAdjust] is the user's Hijri setting.
     */
    fun windows(now: Instant, zone: ZoneId, hijriAdjust: Int, compute: (LocalDate) -> PrayerDay): List<DuaWindow> {
        val today = now.atZone(zone).toLocalDate()
        val days = (-1..2).map { today.plusDays(it.toLong()) }.associateWith(compute)
        val out = ArrayList<DuaWindow>()
        for (d in today.minusDays(1)..today.plusDays(1)) out += on(d, days.getValue(d), days.getValue(d.plusDays(1)), hijriAdjust)
        return out.filter { it.end.isAfter(now) }.sortedWith(compareBy({ it.start }, { it.kind.ordinal })).distinct()
    }

    /**
     * The windows that begin on the civil day [d] (its Maghrib's night included), from [day]'s times and [next]'s
     * (the following day, for the night's Fajr).
     */
    private fun on(d: LocalDate, day: PrayerDay, next: PrayerDay, hijriAdjust: Int): List<DuaWindow> {
        val out = ArrayList<DuaWindow>()
        val n = night(day, next)
        if (n != null) {
            out += DuaWindow(DuaTime.LAST_THIRD, n.lastThird, n.fajr)
            // The night of the 21st begins at Maghrib on the 20th: the night's Hijri day is the next civil day's.
            // (The last ten are the nights of the 21st to the month's last, whether it has 29 days or 30.)
            val h = HijriDate.of(d.plusDays(1), hijriAdjust)
            if (h.month == 9 && h.day >= 21) out += DuaWindow(DuaTime.LAST_TEN_NIGHT, n.maghrib, n.fajr, night = h.day)
        }
        val fajr = day.instant(Prayer.FAJR); val asr = day.instant(Prayer.ASR); val maghrib = day.instant(Prayer.MAGHRIB)
        val hd = HijriDate.of(d, hijriAdjust)
        if (d.dayOfWeek == DayOfWeek.FRIDAY && asr != null && maghrib != null && maghrib.isAfter(asr)) out += DuaWindow(DuaTime.FRIDAY_AFTER_ASR, asr, maghrib)
        if (fajr != null && maghrib != null && maghrib.isAfter(fajr)) {
            if (hd.month == 12 && hd.day == 9) out += DuaWindow(DuaTime.ARAFAH, fajr, maghrib)
            if (hd.month == 9) out += DuaWindow(DuaTime.FASTING, fajr, maghrib)
        }
        return out
    }

    /**
     * The next window of [kind] that has not ended at [now] (the one under way, if one is): every night's last third,
     * the coming Friday, the next Day of Arafah, the next of Ramadan's last ten nights, the next day of its fast. Null
     * only where the prayer times never give one (a place without Fajr or Maghrib).
     */
    fun next(kind: DuaTime, now: Instant, zone: ZoneId, hijriAdjust: Int, compute: (LocalDate) -> PrayerDay): DuaWindow? {
        windows(now, zone, hijriAdjust, compute).firstOrNull { it.kind == kind }?.let { return it }
        val today = now.atZone(zone).toLocalDate()
        val year = HijriDate.of(today, hijriAdjust).year
        // The civil days on which such a window can begin, soonest first.
        val starts: List<LocalDate> = when (kind) {
            DuaTime.LAST_THIRD -> (2..4).map { today.plusDays(it.toLong()) }
            DuaTime.FRIDAY_AFTER_ASR -> (1..8).map { today.plusDays(it.toLong()) }.filter { it.dayOfWeek == DayOfWeek.FRIDAY }
            DuaTime.ARAFAH -> (year..year + 1).map { HijriMonth(it, 12).date(9, hijriAdjust) }
            DuaTime.FASTING -> (year..year + 1).map { HijriMonth(it, 9).date(1, hijriAdjust) }
            // The night of the 21st begins on the evening of the 20th.
            DuaTime.LAST_TEN_NIGHT -> (year..year + 1).map { HijriMonth(it, 9).date(20, hijriAdjust) }
        }
        for (d in starts.filter { !it.isBefore(today) }.sorted()) {
            on(d, compute(d), compute(d.plusDays(1)), hijriAdjust).firstOrNull { it.kind == kind && it.end.isAfter(now) }?.let { return it }
        }
        return null
    }

    /**
     * "Tonight": the night under way at [now] (last evening's Maghrib to this morning's Fajr, while it lasts), or else
     * the coming one (this evening's Maghrib to tomorrow's Fajr).
     */
    fun tonight(now: Instant, zone: ZoneId, compute: (LocalDate) -> PrayerDay): NightMarks? {
        val today = now.atZone(zone).toLocalDate()
        val day = compute(today)
        night(compute(today.minusDays(1)), day)?.takeIf { it.fajr.isAfter(now) }?.let { return it }
        return night(day, compute(today.plusDays(1)))
    }

    /** The windows under way at [now], the one ending soonest first (the last third before a night of the last ten). */
    fun active(now: Instant, zone: ZoneId, hijriAdjust: Int, compute: (LocalDate) -> PrayerDay): List<DuaWindow> =
        windows(now, zone, hijriAdjust, compute).filter { it.contains(now) }.sortedWith(compareBy({ it.end }, { it.kind.ordinal }))

    private operator fun LocalDate.rangeTo(other: LocalDate): List<LocalDate> =
        generateSequence(this) { it.plusDays(1) }.takeWhile { !it.isAfter(other) }.toList()
}
