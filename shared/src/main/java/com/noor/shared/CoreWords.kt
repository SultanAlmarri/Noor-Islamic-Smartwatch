package com.noor.shared

import android.content.Context
import android.content.res.Configuration
import android.content.res.Resources
import com.noor.prayer.Prayer
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.prayer.text.NameForm
import com.noor.prayer.text.Words
import java.time.DayOfWeek
import java.time.Month
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * 0.34: the words `core` writes ([Words]: prayer names, months, weekdays, "in 1 h 23 min", dates...) for the languages
 * other than English and Arabic, read from `strings_core.xml` in that language (this module's resources, which both
 * apps carry). English and Arabic keep `core`'s built-in words, exactly 0.33's; `values/` and `values-ar/` hold the
 * same texts (`CoreWordsTest`).
 */
object CoreWords {
    private val cache = ConcurrentHashMap<String, Words>()

    /** Installs [Words.provider] once, from the application's context (both apps' `Application.onCreate`). */
    fun install(context: Context) {
        val app = context.applicationContext ?: context
        if (Words.provider != null) return
        Words.provider = { lang -> of(app, lang) }
    }

    /** [lang]'s words: the built-in ones for English and Arabic, else the language's resources. */
    fun of(context: Context, lang: Lang): Words = when (lang) {
        Langs.EN, Langs.AR -> Words.of(lang)
        // (A translation that cannot be read, an array of the wrong length, never stops the app: English words then.
        // CoreWordsTest reads every shipped language, so it fails before such a file ships.)
        else -> cache.getOrPut(lang.tag) { runCatching { ResWords(localized(context, lang).resources, lang) }.getOrElse { com.noor.prayer.text.EnglishWords } }
    }

    /** The words of the language a [locale] speaks, among the shipped ones (English when it is none of them). */
    fun forLocale(context: Context, locale: Locale): Words = of(context, Langs.of(locale.language, Locale.ENGLISH))

    /** A context whose resources are in [lang] (its direction too). */
    fun localized(context: Context, lang: Lang): Context {
        val conf = Configuration(context.resources.configuration)
        val locale = Locale.forLanguageTag(lang.tag)
        conf.setLocale(locale); conf.setLayoutDirection(locale)
        return context.createConfigurationContext(conf)
    }

    /** The Hijri eras written so far ("AH", "هـ" and those of the languages read), for code that trims a date's era. */
    fun eras(): List<String> = listOf("AH", "هـ") + cache.values.mapNotNull { (it as? ResWords)?.era }

    /** [hijri] without its era at the end, if it has one ("1448 AH" → "1448"). */
    fun withoutEra(hijri: String): String = eraSuffix(hijri)?.let { hijri.removeSuffix(it) } ?: hijri

    /** (0.34 review) The era at the end of [hijri] with the space before it, a plain or a no-break one (the nine keep it with the year). */
    private fun eraSuffix(hijri: String): String? =
        eras().firstNotNullOfOrNull { e -> listOf(" $e", "\u00a0$e").firstOrNull { hijri.endsWith(it) } }

    /** [hijri] with a no-break space before its era, so the year and era are never broken apart. */
    fun eraKept(hijri: String): String = eraSuffix(hijri)?.let { hijri.removeSuffix(it) + "\u00a0" + it.drop(1) } ?: hijri

    /** The name Rule 9 shows for a place in IL (and in PS), in [lang]. */
    fun palestine(context: Context, lang: Lang): String = when (lang) {
        Langs.EN -> "Palestine"
        Langs.AR -> "فلسطين"
        else -> localized(context, lang).getString(R.string.core_palestine)
    }
}

/** [Words] from `strings_core.xml` in [lang] ([res] already localized). Read once: every value is kept. */
class ResWords(private val res: Resources, override val lang: Lang) : Words {
    private fun arr(id: Int, n: Int): List<String> = res.getStringArray(id).toList().also { require(it.size == n) { "${lang.tag}: array of ${it.size}, $n wanted" } }

    private val prayers = arr(R.array.core_prayers, 6)
    private val jumuah = res.getString(R.string.core_jumuah)
    /**
     * The short forms. A translation without them yet gets the English ones from `values/`: then its own full names
     * stand in for them (never English short names under a translated full name).
     */
    // (0.34 review) Read as given: every language writes its short names (German's "Shuruq" equals English's, which the
    // "not translated" test below took for a missing translation, so the cut "Sonnenaufgang" stood in the alarm's wheel).
    private val prayersShort = arr(R.array.core_prayers_short, 6)
    private val jumuahShort = res.getString(R.string.core_jumuah_short)
    /** After "until", "before", "after" (Russian's genitive); a translation without them yet: its own names. */
    private val prayersGenitive = arr(R.array.core_prayers_genitive, 6).takeIf { it != ENGLISH_PRAYERS || prayers == ENGLISH_PRAYERS } ?: prayers
    private val jumuahGenitive = res.getString(R.string.core_jumuah_genitive).takeIf { it != ENGLISH_JUMUAH || jumuah == ENGLISH_JUMUAH } ?: jumuah

    private companion object {
        val ENGLISH_PRAYERS = Prayer.entries.map { it.en }
        const val ENGLISH_JUMUAH = "Jumu’ah"
    }
    private val hijri = arr(R.array.core_hijri_months, 12)
    private val hijriShort = arr(R.array.core_hijri_months_short, 12)
    private val weekdays = arr(R.array.core_weekdays, 7)
    private val weekdaysShort = arr(R.array.core_weekdays_short, 7)
    private val months = arr(R.array.core_months, 12)
    private val monthsInDate = arr(R.array.core_months_in_date, 12)
    private val monthsShort = arr(R.array.core_months_short, 12)
    private val events = IslamicEvent.entries.associateWith { e ->
        res.getString(when (e) {
            IslamicEvent.TASUA -> R.string.core_event_tasua
            IslamicEvent.ASHURA -> R.string.core_event_ashura
            IslamicEvent.RAMADAN -> R.string.core_event_ramadan
            IslamicEvent.LAST_TEN_NIGHTS -> R.string.core_event_last_ten_nights
            IslamicEvent.EID_AL_FITR -> R.string.core_event_eid_al_fitr
            IslamicEvent.FIRST_TEN_DHUL_HIJJAH -> R.string.core_event_first_ten_dhul_hijjah
            IslamicEvent.DAY_OF_ARAFAH -> R.string.core_event_day_of_arafah
            IslamicEvent.EID_AL_ADHA -> R.string.core_event_eid_al_adha
            IslamicEvent.DAYS_OF_TASHREEQ -> R.string.core_event_days_of_tashreeq
            IslamicEvent.WHITE_DAYS -> R.string.core_event_white_days
        })
    }
    private val am = res.getString(R.string.core_am)
    private val pm = res.getString(R.string.core_pm)
    /**
     * (Polish hunt, 15 December 2026) The periods of the day a language says after a 12-hour time instead of AM/PM:
     * night, morning, midday, afternoon, evening; none (an empty array) where AM/PM is said. Urdu and Bengali have
     * them: CLDR (common/main/ur.xml, bn.xml) leaves their AM/PM to the root's Latin "AM"/"PM" and gives these words
     * (abbreviated) for their periods, which are what a reader says ("رات 11 بجے", "সকাল ৭টা"). Each word's first hour
     * is in core_day_period_starts, from CLDR's dayPeriods.xml rules for the language. (16 December: Bengali, and the
     * hours in the resources, as Bengali has six periods where Urdu has five.)
     */
    private val periods = res.getStringArray(R.array.core_day_periods).toList()
        .zip(res.getIntArray(R.array.core_day_period_starts).toList())
        .takeIf { it.isNotEmpty() && it.size == res.getStringArray(R.array.core_day_periods).size }
    private val tHoursMinutes = res.getString(R.string.core_hours_minutes)
    private val tMinutes = res.getString(R.string.core_minutes)
    private val tIn = res.getString(R.string.core_in_time)
    private val tSeconds = res.getString(R.string.core_seconds)
    private val tKm = res.getString(R.string.core_kilometres)
    private val tPercent = res.getString(R.string.core_percent)
    private val tDate = res.getString(R.string.core_date)
    private val tDateNoYear = res.getString(R.string.core_date_no_year)
    private val tDateShort = res.getString(R.string.core_date_short)
    private val tDateShortNoYear = res.getString(R.string.core_date_short_no_year)
    private val tWeekdayDate = res.getString(R.string.core_weekday_date)
    private val tMonthYear = res.getString(R.string.core_month_year)
    private val tDayRange = res.getString(R.string.core_day_range)
    private val tDayRangeYear = res.getString(R.string.core_day_range_year)
    private val tDateRange = res.getString(R.string.core_date_range)
    private val tDateRangeYear = res.getString(R.string.core_date_range_year)
    private val tHijri = res.getString(R.string.core_hijri_date)
    private val tHijriNoYear = res.getString(R.string.core_hijri_date_no_year)
    private val tHijriEra = res.getString(R.string.core_hijri_date_era)
    /** The era alone ("AH"), for places that write it after a year themselves. */
    val era: String = res.getString(R.string.core_hijri_era)
    private val comma = res.getString(R.string.core_list_comma)
    private val decimal = res.getString(R.string.core_decimal_mark).firstOrNull() ?: '.'
    private val group = res.getString(R.string.core_group_mark).firstOrNull() ?: ','
    private val qiblaWord = res.getString(R.string.core_qibla)
    private val tQibla = res.getString(R.string.core_qibla_bearing)
    private val compassLetters = arr(R.array.core_compass, 4)
    private val app = res.getString(R.string.core_app_name)
    private val open = res.getString(R.string.core_open_app)
    private val nextDay = res.getString(R.string.core_tomorrow)
    private val heart = res.getString(R.string.core_heart_unit)
    private val steps = res.getString(R.string.core_steps_unit)

    /** Fills a template's %1$s, %2$s... without String.format (which writes the default locale's digits, 0.9.8, and reads "%%"). */
    private fun fill(t: String, vararg a: String): String {
        val b = StringBuilder(t.length + 16)
        var i = 0
        while (i < t.length) {
            val ch = t[i]
            if (ch == '%' && i + 1 < t.length) {
                if (t[i + 1] == '%') { b.append('%'); i += 2; continue }
                var j = i + 1
                while (j < t.length && t[j].isDigit()) j++
                if (j > i + 1 && j + 1 < t.length && t[j] == '$' && t[j + 1] == 's') {
                    val n = t.substring(i + 1, j).toInt()
                    b.append(a.getOrElse(n - 1) { "" }); i = j + 2; continue
                }
                if (j == i + 1 && t[j] == 's') { b.append(a.getOrElse(0) { "" }); i += 2; continue }
            }
            b.append(ch); i++
        }
        return b.toString()
    }

    override fun prayer(p: Prayer, form: NameForm, short: Boolean): String =
        (if (short) prayersShort else if (form != NameForm.NAME) prayersGenitive else prayers)[p.ordinal]
    override fun jumuah(form: NameForm, short: Boolean): String = if (short) jumuahShort else if (form != NameForm.NAME) jumuahGenitive else jumuah
    override fun hijriMonth(month: Int, short: Boolean): String = (if (short) hijriShort else hijri)[month - 1]
    override fun weekday(d: DayOfWeek, short: Boolean): String = (if (short) weekdaysShort else weekdays)[d.value - 1]
    override fun month(m: Month, inDate: Boolean, short: Boolean): String =
        (if (short) monthsShort else if (inDate) monthsInDate else months)[m.value - 1]
    override fun event(e: IslamicEvent): String = events.getValue(e)
    override fun ampm(pm: Boolean): String = if (pm) this.pm else am
    override fun dayPeriod(h: Int): String = periods?.let { dayPeriodOf(it, h) } ?: ampm(h >= 12)
    override fun hoursMinutes(hours: String, minutes: String): String = fill(tHoursMinutes, hours, minutes)
    override fun minutes(minutes: String): String = fill(tMinutes, minutes)
    override fun inTime(span: String): String = fill(tIn, span)
    override fun seconds(value: String): String = fill(tSeconds, value)
    override fun kilometres(value: String): String = fill(tKm, value)
    override fun percent(value: String): String = fill(tPercent, value)
    override fun date(day: String, month: String, year: String?): String =
        if (year == null) fill(tDateNoYear, day, month) else fill(tDate, day, month, year)
    override fun shortDate(day: String, month: String, year: String?): String =
        if (year == null) fill(tDateShortNoYear, day, month) else fill(tDateShort, day, month, year)
    override fun weekdayDate(weekday: String, date: String): String = fill(tWeekdayDate, weekday, date)
    override fun monthYear(month: String, year: String): String = fill(tMonthYear, month, year)
    override fun dayRange(from: String, to: String, month: String, year: String?): String =
        if (year == null) fill(tDayRange, from, to, month) else fill(tDayRangeYear, from, to, month, year)
    override fun dateRange(from: String, to: String, year: String?): String =
        if (year == null) fill(tDateRange, from, to) else fill(tDateRangeYear, from, to, year)
    override fun hijriDate(day: String, month: String, year: String?, era: Boolean): String = when {
        year == null -> fill(tHijriNoYear, day, month)
        era -> fill(tHijriEra, day, month, year)
        else -> fill(tHijri, day, month, year)
    }
    override val listComma: String get() = comma
    override val decimalMark: Char get() = decimal
    override val groupMark: Char get() = group
    override val qibla: String get() = qiblaWord
    override fun qiblaBearing(bearing: String): String = fill(tQibla, bearing)
    override val compass: List<String> get() = compassLetters
    override val appName: String get() = app
    override val openApp: String get() = open
    override val tomorrow: String get() = nextDay
    override val heartUnit: String get() = heart
    override val stepsUnit: String get() = steps
    override fun stepsUnit(count: Int): String =
        res.getQuantityString(R.plurals.core_steps_unit_count, count).takeIf { it != "steps" || steps == "steps" } ?: steps
}

/**
 * The period of the day hour [h] falls in: the one whose first hour (CLDR's dayPeriods.xml rules, e.g. for ur night1
 * from 20:00, morning1 from 04:00, afternoon1 from 12:00, afternoon2 from 16:00, evening1 from 18:00) came last before
 * it, round the clock. (CLDR's "midnight", for 00:00 exactly, is left out: a clock at midnight says "12:00" and night.)
 */
internal fun <T> dayPeriodOf(periods: List<Pair<T, Int>>, h: Int): T = periods.minBy { (((h - it.second) % 24) + 24) % 24 }.first
