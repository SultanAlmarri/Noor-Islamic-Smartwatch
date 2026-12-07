package com.noor.wear

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.TimedEvent
import com.noor.prayer.WatchConfig
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.util.Locale

/**
 * 0.34: a FROZEN copy of 0.33's `WearText` (wear/src/main/.../WearText.kt at a47a2405), kept only so the tests can
 * compare the new one, a face of core's TextFormat, with what 0.33 wrote. Below the class, the texts 0.33 built inline
 * in its screens, tiles and complications, copied as they were (file and line given). Never change this file.
 */
class WearText033(private val config: WatchConfig?, deviceLocale: Locale = Locale.getDefault()) {
    val arabic: Boolean = when (config?.language) {
        "ar" -> true
        "en" -> false
        else -> deviceLocale.language == "ar"
    }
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

    fun name(p: Prayer): String = if (arabic) p.ar else p.en

    /** Between the parts of what a screen reader says (0.32: Arabic was read with a Latin comma). */
    val comma: String get() = if (arabic) "، " else ", "

    /** 0.18: Dhuhr on a Friday is Jumu'ah, as on the phone and in the watch's own alerts. */
    fun name(p: Prayer, date: java.time.LocalDate): String =
        if (p == Prayer.DHUHR && date.dayOfWeek == java.time.DayOfWeek.FRIDAY) (if (arabic) "الجمعة" else "Jumu’ah") else name(p)

    fun name(e: com.noor.prayer.TimedEvent): String = name(e.prayer, e.date)

    fun place(c: WatchConfig): String = if (arabic) c.placeAr ?: c.placeEn else c.placeEn

    /** Place with its country flag (shared mapping with the phone: com.noor.prayer.geo.Flags). */
    fun placeWithFlag(c: WatchConfig): String = (com.noor.prayer.geo.Flags.emoji(c.countryCode)?.let { "$it " } ?: "") + place(c)

    /** "3:14 PM", "15:14", "٣:١٤ م". */
    fun time(at: Instant, zone: ZoneId): String {
        val t = at.atZone(zone)
        // (0.18: two-digit hours, as on the phone: "05:09".)
        if (h24) return digits("%02d:%02d".format(Locale.ROOT, t.hour, t.minute))
        val h = (t.hour + 11) % 12 + 1
        val suffix = if (arabic) (if (t.hour < 12) "ص" else "م") else (if (t.hour < 12) "AM" else "PM")
        return digits("%d:%02d".format(Locale.ROOT, h, t.minute)) + " " + suffix
    }

    /** Time without the AM/PM marker, for tight places. */
    fun timeShort(at: Instant, zone: ZoneId): String {
        val t = at.atZone(zone)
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
        return digits(
            when {
                arabic && h > 0 -> "$h س $m د"
                arabic -> "$m د"
                h > 0 -> "$h h $m min"
                else -> "$m min"
            }
        )
    }

    fun hijri(h: HijriDate): String =
        digits("${h.day} ") + (if (arabic) h.monthNameAr else h.monthNameEn) + digits(" ${h.year}")

    fun eventLine(e: TimedEvent, zone: ZoneId): String = name(e.prayer) + "  " + time(e.at, zone)

    fun eventName(e: com.noor.prayer.calendar.IslamicEvent): String = if (arabic) e.ar else e.en

    /** "Thu 8 Feb", "الإثنين ٨ فبراير" (the year only when it is not this year). */
    fun date(d: java.time.LocalDate, today: java.time.LocalDate): String {
        val loc = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
        val day = d.dayOfWeek.getDisplayName(java.time.format.TextStyle.SHORT, loc)
        val month = d.month.getDisplayName(java.time.format.TextStyle.SHORT, loc)
        val year = if (d.year != today.year) " " + d.year else ""
        return digits("$day ${d.dayOfMonth} $month$year")
    }

    /** Full Gregorian date for the calendar header: "Thursday 5 November". */
    fun longDate(d: java.time.LocalDate): String {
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
        val loc = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
        val ma = a.month.getDisplayName(java.time.format.TextStyle.SHORT, loc)
        val mb = b.month.getDisplayName(java.time.format.TextStyle.SHORT, loc)
        val year = if (b.year != today.year) " " + b.year else ""
        return digits(if (a.month == b.month && a.year == b.year) "${a.dayOfMonth}–${b.dayOfMonth} $ma$year" else "${a.dayOfMonth} $ma – ${b.dayOfMonth} $mb$year")
    }

    /** "1,234" with the chosen digits ("١٬٢٣٤": Arabic-Indic digits take the Arabic thousands mark). */
    fun count(n: Long): String = digits("%,d".format(Locale.ENGLISH, n)).let { if (arabicDigits) it.replace(',', '\u066C') else it }

    // ---- 0.33's inline texts ----

    /** CalendarScreen.kt:54 (the header under the day). */
    fun calendarHeader(h: HijriDate): String = (if (arabic) h.monthNameAr else h.monthNameEn) + " " + digits(h.year.toString()) + if (arabic) " هـ" else " AH"

    /** CalendarScreen.kt:79 (an event's Hijri days). */
    fun eventHijri(e: com.noor.prayer.calendar.IslamicEvent, h: HijriDate): String =
        digits(h.day.toString()) + (if (e.span) digits("–" + e.lastDay) else "") + " " + (if (arabic) h.monthNameAr else h.monthNameEn)

    /** ToolsTileService.kt:158. */
    fun toolsTileHijri(h: HijriDate): String = digits(h.day.toString()) + " " + (if (arabic) h.monthNameAr else h.monthNameEn)

    /** ToolComplications.kt:78 (the long complication). */
    fun complicationLong(h: HijriDate): String = hijri(h) + if (arabic) " هـ" else " AH"

    /** ToolComplications.kt:62-65. */
    fun complicationShortMonth(h: HijriDate): String = (if (arabic) SHORT_AR else SHORT_EN)[h.month - 1]
    private val SHORT_EN = listOf("Muh", "Saf", "Rab I", "Rab II", "Jum I", "Jum II", "Raj", "Sha'b", "Ram", "Shaw", "Dhu Q", "Dhu H")
    private val SHORT_AR = listOf("محرم", "صفر", "ربيع ١", "ربيع ٢", "جمادى ١", "جمادى ٢", "رجب", "شعبان", "رمضان", "شوال", "القعدة", "الحجة")

    /** QiblaScreen.kt:131. */
    val cardinals: List<String> get() = if (arabic) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W")

    /** SettingsScreens.kt:226 (the prayers that alert). */
    fun prayerList(names: List<String>): String = names.joinToString(if (arabic) "، " else ", ")

    /** PrayerTileService.kt:168: (hours' unit, minutes' unit, the word before). */
    val tileCountdown: Triple<String, String, String> get() = if (arabic) Triple(" س ", " د", "بعد ") else Triple(" h ", " min", "in ")

    /** Theme.kt:108. */
    fun caps(s: String): String = if (arabic) s else s.uppercase()

    /** SettingsScreens.kt:134, 198, 369, 379 (data written in English and Arabic). */
    fun <T> pick(en: T, ar: T): T = if (arabic) ar else en
}

/** A bearing in whole degrees, 0 to 359 (359.6° is 0°, not 360°). */
private fun wholeDegrees(value: Double): Long = Math.round(value).mod(360L)

/** 0.33's settings: the language chip's next value (SettingsScreens.kt:249) and the names it showed (164). */
internal object Settings033 {
    fun nextLanguage(l: String): String = when (l) { "" -> "en"; "en" -> "ar"; else -> "" }
}

/** Resources in the language chosen on the phone (Arabic or English), or the watch's own language when it says "system". */
fun android.content.Context.localizedFor033(config: WatchConfig?): android.content.Context {
    val tag = config?.language?.takeIf { it.isNotEmpty() } ?: return this
    val conf = android.content.res.Configuration(resources.configuration)
    val locale = Locale.forLanguageTag(tag)
    conf.setLocale(locale); conf.setLayoutDirection(locale)
    return createConfigurationContext(conf)
}
