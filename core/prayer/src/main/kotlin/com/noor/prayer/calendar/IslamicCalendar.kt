package com.noor.prayer.calendar

import com.noor.prayer.HijriDate
import java.time.LocalDate
import java.time.chrono.HijrahDate
import java.time.temporal.ChronoUnit

/**
 * The days of the Islamic year that the Qur'an or an authentic (sahih) hadith singles out (0.27: the owner asked for
 * significant days "at least from a strong hadith from the Prophet ﷺ ... I don't want any bid'ah"; the Islamic New
 * Year, which no hadith marks, left the list; nothing sectarian or invented is added). Dates come from the Umm al-Qura
 * calendar (the one the app shows), shifted by the user's Hijri adjustment; the actual day can follow a local
 * moon-sighting announcement. [lastDay] is the last day of a span. The evidence for each is given beside it.
 */
enum class IslamicEvent(val month: Int, val day: Int, val en: String, val ar: String, val lastDay: Int = day) {
    /** Fasting the 9th with the 10th: Sahih Muslim 1134. */
    TASUA(1, 9, "Tasu'a", "تاسوعاء"),
    /** Fasting Ashura expiates the year before: Sahih Muslim 1162; the Prophet ﷺ fasted it: Sahih al-Bukhari 2004. */
    ASHURA(1, 10, "Day of Ashura", "يوم عاشوراء"),
    /** The month of fasting: Qur'an 2:183-185. */
    RAMADAN(9, 1, "Ramadan begins", "بداية رمضان"),
    /** Laylat al-Qadr is sought in the odd nights of the last ten: Sahih al-Bukhari 2017, 2020. */
    // (0.32 bug hunt: to the month's end, as docs/ISLAMIC_DAYS_030.md has it: the 30th of a 30-day Ramadan was left out,
    // and on it the card already counted to next year's. A 29-day month simply has no 30th: [IslamicCalendar] clamps.)
    LAST_TEN_NIGHTS(9, 21, "The last ten nights", "العشر الأواخر", lastDay = 30),
    /** The two Eids: Sunan Abi Dawud 1134 (sahih); no fasting on them: Sahih al-Bukhari 1990. */
    EID_AL_FITR(10, 1, "Eid al-Fitr", "عيد الفطر"),
    /** No days in which good deeds are more beloved to Allah: Sahih al-Bukhari 969. */
    // (0.30 review: no-break spaces inside the month's name, so that a line never breaks inside it.)
    FIRST_TEN_DHUL_HIJJAH(12, 1, "The first ten days of Dhu\u00A0al-Hijjah", "العشر الأوائل من ذي\u00A0الحجة", lastDay = 8),
    /** Fasting Arafah expiates two years: Sahih Muslim 1162. */
    DAY_OF_ARAFAH(12, 9, "Day of Arafah", "يوم عرفة"),
    EID_AL_ADHA(12, 10, "Eid al-Adha", "عيد الأضحى"),
    /** Days of eating, drinking and remembering Allah: Sahih Muslim 1141. */
    DAYS_OF_TASHREEQ(12, 11, "Days of Tashreeq", "أيام التشريق", lastDay = 13),
    /**
     * 13–15 of each month, when many fast (three days each month: Sahih al-Bukhari 1981; the 13th, 14th and 15th:
     * Jami' at-Tirmidhi 761, hasan); not in Ramadan (already fasting) nor Dhu al-Hijjah (the 13th is a day of Tashreeq).
     */
    WHITE_DAYS(0, 13, "White Days", "الأيام البيض", lastDay = 15);

    val monthly: Boolean get() = month == 0

    /** A span of days ([lastDay] after [day]) rather than one day. */
    val span: Boolean get() = lastDay != day

    companion object {
        /**
         * The event a Hijri day belongs to, if any: a single day (Arafah, an Eid) before a span it falls in (the first
         * ten of Dhu al-Hijjah), and the White Days only where they apply (not in Ramadan or Dhu al-Hijjah).
         */
        fun on(month: Int, day: Int): IslamicEvent? =
            entries.firstOrNull { !it.monthly && !it.span && it.month == month && it.day == day }
                ?: entries.firstOrNull { !it.monthly && it.span && it.month == month && day in it.day..it.lastDay }
                ?: WHITE_DAYS.takeIf { month != 9 && month != 12 && day in 13..15 }
    }
}

data class UpcomingEvent(
    val event: IslamicEvent,
    val date: LocalDate,
    val hijri: HijriDate,
    /** 0 = today. For the White Days, 0 while they are under way. */
    val daysUntil: Long,
    /** Last Gregorian day of the event (the White Days span three days). */
    val endDate: LocalDate = date,
)

object IslamicCalendar {
    /** java.time's Umm al-Qura data covers these Hijri years. */
    private const val MIN_YEAR = 1300
    private const val MAX_YEAR = 1600

    /** The Gregorian date of a Hijri day, with the user's adjustment (the inverse of [HijriDate.of]). */
    fun gregorian(year: Int, month: Int, day: Int, adjustDays: Int = 0): LocalDate? = runCatching {
        LocalDate.from(HijrahDate.of(year, month, day)).minusDays(adjustDays.toLong())
    }.getOrNull()

    /** Days in a Hijri month (29 or 30), or null outside the calendar's range. */
    fun monthLength(year: Int, month: Int): Int? = runCatching { HijrahDate.of(year, month, 1).lengthOfMonth() }.getOrNull()

    /**
     * The next occurrences of the events from [today] on (an event happening today is included), soonest first.
     * Each event appears once; the White Days appear for the next month where they apply.
     */
    fun upcoming(today: LocalDate, adjustDays: Int = 0, limit: Int = IslamicEvent.entries.size): List<UpcomingEvent> {
        val h = HijriDate.of(today, adjustDays)
        if (h.year !in MIN_YEAR..MAX_YEAR - 2) return emptyList()
        val out = ArrayList<UpcomingEvent>()
        for (e in IslamicEvent.entries) {
            val next = if (e.monthly) nextWhiteDays(today, h, adjustDays) else nextYearly(e, today, h.year, adjustDays)
            next?.let(out::add)
        }
        return out.sortedBy { it.date }.take(limit)
    }

    /**
     * (0.30) The year's great days that people look ahead to (the owner: "when the beginning of Ramadan is, or when Eid
     * is, or when Arafah is"): the start of Ramadan, Eid al-Fitr, the Day of Arafah, Eid al-Adha and Ashura, each next
     * one from [today] on (one under way today included), soonest first.
     */
    val MAJOR: List<IslamicEvent> = listOf(IslamicEvent.RAMADAN, IslamicEvent.EID_AL_FITR, IslamicEvent.DAY_OF_ARAFAH, IslamicEvent.EID_AL_ADHA, IslamicEvent.ASHURA)

    fun coming(today: LocalDate, adjustDays: Int = 0): List<UpcomingEvent> = upcoming(today, adjustDays).filter { it.event in MAJOR }

    private fun nextYearly(e: IslamicEvent, today: LocalDate, year: Int, adjust: Int): UpcomingEvent? {
        for (y in year..year + 1) {
            val d = gregorian(y, e.month, e.day, adjust) ?: continue
            val end = if (e.span) gregorian(y, e.month, minOf(e.lastDay, monthLength(y, e.month) ?: e.lastDay), adjust) ?: d else d
            // (0.27) A span under way (the last ten nights, the first ten of Dhu al-Hijjah) counts from today, as the White Days do.
            if (!end.isBefore(today)) return UpcomingEvent(e, d, HijriDate(e.day, e.month, y), maxOf(0L, ChronoUnit.DAYS.between(today, d)), endDate = end)
        }
        return null
    }

    private fun nextWhiteDays(today: LocalDate, h: HijriDate, adjust: Int): UpcomingEvent? {
        var y = h.year; var m = h.month
        repeat(3) {
            if (m != 9 && m != 12) {
                val start = gregorian(y, m, 13, adjust)
                val end = gregorian(y, m, 15, adjust)
                if (start != null && end != null && !end.isBefore(today)) {
                    val until = if (today.isBefore(start)) ChronoUnit.DAYS.between(today, start) else 0L
                    return UpcomingEvent(IslamicEvent.WHITE_DAYS, start, HijriDate(13, m, y), until, endDate = end)
                }
            }
            m += 1; if (m > 12) { m = 1; y += 1 }
        }
        return null
    }
}
