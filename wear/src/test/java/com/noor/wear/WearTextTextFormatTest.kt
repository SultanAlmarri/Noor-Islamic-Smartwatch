package com.noor.wear

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.TimedEvent
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * 0.34 step A (docs/LANGUAGES_PLAN.md 2.13): core's new [TextFormat], with its built-in English and Arabic words and
 * [Langs.of] choosing the language, writes exactly what the watch's [WearText] writes today, for every function of it
 * that makes text, over a wide sweep of inputs: the phone's language ("en", "ar", "" for the watch's own) with the
 * watch in several languages, both digit sets and both clocks. Nothing uses TextFormat yet (step D will).
 */
class WearTextTextFormatTest {
    private var compared = 0L

    private fun <T> same(expected: T, actual: T, what: () -> String) {
        compared++
        if (expected != actual) throw AssertionError("${what()}: WearText wrote <$expected>, TextFormat <$actual>")
    }

    @Test fun textFormatWritesWhatWearTextWrites() {
        val saved = Locale.getDefault()
        try {
            for (device in listOf("en", "ar", "fr", "fa")) {
                val loc = Locale.forLanguageTag(device)
                Locale.setDefault(loc)
                for (language in listOf("en", "ar", "")) for (arabicDigits in listOf(false, true)) for (h24 in listOf(false, true)) {
                    val config = TestConfigs.dubai(language, arabicDigits).copy(use24h = h24)
                    val old = WearText(config, loc)
                    val lang = Langs.of(config.language, loc)
                    val new = TextFormat(lang, if (config.arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN, config.use24h, Words.of(lang)) // (0.34: Words.of: the built-in words for English and Arabic, the resources for the nine)
                    sweep(old, new, "device=$device lang=$language digits=$arabicDigits h24=$h24")
                }
            }
            // No configuration yet: the watch's own language, Western digits, 12 h.
            for (device in listOf("en", "ar", "tr")) {
                val loc = Locale.forLanguageTag(device)
                val lang = Langs.of(null, loc)
                sweep(WearText(null, loc), TextFormat(lang, Digits.WESTERN, false, Words.of(lang)), "no config, device=$device")
            }
        } finally {
            Locale.setDefault(saved)
        }
        println("WearTextTextFormatTest: WearText compared over $compared cases")
        assertTrue(compared > 500_000)
    }

    private fun sweep(old: WearText, new: TextFormat, tag: String) {
        same(old.arabic, new.lang.rtl) { "$tag arabic" }
        same(old.comma, new.listComma) { "$tag comma" }
        val zone = ZoneId.of("Asia/Dubai")
        val start = Instant.parse("2026-11-03T20:00:00Z")
        for (k in 0 until 24 * 60) {
            val at = start.plusSeconds(k * 60L + (k * 7) % 60)
            same(old.time(at, zone), new.clock(at, zone)) { "$tag time($at)" }
            same(old.timeShort(at, zone), new.clockShort(at, zone)) { "$tag timeShort($at)" }
        }
        for (z in listOf("UTC", "America/Los_Angeles", "Asia/Kolkata", "Pacific/Chatham")) {
            val zz = ZoneId.of(z)
            for (k in 0 until 48) { val at = start.plusSeconds(k * 1801L); same(old.time(at, zz), new.clock(at, zz)) { "$tag time($at, $z)" } }
        }
        val seconds = (-100L..120_000L step 11) + (0L..200_000L step 3600).flatMap { listOf(it - 1, it, it + 1, it + 59, it + 60) }
        for (s in seconds) {
            val d = Duration.ofSeconds(s)
            same(old.countdown(d), new.countdown(d)) { "$tag countdown(${s}s)" }
            same(old.remaining(d), new.span(d)) { "$tag remaining(${s}s)" }
        }
        for (p in Prayer.entries) {
            same(old.name(p), new.prayer(p)) { "$tag name($p)" }
            for (k in 0L..6L) {
                val date = LocalDate.of(2026, 11, 2).plusDays(k)
                same(old.name(p, date), new.prayer(p, date)) { "$tag name($p, $date)" }
                val e = TimedEvent(p, date, start)
                same(old.name(e), new.prayer(e.prayer, e.date)) { "$tag name($e)" }
            }
        }
        for (e in IslamicEvent.entries) same(old.eventName(e), new.event(e)) { "$tag eventName($e)" }
        val todays = listOf(LocalDate.of(2026, 11, 4), LocalDate.of(2027, 6, 1))
        var d = LocalDate.of(2025, 12, 1)
        while (d.isBefore(LocalDate.of(2028, 2, 1))) {
            for (today in todays) {
                same(old.date(d, today), new.date(d, weekday = true, short = true, year = d.year != today.year)) { "$tag date($d, $today)" }
                for (span in listOf(0L, 1L, 2L, 3L, 9L, 40L)) {
                    val b = d.plusDays(span)
                    same(old.dateRange(d, b, today), new.dateRange(d, b, today)) { "$tag dateRange($d, $b, $today)" }
                }
            }
            same(old.longDate(d), new.date(d, weekday = true, year = false)) { "$tag longDate($d)" }
            val h = HijriDate.of(d)
            same(old.hijri(h), new.hijri(h)) { "$tag hijri($h)" }
            d = d.plusDays(1)
        }
        for (y in listOf(1447, 1448, 1500)) for (m in 1..12) for (day in listOf(1, 29, 30)) {
            val h = HijriDate(day, m, y)
            same(old.hijri(h), new.hijri(h)) { "$tag hijri($h)" }
        }
        var deg = -720.0
        while (deg <= 1080.0) {
            same(old.degrees(deg), new.bearing(deg)) { "$tag degrees($deg)" }
            deg += 0.037
        }
        for (x in listOf(-0.5, 0.0, 0.4999, 0.5, 359.4999, 359.5, 359.6, 360.0, 719.5)) same(old.degrees(x), new.bearing(x)) { "$tag degrees($x)" }
        for (n in (-100L..30_000L) + (0L..50_000_000L step 99_991) + listOf(Long.MAX_VALUE, Long.MIN_VALUE)) same(old.count(n), new.grouped(n)) { "$tag count($n)" }
        for (s in listOf("0123456789", "١٢:٣٠", "۱۲", "১", "x")) same(old.digits(s), new.digits(s)) { "$tag digits($s)" }
    }
}
