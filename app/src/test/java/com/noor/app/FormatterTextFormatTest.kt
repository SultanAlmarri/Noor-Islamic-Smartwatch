package com.noor.app

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.lang.Formatter033
import com.noor.app.ui.today.hijriShort
import com.noor.app.util.AppLang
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
 * exactly what the phone's 0.33 Formatter wrote ([Formatter033], frozen), for every function of it, over a wide sweep of
 * inputs, in both languages, with both digit sets and both clocks, whatever the process's default locale. The month and
 * weekday names 0.33 took from the platform (java.time's locale data, here the JVM's, as in every picture test).
 *
 * Step E: the phone's [Formatter] is now a face of [TextFormat] (with [AppLang.words]: the platform's month and weekday
 * names, as 0.33); the same sweep holds it to [Formatter033] too, function by function, and the functions step E added
 * ([Formatter.percent], [Formatter.dayMonth], `Words.hijriMonthYear`...) to the texts 0.33 built by hand.
 */
class FormatterTextFormatTest {
    private var compared = 0L

    private fun <T> same(expected: T, actual: T, what: () -> String) {
        compared++
        if (expected != actual) throw AssertionError("${what()}: Formatter wrote <$expected>, TextFormat <$actual>")
    }

    /** [old] (0.33's) against both the step-A [text] and the step-E Formatter's [new]. */
    private fun <T> same3(old: T, text: T, new: T, what: () -> String) {
        same(old, text, what)
        compared++
        if (old != new) throw AssertionError("${what()}: 0.33's Formatter wrote <$old>, the 0.34 Formatter <$new>")
    }

    @Test fun textFormatWritesWhatFormatterWrites() {
        val saved = Locale.getDefault()
        try {
            for (default in listOf(Locale.ENGLISH, Locale.forLanguageTag("ar"), Locale.forLanguageTag("fa"), Locale.forLanguageTag("bn"))) {
                Locale.setDefault(default)
                for (arabic in listOf(false, true)) for (numerals in Numerals.entries) for (clock in TimeFormat.entries) {
                    val lang = if (arabic) Langs.AR else Langs.EN
                    sweep(Formatter033(arabic, numerals, clock), TextFormat.of(arabic, numerals == Numerals.ARABIC_INDIC, clock == TimeFormat.H24),
                        Formatter(lang, numerals, clock), "default=$default ar=$arabic $numerals $clock")
                }
            }
        } finally {
            Locale.setDefault(saved)
        }
        println("FormatterTextFormatTest: Formatter compared over $compared cases")
        assertTrue(compared > 1_000_000)
    }

    private fun sweep(f: Formatter033, t: TextFormat, n: Formatter, tag: String) {
        same3(f.arabic, t.lang.rtl, n.lang.rtl) { "$tag arabic" }
        same3(f.arabic, t.lang.rtl, n.arabic) { "$tag arabic (the widgets' question)" }
        same3(f.locale.language, t.lang.tag, n.locale.language) { "$tag locale" }
        same(f.locale, n.locale) { "$tag locale" }
        same3(f.bidiJoin, t.bidiJoin, n.bidiJoin) { "$tag bidiJoin" }
        for (m in (-1500..3000) + listOf(Int.MIN_VALUE / 2, Int.MAX_VALUE / 2)) {
            same3(f.time(m), t.time(m), n.time(m)) { "$tag time($m)" }
            same3(f.timeText(m), t.timeText(m), n.timeText(m)) { "$tag timeText($m)" }
        }
        val zone = ZoneId.of("Asia/Dubai")
        for (k in 0 until 24 * 60 step 7) {
            val at = Instant.parse("2026-11-04T00:00:00Z").plusSeconds(k * 60L + k % 60)
            same3(f.timeAt(at, zone), t.clock(at, zone), n.timeAt(at, zone)) { "$tag timeAt($at)" }
        }
        val seconds = (-100L..100_000L step 13) + (0L..400_000L step 3600).flatMap { listOf(it - 1, it, it + 1, it + 59, it + 60) } + listOf(Long.MAX_VALUE / 2)
        for (s in seconds) {
            val d = Duration.ofSeconds(s)
            same3(f.countdown(d), t.countdown(d), n.countdown(d)) { "$tag countdown(${s}s)" }
            same3(f.timer(d), t.timer(d), n.timer(d)) { "$tag timer(${s}s)" }
            same3(f.hoursMinutes(d), t.hoursMinutes(d), n.hoursMinutes(d)) { "$tag hoursMinutes(${s}s)" }
        }
        var day = LocalDate.of(2024, 1, 1)
        while (day.year < 2029) {
            same3(f.gregorian(day), t.date(day, weekday = true), n.gregorian(day)) { "$tag gregorian($day)" }
            same3(f.gregorianDate(day), t.date(day), n.gregorianDate(day)) { "$tag gregorianDate($day)" }
            same3(f.weekday(day), t.weekday(day), n.weekday(day)) { "$tag weekday($day)" }
            // Step E: texts the screens built by hand from these, now from the words (the timetable, the calendar).
            same(f.number(day.dayOfMonth) + " " + f.monthName(day.month), n.dayMonth(day)) { "$tag dayMonth($day)" }
            same(f.weekday(day) + " " + f.gregorianDate(day), n.words.weekdayDate(n.weekday(day), n.gregorianDate(day))) { "$tag weekday + date($day)" }
            same("${f.number(day.dayOfMonth)} ${f.monthShort(day.month).take(if (f.arabic) 6 else 3)}", n.words.date(n.number(day.dayOfMonth), n.monthShort(day.month), null)) { "$tag calendar's day and month($day)" }
            // (The Moon's and the times of du'a's short dates, the home screen's narrow date bar.)
            val short033 = "${f.weekdayShort(day.dayOfWeek)} ${f.number(day.dayOfMonth)} ${f.monthShort(day.month)}"
            same(short033, n.text.date(day, weekday = true, short = true, year = false)) { "$tag short date($day)" }
            same(short033 + " ${f.digits(day.year.toString())}", n.text.date(day, weekday = true, short = true, year = true)) { "$tag short date with year($day)" }
            same("${f.number(day.dayOfMonth)} ${f.monthShort(day.month)} ${f.digits(day.year.toString())}", n.text.date(day, short = true)) { "$tag narrow date($day)" }
            val h = HijriDate.of(day)
            same3(f.hijri(h), t.hijri(h, era = true), n.hijri(h)) { "$tag hijri($h)" }
            for (adjust in listOf(-2, 2)) HijriDate.of(day, adjust).let { a -> same3(f.hijri(a), t.hijri(a, era = true), n.hijri(a)) { "$tag hijri($a)" } }
            for (p in Prayer.entries) same3(f.prayerName(p, day), t.prayer(p, day), n.prayerName(p, day)) { "$tag prayerName($p, $day)" }
            day = day.plusDays(1)
        }
        for (p in Prayer.entries) same3(f.prayerName(p), t.prayer(p), n.prayerName(p)) { "$tag prayerName($p)" }
        for (p in Prayer.entries) same(if (f.arabic) p.ar else p.en, n.words.prayer(p)) { "$tag words.prayer($p)" }
        for (d in DayOfWeek.entries) same3(f.weekdayShort(d), t.weekday(d, short = true), n.weekdayShort(d)) { "$tag weekdayShort($d)" }
        for (m in Month.entries) {
            same3(f.monthName(m), t.monthName(m), n.monthName(m)) { "$tag monthName($m)" }
            same3(f.monthShort(m), t.monthShort(m), n.monthShort(m)) { "$tag monthShort($m)" }
        }
        for (y in 1440..1500) for (month in 1..12) for (d in listOf(1, 10, 29, 30)) {
            val h = HijriDate(d, month, y)
            same3(f.hijri(h), t.hijri(h, era = true), n.hijri(h)) { "$tag hijri($h)" }
            if (d == 1) {
                // Step E: the calendar's and the timetable's titles, as 0.33 built them by hand.
                val m = com.noor.prayer.HijriMonth(y, month)
                val name = if (f.arabic) m.nameAr else m.nameEn
                val era = if (f.arabic) "هـ" else "AH"
                same("$name ${f.number(y)}", n.text.hijriMonthYear(m, era = false)) { "$tag hijriMonthYear($m)" }
                same("$name ${f.number(y)} $era", n.text.hijriMonthYear(m, era = true)) { "$tag hijriMonthYear($m, era)" }
                same("${f.number(y)} $era", n.text.hijriYear(y)) { "$tag hijriYear($y)" }
                same("${f.number(y)} – ${f.number(y + 11)} $era", n.text.hijriYears(y, y + 11)) { "$tag hijriYears($y)" }
            }
        }
        for (month in 1..12) same3(hijriShort033(month, f), t.hijriMonth(month, short = true), hijriShort(month, n)) { "$tag hijriShort($month)" }
        for (y in 2020..2035) for (m in 1..12) YearMonth.of(y, m).let { ym -> same3(f.monthYear(ym), t.monthYear(ym), n.monthYear(ym)) { "$tag monthYear($ym)" } }
        for (x in (-50..20_000) + (0..3_000_000 step 9973) + listOf(Int.MAX_VALUE, Int.MIN_VALUE)) {
            same3(f.number(x), t.number(x), n.number(x)) { "$tag number($x)" }
            // Step E: a percent, as 0.33's pages wrote it (the volume, the Moon's light).
            if (x in -50..20_000 || x % 7 == 0) same(f.number(x) + if (f.arabic) "٪" else "%", n.percent(x)) { "$tag percent($x)" }
        }
        var sec = -0.25
        while (sec < 4000.0) {
            same3(f.duration(sec), t.soundLength(sec), n.duration(sec)) { "$tag duration($sec)" }
            sec += if (sec < 2.0) 0.005 else 0.37
        }
        for (x in listOf(0.0, 0.049, 0.05, 0.95, 0.9999, 1.0, 1.4999, 1.5, 59.49, 59.5, 60.0, 3599.5, 86_400.0)) same3(f.duration(x), t.soundLength(x), n.duration(x)) { "$tag duration($x)" }
        var deg = -400.0
        while (deg <= 800.0) {
            same3(f.degrees(deg), t.degrees(deg), n.degrees(deg)) { "$tag degrees($deg)" }
            same3(f.signedDegrees(deg), t.signedDegrees(deg), n.signedDegrees(deg)) { "$tag signedDegrees($deg)" }
            deg += 0.0131
        }
        for (x in listOf(0.0, -0.0, 0.005, -0.005, 0.004999, 259.385, 259.395, 359.999, 1e-9)) {
            same3(f.degrees(x), t.degrees(x), n.degrees(x)) { "$tag degrees($x)" }
            same3(f.signedDegrees(x), t.signedDegrees(x), n.signedDegrees(x)) { "$tag signedDegrees($x)" }
        }
        var km = 0.0
        while (km < 45_000.0) {
            same3(f.kilometres(km), t.kilometres(km), n.kilometres(km)) { "$tag kilometres($km)" }
            km += if (km < 100.0) 0.25 else 7.77
        }
        for (s in listOf("0123456789", "−٣:٠٤:٢٣", "۱۲:۳۰", "১২", "abc", "")) same3(f.digits(s), t.digits(s), n.digits(s)) { "$tag digits($s)" }
        // Step E: the words the screens took from the code until 0.33.
        same(if (f.arabic) listOf("ش", "ق", "ج", "غ") else listOf("N", "E", "S", "W"), n.words.compass) { "$tag compass" }
        same(if (f.arabic) "، " else ", ", n.text.listComma) { "$tag list comma" }
        for (e in com.noor.prayer.calendar.IslamicEvent.entries) same(if (f.arabic) e.ar else e.en, n.text.event(e)) { "$tag event($e)" }
    }

    /** 0.33's calendar's short Hijri months (ui/today/CalendarPicker.kt), frozen. */
    private fun hijriShort033(month: Int, f: Formatter033): String = when (month) {
        1 -> if (f.arabic) "محرّم" else "Muh."
        2 -> if (f.arabic) "صفر" else "Safar"
        3 -> if (f.arabic) "ربيع\u00A0" + f.number(1) else "Rab.\u00A0I"
        4 -> if (f.arabic) "ربيع\u00A0" + f.number(2) else "Rab.\u00A0II"
        5 -> if (f.arabic) "جمادى\u00A0" + f.number(1) else "Jum.\u00A0I"
        6 -> if (f.arabic) "جمادى\u00A0" + f.number(2) else "Jum.\u00A0II"
        7 -> if (f.arabic) "رجب" else "Rajab"
        8 -> if (f.arabic) "شعبان" else "Sha‘b."
        9 -> if (f.arabic) "رمضان" else "Ram."
        10 -> if (f.arabic) "شوّال" else "Shaw."
        11 -> if (f.arabic) "القعدة" else "Dhul-Q."
        else -> if (f.arabic) "الحجة" else "Dhul-H."
    }

    @Test fun theLanguagesFormatterKnowsAreTheShippedOnes() {
        assertEquals(listOf(Langs.EN, Langs.AR), Langs.shipped)
        for (arabic in listOf(false, true)) assertEquals(Formatter(arabic, Numerals.WESTERN, TimeFormat.H12).locale.language, (if (arabic) Langs.AR else Langs.EN).tag)
        // 0.33's Boolean constructor (still the widgets' and the notification's, plan step F) makes the same Formatter.
        for (arabic in listOf(false, true)) for (numerals in Numerals.entries) for (clock in TimeFormat.entries)
            assertEquals(Formatter(if (arabic) Langs.AR else Langs.EN, numerals, clock), Formatter(arabic, numerals, clock))
    }

    /**
     * Step E: the app's language comes from one place, [AppLang], through `Langs.of`, and answers exactly as 0.33's
     * `isArabicUi()` (the configuration's language is "ar") and the Adhan page's own test did, for every locale the JVM
     * knows; and the platform's month and weekday names (what the app shows) equal the built-in ones here, on the JVM
     * (on a phone they are Android's: why the app keeps taking them from the platform for English and Arabic).
     */
    @Test fun theAppsLanguageIsAnsweredAs033Did() {
        var n = 0
        for (l in Locale.getAvailableLocales() + listOf(Locale.ROOT, Locale.forLanguageTag("ar"), Locale.forLanguageTag("ar-AE"), Locale.forLanguageTag("en-AE"))) {
            assertEquals("$l", if (l.language == "ar") Langs.AR else Langs.EN, AppLang.of(l)); n++
        }
        assertEquals(Langs.EN, AppLang.of(null as Locale?))
        for (lang in Langs.shipped) {
            val w = AppLang.words(lang); val b = com.noor.prayer.text.Words.builtIn(lang)
            for (d in DayOfWeek.entries) for (short in listOf(false, true)) assertEquals("$lang $d $short", b.weekday(d, short), w.weekday(d, short))
            for (m in Month.entries) for (inDate in listOf(false, true)) for (short in listOf(false, true)) assertEquals("$lang $m $inDate $short", b.month(m, inDate, short), w.month(m, inDate, short))
        }
        println("FormatterTextFormatTest: the app's language checked for $n locales")
    }
}
