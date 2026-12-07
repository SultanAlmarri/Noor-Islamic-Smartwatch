package com.noor.app

import com.noor.app.data.Language
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.text.ArabicWords
import com.noor.prayer.text.EnglishWords
import com.noor.prayer.text.Langs
import com.noor.prayer.text.Words
import com.noor.shared.CoreWords
import com.noor.shared.ResWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month

/**
 * 0.34: the words of the languages other than English and Arabic come from `shared`'s `strings_core.xml`.
 * - English's and Arabic's resources say exactly what the built-in words (0.33's texts) say, word for word and
 *   template for template, so a translator copying the English file starts from the truth.
 * - Every language's resources are complete and well-formed where they exist ([ResWords] reads every value).
 * - English and Arabic formatters are unchanged by the words of another language (the third path is taken only for
 *   the others), and a formatter given another language's words writes them.
 * - The stored language settings of 0.33 keep their meaning, and the phone-watch formats carry the new tags.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CoreWordsTest {
    private val app get() = RuntimeEnvironment.getApplication()

    private fun sameAs(a: Words, b: Words) {
        val tag = b.lang.tag
        for (p in Prayer.entries) {
            assertEquals("$tag ${p.name}", a.prayer(p), b.prayer(p))
            assertEquals("$tag ${p.name} short", a.prayer(p, short = true), b.prayer(p, short = true))
            for (form in com.noor.prayer.text.NameForm.entries) assertEquals("$tag ${p.name} $form", a.prayer(p, form), b.prayer(p, form))
        }
        assertEquals(tag, a.jumuah(), b.jumuah()); assertEquals(tag, a.jumuah(short = true), b.jumuah(short = true))
        for (m in 1..12) {
            assertEquals("$tag hijri $m", a.hijriMonth(m), b.hijriMonth(m))
            assertEquals("$tag hijri short $m", a.hijriMonth(m, true), b.hijriMonth(m, true))
        }
        for (d in DayOfWeek.entries) for (short in listOf(false, true)) assertEquals("$tag $d $short", a.weekday(d, short), b.weekday(d, short))
        for (m in Month.entries) for (inDate in listOf(false, true)) for (short in listOf(false, true))
            assertEquals("$tag $m $inDate $short", a.month(m, inDate, short), b.month(m, inDate, short))
        for (e in IslamicEvent.entries) assertEquals("$tag $e", a.event(e), b.event(e))
        assertEquals(a.ampm(false), b.ampm(false)); assertEquals(a.ampm(true), b.ampm(true))
        assertEquals(a.hoursMinutes("1", "23"), b.hoursMinutes("1", "23"))
        assertEquals(a.minutes("7"), b.minutes("7"))
        assertEquals(a.inTime("x"), b.inTime("x"))
        assertEquals(a.remaining("1", "2"), b.remaining("1", "2")); assertEquals(a.remaining(null, "2"), b.remaining(null, "2"))
        assertEquals(a.seconds("22"), b.seconds("22")); assertEquals(a.kilometres("1,633"), b.kilometres("1,633")); assertEquals(a.percent("85"), b.percent("85"))
        assertEquals(a.date("4", "November", "2026"), b.date("4", "November", "2026")); assertEquals(a.date("4", "Nov", null), b.date("4", "Nov", null))
        assertEquals(a.weekdayDate("Wed", "4 Nov"), b.weekdayDate("Wed", "4 Nov"))
        assertEquals(a.monthYear("November", "2026"), b.monthYear("November", "2026"))
        assertEquals(a.dayRange("24", "26", "Nov", null), b.dayRange("24", "26", "Nov", null))
        assertEquals(a.dayRange("24", "26", "Nov", "2027"), b.dayRange("24", "26", "Nov", "2027"))
        assertEquals(a.dateRange("30 Nov", "2 Dec", null), b.dateRange("30 Nov", "2 Dec", null))
        assertEquals(a.dateRange("30 Nov", "2 Dec", "2027"), b.dateRange("30 Nov", "2 Dec", "2027"))
        for (year in listOf("1448", null)) for (era in listOf(false, true)) assertEquals(a.hijriDate("25", "M", year, era), b.hijriDate("25", "M", year, era))
        assertEquals(a.listComma, b.listComma); assertEquals(a.decimalMark, b.decimalMark)
        assertEquals(a.qibla, b.qibla); assertEquals(a.qiblaBearing("258°"), b.qiblaBearing("258°")); assertEquals(a.compass, b.compass)
        for (n in listOf(0, 1, 2, 5, 11, 21, 6480)) assertEquals("$tag steps $n", a.stepsUnit(n), b.stepsUnit(n))
        for (form in com.noor.prayer.text.NameForm.entries) assertEquals(a.jumuah(form), b.jumuah(form))
        assertEquals(a.appName, b.appName); assertEquals(a.openApp, b.openApp); assertEquals(a.heartUnit, b.heartUnit); assertEquals(a.stepsUnit, b.stepsUnit)
    }

    @Test fun englishAndArabicResourcesAreTheBuiltInWords() {
        sameAs(ResWords(CoreWords.localized(app, Langs.EN).resources, Langs.EN), EnglishWords)
        sameAs(ResWords(CoreWords.localized(app, Langs.AR).resources, Langs.AR), ArabicWords.STANDARD)
        assertEquals("AH", ResWords(CoreWords.localized(app, Langs.EN).resources, Langs.EN).era)
        assertEquals("هـ", ResWords(CoreWords.localized(app, Langs.AR).resources, Langs.AR).era)
        assertEquals("Palestine", CoreWords.localized(app, Langs.EN).getString(com.noor.shared.R.string.core_palestine))
        assertEquals("فلسطين", CoreWords.localized(app, Langs.AR).getString(com.noor.shared.R.string.core_palestine))
        // English and Arabic never go through resources: the built-in words, exactly 0.33's.
        assertTrue(CoreWords.of(app, Langs.EN) === EnglishWords)
        assertTrue(CoreWords.of(app, Langs.AR) === ArabicWords.STANDARD)
    }

    @Test fun everyShippedLanguageReadsCompletely() {
        // (Arrays of the wrong length fail in ResWords' constructor; every key is read there.)
        for (l in Langs.shipped) {
            val w = if (l == Langs.EN || l == Langs.AR) CoreWords.of(app, l) else ResWords(CoreWords.localized(app, l).resources, l)
            assertEquals(l, w.lang)
            // (Translated, not the English defaults: Monday is the language's own word.)
            if (l != Langs.EN) assertTrue(l.tag, w.weekday(DayOfWeek.MONDAY) != "Monday")
            for (p in Prayer.entries) assertTrue("${l.tag} ${p.name}", w.prayer(p).isNotBlank())
            assertTrue(w.hoursMinutes("1", "23").contains("1") && w.hoursMinutes("1", "23").contains("23"))
            assertTrue(w.hijriDate("25", "X", "1448", era = true).let { it.contains("25") && it.contains("X") && it.contains("1448") })
        }
        // Installed by the application: core asks the resources for the other languages.
        assertNotNull(Words.provider)
    }

    @Test fun englishAndArabicFormattersIgnoreAnotherLanguagesWords() {
        val tr = CoreWords.of(app, Langs.TR)
        val d = LocalDate.of(2026, 11, 4)
        for (n in Numerals.entries) for (t in TimeFormat.entries) {
            // Arabic: the words of another language are never used.
            val ar0 = Formatter(true, n, t); val ar1 = Formatter(true, n, t, tr)
            assertNull(ar1.other)
            assertEquals(ar0.gregorian(d), ar1.gregorian(d)); assertEquals(ar0.hijri(HijriDate.of(d)), ar1.hijri(HijriDate.of(d)))
            assertEquals(ar0.timeText(17 * 60 + 40), ar1.timeText(17 * 60 + 40)); assertEquals(ar0.prayerName(Prayer.ASR), ar1.prayerName(Prayer.ASR))
            // English words given to an English formatter: the same as none.
            val en0 = Formatter(false, n, t); val en1 = Formatter(false, n, t, EnglishWords)
            assertNull(en1.other)
            assertEquals(en0.gregorian(d), en1.gregorian(d)); assertEquals(en0.timeText(5 * 60 + 9), en1.timeText(5 * 60 + 9))
            assertEquals(en0.era, en1.era); assertEquals(en0.hijriMonth(5), en1.hijriMonth(5)); assertEquals(en0.event(IslamicEvent.ASHURA), en1.event(IslamicEvent.ASHURA))
        }
        assertEquals("AH", Formatter(false, Numerals.WESTERN, TimeFormat.H12).era)
        assertEquals("هـ", Formatter(true, Numerals.WESTERN, TimeFormat.H12).era)
        assertEquals("Day of Ashura", Formatter(false, Numerals.WESTERN, TimeFormat.H12).event(IslamicEvent.ASHURA))
    }

    @Test fun anotherLanguagesFormatterWritesItsWords() {
        // With a stand-in language (Turkish) whose words are given: whatever its resources say, the formatter writes them.
        val w = CoreWords.of(app, Langs.TR)
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12, w)
        assertEquals(Langs.TR, f.lang)
        assertEquals(w.prayer(Prayer.ASR), f.prayerName(Prayer.ASR))
        assertEquals(w.jumuah(), f.prayerName(Prayer.DHUHR, LocalDate.of(2026, 11, 6)))
        assertEquals("5:09 " + w.ampm(false), f.timeText(5 * 60 + 9))
        val d = LocalDate.of(2026, 11, 4)
        assertEquals(w.date("4", w.month(Month.NOVEMBER, inDate = true), "2026"), f.gregorianDate(d))
        assertEquals(w.monthYear(w.month(Month.NOVEMBER, inDate = false), "2026"), f.monthYear(java.time.YearMonth.of(2026, 11)))
        // Russian: "до Асра" under the countdown, the steps' unit by its plural.
        val ru = CoreWords.of(app, Langs.RU)
        assertEquals("Асра", Formatter(false, Numerals.WESTERN, TimeFormat.H12, ru).prayerNameUntil(Prayer.ASR, d))
        assertEquals("Джумы", Formatter(false, Numerals.WESTERN, TimeFormat.H12, ru).prayerNameUntil(Prayer.DHUHR, LocalDate.of(2026, 11, 6)))
        assertEquals("Аср", Formatter(false, Numerals.WESTERN, TimeFormat.H12, ru).prayerName(Prayer.ASR))
        assertEquals(listOf("шаг", "шага", "шагов", "шаг"), listOf(1, 2, 5, 21).map { ru.stepsUnit(it) })
        // English and Arabic: the name itself after "until", as 0.33.
        assertEquals("Asr", Formatter(false, Numerals.WESTERN, TimeFormat.H12).prayerNameUntil(Prayer.ASR, d))
        assertEquals("العصر", Formatter(true, Numerals.WESTERN, TimeFormat.H12, ru).prayerNameUntil(Prayer.ASR, d))
        // Arabic-Indic digits still apply in another language (the Numerals setting is kept).
        val fi = Formatter(false, Numerals.ARABIC_INDIC, TimeFormat.H24, w)
        assertEquals("١٧:٤٠", fi.timeText(17 * 60 + 40))
    }

    private fun cfg(lang: String) = WatchConfig(com.noor.prayer.GeoPoint(25.2, 55.3), "Asia/Dubai", "Dubai", null, false, "mwl", null,
        com.noor.prayer.HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, lang, false, false, 0L)

    @Test fun storedSettingsAndFormatsKeepTheirMeaning() {
        // 0.33's stored names.
        assertEquals(Language.SYSTEM, Language.valueOf("SYSTEM")); assertEquals("", Language.SYSTEM.tag)
        assertEquals("en", Language.valueOf("ENGLISH").tag); assertEquals("ar", Language.valueOf("ARABIC").tag)
        // Every new choice names a shipped language, by its resource folder's tag.
        for (l in Language.entries.drop(3)) assertTrue(l.name, l.lang != null && l.lang in Langs.shipped && l.tag == l.lang!!.tag)
        assertEquals(Langs.shipped.size, Language.entries.size - 1)
        // The formats: a 0.34 tag goes through; Indonesian's "id" is read as "in"; anything else is "the watch's own".
        for (tag in listOf("", "en", "ar", "tr", "ur", "bn", "in")) {
            val c = WatchConfig.decode(cfg(tag).encode())
            assertEquals(tag, c?.language)
        }
        assertEquals("in", WatchConfig.decode(cfg("id").encode())?.language)
        assertEquals("", WatchConfig.decode(cfg("xx").encode())?.language)
        assertEquals("", WatchConfig.decode(cfg("fa").encode())?.language)
        assertEquals("tr", LocalSetup.decode(LocalSetup(language = "tr").encode())?.language)
    }
}
