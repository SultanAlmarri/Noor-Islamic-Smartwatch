package com.noor.wear

import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.prayer.text.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/**
 * (25 December 2026) A short date is written on the watch as on the phone, in its app and on its face: Spanish "lun., 30 nov.",
 * not "lun., 30 de nov.", which is the way of a date in full.
 */
@RunWith(RobolectricTestRunner::class) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class ShortDatesTest {
    private val today = LocalDate.of(2026, 12, 25)

    private fun text(c: com.noor.prayer.WatchConfig) = WearText(c)
    private fun face(c: com.noor.prayer.WatchConfig): TextFormat {
        val lang = Langs.of(c.language, Locale.ENGLISH)
        return TextFormat(lang, if (c.arabicDigits) Digits.ARABIC_INDIC else Digits.WESTERN, c.use24h, Words.of(lang))
    }

    @Test fun spanishAsOnThePhone() {
        val c = Names.configs.first { it.language == "es" }
        val monday = LocalDate.of(2026, 11, 30); val wednesday = LocalDate.of(2026, 12, 2)
        assertEquals("lun., 30 nov.", text(c).date(monday, today))
        assertEquals("lun., 8 feb. 2027", text(c).date(LocalDate.of(2027, 2, 8), today))
        assertEquals("30 nov. – 2 dic.", text(c).dateRange(monday, wednesday, today))
        assertEquals("the watch face", "lun., 30 nov.", face(c).date(monday, weekday = true, short = true, year = false))
        assertEquals("30 nov. – 2 dic.", face(c).dateRange(monday, wednesday, today))
        // In full it keeps its "de".
        assertTrue(text(c).longDate(monday), "30 de noviembre" in text(c).longDate(monday))
        assertTrue("30 de noviembre" in face(c).date(monday, year = false))
    }

    /** The phone's rule (its Format.shortDate): the language's short weekday and month in its own short order. */
    @Test fun everyLanguageByThePhonesRule() {
        var compared = 0
        for (c in Names.configs) {
            val t = text(c); val w = t.other ?: continue; val f = face(c)
            for (i in 0L until 400L step 9) {
                val d = today.plusDays(i)
                fun short(year: Boolean) = w.weekdayDate(w.weekday(d.dayOfWeek, short = true),
                    w.shortDate(t.digits(d.dayOfMonth.toString()), w.month(d.month, inDate = true, short = true), if (year) t.digits(d.year.toString()) else null))
                assertEquals("${c.language} $d", short(d.year != today.year), t.date(d, today))
                assertEquals("${c.language} $d, the watch face", short(false), f.date(d, weekday = true, short = true, year = false))
                compared++
            }
        }
        assertTrue("$compared", compared >= 9 * 45)
    }
}
