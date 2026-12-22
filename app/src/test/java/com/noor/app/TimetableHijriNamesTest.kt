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
}
