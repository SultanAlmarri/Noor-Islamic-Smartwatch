package com.noor.app

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.timetable.MonthWords
import com.noor.app.ui.timetable.TableMonth
import com.noor.app.util.Formatter
import com.noor.prayer.HijriMonth
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.YearMonth

/**
 * (Bug hunt, 22 December 2026) The timetable's month titles named the Hijri months in English in every language but
 * Arabic: an Urdu page read "Jumada al-Ula – Jumada al-Akhirah ١٤٤٨ ہجری", Latin letters on an Urdu screen, and the
 * German, Turkish... pages had English beside their own era word. Now the month names in the page's language, as
 * everywhere else (Formatter.hijriMonth).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimetableHijriNamesTest {
    @Test fun theHijriMonthsInThePagesLanguage() {
        val app = RuntimeEnvironment.getApplication()
        val nov = TableMonth.Gregorian(YearMonth.of(2026, 11))
        val ramadan = TableMonth.Hijri(HijriMonth(1448, 9))
        val ur = Formatter(false, Numerals.WESTERN, TimeFormat.H24, CoreWords.of(app, Langs.UR))
        for (s in listOf(MonthWords.span(nov, 0, ur), MonthWords.title(ramadan, ur)))
            assertFalse("Urdu timetable: Latin letters in \"$s\"", Regex("[A-Za-z]").containsMatchIn(s))
        val de = Formatter(false, Numerals.WESTERN, TimeFormat.H24, CoreWords.of(app, Langs.DE))
        val w = CoreWords.of(app, Langs.DE)
        assertEquals(w.hijriMonth(9) + " 1448 " + de.era, MonthWords.title(ramadan, de))
        // English and Arabic as before.
        val en = Formatter(false, Numerals.WESTERN, TimeFormat.H24)
        assertEquals("Jumada al-Ula – Jumada al-Akhirah 1448 AH", MonthWords.span(nov, 0, en))
    }

    /** (Bug hunt, 25 December 2026) The days a Hijri month runs from and to: both written as the language writes a date. */
    @Test fun theFirstDayIsWrittenAsTheLastIs() {
        val app = RuntimeEnvironment.getApplication()
        val ramadan = TableMonth.Hijri(HijriMonth(1448, 9))
        for ((lang, wanted) in listOf(
            Langs.DE to "8. Februar – 8. März 2027", Langs.ES to "8 de febrero – 8 de marzo de 2027", Langs.RU to "8 февраля – 8 марта 2027 г.",
            Langs.FR to "8 février – 8 mars 2027", Langs.TR to "8 Şubat – 8 Mart 2027", Langs.EN to "8 February – 8 March 2027",
        )) assertEquals(wanted, MonthWords.span(ramadan, 0, Formatter(false, Numerals.WESTERN, TimeFormat.H24, CoreWords.of(app, lang))).replace('\u00A0', ' '))
        assertEquals("8 فبراير – 8 مارس 2027", MonthWords.span(ramadan, 0, Formatter(true, Numerals.WESTERN, TimeFormat.H24)))
    }
}
