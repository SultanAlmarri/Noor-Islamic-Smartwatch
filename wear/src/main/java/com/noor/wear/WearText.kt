package com.noor.wear

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.TimedEvent
import com.noor.prayer.WatchConfig
import com.noor.prayer.geo.clockIn
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/** Text on the watch follows the phone's language, numeral and clock choices, with the watch's language as fallback. */
class WearText(private val config: WatchConfig?, deviceLocale: Locale = Locale.getDefault()) {
    /**
     * 0.34: the language chosen on the phone (or the watch's own), among those Minhad ships; English when it is none
     * of them. For "en", "ar" and "" it answers as 0.33 did between English and Arabic.
     */
    val lang: com.noor.prayer.text.Lang = com.noor.prayer.text.Langs.of(config?.language, deviceLocale)
    val arabic: Boolean = lang == com.noor.prayer.text.Langs.AR
    /** 0.34: the words of a language other than English and Arabic (null in those two, which keep 0.33's own code below). */
    val other: com.noor.prayer.text.Words? = if (arabic || lang == com.noor.prayer.text.Langs.EN) null else com.noor.prayer.text.Words.of(lang)
    /** The locale of [lang] (capitals, the platform's names where still used). */
    val locale: Locale get() = if (arabic) Locale.forLanguageTag("ar") else if (other != null) Locale.forLanguageTag(lang.tag) else Locale.ENGLISH
    private val arabicDigits = config?.arabicDigits == true
    private val h24 = config?.use24h == true

    /** The digits chosen, whatever produced [s] (String.format writes the default locale's digits: 0.9.8). */
    fun digits(s: String): String = buildString(s.length) {
        for (ch in s) {
            // (0.32: any script's decimal digits, not only Arabic-Indic and Persian: a watch in Bengali wrote its own.)
            val d = if (Character.isDigit(ch)) Character.digit(ch, 10) else -1
            append(if (d < 0) ch else if (arabicDigits) '\u0660' + d else '0' + d)
        }
    }

    fun name(p: Prayer): String = other?.prayer(p) ?: if (arabic) p.ar else p.en

    /** Between the parts of what a screen reader says (0.32: Arabic was read with a Latin comma). */
    val comma: String get() = other?.listComma ?: if (arabic) "، " else ", "

    /** 0.18: Dhuhr on a Friday is Jumu'ah, as on the phone and in the watch's own alerts. */
    fun name(p: Prayer, date: java.time.LocalDate): String =
        if (p == Prayer.DHUHR && date.dayOfWeek == java.time.DayOfWeek.FRIDAY) (other?.jumuah() ?: if (arabic) "الجمعة" else "Jumu’ah") else name(p)

    fun name(e: com.noor.prayer.TimedEvent): String = name(e.prayer, e.date)

    /**
     * (0.34) The name where room is tightest (a complication's title, the tile's line of the prayers that follow): in
     * English and Arabic the name itself, as 0.33; in the nine, the language's short form (`core_prayers_short`).
     */
    fun shortName(e: com.noor.prayer.TimedEvent): String = other?.let { w ->
        if (e.prayer == Prayer.DHUHR && e.date.dayOfWeek == java.time.DayOfWeek.FRIDAY) w.jumuah(short = true) else w.prayer(e.prayer, short = true)
    } ?: name(e)

    // (0.35) In the watch's language, the nine included (until 0.34 English unless it was Arabic).
    fun place(c: WatchConfig): String = c.place(lang)

    /** Place with its country flag (shared mapping with the phone: com.noor.prayer.geo.Flags). */
    fun placeWithFlag(c: WatchConfig): String = (com.noor.prayer.geo.Flags.emoji(c.countryCode)?.let { "$it " } ?: "") + place(c)

    /** "3:14 PM", "15:14", "٣:١٤ م". */
    fun time(at: Instant, zone: ZoneId): String {
        val t = at.clockIn(zone)
        // (0.18: two-digit hours, as on the phone: "05:09".)
        if (h24) return digits("%02d:%02d".format(Locale.ROOT, t.hour, t.minute))
        val h = (t.hour + 11) % 12 + 1
        val suffix = other?.dayPeriod(t.hour) ?: if (arabic) (if (t.hour < 12) "ص" else "م") else (if (t.hour < 12) "AM" else "PM")
        return digits("%d:%02d".format(Locale.ROOT, h, t.minute)) + " " + suffix
    }

    /** Time without the AM/PM marker, for tight places. */
    fun timeShort(at: Instant, zone: ZoneId): String {
        val t = at.clockIn(zone)
        // (0.22: two-digit hours with the 24-hour clock, as in [time]: the tile's line read "Fajr 5:12" under "05:12".)
        if (h24) return digits("%02d:%02d".format(Locale.ROOT, t.hour, t.minute))
        return digits("%d:%02d".format(Locale.ROOT, (t.hour + 11) % 12 + 1, t.minute))
    }

    /** Live countdown: "1:23:07" or "23:07". */
    fun countdown(d: Duration): String {
        val s = maxOf(0L, d.seconds)
        val h = s / 3600; val m = (s % 3600) / 60; val sec = s % 60
        return digits(if (h > 0) "%d:%02d:%02d".format(Locale.ROOT, h, m, sec) else "%d:%02d".format(Locale.ROOT, m, sec))
    }

    /** Rounded-up remaining time without seconds: "1 h 23 min", "7 min", "١ س ٢٣ د". */
    fun remaining(d: Duration): String {
        val total = (maxOf(0L, d.seconds) + 59) / 60
        val h = total / 60; val m = total % 60
        other?.let { w -> return if (h == 0L) w.minutes(digits(m.toString())) else if (m == 0L) w.hours(digits(h.toString())) else w.hoursMinutes(digits(h.toString()), digits(m.toString())) }
        return digits(
            when {
                // (16 December 2026) A whole hour without "0 min".
                arabic && h > 0 && m == 0L -> "$h س"
                h > 0 && m == 0L -> "$h h"
                arabic && h > 0 -> "$h س $m د"
                arabic -> "$m د"
                h > 0 -> "$h h $m min"
                else -> "$m min"
            }
        )
    }

    fun hijri(h: HijriDate): String = other?.let { w -> w.hijriDate(digits(h.day.toString()), w.hijriMonth(h.month), digits(h.year.toString()), era = false) } ?:
        digits("${h.day} ") + (if (arabic) h.monthNameAr else h.monthNameEn) + digits(" ${h.year}")

    /** 0.34: a Hijri month's name. */
    fun hijriMonth(month: Int): String = other?.hijriMonth(month) ?: if (arabic) HijriDate.MONTHS_AR[month - 1] else HijriDate.MONTHS_EN[month - 1]

    /** 0.34: the Hijri era after a year: "AH", "هـ". */
    val era: String get() = (other as? com.noor.shared.ResWords)?.era ?: if (arabic) "هـ" else "AH"

    fun eventLine(e: TimedEvent, zone: ZoneId): String = name(e.prayer) + "  " + time(e.at, zone)

    fun eventName(e: com.noor.prayer.calendar.IslamicEvent): String = other?.event(e) ?: if (arabic) e.ar else e.en

    /** "Thu 8 Feb", "الإثنين ٨ فبراير" (the year only when it is not this year). */
    fun date(d: java.time.LocalDate, today: java.time.LocalDate): String {
        other?.let { w ->
            // (0.37: as on the phone, in the short order: Spanish "lun., 8 feb.", not "lun., 8 de feb.")
            val core = w.shortDate(digits(d.dayOfMonth.toString()), w.month(d.month, inDate = true, short = true), if (d.year != today.year) digits(d.year.toString()) else null)
            return w.weekdayDate(w.weekday(d.dayOfWeek, short = true), core)
        }
        val loc = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
        val day = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, loc)
        val month = d.month.getDisplayName(java.time.format.TextStyle.SHORT, loc)
        val year = if (d.year != today.year) " " + d.year else ""
        return digits("$day ${d.dayOfMonth} $month$year")
    }

    /** Full Gregorian date for the calendar header: "Thursday 5 November". */
    fun longDate(d: java.time.LocalDate): String {
        other?.let { w -> return w.weekdayDate(w.weekday(d.dayOfWeek), w.date(digits(d.dayOfMonth.toString()), w.month(d.month, inDate = true), null)) }
        val loc = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
        return digits(d.dayOfWeek.getDisplayName(java.time.format.TextStyle.FULL, loc) + " " + d.dayOfMonth + " " +
            d.month.getDisplayName(java.time.format.TextStyle.FULL, loc))
    }

    /**
     * "258°" kept as one left-to-right run, so Arabic text around it cannot move the degree sign. 0.32: whole degrees
     * round the circle ([wholeDegrees]): a bearing of 359.6° reads 0°, never 360°.
     */
    fun degrees(value: Double): String = "\u2066" + digits(wholeDegrees(value).toString()) + "°\u2069"

    /**
     * "24–26 Nov", or "30 Nov – 2 Dec" across months; with the year when it is not this year, as [date] (0.32: the
     * calendar's "Days of Tashreeq 17–19 May" stood without its year between "Sat 15 May 2027" and "Mon 14 Jun 2027").
     */
    fun dateRange(a: java.time.LocalDate, b: java.time.LocalDate, today: java.time.LocalDate): String {
        if (a == b) return date(a, today)
        other?.let { w ->
            val year = if (b.year != today.year) digits(b.year.toString()) else null
            val ma = w.month(a.month, inDate = true, short = true)
            return if (a.month == b.month && a.year == b.year) w.dayRange(digits(a.dayOfMonth.toString()), digits(b.dayOfMonth.toString()), ma, year)
            else w.dateRange(w.shortDate(digits(a.dayOfMonth.toString()), ma, null), w.shortDate(digits(b.dayOfMonth.toString()), w.month(b.month, inDate = true, short = true), null), year)
        }
        val loc = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
        val ma = a.month.getDisplayName(java.time.format.TextStyle.SHORT, loc)
        val mb = b.month.getDisplayName(java.time.format.TextStyle.SHORT, loc)
        val year = if (b.year != today.year) " " + b.year else ""
        return digits(if (a.month == b.month && a.year == b.year) "${a.dayOfMonth}–${b.dayOfMonth} $ma$year" else "${a.dayOfMonth} $ma – ${b.dayOfMonth} $mb$year")
    }

    /**
     * "1,234" with the chosen digits ("١٬٢٣٤": Arabic-Indic digits take the Arabic thousands mark). 0.36: in one
     * of the nine with Western digits, the language's own mark, as the phone's `TextFormat.grouped` ("2.345 km" in
     * German, where "2,345" read as two and a third).
     */
    fun count(n: Long): String {
        val s = digits("%,d".format(Locale.ENGLISH, n))
        val mark = if (arabicDigits) '٬' else other?.groupMark ?: ','
        return if (mark == ',') s else s.replace(',', mark)
    }
}

/** A bearing in whole degrees, 0 to 359 (359.6° is 0°, not 360°). */
internal fun wholeDegrees(value: Double): Long = Math.round(value).mod(360L)

/** Resources in the language chosen on the phone (Arabic or English), or the watch's own language when it says "system". */
fun android.content.Context.localizedFor(config: WatchConfig?): android.content.Context {
    val tag = config?.language?.takeIf { it.isNotEmpty() } ?: return this
    val conf = android.content.res.Configuration(resources.configuration)
    val locale = Locale.forLanguageTag(tag)
    conf.setLocale(locale); conf.setLayoutDirection(locale)
    return createConfigurationContext(conf)
}
