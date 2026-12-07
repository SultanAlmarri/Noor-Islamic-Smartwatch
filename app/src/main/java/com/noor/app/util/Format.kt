package com.noor.app.util

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.util.Locale

/**
 * Text formatting with numerals chosen independently of the language (as on the watch face).
 *
 * 0.34 step E (docs/LANGUAGES_PLAN.md 2.12 point 3): a thin face of `core`'s [TextFormat], in the app's [lang] (from
 * [AppLang]) with the words [AppLang.words] gives it (the platform's month and weekday names, as 0.33 took them).
 * Every function writes exactly what 0.33's wrote (`FormatterTextFormatTest` compares it with a frozen copy of 0.33's
 * Formatter over about nine million cases). New code may ask [text] directly. (Immutable: every field follows from the
 * three in [equals]; so Compose skips a row handed an equal formatter, as it did when the fields were a Boolean and
 * two enums.)
 */
@androidx.compose.runtime.Immutable
class Formatter(val lang: Lang, private val numerals: Numerals, private val timeFormat: TimeFormat) {

    /** 0.33's constructor: English or Arabic. Kept for the widgets and the countdown notification until plan step F. */
    constructor(arabic: Boolean, numerals: Numerals, timeFormat: TimeFormat) : this(if (arabic) Langs.AR else Langs.EN, numerals, timeFormat)

    /** The words of [lang] the app shows. */
    val words: Words = AppLang.words(lang)

    /** The one formatter, in [lang], with the digits and the clock chosen in Minhad. */
    val text: TextFormat = TextFormat(lang, if (numerals == Numerals.ARABIC_INDIC) Digits.ARABIC_INDIC else Digits.WESTERN, timeFormat == TimeFormat.H24, words)

    /** Only for the widgets and the countdown notification, still on 0.33's Boolean until plan step F: nothing else asks it. */
    val arabic: Boolean get() = lang.legacyArabic

    // (0.33) Two formatters for the same language, digits and clock write the same text: they are equal. Most pages
    // make a new one each time they are composed (Settings, the Adhan tab's pages, the location pages, the watch's);
    // compared as two different objects, it made every row and card it was handed to look changed, so each was
    // composed again whenever anything on its page changed. (The home screen, the timetable, the Qibla, the Moon
    // and the times of du'a already kept theirs.)
    override fun equals(other: Any?): Boolean = this === other || (other is Formatter && lang == other.lang && numerals == other.numerals && timeFormat == other.timeFormat)
    override fun hashCode(): Int = (lang.hashCode() * 31 + numerals.hashCode()) * 31 + timeFormat.hashCode()

    /**
     * The digits chosen in Noor, whatever produced [s]: String.format and friends write the process's default
     * locale's digits, which can be the phone's (Arabic-Indic or Persian on a phone in Arabic or Persian) even with
     * Noor in English; an Android 15 emulator set to Arabic showed the notification's countdown that way (0.9.8).
     * (0.32 bug hunt: any decimal digit, not only Western, Arabic-Indic and Persian: a phone in Bengali, Marathi or
     * Burmese had String.format write its own digits.)
     */
    fun digits(s: String): String = text.digits(s)

    /** Minutes after midnight -> "5:09" + suffix, or "05:09". */
    fun time(minutes: Int): Pair<String, String?> = text.time(minutes)

    fun timeText(minutes: Int): String = text.timeText(minutes)

    /** Live countdown h:mm:ss (or m:ss under an hour). */
    fun countdown(d: Duration): String = text.countdown(d)

    /**
     * The prayer countdown on the home screen and in the notification (0.9.7): h:mm:ss, or mm:ss under an hour, exactly
     * as Android's own Chronometer writes it in the notification, so the two always read alike.
     */
    fun timer(d: Duration): String = text.timer(d)

    fun hoursMinutes(d: Duration): Pair<Long, Long> = text.hoursMinutes(d)

    /** "Wednesday 4 November 2026" (numbers in the chosen numerals). */
    fun gregorian(date: LocalDate): String = text.date(date, weekday = true)

    /** "25 Jumada al-Ula 1448 AH". */
    fun hijri(h: HijriDate): String = text.hijri(h, era = true)

    fun prayerName(p: Prayer): String = text.prayer(p)

    /** Dhuhr is shown as Jumu'ah on Fridays. */
    fun prayerName(p: Prayer, date: LocalDate): String = text.prayer(p, date)

    /** The platform's locale for [lang] (the week's first day, the narrow weekday letters, collation). */
    val locale: Locale get() = lang.locale

    fun number(n: Int): String = text.number(n)

    /** Length of a sound: "0.5 s", "22 s", "3:05". */
    fun duration(seconds: Double): String = text.soundLength(seconds)

    /** Clock time of an instant in [zone], in the user's format. */
    fun timeAt(at: java.time.Instant, zone: java.time.ZoneId): String = text.clock(at, zone)

    /** Degrees with exactly two decimals, e.g. "259.39°" (Arabic-Indic numerals use the Arabic decimal separator). */
    fun degrees(d: Double): String = text.degrees(d)

    /**
     * (0.32 bug hunt) What goes between a number and the sign or unit beside it ("°", "′", a minus) to keep them in
     * reading order inside an Arabic line: nothing for Western digits, a left-to-right mark for Arabic-Indic ones. To
     * Unicode's bidirectional rules Arabic-Indic digits are "Arabic numbers", and a unit after them, even inside
     * left-to-right marks, went to their left: the Qibla page read "°٢٥٩" for 259° (Western digits were right).
     */
    val bidiJoin: String get() = text.bidiJoin

    /** Signed degrees: "+83.49°" / "−43.09°". */
    fun signedDegrees(d: Double): String = text.signedDegrees(d)

    /** Whole kilometres with grouping, e.g. "1,633 km". */
    fun kilometres(km: Double): String = text.kilometres(km)

    /** A whole percent: "85%", "٨٥٪". */
    fun percent(n: Int): String = words.percent(number(n))

    fun weekday(date: LocalDate): String = text.weekday(date)

    /** A weekday over a calendar's column: "Mon"; in a language without short names (Arabic), the full name. */
    fun weekdayShort(d: DayOfWeek): String = text.weekday(d, short = true)

    fun monthName(m: Month): String = text.monthName(m)

    fun monthShort(m: Month): String = text.monthShort(m)

    /** "4 November 2026" (numbers in the chosen numerals; the month as it stands alone, as 0.33 wrote it). */
    fun gregorianDate(date: LocalDate): String = words.date(number(date.dayOfMonth), monthName(date.month), number(date.year))

    /** "4 November" (the month as it stands alone, as 0.33 wrote it). */
    fun dayMonth(date: LocalDate): String = words.date(number(date.dayOfMonth), monthName(date.month), null)

    fun monthYear(ym: YearMonth): String = text.monthYear(ym)
}
