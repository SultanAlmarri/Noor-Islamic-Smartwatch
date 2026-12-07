package com.noor.app

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.today.hijriShort
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.Month
import java.time.YearMonth
import java.time.ZoneId
import java.util.Locale

/**
 * 0.34 step A (docs/LANGUAGES_PLAN.md 2.13): core's new [TextFormat], with its built-in English and Arabic words, writes
 * exactly what the phone's [Formatter] writes today, for every function of it, over a wide sweep of inputs, in both
 * languages, with both digit sets and both clocks, whatever the process's default locale. Nothing uses TextFormat yet;
 * this is the proof that moving the phone onto it (step E) can change nothing. The month and weekday names
 * [Formatter] takes from the platform (java.time's locale data, here the JVM's, as in every picture test).
 */
class FormatterTextFormatTest {
    private var compared = 0L

    private fun <T> same(expected: T, actual: T, what: () -> String) {
        compared++
        if (expected != actual) throw AssertionError("${what()}: Formatter wrote <$expected>, TextFormat <$actual>")
    }

    @Test fun textFormatWritesWhatFormatterWrites() {
        val saved = Locale.getDefault()
        try {
            for (default in listOf(Locale.ENGLISH, Locale.forLanguageTag("ar"), Locale.forLanguageTag("fa"), Locale.forLanguageTag("bn"))) {
                Locale.setDefault(default)
                for (arabic in listOf(false, true)) for (numerals in Numerals.entries) for (clock in TimeFormat.entries) {
                    sweep(Formatter(arabic, numerals, clock), TextFormat.of(arabic, numerals == Numerals.ARABIC_INDIC, clock == TimeFormat.H24),
                        "default=$default ar=$arabic $numerals $clock")
                }
            }
        } finally {
            Locale.setDefault(saved)
        }
        println("FormatterTextFormatTest: Formatter compared over $compared cases")
        assertTrue(compared > 1_000_000)
    }

    private fun sweep(f: Formatter, t: TextFormat, tag: String) {
        same(f.arabic, t.lang.rtl) { "$tag arabic" }
        same(f.locale.language, t.lang.tag) { "$tag locale" }
        same(f.bidiJoin, t.bidiJoin) { "$tag bidiJoin" }
        for (m in (-1500..3000) + listOf(Int.MIN_VALUE / 2, Int.MAX_VALUE / 2)) {
            same(f.time(m), t.time(m)) { "$tag time($m)" }
            same(f.timeText(m), t.timeText(m)) { "$tag timeText($m)" }
        }
        val zone = ZoneId.of("Asia/Dubai")
        for (k in 0 until 24 * 60 step 7) {
            val at = Instant.parse("2026-11-04T00:00:00Z").plusSeconds(k * 60L + k % 60)
            same(f.timeAt(at, zone), t.clock(at, zone)) { "$tag timeAt($at)" }
        }
        val seconds = (-100L..100_000L step 13) + (0L..400_000L step 3600).flatMap { listOf(it - 1, it, it + 1, it + 59, it + 60) } + listOf(Long.MAX_VALUE / 2)
        for (s in seconds) {
            val d = Duration.ofSeconds(s)
            same(f.countdown(d), t.countdown(d)) { "$tag countdown(${s}s)" }
            same(f.timer(d), t.timer(d)) { "$tag timer(${s}s)" }
            same(f.hoursMinutes(d), t.hoursMinutes(d)) { "$tag hoursMinutes(${s}s)" }
        }
        var day = LocalDate.of(2024, 1, 1)
        while (day.year < 2029) {
            same(f.gregorian(day), t.date(day, weekday = true)) { "$tag gregorian($day)" }
            same(f.gregorianDate(day), t.date(day)) { "$tag gregorianDate($day)" }
            same(f.weekday(day), t.weekday(day)) { "$tag weekday($day)" }
            val h = HijriDate.of(day)
            same(f.hijri(h), t.hijri(h, era = true)) { "$tag hijri($h)" }
            for (adjust in listOf(-2, 2)) HijriDate.of(day, adjust).let { a -> same(f.hijri(a), t.hijri(a, era = true)) { "$tag hijri($a)" } }
            for (p in Prayer.entries) same(f.prayerName(p, day), t.prayer(p, day)) { "$tag prayerName($p, $day)" }
            day = day.plusDays(1)
        }
        for (p in Prayer.entries) same(f.prayerName(p), t.prayer(p)) { "$tag prayerName($p)" }
        for (d in DayOfWeek.entries) same(f.weekdayShort(d), t.weekday(d, short = true)) { "$tag weekdayShort($d)" }
        for (m in Month.entries) {
            same(f.monthName(m), t.monthName(m)) { "$tag monthName($m)" }
            same(f.monthShort(m), t.monthShort(m)) { "$tag monthShort($m)" }
        }
        for (y in 1440..1500) for (month in 1..12) for (d in listOf(1, 10, 29, 30)) {
            val h = HijriDate(d, month, y)
            same(f.hijri(h), t.hijri(h, era = true)) { "$tag hijri($h)" }
        }
        for (month in 1..12) same(hijriShort(month, f), t.hijriMonth(month, short = true)) { "$tag hijriShort($month)" }
        for (y in 2020..2035) for (m in 1..12) YearMonth.of(y, m).let { ym -> same(f.monthYear(ym), t.monthYear(ym)) { "$tag monthYear($ym)" } }
        for (n in (-50..20_000) + (0..3_000_000 step 9973) + listOf(Int.MAX_VALUE, Int.MIN_VALUE)) same(f.number(n), t.number(n)) { "$tag number($n)" }
        var sec = -0.25
        while (sec < 4000.0) {
            same(f.duration(sec), t.soundLength(sec)) { "$tag duration($sec)" }
            sec += if (sec < 2.0) 0.005 else 0.37
        }
        for (x in listOf(0.0, 0.049, 0.05, 0.95, 0.9999, 1.0, 1.4999, 1.5, 59.49, 59.5, 60.0, 3599.5, 86_400.0)) same(f.duration(x), t.soundLength(x)) { "$tag duration($x)" }
        var deg = -400.0
        while (deg <= 800.0) {
            same(f.degrees(deg), t.degrees(deg)) { "$tag degrees($deg)" }
            same(f.signedDegrees(deg), t.signedDegrees(deg)) { "$tag signedDegrees($deg)" }
            deg += 0.0131
        }
        for (x in listOf(0.0, -0.0, 0.005, -0.005, 0.004999, 259.385, 259.395, 359.999, 1e-9)) {
            same(f.degrees(x), t.degrees(x)) { "$tag degrees($x)" }
            same(f.signedDegrees(x), t.signedDegrees(x)) { "$tag signedDegrees($x)" }
        }
        var km = 0.0
        while (km < 45_000.0) {
            same(f.kilometres(km), t.kilometres(km)) { "$tag kilometres($km)" }
            km += if (km < 100.0) 0.25 else 7.77
        }
        for (s in listOf("0123456789", "−٣:٠٤:٢٣", "۱۲:۳۰", "১২", "abc", "")) same(f.digits(s), t.digits(s)) { "$tag digits($s)" }
    }

    @Test fun theLanguagesFormatterKnowsAreTheShippedOnes() {
        // (0.34: the nine of the first wave ship too; the Formatter's own English and Arabic are unchanged.)
        assertEquals(listOf(Langs.EN, Langs.AR, Langs.IN, Langs.MS, Langs.TR, Langs.FR, Langs.DE, Langs.ES, Langs.RU, Langs.UR, Langs.BN), Langs.shipped)
        for (arabic in listOf(false, true)) assertEquals(Formatter(arabic, Numerals.WESTERN, TimeFormat.H12).locale.language, (if (arabic) Langs.AR else Langs.EN).tag)
    }
}
