package com.noor.app.util

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.geo.clockIn
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.prayer.text.Words
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

/** Text formatting with numerals chosen independently of the language (as on the watch face). */
class Formatter(val arabic: Boolean, private val numerals: Numerals, private val timeFormat: TimeFormat, words: Words? = null) {

    /**
     * 0.34: the words of a language other than English and Arabic (Turkish, Urdu...), from its resources; null in
     * English and Arabic, whose texts are written by 0.33's own code below, unchanged. Every function that writes a
     * word asks this first.
     */
    val other: Words? = words?.takeIf { !arabic && it.lang != Langs.EN && it.lang != Langs.AR }

    /** The language this formatter writes. */
    val lang: Lang get() = other?.lang ?: if (arabic) Langs.AR else Langs.EN

    // (0.33) Two formatters for the same language, digits and clock write the same text: they are equal. Most pages
    // make a new one each time they are composed (Settings, the Adhan tab's pages, the location pages, the watch's);
    // compared as two different objects, it made every row and card it was handed to look changed, so each was
    // composed again whenever anything on its page changed. (The home screen, the timetable, the Qibla, the Moon
    // and the times of du'a already kept theirs.)
    override fun equals(other: Any?): Boolean = this === other || (other is Formatter && arabic == other.arabic && numerals == other.numerals && timeFormat == other.timeFormat && this.other?.lang == other.other?.lang)
    override fun hashCode(): Int = ((arabic.hashCode() * 31 + numerals.hashCode()) * 31 + timeFormat.hashCode()) * 31 + (other?.lang?.hashCode() ?: 0)

    /**
     * The digits chosen in Noor, whatever produced [s]: String.format and friends write the process's default
     * locale's digits, which can be the phone's (Arabic-Indic or Persian on a phone in Arabic or Persian) even with
     * Noor in English; an Android 15 emulator set to Arabic showed the notification's countdown that way (0.9.8).
     */
    fun digits(s: String): String = buildString(s.length) {
        for (ch in s) {
            // (0.32 bug hunt: any decimal digit, not only Western, Arabic-Indic and Persian: with the phone's language
            // as Minhad's, a phone in Bengali, Marathi or Burmese had String.format write its own digits, which went
            // through as they were, whatever digits were chosen in Minhad.)
            val d = if (Character.isDigit(ch)) Character.digit(ch, 10) else -1
            append(if (d < 0) ch else if (numerals == Numerals.ARABIC_INDIC) '\u0660' + d else '0' + d)
        }
    }

    /** Minutes after midnight -> "5:09" + suffix, or "05:09". */
    fun time(minutes: Int): Pair<String, String?> {
        val m = ((minutes % 1440) + 1440) % 1440
        val h = m / 60; val mm = m % 60
        return if (timeFormat == TimeFormat.H24) digits("%02d:%02d".format(h, mm)) to null
        else {
            val h12 = if (h % 12 == 0) 12 else h % 12
            val suffix = other?.dayPeriod(h) ?: if (arabic) (if (h < 12) "ص" else "م") else (if (h < 12) "AM" else "PM")
            digits("%d:%02d".format(h12, mm)) to suffix
        }
    }

    fun timeText(minutes: Int): String = time(minutes).let { (t, s) -> if (s == null) t else "$t $s" }

    /** Live countdown h:mm:ss (or m:ss under an hour). */
    fun countdown(d: Duration): String {
        val total = maxOf(0L, d.seconds)
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return digits(if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%d:%02d".format(m, s))
    }

    /**
     * The prayer countdown on the home screen and in the notification (0.9.7): h:mm:ss, or mm:ss under an hour, exactly
     * as Android's own Chronometer writes it in the notification, so the two always read alike.
     */
    fun timer(d: Duration): String {
        val total = maxOf(0L, d.seconds)
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return digits(if (h > 0) "%d:%02d:%02d".format(h, m, s) else "%02d:%02d".format(m, s))
    }

    fun hoursMinutes(d: Duration): Pair<Long, Long> {
        val total = maxOf(0L, d.seconds + 59) / 60
        return total / 60 to total % 60
    }

    fun gregorian(date: LocalDate): String {
        other?.let { w -> return w.weekdayDate(w.weekday(date.dayOfWeek), w.date(number(date.dayOfMonth), w.month(date.month, inDate = true), number(date.year))) }
        val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
        val day = date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)
        // Format the numbers ourselves so the numeral choice is respected in both languages.
        val month = date.month.getDisplayName(TextStyle.FULL, locale)
        return "$day ${digits(date.dayOfMonth.toString())} $month ${digits(date.year.toString())}"
    }

    fun hijri(h: HijriDate): String = other?.let { w -> w.hijriDate(number(h.day), w.hijriMonth(h.month), number(h.year), era = true) } ?:
        "${digits(h.day.toString())} ${if (arabic) h.monthNameAr else h.monthNameEn} ${digits(h.year.toString())}" + if (arabic) " هـ" else " AH"

    fun prayerName(p: Prayer): String = other?.prayer(p) ?: if (arabic) p.ar else p.en

    /** Dhuhr is shown as Jumu'ah on Fridays. */
    fun prayerName(p: Prayer, date: LocalDate): String =
        if (p == Prayer.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY) (other?.jumuah() ?: if (arabic) "الجمعة" else "Jumu’ah") else prayerName(p)

    /** 0.34: the name where room is tightest (a widget's columns): the name itself in English and Arabic (as 0.33), the short form in the nine. */
    fun prayerNameShort(p: Prayer, date: LocalDate): String = other?.let { w ->
        if (p == Prayer.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY) w.jumuah(short = true) else w.prayer(p, short = true)
    } ?: prayerName(p, date)

    /** 0.34: the short name without a date (the alarm's wheel): the name itself in English and Arabic, the short form in the nine. */
    fun prayerNameShort(p: Prayer): String = other?.prayer(p, short = true) ?: prayerName(p)

    /**
     * 0.34: a prayer's name after "until" (the home screen's countdown, `cd_until`): the name itself in English and
     * Arabic (as 0.33), the language's form for it in the nine (Russian's genitive: "до Асра").
     */
    fun prayerNameUntil(p: Prayer, date: LocalDate): String = other?.let { w ->
        if (p == Prayer.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY) w.jumuah(com.noor.prayer.text.NameForm.BEFORE) else w.prayer(p, com.noor.prayer.text.NameForm.BEFORE)
    } ?: prayerName(p, date)

    /** 0.34: a Hijri month's name ("Jumada al-Ula", "جمادى الأولى", "Cemaziyelevvel"). */
    fun hijriMonth(month: Int): String = other?.hijriMonth(month) ?: if (arabic) HijriDate.MONTHS_AR[month - 1] else HijriDate.MONTHS_EN[month - 1]

    /** 0.34: the Hijri era after a year ("AH", "هـ"). */
    val era: String get() = (other as? com.noor.shared.ResWords)?.era ?: if (arabic) "هـ" else "AH"

    /** 0.34: an Islamic day's name. */
    fun event(e: IslamicEvent): String = other?.event(e) ?: if (arabic) e.ar else e.en

    /** 0.34: between the items of a list. */
    val listComma: String get() = other?.listComma ?: if (arabic) "، " else ", "


    val locale: Locale get() = other?.let { Locale.forLanguageTag(it.lang.tag) } ?: if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH

    fun number(n: Int): String = digits(n.toString())

    /**
     * (0.36) A number written with a point ("9.6", from String.format(Locale.ROOT, …)) in the chosen digits and the
     * language's own decimal mark: "9,6" in German, "٩٫٦" with Arabic-Indic digits, as [degrees] writes them. The weather
     * pages wrote "9.6" in every language.
     */
    fun decimal(s: String): String = if (numerals == Numerals.ARABIC_INDIC) digits(s).replace('.', '٫') else other?.let { digits(s).replace('.', it.decimalMark) } ?: digits(s)

    /** Length of a sound: "0.5 s", "22 s", "3:05". */
    fun duration(seconds: Double): String {
        other?.let { w ->
            if (seconds < 1.0) return w.seconds(digits("%.1f".format(Locale.ENGLISH, seconds)).replace('.', w.decimalMark))
            val t = kotlin.math.round(seconds).toLong().coerceAtLeast(1)
            return if (t < 60) w.seconds(digits(t.toString())) else digits("%d:%02d".format(Locale.ROOT, t / 60, t % 60))
        }
        val unit = if (arabic) " ث" else " s"
        if (seconds < 1.0) return digits("%.1f".format(Locale.ENGLISH, seconds)).replace('.', if (arabic) '٫' else '.') + unit
        val t = kotlin.math.round(seconds).toLong().coerceAtLeast(1)
        return if (t < 60) digits(t.toString()) + unit else digits("%d:%02d".format(t / 60, t % 60))
    }

    /** Clock time of an instant in [zone], in the user's format. */
    fun timeAt(at: java.time.Instant, zone: java.time.ZoneId): String {
        val z = at.clockIn(zone)
        return timeText(z.hour * 60 + z.minute)
    }

    /** Degrees with exactly two decimals, e.g. "259.39°" (Arabic-Indic numerals use the Arabic decimal separator). */
    fun degrees(d: Double): String {
        val s = String.format(Locale.US, "%.2f", d)
        // Left-to-right marks keep "°" and any sign beside the number inside Arabic sentences. (0.34: the nine with
        // Western digits write their own decimal mark, "259,39°" in German.)
        return LRM + (if (numerals == Numerals.ARABIC_INDIC) digits(s).replace('.', '٫') else other?.let { s.replace('.', it.decimalMark) } ?: s) + bidiJoin + "°" + LRM
    }

    /**
     * (0.32 bug hunt) What goes between a number and the sign or unit beside it ("°", "′", a minus) to keep them in
     * reading order inside an Arabic line: nothing for Western digits, a left-to-right mark for Arabic-Indic ones. To
     * Unicode's bidirectional rules Arabic-Indic digits are "Arabic numbers", and a unit after them, even inside
     * left-to-right marks, went to their left: the Qibla page read "°٢٥٩" for 259° (Western digits were right).
     */
    val bidiJoin: String get() = if (numerals == Numerals.ARABIC_INDIC) LRM else ""

    /**
     * (Polish hunt, 15 December 2026) [number] (already in the app's digits) and a degree sign on its right in every
     * line. [bidiJoin] alone is not enough where the line is laid out right to left whatever it holds (Compose's text in
     * an Arabic page): the weather read "°٢٢" for 22° everywhere with Arabic-Indic digits. Held in left-to-right marks
     * as [degrees] is; Western digits need nothing.
     */
    fun withDegree(number: String): String = if (numerals == Numerals.ARABIC_INDIC) LRM + number + LRM + "°" + LRM else number + "°"

    /** (Bug hunt, 10 December 2026) [n] percent in the language's own form: "٪" in Arabic, "50 %" with a fixed space in
     *  German, French and Russian (core_percent); before, a bare "%" was added at about two dozen places. */
    fun percent(n: Int): String = percentText(number(n))
    /** [number] (already written in the app's digits, perhaps with a decimal) as a percent, as [percent]. */
    fun percentText(number: String): String = other?.percent(number) ?: (number + percentSign)
    /** (Polish hunt, 16 December 2026) The sign alone, where a large figure and a smaller sign are set apart: Arabic's
     *  own "٪" (the weather wrote "%٠" for 0 % in Arabic). It follows the figure, so on a right-to-left line it stands
     *  on the figure's left, as Arabic writes "٥٠٪". */
    val percentSign: String get() = if (arabic) "٪" else "%"

    /** (Journeys, 25 December 2026) "+3", "−2", "0": a whole number with its sign, left of the figure in Arabic too ([ltrFigure]; it stood as "2-"). */
    fun signed(n: Int): String = if (n == 0) digits("0") else ltrFigure((if (n > 0) "+" else "−") + digits("${kotlin.math.abs(n)}"))

    /** Signed degrees: "+83.49°" / "−43.09°". */
    fun signedDegrees(d: Double): String = LRM + (if (d > 0) "+" else if (d < 0) "−" else "") + degrees(kotlin.math.abs(d))

    /** Whole kilometres with grouping, e.g. "1,633 km". */
    fun kilometres(km: Double): String {
        val s = String.format(Locale.US, "%,d", Math.round(km))
        // (0.34) In the nine with Western digits, the language's own thousands mark ("1.633 km" in German).
        val n = if (numerals == Numerals.ARABIC_INDIC) digits(s).replace(',', '٬') else other?.groupMark?.let { s.replace(',', it) } ?: s
        return other?.kilometres(n) ?: (n + if (arabic) " كم" else " km")
    }

    fun weekday(date: LocalDate): String = other?.weekday(date.dayOfWeek) ?: date.dayOfWeek.getDisplayName(TextStyle.FULL, locale)

    fun weekdayShort(d: DayOfWeek): String =
        if (other != null) other.weekday(d, short = true) else if (arabic) d.getDisplayName(TextStyle.FULL, locale) else d.getDisplayName(TextStyle.SHORT, locale).take(3)

    fun monthName(m: Month): String = other?.month(m, inDate = false) ?: m.getDisplayName(TextStyle.FULL_STANDALONE, locale)
        .let { if (it.firstOrNull()?.isDigit() == true) m.getDisplayName(TextStyle.FULL, locale) else it }

    fun monthShort(m: Month): String = if (other != null) other.month(m, inDate = false, short = true) else if (arabic) monthName(m) else m.getDisplayName(TextStyle.SHORT, locale)

    /** "4 November 2026" (numbers in the chosen numerals). */
    fun gregorianDate(date: LocalDate): String = other?.let { w -> w.date(number(date.dayOfMonth), w.month(date.month, inDate = true), number(date.year)) } ?:
        "${digits(date.dayOfMonth.toString())} ${monthName(date.month)} ${digits(date.year.toString())}"

    /**
     * (25 December 2026) A date with the short month, in the language's own order and marks: "8 Feb", German "8. Feb."; with
     * [weekday] "Mon 8 Feb", "Mo., 8. Feb.", Turkish "8 Şub Pzt"; with [year] "8 Feb 2027", Russian "8 февр. 2027 г.". The
     * screens each put it together as English does ("Mo. 8 Feb.").
     */
    fun shortDate(date: LocalDate, weekday: Boolean = false, year: Boolean = false): String {
        val day = number(date.dayOfMonth); val month = monthShort(date.month); val y = if (year) digits(date.year.toString()) else null
        val core = other?.shortDate(day, month, y) ?: listOfNotNull(day, month, y).joinToString(" ")
        return if (!weekday) core else other?.weekdayDate(weekdayShort(date.dayOfWeek), core) ?: "${weekdayShort(date.dayOfWeek)} $core"
    }

    fun monthYear(ym: YearMonth): String = other?.monthYear(monthName(ym.month), number(ym.year)) ?: "${monthName(ym.month)} ${digits(ym.year.toString())}"

    private companion object { const val LRM = "\u200E" }
}

/** Whether [text]'s first letter is written right to left (Arabic, Urdu); false with no letter. */
fun startsRightToLeft(text: String): Boolean = text.firstNotNullOfOrNull { ch ->
    when (Character.getDirectionality(ch)) {
        Character.DIRECTIONALITY_RIGHT_TO_LEFT, Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC -> true
        Character.DIRECTIONALITY_LEFT_TO_RIGHT -> false
        else -> null
    }
} ?: false

/**
 * (Polish hunt, 15 December 2026) [parts] joined with [sep] in a line read right to left ([rtl]) or left to right, each
 * part kept whole: a mark of the line's direction opens the line and stands on both sides of every part, so a number
 * at a part's start belongs to its own words, never to a neighbour in the other script. On an Arabic line a Latin place
 * name tore "1,633" from "كم إلى الكعبة" and turned "6 رجب 1448" round. (Unicode's isolates, FSI/RLI … PDI, were tried
 * first: Android 14 on the emulator laid them out as if they were not there.)
 */
fun bidiJoined(parts: List<String>, sep: String, rtl: Boolean): String {
    if (parts.size < 2) return parts.joinToString(sep)
    val m = if (rtl) "\u200F" else "\u200E"
    return m + parts.joinToString(sep) { m + it + m }
}

/**
 * (0.36) A short figure ("-3°", "−٣°", "-25") laid out left to right inside a right-to-left line, with a left-to-right
 * mark around each of its characters, as [Formatter.signedDegrees] does: a mark on each side holds Western digits, but
 * Arabic-Indic digits are numbers of their own kind and a minus beside them still went to the line's start ("°٣−").
 */
fun ltrFigure(s: String): String = buildString(s.length * 2 + 1) { append('\u200E'); for (ch in s) { append(ch); append('\u200E') } }

/**
 * "1 h 20 min", "35 min", and (polish hunt, 16 December 2026) "2 h" on a whole hour, not "2 h 0 min": the hours alone in
 * the alarms' own form (alarm_amount_h), in all 11 languages. In the user's numerals.
 */
fun spanText(res: android.content.res.Resources, f: Formatter, h: Long, m: Long): String = when {
    h <= 0L -> res.getString(com.noor.app.R.string.minutes_only, f.number(m.toInt()))
    m == 0L -> res.getString(com.noor.app.R.string.alarm_amount_h, f.number(h.toInt()))
    else -> res.getString(com.noor.app.R.string.hours_minutes, f.number(h.toInt()), f.number(m.toInt()))
}
