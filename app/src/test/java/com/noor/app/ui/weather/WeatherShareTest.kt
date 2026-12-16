package com.noor.app.ui.weather

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * (Polish hunt, 16 December 2026, seen on the emulator) The weather's shares (rain chance, humidity, clouds) were a
 * figure and a bare "%": in Arabic "%٠" where Arabic writes "٠٪". Now in the language's own form.
 */
class WeatherShareTest {
    @Test fun sharesAreWrittenAsTheLanguageWritesThem() {
        val arIndic = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)
        assertEquals("٣٪", share(arIndic, 3.2f))
        assertEquals("٠٪", share(arIndic, 0f))
        assertEquals("٪", arIndic.percentSign)
        assertEquals("3٪", share(Formatter(true, Numerals.WESTERN, TimeFormat.H12), 3f))
        val en = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        assertEquals("45%", share(en, 45f))
        assertEquals("%", en.percentSign)
        assertEquals("–", share(en, Float.NaN))
        assertEquals("0.9%", litPercent(en, 0.009))
        assertEquals("٠٫٩٪", litPercent(arIndic, 0.009))
    }
}
