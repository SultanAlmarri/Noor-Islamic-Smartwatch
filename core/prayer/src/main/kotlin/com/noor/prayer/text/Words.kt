package com.noor.prayer.text

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.calendar.IslamicEvent
import java.time.DayOfWeek
import java.time.Month

/**
 * Which form of a prayer's name a sentence needs (plan 1.4, "grammatical case"): the name alone, or as it stands in
 * "before ..." and "after ...". English and Arabic use the name in all three; Russian, Turkish and Bengali will not.
 */
enum class NameForm { NAME, BEFORE, AFTER }

/**
 * 0.34 (plan 2.12 point 2): every word `core` needs, and every way it joins words, in one language. Numbers reach it
 * already written in the chosen digits ([TextFormat] does that), so a language decides only the words and their
 * order: "in 1 h 23 min" in English, "1 sa 23 dk sonra" in Turkish.
 *
 * The apps will implement it from Android resources (a `strings_core.xml` per language in `shared`); `core` keeps the
 * two built-in ones below ([EnglishWords], [ArabicWords]) for its own tests and as the last fallback. They write
 * exactly what 0.33 writes (tests: `TextFormatTest`, and in the app, watch and alerts modules the comparisons with
 * `Formatter`, `WearText` and `AlertText`). [Prayer.en]/[Prayer.ar], [HijriDate.MONTHS_EN] and the other pairs stay
 * as they are (tests, logs and the wire use them).
 */
interface Words {
    /** The language these words are in. */
    val lang: Lang

    fun prayer(p: Prayer, form: NameForm = NameForm.NAME, short: Boolean = false): String

    /** Dhuhr's name on a Friday. */
    fun jumuah(form: NameForm = NameForm.NAME, short: Boolean = false): String

    /** A Hijri month (1..12). [short]: unambiguous and short; any digit in it is written in the chosen digits. */
    fun hijriMonth(month: Int, short: Boolean = false): String

    fun weekday(d: DayOfWeek, short: Boolean = false): String

    /** A Gregorian month: [inDate] the form it takes inside a date ("4 ноября"), else the form it takes alone ("ноябрь"). */
    fun month(m: Month, inDate: Boolean, short: Boolean = false): String

    fun event(e: IslamicEvent): String

    fun ampm(pm: Boolean): String

    /**
     * (Polish hunt, 15 December 2026) What a 12-hour time is followed by at hour [h] (0..23): the language's AM or PM,
     * or, where it says the time of day instead (Urdu: CLDR gives Urdu no AM/PM of its own, only the Latin "AM"/"PM",
     * and these periods), the period's word. Every 12-hour time of every app asks this.
     */
    fun dayPeriod(h: Int): String = ampm(h >= 12)

    /** A span of time: "1 h 23 min" ([hours] and [minutes] already in the chosen digits). */
    fun hoursMinutes(hours: String, minutes: String): String

    /**
     * (Polish hunt, 16 December 2026) A whole number of hours: "2 h", "٢ س", "2 گھنٹے". Not a wording of its own: the
     * [hoursMinutes] form cut before its minutes ([hoursOnly]), so a whole hour is no longer "2 h 0 min".
     */
    fun hours(hours: String): String = hoursOnly(hoursMinutes(hours, MINUTES_MARK))

    /** "23 min". */
    fun minutes(minutes: String): String

    /** "in 1 h 23 min" from "1 h 23 min". */
    fun inTime(span: String): String

    /** Plan 2.12's `remaining`: "in 1 h 23 min". */
    fun remaining(hours: String?, minutes: String): String = inTime(if (hours == null) minutes(minutes) else hoursMinutes(hours, minutes))

    /** A sound's length: "22 s". */
    fun seconds(value: String): String

    fun kilometres(value: String): String

    fun percent(value: String): String

    /** "4 November 2026", or "4 November" when [year] is null. */
    fun date(day: String, month: String, year: String?): String

    /** The same with a short month: "8 Feb 2027", "8 Feb" (Spanish "8 feb.", without the "de" of a date in full). */
    fun shortDate(day: String, month: String, year: String?): String = date(day, month, year)

    /** "Thursday 4 November 2026" from the weekday and a [date]. */
    fun weekdayDate(weekday: String, date: String): String

    /** "November 2026". */
    fun monthYear(month: String, year: String): String

    /** Days of one month: "24–26 Nov", with the year when given. */
    fun dayRange(from: String, to: String, month: String, year: String?): String

    /** Across months: "30 Nov – 2 Dec" ([from] and [to] made by [date] without a year), with the year when given. */
    fun dateRange(from: String, to: String, year: String?): String

    /** "25 Jumada al-Ula 1448", with the era when [era] ("… AH"); "25 Jumada al-Ula" when [year] is null. */
    fun hijriDate(day: String, month: String, year: String?, era: Boolean): String

    /** Between the items of a list. */
    val listComma: String

    /** The language's own decimal mark, where the language and not the digits decide it (a sound's length). */
    val decimalMark: Char

    /** (0.34) The language's own thousands mark with Western digits ("." in German); null: the digits' own (English, Arabic). */
    val groupMark: Char? get() = null

    val qibla: String

    /** "Qibla 258°" from the bearing already written ("258°"). */
    fun qiblaBearing(bearing: String): String

    /** The four cardinal letters: north, east, south, west. */
    val compass: List<String>

    val appName: String

    /** Shown where prayer information would be when the watch has no place yet. */
    val openApp: String

    /** 0.38: "Tomorrow": said with times that are the next day's. */
    val tomorrow: String

    /** The heart rate's unit. */
    val heartUnit: String

    /** The steps' unit. */
    val stepsUnit: String

    /** (0.34) The steps' unit beside [count] steps, in the language's plural ("шаг", "шага", "шагов"); English and Arabic: [stepsUnit]. */
    fun stepsUnit(count: Int): String = stepsUnit

    companion object {
        /** Stands for the minutes' number in a span to be cut by [hoursOnly]. */
        const val MINUTES_MARK = "\u0002"

        /**
         * A span written with [MINUTES_MARK] for its minutes, cut before them: everything up to the last space (or
         * no-break space) before the mark, so "2 h ␂ min" is "2 h" and Arabic's "٢ س و␂ د" is "٢ س". A span whose
         * minutes come first (no language so far) is left whole, with "0" for its minutes.
         */
        fun hoursOnly(marked: String): String {
            val at = marked.indexOf(MINUTES_MARK)
            if (at < 0) return marked
            val head = marked.substring(0, at)
            val cut = head.indexOfLast { it == ' ' || it == '\u00A0' }
            return if (cut <= 0) marked.replace(MINUTES_MARK, "0") else head.substring(0, cut).trimEnd(' ', '\u00A0')
        }

        /** The built-in words for [lang]: Arabic for Arabic, English for every other language (the last fallback). */
        fun builtIn(lang: Lang): Words = if (lang == Langs.AR) ArabicWords.STANDARD else EnglishWords

        /**
         * 0.34: where the words of the other languages come from. The apps install it once at start
         * (`com.noor.shared.CoreWords.install`: the `strings_core.xml` of each language); `core` has no resources.
         * Never asked for English or Arabic, whose words stay the built-in ones (exactly 0.33's).
         */
        @Volatile var provider: ((Lang) -> Words?)? = null

        /**
         * The words for [lang]: English and Arabic built in (as 0.33), every other language from [provider], or the
         * English words when there is none (core's own tests, a JVM without resources).
         */
        fun of(lang: Lang): Words = when (lang) {
            Langs.EN -> EnglishWords
            Langs.AR -> ArabicWords.STANDARD
            else -> provider?.invoke(lang) ?: EnglishWords
        }
    }
}

/** English, exactly as 0.33 writes it. */
object EnglishWords : Words {
    override val lang: Lang get() = Langs.EN

    override fun prayer(p: Prayer, form: NameForm, short: Boolean): String = p.en
    override fun jumuah(form: NameForm, short: Boolean): String = "Jumu’ah"

    override fun hijriMonth(month: Int, short: Boolean): String = if (short) HIJRI_SHORT[month - 1] else HijriDate.MONTHS_EN[month - 1]

    override fun weekday(d: DayOfWeek, short: Boolean): String = (if (short) WEEKDAYS_SHORT else WEEKDAYS)[d.value - 1]
    override fun month(m: Month, inDate: Boolean, short: Boolean): String = (if (short) MONTHS_SHORT else MONTHS)[m.value - 1]

    override fun event(e: IslamicEvent): String = e.en
    override fun ampm(pm: Boolean): String = if (pm) "PM" else "AM"

    override fun hoursMinutes(hours: String, minutes: String): String = "$hours h $minutes min"
    override fun minutes(minutes: String): String = "$minutes min"
    override fun inTime(span: String): String = "in $span"
    override fun seconds(value: String): String = "$value s"
    override fun kilometres(value: String): String = "$value km"
    override fun percent(value: String): String = "$value%"

    override fun date(day: String, month: String, year: String?): String = if (year == null) "$day $month" else "$day $month $year"
    override fun weekdayDate(weekday: String, date: String): String = "$weekday $date"
    override fun monthYear(month: String, year: String): String = "$month $year"
    override fun dayRange(from: String, to: String, month: String, year: String?): String = "$from–$to $month" + (year?.let { " $it" } ?: "")
    override fun dateRange(from: String, to: String, year: String?): String = "$from – $to" + (year?.let { " $it" } ?: "")
    override fun hijriDate(day: String, month: String, year: String?, era: Boolean): String =
        "$day $month" + (year?.let { " $it" } ?: "") + (if (era && year != null) " AH" else "")

    override val listComma: String get() = ", "
    override val decimalMark: Char get() = '.'
    override val qibla: String get() = "Qibla"
    override fun qiblaBearing(bearing: String): String = "Qibla $bearing"
    override val compass: List<String> = listOf("N", "E", "S", "W")
    override val appName: String get() = "Minhad"
    override val openApp: String get() = "Open Minhad"
    override val tomorrow: String get() = "Tomorrow"
    override val heartUnit: String get() = "bpm"
    override val stepsUnit: String get() = "steps"

    /** Weekdays, Monday first. */
    val WEEKDAYS = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
    val WEEKDAYS_SHORT = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")
    val MONTHS = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
    /** As Java's and Android's English data abbreviate them (the phone's and the watch's short dates). */
    val MONTHS_SHORT = listOf("Jan", "Feb", "Mar", "Apr", "May", "Jun", "Jul", "Aug", "Sep", "Oct", "Nov", "Dec")
    /** The phone's calendar's short Hijri months (0.30), unambiguous: the two Rabi's, the two Jumadas, the two Dhu al-. */
    val HIJRI_SHORT = listOf("Muh.", "Safar", "Rab. I", "Rab. II", "Jum. I", "Jum. II", "Rajab", "Sha‘b.", "Ram.", "Shaw.", "Dhul-Q.", "Dhul-H.")
}

/**
 * Arabic, exactly as 0.33 writes it. [STANDARD] is the phone's, the watch's and the alerts' (whose weekdays come from
 * the platform's Arabic data: الاثنين); [FACE] is Minhad Studio's face, whose own table has always written Monday
 * with a hamza (الإثنين). Both spellings are correct; making them one is a visible change, left to the owner (notes).
 */
class ArabicWords private constructor(private val monday: String) : Words {
    override val lang: Lang get() = Langs.AR

    override fun prayer(p: Prayer, form: NameForm, short: Boolean): String = p.ar
    override fun jumuah(form: NameForm, short: Boolean): String = "الجمعة"

    override fun hijriMonth(month: Int, short: Boolean): String = if (short) HIJRI_SHORT[month - 1] else HijriDate.MONTHS_AR[month - 1]

    // Arabic has no short weekdays or months: the platform's abbreviated ones are the full names.
    override fun weekday(d: DayOfWeek, short: Boolean): String = if (d == DayOfWeek.MONDAY) monday else WEEKDAYS[d.value - 1]
    override fun month(m: Month, inDate: Boolean, short: Boolean): String = MONTHS[m.value - 1]

    override fun event(e: IslamicEvent): String = e.ar
    override fun ampm(pm: Boolean): String = if (pm) "م" else "ص"

    override fun hoursMinutes(hours: String, minutes: String): String = "$hours س $minutes د"
    override fun minutes(minutes: String): String = "$minutes د"
    override fun inTime(span: String): String = "بعد $span"
    override fun seconds(value: String): String = "$value ث"
    override fun kilometres(value: String): String = "$value كم"
    override fun percent(value: String): String = "$value٪"

    override fun date(day: String, month: String, year: String?): String = if (year == null) "$day $month" else "$day $month $year"
    override fun weekdayDate(weekday: String, date: String): String = "$weekday $date"
    override fun monthYear(month: String, year: String): String = "$month $year"
    override fun dayRange(from: String, to: String, month: String, year: String?): String = "$from–$to $month" + (year?.let { " $it" } ?: "")
    override fun dateRange(from: String, to: String, year: String?): String = "$from – $to" + (year?.let { " $it" } ?: "")
    override fun hijriDate(day: String, month: String, year: String?, era: Boolean): String =
        "$day $month" + (year?.let { " $it" } ?: "") + (if (era && year != null) " هـ" else "")

    override val listComma: String get() = "، "
    override val decimalMark: Char get() = '٫'
    override val qibla: String get() = "القبلة"
    override fun qiblaBearing(bearing: String): String = "القبلة $bearing"
    override val compass: List<String> = listOf("ش", "ق", "ج", "غ")
    override val appName: String get() = "منهاد"
    override val openApp: String get() = "افتح منهاد"
    override val tomorrow: String get() = "غدًا"
    override val heartUnit: String get() = "ن/د"
    override val stepsUnit: String get() = "خطوة"

    companion object {
        /** The phone's, the watch's and the alerts' Arabic. */
        val STANDARD = ArabicWords("الاثنين")
        /** Minhad Studio's face's Arabic (Monday with a hamza, as its own table has always had it). */
        val FACE = ArabicWords("الإثنين")

        /** Weekdays, Monday first (Monday as the platform writes it; [FACE] writes it with a hamza). */
        val WEEKDAYS = listOf("الاثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")
        val MONTHS = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
        /** The phone's calendar's short Hijri months; "1" and "2" are written in the chosen digits. */
        val HIJRI_SHORT = listOf("محرّم", "صفر", "ربيع 1", "ربيع 2", "جمادى 1", "جمادى 2", "رجب", "شعبان", "رمضان", "شوّال", "القعدة", "الحجة")
    }
}
