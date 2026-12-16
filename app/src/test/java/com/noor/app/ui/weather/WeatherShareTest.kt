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

/** (Polish hunt, 16 December 2026) The UV tile's zero at night: no lone "٠" under the curve. */
class UvNightZeroTest {
    @org.junit.Test fun aZeroUvAtNightHasNoNumber() {
        val from = 1_000_000L; val to = from + 13 * 3600L
        org.junit.Assert.assertTrue(uvHidesItsZero(0f, from - 3 * 3600L, from, to))      // 03:00
        org.junit.Assert.assertTrue(uvHidesItsZero(0.3f, to + 3600L, from, to))           // 20:00
        org.junit.Assert.assertFalse(uvHidesItsZero(0f, from + 600L, from, to))           // 06:10, on the curve
        org.junit.Assert.assertFalse(uvHidesItsZero(0.6f, from - 3600L, from, to))        // rounds to 1
        org.junit.Assert.assertFalse(uvHidesItsZero(Float.NaN, from - 3600L, from, to))   // no data: "–"
    }
}
