package com.noor.wear

import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.TimedEvent
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import com.noor.prayer.text.arabicScript
import com.noor.wear.ui.caps
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * 0.34 step A (docs/LANGUAGES_PLAN.md 2.13): core's new [TextFormat], with its built-in English and Arabic words and
 * [Langs.of] choosing the language, writes exactly what the watch's 0.33 `WearText` wrote, for every function of it
 * that makes text, over a wide sweep of inputs: the phone's language ("en", "ar", "" for the watch's own) with the
 * watch in several languages, both digit sets and both clocks.
 *
 * Step D: `WearText` is now a face of TextFormat, so the comparison is with [WearText033], a frozen copy of 0.33's
 * class (and of the texts 0.33's screens, tiles and complications built inline), against both TextFormat and the new
 * [WearText]: every function, every inline text, and every language question (direction, capitals, script) asked.
 */
class WearTextTextFormatTest {
    private var compared = 0L

    private fun <T> same(expected: T, actual: T, what: () -> String) {
        compared++
        if (expected != actual) throw AssertionError("${what()}: 0.33's WearText wrote <$expected>, now <$actual>")
    }

    @Test fun textFormatWritesWhatWearTextWrites() {
        val saved = Locale.getDefault()
        try {
            for (device in listOf("en", "ar", "fr", "fa")) {
                val loc = Locale.forLanguageTag(device)
                Locale.setDefault(loc)
                for (language in listOf("en", "ar", "")) for (arabicDigits in listOf(false, true)) for (h24 in listOf(false, true)) {
                    val config = TestConfigs.dubai(language, arabicDigits).copy(use24h = h24)
                    val old = WearText033(config, loc)
                    val lang = Langs.of(config.language, loc)
                    val new = TextFormat(lang, if (config.arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN, config.use24h, Words.builtIn(lang))
                    sweep(old, new, "device=$device lang=$language digits=$arabicDigits h24=$h24")
                    val now = WearText(config, loc)
                    sweep(old, now.format, "WearText.format device=$device lang=$language digits=$arabicDigits h24=$h24")
                    faces(old, now, config, "WearText device=$device lang=$language digits=$arabicDigits h24=$h24")
                    // 0.34: a newer phone's language the watch does not ship ("tr") reads as 0.33 read it: as "".
                    for (later in listOf("tr", "ur", "in", "fa")) {
                        val c = config.copy(language = later)
                        faces(WearText033(c.copy(language = ""), loc), WearText(c, loc), c, "WearText device=$device lang=$later digits=$arabicDigits h24=$h24")
                    }
                }
            }
            // No configuration yet: the watch's own language, Western digits, 12 h.
            for (device in listOf("en", "ar", "tr")) {
                val loc = Locale.forLanguageTag(device)
                val lang = Langs.of(null, loc)
                sweep(WearText033(null, loc), TextFormat(lang, Digits.WESTERN, false, Words.builtIn(lang)), "no config, device=$device")
                sweep(WearText033(null, loc), WearText(null, loc).format, "WearText(null).format, device=$device")
                faces(WearText033(null, loc), WearText(null, loc), null, "WearText(null), device=$device")
            }
        } finally {
            Locale.setDefault(saved)
        }
        println("WearTextTextFormatTest: WearText compared over $compared cases")
        assertTrue(compared > 500_000)
    }

    /**
     * The new [WearText] itself against 0.33's, function by function (each a face of [sweep]'s TextFormat functions,
     * but called here as the screens call them), plus the texts 0.33 built inline and the questions it asked `arabic`.
     */
    private fun faces(old: WearText033, new: WearText, config: com.noor.prayer.WatchConfig?, tag: String) {
        val arabic = old.arabic
        same(arabic, new.lang == Langs.AR) { "$tag lang" }
        same(arabic, new.lang.rtl) { "$tag rtl (layout direction, the tools' order)" }
        same(!arabic, new.lang.cased) { "$tag cased (capitals)" }
        same(arabic, new.lang.joined) { "$tag joined (no letter-spacing)" }
        same(arabic, new.lang.arabicScript) { "$tag script (Kufi, the dhikr in Arabic)" }
        same(old.comma, new.comma) { "$tag comma" }
        same(old.cardinals, new.compass) { "$tag compass" }
        same(old.tileCountdown, tileTriple(new)) { "$tag tile countdown" }
        for (s in listOf("Next prayer", "Today", "Tasbih", "istanbul", "ﬀ", "ß", "Qibla 258°")) same(old.caps(s), caps(new, s)) { "$tag caps($s)" }
        same(old.pick("en", "ar"), new.pick("en", "ar")) { "$tag pick" }
        if (config != null) {
            same(old.place(config), new.place(config)) { "$tag place" }
            same(old.placeWithFlag(config), new.placeWithFlag(config)) { "$tag placeWithFlag" }
            val noAr = config.copy(placeAr = null)
            same(old.place(noAr), new.place(noAr)) { "$tag place without Arabic" }
            for (p in com.noor.prayer.Profiles.ALL) same(old.pick(p.nameEn, p.nameAr), new.pick(p.nameEn, p.nameAr)) { "$tag profile ${p.id}" }
            for (c in com.noor.prayer.Places.ALL) same(old.pick(c.nameEn, c.nameAr), new.pick(c.nameEn, c.nameAr)) { "$tag city ${c.nameEn}" }
        }
        val names = Prayer.entries.map { new.name(it) }
        for (k in 0..names.size) same(old.prayerList(names.take(k)), new.list(names.take(k))) { "$tag list of $k" }
        val zone = ZoneId.of("Asia/Dubai")
        val start = Instant.parse("2026-11-03T20:00:00Z")
        for (k in 0 until 24 * 60 step 7) {
            val at = start.plusSeconds(k * 60L)
            same(old.time(at, zone), new.time(at, zone)) { "$tag time($at)" }
            same(old.timeShort(at, zone), new.timeShort(at, zone)) { "$tag timeShort($at)" }
            val e = TimedEvent(Prayer.entries[k % Prayer.entries.size], LocalDate.of(2026, 11, 2 + k % 7), at)
            same(old.eventLine(e, zone), new.eventLine(e, zone)) { "$tag eventLine($e)" }
            same(old.name(e), new.name(e)) { "$tag name($e)" }
        }
        for (s in (-100L..20_000L step 13) + listOf(3599L, 3600L, 3601L, 86_399L, 360_000L)) {
            val d = Duration.ofSeconds(s)
            same(old.countdown(d), new.countdown(d)) { "$tag countdown($s)" }
            same(old.remaining(d), new.remaining(d)) { "$tag remaining($s)" }
        }
        for (p in Prayer.entries) { same(old.name(p), new.name(p)) { "$tag name($p)" }; for (k in 0L..6L) { val dd = LocalDate.of(2026, 11, 2).plusDays(k); same(old.name(p, dd), new.name(p, dd)) { "$tag name($p, $dd)" } } }
        for (e in IslamicEvent.entries) {
            same(old.eventName(e), new.eventName(e)) { "$tag eventName($e)" }
            for (y in listOf(1447, 1448)) {
                val h = HijriDate(e.day, e.month, y)
                same(old.eventHijri(e, h), new.hijriDays(h, if (e.span) e.lastDay else null)) { "$tag event hijri($e, $y)" }
            }
        }
        val today = LocalDate.of(2026, 11, 4)
        var d = LocalDate.of(2025, 12, 1)
        while (d.isBefore(LocalDate.of(2028, 2, 1))) {
            same(old.date(d, today), new.date(d, today)) { "$tag date($d)" }
            same(old.longDate(d), new.longDate(d)) { "$tag longDate($d)" }
            same(old.dateRange(d, d.plusDays((d.dayOfYear % 5).toLong()), today), new.dateRange(d, d.plusDays((d.dayOfYear % 5).toLong()), today)) { "$tag dateRange($d)" }
            for (adjust in -2..2) {
                val h = HijriDate.of(d, adjust)
                same(old.hijri(h), new.hijri(h)) { "$tag hijri($h)" }
                same(old.calendarHeader(h), new.hijriMonthYear(h)) { "$tag calendar header($h)" }
                same(old.toolsTileHijri(h), new.hijriDayMonth(h)) { "$tag tools tile($h)" }
                same(old.complicationLong(h), new.hijriWithEra(h)) { "$tag long complication($h)" }
                same(old.complicationShortMonth(h), com.noor.wear.complication.HijriData.shortMonth(h, new.lang)) { "$tag short complication($h)" }
            }
            d = d.plusDays(1)
        }
        var deg = -400.0
        while (deg <= 800.0) { same(old.degrees(deg), new.degrees(deg)) { "$tag degrees($deg)" }; deg += 0.29 }
        for (n in (-100L..3_000L) + listOf(1_000_000L, Long.MAX_VALUE, Long.MIN_VALUE)) same(old.count(n), new.count(n)) { "$tag count($n)" }
        for (s in listOf("0123456789", "١٢:٣٠", "۱۲", "১", "x", "33 + 33 + 33 + 1")) same(old.digits(s), new.digits(s)) { "$tag digits($s)" }
    }

    /** The tile's countdown words in 0.33's shape: (hours' unit, minutes' unit, the word before), from the language's parts. */
    private fun tileTriple(t: WearText): Triple<String, String, String> {
        val withHours = com.noor.wear.tile.PrayerTileService.countdownParts(t, hours = true)
        val onlyMinutes = com.noor.wear.tile.PrayerTileService.countdownParts(t, hours = false)
        val slots = com.noor.wear.tile.PrayerTileService.CountdownSlot.entries
        // 0.33's shape: pre, HOURS, hu, MINUTES, mu; and pre, MINUTES, mu.
        check(withHours.size == 5 && withHours[1] == slots[0] && withHours[3] == slots[1]) { "parts $withHours" }
        check(onlyMinutes == listOf(withHours[0], slots[1], withHours[4])) { "parts $onlyMinutes" }
        return Triple(withHours[2] as String, withHours[4] as String, withHours[0] as String)
    }

    private fun caps(t: WearText, s: String): String = t.caps(s)

    private fun sweep(old: WearText033, new: TextFormat, tag: String) {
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
