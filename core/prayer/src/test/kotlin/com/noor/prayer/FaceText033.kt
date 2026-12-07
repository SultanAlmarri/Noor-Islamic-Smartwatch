package com.noor.prayer

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import java.time.Duration
import java.time.LocalDate
import java.time.ZonedDateTime

/**
 * 0.33's FaceText, frozen here exactly as it was (core/prayer/.../face/FaceData.kt at 0.33.0) when 0.34 moved the face
 * onto `com.noor.prayer.text` (step B): the reference `TextFormatTest` holds the new code to. Do not change it.
 */
class FaceText033(val arabic: Boolean, val arabicDigits: Boolean, val h24: Boolean) {
    /** "0".."59" in the chosen digits, two-digit forms "00".."59", made once. */
    private val two = Array(60) { digits(String.format(java.util.Locale.ROOT, "%02d", it)) }
    private val one = Array(60) { digits(it.toString()) }

    fun digits(s: String): String {
        if (!arabicDigits) return s
        val b = StringBuilder(s.length)
        for (ch in s) b.append(if (ch in '0'..'9') '٠' + (ch - '0') else ch)
        return b.toString()
    }

    /** "05"/"٠٥", without allocating (for seconds on every frame). */
    fun twoDigits(n: Int): String = two[n.coerceIn(0, 59)]

    fun hour(h: Int): Int = if (h24) h else (h + 11) % 12 + 1

    fun hhmm(h: Int, m: Int): String = (if (h24) two[h.coerceIn(0, 23)] else one[hour(h)]) + ":" + two[m.coerceIn(0, 59)]

    fun ampm(h: Int): String = if (arabic) (if (h < 12) "ص" else "م") else (if (h < 12) "AM" else "PM")

    /** A prayer's time: "3:14 PM", "15:14", "٣:١٤ م". */
    fun clock(t: ZonedDateTime): String = hhmm(t.hour, t.minute) + (if (h24) "" else " " + ampm(t.hour))

    fun name(p: Prayer): String = if (arabic) p.ar else p.en

    /** 0.22: Dhuhr on a Friday is Jumu'ah, as in the rest of the app on the phone and the watch (the face said Dhuhr). */
    fun name(p: Prayer, date: LocalDate): String =
        if (p == Prayer.DHUHR && date.dayOfWeek == java.time.DayOfWeek.FRIDAY) (if (arabic) "الجمعة" else "Jumu’ah") else name(p)

    fun weekday(d: LocalDate): String = (if (arabic) WEEKDAYS_AR else WEEKDAYS_EN)[d.dayOfWeek.value - 1]

    /** "Mon 16 Nov", "الإثنين ١٦ نوفمبر". */
    fun date(d: LocalDate): String = if (arabic) WEEKDAYS_AR[d.dayOfWeek.value - 1] + " " + digits(d.dayOfMonth.toString()) + " " + MONTHS_AR[d.monthValue - 1]
    // (0.32: the day in the chosen digits in English too; with Arabic-Indic digits an English face wrote "Mon 16 Nov".)
    else WEEKDAYS_EN[d.dayOfWeek.value - 1].take(3) + " " + digits(d.dayOfMonth.toString()) + " " + MONTHS_EN[d.monthValue - 1].take(3)

    /** "25 Jumada al-Ula", "٢٥ جمادى الأولى" (without the year: it fits a watch). */
    fun hijri(h: HijriDate): String = digits(h.day.toString()) + " " + (if (arabic) h.monthNameAr else h.monthNameEn)

    /** Rounded up to the minute, like the app: "in 1 h 23 min", "بعد ١ س ٢٣ د". */
    fun countdown(d: Duration): String {
        val total = (maxOf(0L, d.seconds) + 59) / 60
        val h = total / 60; val m = total % 60
        return digits(when {
            arabic && h > 0 -> "بعد $h س $m د"
            arabic -> "بعد $m د"
            h > 0 -> "in $h h $m min"
            else -> "in $m min"
        })
    }

    /** "1:23", or "23 min"/"٢٣ د" under an hour. */
    fun countdownShort(d: Duration): String {
        val total = (maxOf(0L, d.seconds) + 59) / 60
        val h = total / 60; val m = total % 60
        return if (h > 0) digits("$h:") + two[m.toInt()] else digits("$m") + (if (arabic) " د" else " min")
    }

    /** "Qibla 258°" kept as one left-to-right run for the number. */
    fun qibla(deg: Double): String = (if (arabic) "القبلة " else "Qibla ") + "⁦" + digits(String.format(java.util.Locale.ROOT, "%.0f", deg)) + "°⁩"

    fun qiblaShort(deg: Float): String = "⁦" + digits(String.format(java.util.Locale.ROOT, "%.0f", deg)) + "°⁩"

    /** "6,480", "٦٬٤٨٠" (the Arabic thousands sign with Arabic-Indic digits). */
    fun grouped(n: Int): String {
        val s = String.format(java.util.Locale.ROOT, "%,d", n)
        return if (arabicDigits) digits(s).replace(',', '٬') else s
    }

    fun percent(level: Float): String = digits(String.format(java.util.Locale.ROOT, "%.0f", level * 100)) + if (arabic) "٪" else "%"

    /** The twelve numerals of a dial. */
    val numerals: List<String> = (1..12).map { digits(it.toString()) }

    companion object {
        val WEEKDAYS_EN = listOf("Monday", "Tuesday", "Wednesday", "Thursday", "Friday", "Saturday", "Sunday")
        val WEEKDAYS_AR = listOf("الإثنين", "الثلاثاء", "الأربعاء", "الخميس", "الجمعة", "السبت", "الأحد")
        val MONTHS_EN = listOf("January", "February", "March", "April", "May", "June", "July", "August", "September", "October", "November", "December")
        val MONTHS_AR = listOf("يناير", "فبراير", "مارس", "أبريل", "مايو", "يونيو", "يوليو", "أغسطس", "سبتمبر", "أكتوبر", "نوفمبر", "ديسمبر")
    }
}
