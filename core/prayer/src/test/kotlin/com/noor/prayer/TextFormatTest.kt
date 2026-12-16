package com.noor.prayer

import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.face.FaceText
import com.noor.prayer.geo.Coordinates
import com.noor.prayer.text.ArabicWords
import com.noor.prayer.text.Digits
import com.noor.prayer.text.EnglishWords
import com.noor.prayer.text.Langs
import com.noor.prayer.text.NameForm
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import java.time.DayOfWeek
import java.time.Duration
import java.time.LocalDate
import java.time.Month
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * 0.34 step A (docs/LANGUAGES_PLAN.md 2.13): the new [TextFormat] with the built-in [Words] writes exactly what 0.33's
 * [FaceText] and `Coordinates.format` write, over a wide sweep of every input they take, in English and Arabic, with
 * both digit sets and both clocks; and [Langs] answers as the plan sets it. (The phone's `Formatter`, the watch's
 * `WearText` and the alerts' `AlertText` are compared in their own modules' tests.)
 */
class TextFormatTest {
    private var compared = 0L

    private fun <T> same(expected: T, actual: T, what: () -> String) {
        compared++
        if (expected != actual) throw AssertionError("${what()}: 0.33 wrote <$expected>, TextFormat <$actual>")
    }

    /**
     * (Polish hunt, 16 December 2026) 0.33's countdown, except a whole hour: "in 2 h", "بعد ٢ س", no longer "in 2 h 0 min",
     * "بعد ٢ س ٠ د". Only those lose anything; every other text must still be 0.33's, character for character.
     */
    private fun wholeHours(t: String) = Regex("^(in|بعد) ([0-9٠-٩]+) (h|س) [0٠] (min|د)$").replace(t, "$1 $2 $3")

    private val combos = listOf(false, true).flatMap { ar -> listOf(false, true).flatMap { ad -> listOf(false, true).map { h -> Triple(ar, ad, h) } } }

    /** What the face asks of its text, from [TextFormat] directly or through the face's own [FaceText]. */
    private interface FaceApi {
        fun ampm(h: Int): String; fun hour(h: Int): Int; fun hhmm(h: Int, m: Int): String; fun clock(t: ZonedDateTime): String
        fun twoDigits(n: Int): String; val numerals: List<String>; fun name(p: Prayer): String; fun name(p: Prayer, d: LocalDate): String
        fun weekday(d: LocalDate): String; fun date(d: LocalDate): String; fun hijri(h: HijriDate): String
        fun countdown(d: Duration): String; fun countdownShort(d: Duration): String; fun qibla(deg: Double): String; fun qiblaShort(deg: Float): String
        fun grouped(n: Int): String; fun percent(level: Float): String; fun digits(s: String): String
    }

    private fun api(t: TextFormat) = object : FaceApi {
        override fun ampm(h: Int) = t.ampm(h); override fun hour(h: Int) = t.hour(h); override fun hhmm(h: Int, m: Int) = t.hhmm(h, m)
        override fun clock(t2: ZonedDateTime) = t.clock(t2); override fun twoDigits(n: Int) = t.twoDigits(n); override val numerals get() = t.numerals
        override fun name(p: Prayer) = t.prayer(p); override fun name(p: Prayer, d: LocalDate) = t.prayer(p, d)
        override fun weekday(d: LocalDate) = t.weekday(d); override fun date(d: LocalDate) = t.date(d, weekday = true, short = true, year = false)
        override fun hijri(h: HijriDate) = t.hijri(h, year = false); override fun countdown(d: Duration) = t.remaining(d)
        override fun countdownShort(d: Duration) = t.spanShort(d); override fun qibla(deg: Double) = t.qibla(deg)
        override fun qiblaShort(deg: Float) = t.bearingRounded(deg); override fun grouped(n: Int) = t.grouped(n.toLong())
        override fun percent(level: Float) = t.percent(level); override fun digits(s: String) = t.digits(s)
    }

    private fun api(f: FaceText) = object : FaceApi {
        override fun ampm(h: Int) = f.ampm(h); override fun hour(h: Int) = f.hour(h); override fun hhmm(h: Int, m: Int) = f.hhmm(h, m)
        override fun clock(t2: ZonedDateTime) = f.clock(t2); override fun twoDigits(n: Int) = f.twoDigits(n); override val numerals get() = f.numerals
        override fun name(p: Prayer) = f.name(p); override fun name(p: Prayer, d: LocalDate) = f.name(p, d)
        override fun weekday(d: LocalDate) = f.weekday(d); override fun date(d: LocalDate) = f.date(d)
        override fun hijri(h: HijriDate) = f.hijri(h); override fun countdown(d: Duration) = f.countdown(d)
        override fun countdownShort(d: Duration) = f.countdownShort(d); override fun qibla(deg: Double) = f.qibla(deg)
        override fun qiblaShort(deg: Float) = f.qiblaShort(deg); override fun grouped(n: Int) = f.grouped(n)
        override fun percent(level: Float) = f.percent(level); override fun digits(s: String) = f.digits(s)
    }

    /** [TextFormat] with the face's words writes what 0.33's FaceText ([FaceText033], frozen) wrote. */
    @Test fun faceTextIsReproducedExactly() {
        for ((arabic, arabicDigits, h24) in combos) {
            faceSweep(FaceText033(arabic, arabicDigits, h24), api(TextFormat.of(arabic, arabicDigits, h24, if (arabic) ArabicWords.FACE else EnglishWords)),
                "TextFormat ar=$arabic digits=$arabicDigits h24=$h24")
        }
        println("TextFormatTest: FaceText (0.33) against TextFormat compared over $compared cases")
        assertTrue(compared > 1_000_000)
    }

    /** 0.34 step B: the face's FaceText, now on [TextFormat], still writes what 0.33's wrote. */
    @Test fun faceTextStillWritesWhat033Wrote() {
        for ((arabic, arabicDigits, h24) in combos) {
            faceSweep(FaceText033(arabic, arabicDigits, h24), api(FaceText(arabic, arabicDigits, h24)), "FaceText ar=$arabic digits=$arabicDigits h24=$h24")
        }
        println("TextFormatTest: FaceText (0.33) against FaceText (now) compared over $compared cases")
        assertTrue(compared > 1_000_000)
    }

    private fun faceSweep(old: FaceText033, new: FaceApi, label: String) {
        val zone = ZoneId.of("Asia/Dubai")
        run {
            val tag = { label }
            for (h in 0..23) {
                same(old.ampm(h), new.ampm(h)) { "${tag()} ampm($h)" }
                same(old.hour(h), new.hour(h)) { "${tag()} hour($h)" }
                for (m in 0..59) {
                    same(old.hhmm(h, m), new.hhmm(h, m)) { "${tag()} hhmm($h,$m)" }
                    val t = ZonedDateTime.of(2026, 11, 4, h, m, 0, 0, zone)
                    same(old.clock(t), new.clock(t)) { "${tag()} clock($t)" }
                }
            }
            for (n in 0..59) same(old.twoDigits(n), new.twoDigits(n)) { "${tag()} twoDigits($n)" }
            same(old.numerals, new.numerals) { "${tag()} numerals" }
            for (p in Prayer.entries) {
                same(old.name(p), new.name(p)) { "${tag()} name($p)" }
                for (k in 0L..6L) {
                    val d = LocalDate.of(2026, 11, 2).plusDays(k)
                    same(old.name(p, d), new.name(p, d)) { "${tag()} name($p, $d)" }
                }
            }
            var d = LocalDate.of(2025, 1, 1)
            while (d.year < 2029) {
                same(old.weekday(d), new.weekday(d)) { "${tag()} weekday($d)" }
                same(old.date(d), new.date(d)) { "${tag()} date($d)" }
                val hd = HijriDate.of(d)
                same(old.hijri(hd), new.hijri(hd)) { "${tag()} hijri($hd)" }
                d = d.plusDays(1)
            }
            for (month in 1..12) for (day in listOf(1, 9, 10, 29, 30)) {
                val hd = HijriDate(day, month, 1448)
                same(old.hijri(hd), new.hijri(hd)) { "${tag()} hijri($hd)" }
            }
            val seconds = (-120L..200_000L step 7) + (0L..90_000L step 60).flatMap { listOf(it, it + 1, it + 59) }
            for (s in seconds) {
                val dur = Duration.ofSeconds(s)
                same(wholeHours(old.countdown(dur)), new.countdown(dur)) { "${tag()} countdown(${s}s)" }
                same(old.countdownShort(dur), new.countdownShort(dur)) { "${tag()} countdownShort(${s}s)" }
            }
            var deg = -1.0
            while (deg <= 361.0) {
                same(old.qibla(deg), new.qibla(deg)) { "${tag()} qibla($deg)" }
                same(old.qiblaShort(deg.toFloat()), new.qiblaShort(deg.toFloat())) { "${tag()} qiblaShort($deg)" }
                deg += 0.0125
            }
            for (x in listOf(0.5, 1.5, 2.5, 258.5, 359.5, 359.6)) {
                same(old.qibla(x), new.qibla(x)) { "${tag()} qibla($x)" }
                same(old.qiblaShort(x.toFloat()), new.qiblaShort(x.toFloat())) { "${tag()} qiblaShort($x)" }
            }
            for (n in (0..20_000) + (0..2_000_000 step 997) + listOf(Int.MAX_VALUE, -1, -1234567)) {
                same(old.grouped(n), new.grouped(n)) { "${tag()} grouped($n)" }
            }
            for (i in 0..2000) {
                val level = i / 2000f
                same(old.percent(level), new.percent(level)) { "${tag()} percent($level)" }
            }
            for (s in listOf("0123456789", "12:05", "", "a1b2", "١٢", "۱۲")) {
                // FaceText converts only Western digits; TextFormat any script's (as the phone and the watch do). The
                // face never hands it anything but Western digits; the two agree on those.
                if (s.all { it !in '٠'..'۹' }) same(old.digits(s), new.digits(s)) { "${tag()} digits($s)" }
            }
        }
    }

    /** FaceData's own words ("Minhad", "Open Minhad", "bpm", "steps", "Qibla") are the Words' (FaceData.build, FaceRenderer). */
    @Test fun faceWords() {
        assertEquals("Minhad", EnglishWords.appName); assertEquals("منهاد", ArabicWords.FACE.appName)
        assertEquals("Open Minhad", EnglishWords.openApp); assertEquals("افتح منهاد", ArabicWords.FACE.openApp)
        assertEquals("bpm", EnglishWords.heartUnit); assertEquals("ن/د", ArabicWords.FACE.heartUnit)
        assertEquals("steps", EnglishWords.stepsUnit); assertEquals("خطوة", ArabicWords.FACE.stepsUnit)
        assertEquals("Qibla", EnglishWords.qibla); assertEquals("القبلة", ArabicWords.FACE.qibla)
        // The one difference between the face's Arabic and the rest of the app's (the platform's data): Monday.
        assertEquals("الإثنين", ArabicWords.FACE.weekday(DayOfWeek.MONDAY))
        assertEquals("الاثنين", ArabicWords.STANDARD.weekday(DayOfWeek.MONDAY))
        for (d in DayOfWeek.entries.drop(1)) assertEquals(ArabicWords.FACE.weekday(d), ArabicWords.STANDARD.weekday(d))
        // The face's own tables, from which [EnglishWords] and [ArabicWords.FACE] were written.
        for (d in DayOfWeek.entries) {
            assertEquals(FaceText033.WEEKDAYS_EN[d.value - 1], EnglishWords.weekday(d))
            assertEquals(FaceText033.WEEKDAYS_AR[d.value - 1], ArabicWords.FACE.weekday(d))
        }
        for (m in Month.entries) {
            assertEquals(FaceText033.MONTHS_EN[m.value - 1], EnglishWords.month(m, inDate = true))
            assertEquals(FaceText033.MONTHS_AR[m.value - 1], ArabicWords.FACE.month(m, inDate = true))
        }
    }

    @Test fun coordinatesAreReproducedExactly() {
        var n = 0
        for (lat in -90..90 step 3) for (lon in -180..180 step 7) for (frac in listOf(0.0, 0.123456, 0.999995)) {
            val p = GeoPoint((lat + frac).coerceIn(-90.0, 90.0), (lon + frac).coerceIn(-180.0, 180.0))
            for (arabic in listOf(false, true)) for (ad in listOf(false, true)) {
                same(Coordinates.format(p, arabic), TextFormat.of(arabic, ad, false).coordinates(p)) { "coordinates($p, $arabic)" }
                n++
            }
        }
        println("TextFormatTest: Coordinates.format compared over $n cases")
    }

    /** The built-in words are complete: every name, month, day and event has a word, in both languages. */
    @Test fun builtInWordsAreComplete() {
        for (w in listOf<Words>(EnglishWords, ArabicWords.STANDARD, ArabicWords.FACE)) {
            for (p in Prayer.entries) for (f in NameForm.entries) for (s in listOf(false, true)) assertTrue(w.prayer(p, f, s).isNotBlank())
            for (f in NameForm.entries) assertTrue(w.jumuah(f).isNotBlank())
            for (m in 1..12) { assertTrue(w.hijriMonth(m).isNotBlank()); assertTrue(w.hijriMonth(m, true).isNotBlank()) }
            for (d in DayOfWeek.entries) { assertTrue(w.weekday(d).isNotBlank()); assertTrue(w.weekday(d, true).isNotBlank()) }
            for (m in Month.entries) for (i in listOf(false, true)) for (s in listOf(false, true)) assertTrue(w.month(m, i, s).isNotBlank())
            for (e in IslamicEvent.entries) assertTrue(w.event(e).isNotBlank())
            assertEquals(4, w.compass.size)
            assertTrue(listOf(w.ampm(false), w.ampm(true), w.listComma, w.qibla, w.appName, w.openApp, w.heartUnit, w.stepsUnit).all { it.isNotBlank() })
            // Every sentence keeps the numbers it is given.
            assertTrue(w.hoursMinutes("1", "23").let { "1" in it && "23" in it })
            assertTrue("23" in w.remaining(null, "23") && "7" in w.remaining("7", "5"))
            assertTrue(w.hijriDate("25", "M", "1448", true).let { "25" in it && "M" in it && "1448" in it })
            assertTrue(w.dayRange("24", "26", "M", "2027").let { "24" in it && "26" in it && "2027" in it })
        }
        // Today's words, a few by hand (the sweeps above and in the apps hold the rest).
        val en = TextFormat.of(false, false, false)
        val ar = TextFormat.of(true, true, false)
        assertEquals("in 1 h 23 min", en.remaining(Duration.ofMinutes(83)))
        assertEquals("بعد ١ س ٢٣ د", ar.remaining(Duration.ofMinutes(83)))
        assertEquals("25 Jumada al-Ula 1448 AH", en.hijri(HijriDate(25, 5, 1448), era = true))
        assertEquals("٢٥ جمادى الأولى ١٤٤٨ هـ", ar.hijri(HijriDate(25, 5, 1448), era = true))
        assertEquals("Rab. II", en.hijriMonth(4, short = true))
        assertEquals("ربيع ٢", ar.hijriMonth(4, short = true))
        assertEquals("Jumu’ah", en.prayer(Prayer.DHUHR, LocalDate.of(2026, 11, 6)))
        assertEquals("الجمعة", ar.prayer(Prayer.DHUHR, LocalDate.of(2026, 11, 6)))
        assertEquals("Day of Arafah", en.event(IslamicEvent.DAY_OF_ARAFAH))
        assertEquals("Wednesday 4 November 2026", en.date(LocalDate.of(2026, 11, 4), weekday = true))
        assertEquals("٤ نوفمبر ٢٠٢٦", ar.date(LocalDate.of(2026, 11, 4)))
        assertEquals("1,633 km", en.kilometres(1633.4))
        assertEquals("١٬٦٣٣ كم", ar.kilometres(1633.4))
    }

    @Test fun digitsRoundTrip() {
        val all = "0123456789"
        for (d in Digits.entries) {
            val written = d.write(all)
            assertEquals(10, written.length)
            for ((i, ch) in written.withIndex()) { assertEquals(d.zero + i, ch); assertEquals(i, Character.digit(ch, 10)) }
            for (other in Digits.entries) assertEquals(written, d.write(other.write(all)), "$other -> $d")
            assertEquals(all, Digits.WESTERN.write(written))
            assertEquals("a:b c", d.write("a:b c"))
        }
        // Another script's digits (a phone in Bengali or Burmese wrote its own: 0.32) come out in the chosen ones.
        assertEquals("12", Digits.WESTERN.write("१२")) // Devanagari
        assertEquals("١٢", Digits.ARABIC_INDIC.write("၁၂")) // Burmese
        assertEquals("۴", TextFormat(Langs.UR, Digits.PERSIAN, false).number(4))
        assertEquals("০৫:০৯", TextFormat(Langs.BN, Digits.BENGALI, true).hhmm(5, 9))
    }

    @Test fun langsAnswerAsThePlanSetsThem() {
        // Indonesian: Android's old tag "in" and the new "id" are one language.
        assertEquals(Langs.IN, Langs.byTag("in")); assertEquals(Langs.IN, Langs.byTag("id")); assertEquals(Langs.IN, Langs.byTag("id-ID"))
        assertEquals(Langs.IN, Langs.byTag(Locale("in", "ID").language)); assertEquals(Langs.IN, Langs.byTag(Locale.forLanguageTag("id").language))
        assertEquals(Langs.TR, Langs.byTag("tr_TR")); assertEquals(Langs.AR, Langs.byTag("ar-AE")); assertEquals(Langs.EN, Langs.byTag("EN-gb"))
        assertNull(Langs.byTag("")); assertNull(Langs.byTag(null)); assertNull(Langs.byTag("xx")); assertNull(Langs.byTag("fil"))
        assertEquals(12, Langs.all.size); assertEquals(Langs.all.size, Langs.all.map { it.tag }.toSet().size)
        assertEquals(listOf(Langs.FA), Langs.all.filter { !it.offered })
        // (0.34: the nine of the first wave ship, marked Beta; Persian is prepared and not offered.)
        assertEquals(listOf(Langs.EN, Langs.AR, Langs.IN, Langs.MS, Langs.TR, Langs.FR, Langs.DE, Langs.ES, Langs.RU, Langs.UR, Langs.BN), Langs.shipped)
        assertEquals(Langs.shipped.toSet() - setOf(Langs.EN, Langs.AR), Langs.beta)

        // Plan 1.4, row by row: script, direction, digits by default and offered, clock.
        data class Row(val tag: String, val rtl: Boolean, val default: Digits, val own: Digits?, val h24: Boolean)
        val rows = listOf(
            Row("en", false, Digits.WESTERN, Digits.ARABIC_INDIC, false), Row("ar", true, Digits.WESTERN, Digits.ARABIC_INDIC, false),
            Row("in", false, Digits.WESTERN, null, true), Row("ms", false, Digits.WESTERN, null, false), Row("tr", false, Digits.WESTERN, null, true),
            Row("fr", false, Digits.WESTERN, null, true), Row("de", false, Digits.WESTERN, null, true), Row("es", false, Digits.WESTERN, null, true),
            Row("ru", false, Digits.WESTERN, null, true), Row("ur", true, Digits.WESTERN, Digits.PERSIAN, false),
            Row("bn", false, Digits.BENGALI, Digits.BENGALI, false), Row("fa", true, Digits.PERSIAN, Digits.PERSIAN, true),
        )
        for (r in rows) {
            val l = Langs.byTag(r.tag)!!
            assertEquals(r.rtl, l.rtl, r.tag); assertEquals(r.default, l.defaultDigits, r.tag); assertEquals(r.own, l.ownDigits, r.tag); assertEquals(r.h24, l.default24h, r.tag)
            assertTrue(l.defaultDigits in l.digitChoices, r.tag)
        }
        assertEquals(listOf(Digits.WESTERN, Digits.BENGALI), Langs.BN.digitChoices)
        assertEquals(listOf(Digits.WESTERN), Langs.TR.digitChoices)
        // Capitals, joining letters and scripts.
        assertEquals(setOf("ar", "ur", "bn", "fa"), Langs.all.filter { !it.cased }.map { it.tag }.toSet())
        assertEquals(setOf("ar", "ur", "bn", "fa"), Langs.all.filter { it.joined }.map { it.tag }.toSet())
        assertEquals(com.noor.prayer.text.Script.CYRILLIC, Langs.RU.script)
        assertEquals(com.noor.prayer.text.Script.BENGALI, Langs.BN.script)
        assertEquals(setOf("ar", "ur", "fa"), Langs.all.filter { it.script == com.noor.prayer.text.Script.ARABIC }.map { it.tag }.toSet())

        // Langs.of among the shipped languages answers as 0.33's WearText, AlertText and FaceData did for every tag
        // the formats let through in 0.33 ("", "en", "ar"), on a device in a language that is not one of the nine:
        // "en" English, "ar" Arabic, "" the device's if Arabic, else English. (0.34) On a device in one of the nine, ""
        // is now that language (0.33 made it English), and its tag names it.
        for (device in listOf("en", "ar", "tr", "in", "id", "fr", "ur", "bn", "fa", "zz", "")) {
            val loc = Locale.forLanguageTag(device)
            val nine = Langs.byTag(device)?.takeIf { it in Langs.beta }
            for (tag in listOf("", "en", "ar", null)) {
                val old = when (tag) { "ar" -> true; "en" -> false; else -> loc.language == "ar" }
                val expected = if (nine != null && tag.isNullOrEmpty()) nine else if (old) Langs.AR else Langs.EN
                assertEquals(expected, Langs.of(tag, loc), "tag=$tag device=$device")
            }
            // A language the app does not ship (Persian, prepared) is the device's language, as the formats' readers make it.
            assertEquals(Langs.of("", loc), Langs.of("fa", loc))
            assertEquals(Langs.TR, Langs.of("tr", loc))
        }
        assertEquals(listOf("", "en", "ar", "in", "ms", "tr", "fr", "de", "es", "ru", "ur", "bn"), listOf("", "en", "ar", "id", "ms", "TR", "fr-FR", "de", "es", "ru", "ur_PK", "bn").map { Langs.shippedTag(it) ?: "" })
        assertNull(Langs.shippedTag("fa")); assertNull(Langs.shippedTag("xx")); assertNull(Langs.shippedTag(""))
        // Once a language ships, it is chosen by its tag, and by the device's language when the tag says "the device's".
        assertEquals(Langs.TR, Langs.of("tr", Locale.ENGLISH, among = Langs.all))
        assertEquals(Langs.IN, Langs.of("", Locale.forLanguageTag("id"), among = Langs.all))
        assertEquals(Langs.EN, Langs.of("zz", Locale.forLanguageTag("zz"), among = Langs.all))
    }
}
