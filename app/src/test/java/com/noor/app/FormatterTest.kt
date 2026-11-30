package com.noor.app

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration

class FormatterTest {
    @Test fun westernTwelveHour() {
        val f = Formatter(arabic = false, numerals = Numerals.WESTERN, timeFormat = TimeFormat.H12)
        assertEquals("5:09" to "AM", f.time(5 * 60 + 9))
        assertEquals("12:05" to "PM", f.time(12 * 60 + 5))
        assertEquals("12:00" to "AM", f.time(0))
    }

    @Test fun arabicIndicDigitsIndependentOfLanguage() {
        val f = Formatter(arabic = false, numerals = Numerals.ARABIC_INDIC, timeFormat = TimeFormat.H24)
        assertEquals("١٧:٤٠" to null, f.time(17 * 60 + 40))
        val g = Formatter(arabic = true, numerals = Numerals.WESTERN, timeFormat = TimeFormat.H12)
        assertEquals("5:40" to "م", g.time(17 * 60 + 40))
    }

    /**
     * 0.9.8: Noor's digits whatever the process's default locale: an app process can run with the phone's language
     * (Arabic, Persian) as its default, and String.format writes that language's digits. Seen on an Android 15
     * emulator set to Arabic: Noor in English showed "−٣:٠٤:٢٣" in the notification.
     */
    @Test fun noorsDigitsWhateverTheDefaultLocale() {
        val saved = java.util.Locale.getDefault()
        try {
            for (tag in listOf("ar-SA", "ar-EG", "fa-IR", "en-US")) {
                java.util.Locale.setDefault(java.util.Locale.forLanguageTag(tag))
                val w = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
                assertEquals(tag, "1:07:05", w.countdown(Duration.ofSeconds(3600 + 7 * 60 + 5)))
                assertEquals(tag, "12:05" to "PM", w.time(12 * 60 + 5))
                val a = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H24)
                assertEquals(tag, "١:٠٧:٠٥", a.countdown(Duration.ofSeconds(3600 + 7 * 60 + 5)))
                assertEquals(tag, "١٧:٤٠" to null, a.time(17 * 60 + 40))
            }
        } finally { java.util.Locale.setDefault(saved) }
        // Persian digits are read as digits too.
        assertEquals("2026", Formatter(false, Numerals.WESTERN, TimeFormat.H12).digits("۲۰۲۶"))
    }

    /**
     * (0.32 bug hunt) Any phone language's digits become Minhad's: Bengali, Devanagari (Marathi, Nepali) and Myanmar
     * digits, which String.format writes on such a phone with Minhad following the phone's language, went through.
     */
    @Test fun everyScriptsDigitsBecomeMinhads() {
        val w = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        val a = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)
        for (s in listOf("১২:০৫", "१२:०५", "၁၂:၀၅", "12:05", "١٢:٠٥")) {
            assertEquals(s, "12:05", w.digits(s))
            assertEquals(s, "١٢:٠٥", a.digits(s))
        }
        val saved = java.util.Locale.getDefault()
        try {
            for (tag in listOf("bn-BD", "mr-IN", "ne-NP", "my-MM")) {
                java.util.Locale.setDefault(java.util.Locale.forLanguageTag(tag))
                assertEquals(tag, "1:07:05", w.countdown(Duration.ofSeconds(3600 + 7 * 60 + 5)))
                assertEquals(tag, "12:05" to "PM", w.time(12 * 60 + 5))
            }
        } finally { java.util.Locale.setDefault(saved) }
    }

    @Test fun countdown() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        assertEquals("1:07:05", f.countdown(Duration.ofSeconds(3600 + 7 * 60 + 5)))
        assertEquals("7:05", f.countdown(Duration.ofSeconds(7 * 60 + 5)))
        assertEquals(1L to 8L, f.hoursMinutes(Duration.ofSeconds(3600 + 7 * 60 + 5)))
    }

    @Test fun timerReadsLikeAndroidsChronometer() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        assertEquals("1:07:05", f.timer(Duration.ofSeconds(3600 + 7 * 60 + 5)))
        assertEquals("07:05", f.timer(Duration.ofSeconds(7 * 60 + 5)))
        assertEquals("00:00", f.timer(Duration.ofSeconds(-3)))
    }

    @Test fun degreesHaveExactlyTwoDecimals() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        assertEquals("\u200E259.39°\u200E", f.degrees(259.3912))
        assertEquals("\u200E0.05°\u200E", f.degrees(0.049))
        assertEquals("\u200E+\u200E83.49°\u200E", f.signedDegrees(83.49))
        val a = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)
        // (0.32: a left-to-right mark between Arabic-Indic digits and the unit, see degreesStayBesideArabicIndicNumbers.)
        assertEquals("\u200E٢٥٩٫٣٩\u200E°\u200E", a.degrees(259.39))
        assertEquals("1,633 km", f.kilometres(1633.169))
    }

    /**
     * (0.32 bug hunt) In an Arabic line the degree sign stands to the right of its number with either digits, as
     * Android lays text out by Unicode's bidirectional rules (java.text.Bidi follows the same rules). With Arabic-Indic
     * digits it stood to their left: the Qibla page read "°٢٥٩" for 259°, and +83.49° read "°+٨٣٫٤٩".
     */
    @Test fun degreesStayBesideArabicIndicNumbers() {
        val a = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)
        val w = Formatter(true, Numerals.WESTERN, TimeFormat.H12)
        assertEquals("٢٥٩٫٣٩°", visualRtl(a.degrees(259.39)))
        assertEquals("+٨٣٫٤٩°", visualRtl(a.signedDegrees(83.49)))
        assertEquals("−٤٣٫٠٩°", visualRtl(a.signedDegrees(-43.09)))
        assertEquals("259.39°", visualRtl(w.degrees(259.39)))
        assertEquals("+83.49°", visualRtl(w.signedDegrees(83.49)))
    }

    companion object {
        /** [s] as laid out left to right in a right-to-left paragraph, without its invisible marks. */
        fun visualRtl(s: String): String {
            val b = java.text.Bidi(s, java.text.Bidi.DIRECTION_RIGHT_TO_LEFT)
            val levels = ByteArray(s.length) { b.getLevelAt(it).toByte() }
            val order: Array<Any> = Array(s.length) { it }
            java.text.Bidi.reorderVisually(levels, 0, order, 0, s.length)
            return order.map { s[it as Int] }.filter { it != '\u200E' }.joinToString("")
        }
    }

    @Test fun soundLengthsReadNaturally() {
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        assertEquals("0.5 s", f.duration(0.45))
        assertEquals("22 s", f.duration(22.4))
        assertEquals("2:56", f.duration(176.5))
        val a = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)
        assertEquals("٠٫٥ ث", a.duration(0.45))
        assertEquals("٤:٠٣", a.duration(242.9))
    }
    /**
     * (0.33) Two formatters of the same language, digits and clock are equal, so a page handed a new one that writes
     * the same is not composed again; any difference in the three makes them unequal. And equal ones do write the same:
     * everything a formatter writes, for each of the eight, from two separate objects.
     */
    @Test fun formattersThatWriteTheSameAreEqual() {
        val all = listOf(false, true).flatMap { ar -> Numerals.entries.flatMap { n -> TimeFormat.entries.map { t -> Triple(ar, n, t) } } }
        fun written(f: Formatter): List<Any?> {
            val d = java.time.LocalDate.of(2026, 11, 27)
            return listOf(
                f.digits("a1٢۳"), f.time(0), f.time(17 * 60 + 40), f.timeText(13 * 60 + 5), f.countdown(Duration.ofSeconds(3725)), f.timer(Duration.ofSeconds(59)),
                f.hoursMinutes(Duration.ofSeconds(3725)), f.gregorian(d), f.hijri(com.noor.prayer.HijriDate.of(d, 0)), f.prayerName(com.noor.prayer.Prayer.DHUHR, d),
                f.number(1448), f.duration(0.45), f.duration(242.9), f.timeAt(java.time.Instant.parse("2026-11-27T09:41:00Z"), java.time.ZoneId.of("Asia/Dubai")),
                f.degrees(259.39), f.signedDegrees(-43.09), f.kilometres(1633.4), f.weekday(d), f.weekdayShort(d.dayOfWeek), f.monthName(d.month), f.monthShort(d.month),
                f.gregorianDate(d), f.monthYear(java.time.YearMonth.of(2026, 11)), f.bidiJoin, f.locale, f.arabic,
            )
        }
        for ((i, a) in all.withIndex()) for ((j, b) in all.withIndex()) {
            val x = Formatter(a.first, a.second, a.third); val y = Formatter(b.first, b.second, b.third)
            assertEquals("$a and $b", i == j, x == y)
            if (i == j) { assertEquals(x.hashCode(), y.hashCode()); assertEquals("$a writes the same from two objects", written(x), written(y)) }
        }
        assertEquals(8, all.size)
    }
}
