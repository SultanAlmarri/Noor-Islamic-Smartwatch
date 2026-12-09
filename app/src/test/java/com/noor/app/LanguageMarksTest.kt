package com.noor.app

import android.app.Application
import androidx.test.core.app.ApplicationProvider
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * 0.34 design review: in the nine languages with Western digits, numbers take the language's own marks ("1,633 km" read
 * as 1.6 km in German); English, Arabic and Arabic-Indic digits keep 0.33's; the year and its era stay together and the
 * notification can still take the era off.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LanguageMarksTest {
    @Test fun numbersTakeTheLanguagesMarks() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        fun phone(tag: String?, n: Numerals = Numerals.WESTERN) =
            Formatter(false, n, TimeFormat.H24, tag?.let { CoreWords.of(app, Langs.byTag(it)!!) })
        fun core(tag: String, d: Digits = Digits.WESTERN) = Langs.byTag(tag)!!.let { TextFormat(it, d, true, CoreWords.of(app, it)) }

        // English and Arabic as 0.33.
        assertEquals("1,633 km", phone(null).kilometres(1633.0))
        assertEquals("1,633 km", core("en").kilometres(1633.0))
        assertTrue(phone(null).degrees(259.39).contains("259.39°"))
        // The nine with Western digits.
        assertEquals("1.633 km", phone("de").kilometres(1633.0))
        assertEquals("1.633 km", core("de").kilometres(1633.0))
        assertTrue(phone("de").degrees(259.39).contains("259,39°"))
        assertTrue(core("de").degrees(259.39).contains("259,39°"))
        // (0.36) The weather's decimals ("9.6 h" of sunshine was "9.6" in German).
        assertEquals("9.6", phone(null).decimal("9.6"))
        assertEquals("9,6", phone("de").decimal("9.6"))
        assertEquals("9.6", phone("ms").decimal("9.6"))
        assertEquals("٩٫٦", Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H24).decimal("9.6"))
        assertEquals("9.6", Formatter(true, Numerals.WESTERN, TimeFormat.H24).decimal("9.6"))
        assertTrue(phone("fr").kilometres(1633.0).startsWith("1 633"))
        assertTrue(phone("ru").kilometres(1633.0).startsWith("1 633"))
        assertTrue(phone("tr").kilometres(1633.0).startsWith("1.633"))
        assertTrue(phone("ms").kilometres(1633.0).startsWith("1,633"))
        assertTrue(phone("in").kilometres(1633.0).startsWith("1.633"))
        // Arabic-Indic digits keep their own marks in any language.
        assertTrue(phone("de", Numerals.ARABIC_INDIC).kilometres(1633.0).startsWith("١٬٦٣٣"))
        assertTrue(core("de", Digits.ARABIC_INDIC).kilometres(1633.0).startsWith("١٬٦٣٣"))

        // The era kept with its year, and still taken off where room is short.
        val de = core("de")
        val hijri = de.words.hijriDate("24", "Dschumada l-ula", "1448", era = true)
        assertTrue(hijri, hijri.endsWith("1448 n. H."))
        CoreWords.of(app, Langs.DE).let { w -> assertEquals("24. Dschumada l-ula 1448", CoreWords.withoutEra(w.hijriDate("24", "Dschumada l-ula", "1448", era = true))) }
        assertEquals("24 Jumada al-Ula 1448", CoreWords.withoutEra("24 Jumada al-Ula 1448 AH"))
    }
}
