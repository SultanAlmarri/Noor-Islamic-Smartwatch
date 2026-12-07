package com.noor.wear

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.TimedEvent
import com.noor.prayer.WatchConfig
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import com.noor.prayer.text.pick
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * Text on the watch follows the phone's language, numeral and clock choices, with the watch's language as fallback.
 *
 * 0.34 (docs/LANGUAGES_PLAN.md, step D): a thin face of core's [TextFormat]. The language is a [Lang] chosen by
 * [Langs.of] (among the languages the app ships: a tag the watch has no texts for falls back to the watch's own
 * language, as 0.33 did); every screen, tile and complication asks it the question it means ([Lang.rtl],
 * [Lang.cased], [Lang.joined], [Lang.script], [digitSet]) instead of 0.33's `arabic`. Every text it writes is the same
 * as 0.33's in English and Arabic (`WearTextTextFormatTest`, against a frozen copy of 0.33's class).
 */
class WearText(private val config: WatchConfig?, deviceLocale: Locale = Locale.getDefault(), words: Words? = null) {
    /** The language shown. */
    val lang: Lang = Langs.of(config?.language, deviceLocale)

    /** The digits shown. */
    val digitSet: Digits = config?.digits ?: Digits.WESTERN

    val format: TextFormat = TextFormat(lang, digitSet, config?.use24h == true, words ?: Words.builtIn(lang))

    val words: Words get() = format.words

    /** The digits chosen, whatever produced [s] (String.format writes the default locale's digits: 0.9.8; 0.32: any script's). */
    fun digits(s: String): String = format.digits(s)

    fun name(p: Prayer): String = format.prayer(p)

    /** Between the parts of what a screen reader says, and of a list (0.32: Arabic was read with a Latin comma). */
    val comma: String get() = format.listComma

    /** [items] as a list in the language: "Fajr, Dhuhr", "الفجر، الظهر". */
    fun list(items: Iterable<String>): String = items.joinToString(comma)

    /** 0.18: Dhuhr on a Friday is Jumu'ah, as on the phone and in the watch's own alerts. */
    fun name(p: Prayer, date: LocalDate): String = format.prayer(p, date)

    fun name(e: TimedEvent): String = name(e.prayer, e.date)

    fun place(c: WatchConfig): String = c.placeIn(lang)

    /** Data written in English and Arabic only (a city's or a method's name): the language's, else English. */
    fun <T> pick(en: T, ar: T): T = lang.pick(en, ar)

    /** Place with its country flag (shared mapping with the phone: com.noor.prayer.geo.Flags). */
    fun placeWithFlag(c: WatchConfig): String = (com.noor.prayer.geo.Flags.emoji(c.countryCode)?.let { "$it " } ?: "") + place(c)

    /** "3:14 PM", "15:14", "٣:١٤ م" (0.18: two-digit hours with the 24-hour clock, as on the phone: "05:09"). */
    fun time(at: Instant, zone: ZoneId): String = format.clock(at, zone)

    /** Time without the AM/PM marker, for tight places (0.22: "05:12" with the 24-hour clock, as [time]). */
    fun timeShort(at: Instant, zone: ZoneId): String = format.clockShort(at, zone)

    /** Live countdown: "1:23:07" or "23:07". */
    fun countdown(d: Duration): String = format.countdown(d)

    /** Rounded-up remaining time without seconds: "1 h 23 min", "7 min", "١ س ٢٣ د". */
    fun remaining(d: Duration): String = format.span(d)

    /** "25 Jumada al-Ula 1448". */
    fun hijri(h: HijriDate): String = format.hijri(h)

    /** "25 Jumada al-Ula 1448 AH" (the long complication). */
    fun hijriWithEra(h: HijriDate): String = format.hijri(h, era = true)

    /** "25 Jumada al-Ula" (the tools tile). */
    fun hijriDayMonth(h: HijriDate): String = format.hijri(h, year = false)

    /** "Jumada al-Ula 1448 AH" (the calendar's header). */
    fun hijriMonthYear(h: HijriDate): String = format.hijriMonthYear(h, era = true)

    /** "10 Dhul Hijjah", or "10–13 Dhul Hijjah" up to [lastDay] (the calendar's rows). */
    fun hijriDays(h: HijriDate, lastDay: Int?): String = format.hijriDays(h, lastDay)

    fun eventLine(e: TimedEvent, zone: ZoneId): String = name(e.prayer) + "  " + time(e.at, zone)

    fun eventName(e: IslamicEvent): String = format.event(e)

    /** "Thu 8 Feb", "الاثنين ٨ فبراير" (the year only when it is not this year). */
    fun date(d: LocalDate, today: LocalDate): String = format.date(d, weekday = true, short = true, year = d.year != today.year)

    /** Full Gregorian date for the calendar header: "Thursday 5 November". */
    fun longDate(d: LocalDate): String = format.date(d, weekday = true, year = false)

    /**
     * "258°" kept as one left-to-right run, so Arabic text around it cannot move the degree sign. 0.32: whole degrees
     * round the circle ([wholeDegrees]): a bearing of 359.6° reads 0°, never 360°.
     */
    fun degrees(value: Double): String = format.bearing(value)

    /**
     * "24–26 Nov", or "30 Nov – 2 Dec" across months; with the year when it is not this year, as [date] (0.32: the
     * calendar's "Days of Tashreeq 17–19 May" stood without its year between "Sat 15 May 2027" and "Mon 14 Jun 2027").
     */
    fun dateRange(a: LocalDate, b: LocalDate, today: LocalDate): String = format.dateRange(a, b, today)

    /** "1,234" with the chosen digits ("١٬٢٣٤": Arabic-Indic digits take the Arabic thousands mark). */
    fun count(n: Long): String = format.grouped(n)

    /** The compass's four letters: north, east, south, west. */
    val compass: List<String> get() = words.compass
}

/** A bearing in whole degrees, 0 to 359 (359.6° is 0°, not 360°). */
internal fun wholeDegrees(value: Double): Long = Math.round(value).mod(360L)

/**
 * Resources in the language chosen on the phone, or the watch's own language when it says "system". 0.34: only a
 * language the watch ships ([Langs.of]); one it does not ("tr" from a newer phone) keeps the watch's own language, as
 * the text does ([WearText.lang]) and as 0.33 did when it read such a tag as "".
 */
fun android.content.Context.localizedFor(config: WatchConfig?): android.content.Context {
    val tag = config?.language?.takeIf { it.isNotEmpty() } ?: return this
    val lang = Langs.byTag(tag)?.takeIf { it in Langs.shipped } ?: return this
    val conf = android.content.res.Configuration(resources.configuration)
    val locale = Locale.forLanguageTag(lang.tag)
    conf.setLocale(locale); conf.setLayoutDirection(locale)
    return createConfigurationContext(conf)
}
