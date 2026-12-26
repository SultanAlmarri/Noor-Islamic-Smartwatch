package com.noor.prayer.text

import com.noor.prayer.GeoPoint
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.geo.clockIn
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.math.abs

/**
 * 0.34 (plan 2.12 point 3): the one formatter. The phone's `Formatter`, the watch's `WearText`, the alerts' `AlertText`
 * and the face's [com.noor.prayer.face.FaceText] each did this work with small differences; this writes what each of
 * them writes, in any [lang] whose [words] it is given, with the [digits] and the clock ([h24]) chosen. Numbers are
 * formatted here (never with the default locale, which can be the phone's: 0.9.8) and the words around them come from
 * [words]. Where the four differed, both behaviours are here under their own names (say so in the KDoc), so that
 * moving each onto this changes nothing; making them agree is a visible change, for later.
 */
class TextFormat(val lang: Lang, val digits: Digits, val h24: Boolean, val words: Words = Words.builtIn(lang)) {

    override fun equals(other: Any?): Boolean =
        this === other || (other is TextFormat && lang == other.lang && digits == other.digits && h24 == other.h24 && words == other.words)
    override fun hashCode(): Int = ((lang.hashCode() * 31 + digits.hashCode()) * 31 + h24.hashCode()) * 31 + words.hashCode()

    /** "0".."59" and "00".."59" in the chosen digits, made once, so a frame can ask for them without allocating. */
    private val one: Array<String> by lazy(LazyThreadSafetyMode.PUBLICATION) { Array(60) { digits(it.toString()) } }
    private val two: Array<String> by lazy(LazyThreadSafetyMode.PUBLICATION) { Array(60) { digits(String.format(Locale.ROOT, "%02d", it)) } }

    // ---- Numbers ----

    /** [s] with every decimal digit, of whatever script produced it, in the chosen digits. */
    fun digits(s: String): String = digits.write(s)

    fun number(n: Int): String = digits(n.toString())
    fun number(n: Long): String = digits(n.toString())

    /** "05"/"٠٥" (0..59), without allocating. */
    fun twoDigits(n: Int): String = two[n.coerceIn(0, 59)]

    /**
     * In one of the nine (0.34) with Western digits, the language's own marks decide ("1.633 km" in German, "259,39°");
     * English, Arabic and any non-Western digits keep the digits' own marks, as 0.33 wrote them.
     */
    private val ownMarks: Boolean get() = digits == Digits.WESTERN && lang != Langs.EN && lang != Langs.AR

    /** "1,234", "١٬٢٣٤" (the digits' own thousands mark); "1.234" in German (the language's, [ownMarks]). */
    fun grouped(n: Long): String {
        val s = String.format(Locale.ROOT, "%,d", n)
        val group = if (ownMarks) words.groupMark ?: digits.group else digits.group
        return if (group == ',') digits(s) else digits(s).replace(',', group)
    }

    /** The twelve numerals of a dial. */
    val numerals: List<String> by lazy(LazyThreadSafetyMode.PUBLICATION) { (1..12).map { digits(it.toString()) } }

    // ---- Clock ----

    /** The hour as the clock shows it: 0..23, or 1..12. */
    fun hour(h: Int): Int = if (h24) h else (h + 11) % 12 + 1

    /** "5:09" or "05:09" (24 h), without AM/PM. */
    fun hhmm(h: Int, m: Int): String = (if (h24) two[h.coerceIn(0, 23)] else one[hour(h)]) + ":" + two[m.coerceIn(0, 59)]

    /** "AM"/"PM", "ص"/"م" for an hour of the day (0..23). */
    fun ampm(h: Int): String = words.dayPeriod(h)

    /** The phone's `Formatter.time`: minutes after midnight to "5:09" and "AM", or "05:09" and null. */
    fun time(minutes: Int): Pair<String, String?> {
        val m = ((minutes % 1440) + 1440) % 1440
        val h = m / 60
        return hhmm(h, m % 60) to (if (h24) null else ampm(h))
    }

    /** "5:09 AM", "05:09", "٥:٠٩ ص". */
    fun timeText(minutes: Int): String = time(minutes).let { (t, s) -> if (s == null) t else "$t $s" }

    /** A time of day: "3:14 PM", "15:14", "٣:١٤ م". */
    fun clock(t: LocalDateTime): String = hhmm(t.hour, t.minute) + (if (h24) "" else " " + ampm(t.hour))

    fun clock(t: ZonedDateTime): String = clock(t.toLocalDateTime())

    fun clock(at: Instant, zone: ZoneId): String = clock(at.clockIn(zone))

    /** Without AM/PM, for tight places: "3:14", "15:14". */
    fun clockShort(at: Instant, zone: ZoneId): String = at.clockIn(zone).let { hhmm(it.hour, it.minute) }

    // ---- Durations ----

    /** A live countdown: "1:23:07", or "23:07" / "3:07" under an hour (minutes not padded). */
    fun countdown(d: Duration): String {
        val total = maxOf(0L, d.seconds)
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return digits(if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%d:%02d", m, s))
    }

    /** The home screen's and the notification's countdown: "1:23:07", or "03:07" under an hour (as Android's Chronometer). */
    fun timer(d: Duration): String {
        val total = maxOf(0L, d.seconds)
        val h = total / 3600; val m = (total % 3600) / 60; val s = total % 60
        return digits(if (h > 0) String.format(Locale.ROOT, "%d:%02d:%02d", h, m, s) else String.format(Locale.ROOT, "%02d:%02d", m, s))
    }

    /** Whole hours and minutes, rounded up to the minute. */
    fun hoursMinutes(d: Duration): Pair<Long, Long> {
        val total = (maxOf(0L, d.seconds) + 59) / 60
        return total / 60 to total % 60
    }

    /** Rounded up to the minute: "1 h 23 min", "2 h", "7 min", "١ س ٢٣ د" (the watch's `WearText.remaining`). */
    fun span(d: Duration): String {
        val (h, m) = hoursMinutes(d)
        return when {
            h == 0L -> words.minutes(number(m))
            m == 0L -> words.hours(number(h))   // (16 December 2026) not "2 h 0 min"
            else -> words.hoursMinutes(number(h), number(m))
        }
    }

    /** "in 1 h 23 min", "بعد ١ س ٢٣ د" (the face's countdown). */
    fun remaining(d: Duration): String = words.inTime(span(d))

    /** "1:23", or "23 min"/"٢٣ د" under an hour. */
    fun spanShort(d: Duration): String {
        val (h, m) = hoursMinutes(d)
        return if (h > 0) digits("$h:") + two[m.toInt()] else words.minutes(number(m))
    }

    /**
     * The length of a sound: "0.5 s", "22 s", "3:05". As the phone has always written it, the decimal mark is the
     * *language's* ("٠٫٥ ث" in Arabic, also with Western digits), unlike [degrees], where it is the digits'.
     */
    fun soundLength(seconds: Double): String {
        if (seconds < 1.0) return words.seconds(digits(String.format(Locale.ENGLISH, "%.1f", seconds)).replace('.', words.decimalMark))
        val t = Math.round(seconds).coerceAtLeast(1)
        return if (t < 60) words.seconds(number(t)) else digits(String.format(Locale.ROOT, "%d:%02d", t / 60, t % 60))
    }

    // ---- Names ----

    fun prayer(p: Prayer, form: NameForm = NameForm.NAME): String = words.prayer(p, form)

    /** Dhuhr on a Friday is Jumu'ah. */
    fun prayer(p: Prayer, date: LocalDate, form: NameForm = NameForm.NAME): String =
        if (p == Prayer.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY) words.jumuah(form) else words.prayer(p, form)

    fun event(e: IslamicEvent): String = words.event(e)

    // ---- Dates ----

    fun weekday(d: DayOfWeek, short: Boolean = false): String = words.weekday(d, short)
    fun weekday(date: LocalDate, short: Boolean = false): String = words.weekday(date.dayOfWeek, short)

    /** A month standing alone ("November"; the phone's `monthName`). */
    fun monthName(m: Month): String = words.month(m, inDate = false)

    /** "Nov", "نوفمبر". */
    fun monthShort(m: Month): String = words.month(m, inDate = false, short = true)

    /**
     * A Gregorian date: "4 November 2026"; with [weekday] "Wednesday 4 November 2026"; [short] names "Wed 4 Nov"
     * (Arabic has no short names); [year] false leaves the year out.
     */
    fun date(d: LocalDate, weekday: Boolean = false, short: Boolean = false, year: Boolean = true): String {
        val day = number(d.dayOfMonth); val month = words.month(d.month, inDate = true, short = short); val y = if (year) number(d.year) else null
        val core = if (short) words.shortDate(day, month, y) else words.date(day, month, y)
        return if (weekday) words.weekdayDate(words.weekday(d.dayOfWeek, short), core) else core
    }

    /** "November 2026". */
    fun monthYear(ym: YearMonth): String = words.monthYear(monthName(ym.month), number(ym.year))

    /**
     * The watch's span of days: "24–26 Nov", or "30 Nov – 2 Dec" across months, with the year when it is not
     * [today]'s; a single day as `date(a, weekday = true, short = true, year = …)`.
     */
    fun dateRange(a: LocalDate, b: LocalDate, today: LocalDate): String {
        if (a == b) return date(a, weekday = true, short = true, year = a.year != today.year)
        val year = if (b.year != today.year) number(b.year) else null
        val ma = words.month(a.month, inDate = true, short = true)
        return if (a.month == b.month && a.year == b.year) words.dayRange(number(a.dayOfMonth), number(b.dayOfMonth), ma, year)
        else words.dateRange(words.shortDate(number(a.dayOfMonth), ma, null), words.shortDate(number(b.dayOfMonth), words.month(b.month, inDate = true, short = true), null), year)
    }

    fun hijriMonth(month: Int, short: Boolean = false): String = if (short) digits(words.hijriMonth(month, true)) else words.hijriMonth(month)

    /** "25 Jumada al-Ula 1448"; [era] adds " AH"/" هـ"; [year] false leaves the year out (the face). */
    fun hijri(h: HijriDate, year: Boolean = true, era: Boolean = false): String =
        words.hijriDate(number(h.day), words.hijriMonth(h.month), if (year) number(h.year) else null, era)

    // ---- Angles, distances, shares ----

    /** What keeps a sign or unit beside a number in reading order in a right-to-left line: a left-to-right mark after "Arabic numbers". */
    val bidiJoin: String get() = if (digits.arabicNumber) LRM else ""

    /** The phone's degrees, two decimals, in left-to-right marks: "259.39°", "٢٥٩٫٣٩°" (the digits' own decimal mark). */
    fun degrees(d: Double): String {
        val s = String.format(Locale.US, "%.2f", d)
        return LRM + digits(s).replace('.', if (ownMarks) words.decimalMark else digits.decimal) + bidiJoin + "°" + LRM
    }

    /** "+83.49°" / "−43.09°". */
    fun signedDegrees(d: Double): String = LRM + (if (d > 0) "+" else if (d < 0) "−" else "") + degrees(abs(d))

    /** The watch's bearing in whole degrees round the circle (359.6° is 0°, never 360°), as one left-to-right run: "⁦258°⁩". */
    fun bearing(value: Double): String = LRI + digits(Math.round(value).mod(360L).toString()) + "°" + PDI

    /** The face's bearing, rounded as `%.0f` rounds (it is not wrapped: 359.6° is "360°"): "⁦258°⁩". */
    fun bearingRounded(deg: Float): String = LRI + digits(String.format(Locale.ROOT, "%.0f", deg)) + "°" + PDI

    /** The face's "Qibla 258°". */
    fun qibla(deg: Double): String = words.qiblaBearing(LRI + digits(String.format(Locale.ROOT, "%.0f", deg)) + "°" + PDI)

    /** "1,633 km", "١٬٦٣٣ كم". */
    fun kilometres(km: Double): String = words.kilometres(grouped(Math.round(km)))

    /** A share of 0..1 as a whole percent: "85%", "٨٥٪". */
    fun percent(level: Float): String = words.percent(digits(String.format(Locale.ROOT, "%.0f", level * 100)))

    /**
     * "25.20480° N, 55.27080° E" with the language's cardinal letters, five decimals (about a metre). The digits are
     * always Western, as `Coordinates.format` writes them (what maps and GPS apps accept).
     */
    fun coordinates(p: GeoPoint): String {
        val c = words.compass
        val ns = if (p.latitude >= 0) c[0] else c[2]
        val ew = if (p.longitude >= 0) c[1] else c[3]
        return String.format(Locale.ROOT, "%.5f° %s, %.5f° %s", abs(p.latitude), ns, abs(p.longitude), ew)
    }

    val listComma: String get() = words.listComma

    companion object {
        const val LRM = "‎"
        const val LRI = "⁦"
        const val PDI = "⁩"

        /** As 0.33's formatters are built: English or Arabic, Western or Arabic-Indic digits, 12 or 24 h. */
        fun of(arabic: Boolean, arabicDigits: Boolean, h24: Boolean, words: Words? = null): TextFormat {
            val lang = if (arabic) Langs.AR else Langs.EN
            return TextFormat(lang, if (arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN, h24, words ?: Words.builtIn(lang))
        }
    }
}
