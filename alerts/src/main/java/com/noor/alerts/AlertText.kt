package com.noor.alerts

import android.content.Context
import android.content.res.Configuration
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.DecimalStyle
import java.util.Locale

/** Notification wording in the language and number style the user chose in Noor (not just the system's). */
internal class AlertText(context: Context, private val config: WatchConfig) {

    /**
     * 0.34: the language chosen in Minhad, or the device's, among the languages Minhad ships (English when it is none
     * of them). For "en", "ar" and "" this answers exactly as 0.33 did between English and Arabic.
     */
    val lang: com.noor.prayer.text.Lang = com.noor.prayer.text.Langs.of(config.language, context.resources.configuration.locales[0])
    val arabic: Boolean = lang == com.noor.prayer.text.Langs.AR
    /** 0.34: the words of a language other than English and Arabic (null in those two, which keep 0.33's own code). */
    private val other: com.noor.prayer.text.Words? =
        if (arabic || lang == com.noor.prayer.text.Langs.EN) null else com.noor.prayer.text.Words.of(lang)
    private val userLocale: Locale = if (arabic) Locale("ar") else if (other != null) Locale.forLanguageTag(lang.tag) else Locale.ENGLISH
    // Note: inside Configuration.apply{} a bare `locale` would mean Configuration.locale, hence the distinct name.
    val ctx: Context = context.createConfigurationContext(Configuration(context.resources.configuration).also { it.setLocale(userLocale) })

    fun string(id: Int, vararg args: Any): String = ctx.getString(id, *args)

    fun prayer(p: Prayer, date: LocalDate): String = when {
        // (0.34: in the nine, Jumu'ah from the same words as every other prayer name, as on the phone's screens.)
        p == Prayer.DHUHR && date.dayOfWeek == DayOfWeek.FRIDAY -> other?.jumuah() ?: string(R.string.noor_alert_jumuah)
        arabic -> p.ar
        other != null -> other.prayer(p)
        else -> p.en
    }

    fun time(at: Instant): String {
        if (other != null) {
            // (0.34) The language's own AM/PM (from its words, not the platform's data), the digits chosen in Minhad.
            val t = at.atZone(config.zone)
            val clock = if (config.use24h) String.format(Locale.ROOT, "%02d:%02d", t.hour, t.minute)
                else String.format(Locale.ROOT, "%d:%02d", (t.hour + 11) % 12 + 1, t.minute) + " " + other.ampm(t.hour >= 12)
            return if (config.arabicDigits) clock.map { c -> if (c in '0'..'9') '٠' + (c - '0') else c }.joinToString("") else clock
        }
        val pattern = if (config.use24h) "HH:mm" else "h:mm a"
        var f = DateTimeFormatter.ofPattern(pattern, userLocale).withZone(config.zone)
        f = f.withDecimalStyle(if (config.arabicDigits) DecimalStyle.STANDARD.withZeroDigit('٠') else DecimalStyle.STANDARD)
        return f.format(at)
    }

    val place: String get() = (if (arabic) config.placeAr ?: config.placeEn else config.placeEn).ifBlank { "" }

    fun title(p: Prayer, date: LocalDate): String =
        if (p == Prayer.SHURUQ) string(R.string.noor_alert_title_sunrise) else string(R.string.noor_alert_title, prayer(p, date))

    /** A whole number in the digits chosen in Noor. */
    fun number(n: Int): String = n.toString().let { s -> if (config.arabicDigits) s.map { c -> if (c in '0'..'9') '٠' + (c - '0') else c }.joinToString("") else s }

    /** 0.9.9: "Asr in 15 minutes", "Jumu’ah in 10 minutes"; before sunrise, "Fajr time ends in 15 minutes". */
    fun reminderTitle(p: Prayer, date: LocalDate, minutes: Int): String {
        val m = ctx.resources.getQuantityString(R.plurals.noor_remind_minutes, minutes, number(minutes))
        return if (p == Prayer.SHURUQ) string(R.string.noor_remind_title_sunrise, m) else string(R.string.noor_remind_title, prayer(p, date), m)
    }

    /** 0.16: "Asr began 20 minutes ago" (the iqamah); after sunrise, "Shuruq was 20 minutes ago". */
    fun afterTitle(p: Prayer, date: LocalDate, minutes: Int): String {
        val m = ctx.resources.getQuantityString(R.plurals.noor_remind_minutes, minutes, number(minutes))
        return if (p == Prayer.SHURUQ) string(R.string.noor_after_title_sunrise, m) else string(R.string.noor_after_title, prayer(p, date), m)
    }

    /** 0.17: "25 minutes before Fajr", "10 minutes after Dhuhr"; 0.27: "8 hours before Fajr", "1 hour 30 minutes after Isha". */
    fun alarmRelation(a: com.noor.prayer.alerts.PrayerAlarm, date: LocalDate): String {
        val h = a.minutes / 60
        val mm = a.minutes % 60
        fun minutes(n: Int) = ctx.resources.getQuantityString(R.plurals.noor_remind_minutes, n, number(n))
        fun hours(n: Int) = ctx.resources.getQuantityString(R.plurals.noor_alarm_hours, n, number(n))
        val m = when {
            h == 0 -> minutes(a.minutes)
            mm == 0 -> hours(h)
            else -> string(R.string.noor_alarm_hm, hours(h), minutes(mm))
        }
        return string(if (a.after) R.string.noor_alarm_after else R.string.noor_alarm_before, m, prayer(a.prayer, date))
    }

    /** 0.17: an alarm's Snooze button ("Snooze 10 min"); 0.33: in Arabic the minutes in full ("غفوة ١٠ دقائق", not "غفوة ١٠ د"). */
    fun snoozeLabel(minutes: Int): String = ctx.resources.getQuantityString(R.plurals.noor_alarm_snooze_for, minutes, number(minutes))

    /** 0.17: an alarm's name: its label, or what it is ("25 minutes before Fajr"). */
    fun alarmTitle(a: com.noor.prayer.alerts.PrayerAlarm, date: LocalDate): String = a.label.ifBlank { alarmRelation(a, date) }

    /** 0.17: "Fajr 4:52 AM · Dubai" (with the label as the title, what it is first). */
    fun alarmBody(a: com.noor.prayer.alerts.PrayerAlarm, date: LocalDate, prayerAt: Instant): String =
        listOfNotNull(if (a.label.isNotBlank()) alarmRelation(a, date) else null, prayer(a.prayer, date) + " " + time(prayerAt), place.ifBlank { null })
            .joinToString(" · ")

    fun body(p: Prayer, at: Instant): String = listOf(time(at), place).filter { it.isNotBlank() }.joinToString(" · ")
}
