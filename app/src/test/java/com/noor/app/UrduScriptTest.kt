package com.noor.app

import com.noor.app.data.Numerals
import com.noor.app.data.ResolvedPlace
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.WatchConfig
import com.noor.prayer.geo.PlaceNaming
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import com.noor.prayer.text.TextFormat
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * (Polish hunt, 15 December 2026) No Latin letters on an Urdu screen. The ring screen in Urdu read "Dubai · PM 11:36":
 * - A 12-hour time in Urdu ends with the period of the day CLDR gives Urdu (رات, صبح, دوپہر, سہ پہر, شام), at CLDR's
 *   hours: CLDR has no Urdu AM/PM (ur.xml leaves them to the root's Latin "AM"/"PM"). Checked hour by hour against the
 *   JDK's own CLDR data. The phone's formatter and core's (the watch's, the face's, the alerts') write the same.
 * - (16 December) Bengali the same: CLDR's bn AM/PM are Latin too, and its six periods (রাত্রি, ভোর, সকাল, দুপুর,
 *   বিকাল, সন্ধ্যা) are said instead, at CLDR's hours; its AM/PM words are Bengali (পূর্বাহ্ণ, অপরাহ্ণ).
 * - Every other language keeps its AM/PM exactly.
 * - A place with no Urdu name of its own is named by its Arabic name (a real source's, in Urdu's script), not the
 *   English one; with neither, the English one, as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class UrduScriptTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private fun latin(s: String) = s.any { Character.UnicodeScript.of(it.code) == Character.UnicodeScript.LATIN }

    @Test fun urduScreensHaveNoLatinLetters() {
        CoreWords.install(app)
        val ur = CoreWords.of(app, Langs.UR)
        val cldr = DateTimeFormatter.ofPattern("BBBBB", Locale.forLanguageTag("ur"))
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12, ur)
        val core = TextFormat(Langs.UR, Digits.WESTERN, false, ur)
        for (h in 0..23) {
            val period = ur.dayPeriod(h)
            assertFalse("$h: $period", latin(period))
            // (CLDR's "midnight" is for 00:00 exactly; a clock at 00:00 says night, as at 00:30.)
            val expected = cldr.format(LocalTime.of(h, 30)).replace(' ', ' ')
            assertEquals("hour $h", expected, period)
            for (m in listOf(0, 59)) {
                val t = f.timeText(h * 60 + m)
                assertFalse(t, latin(t))
                assertEquals(core.time(h * 60 + m).let { (a, b) -> "$a $b" }, t)
            }
        }
        assertEquals("11:36 رات", f.timeText(23 * 60 + 36))
        assertEquals("5:34 صبح", f.timeText(5 * 60 + 34))
        assertEquals("12:17 دوپہر", f.timeText(12 * 60 + 17))
        assertEquals("4:05 سہ پہر", f.timeText(16 * 60 + 5))
        assertEquals("6:54 شام", f.timeText(18 * 60 + 54))
        assertFalse(latin(ur.ampm(false) + ur.ampm(true)))
        // Bengali, against the JDK's CLDR as Urdu.
        val bn = CoreWords.of(app, Langs.BN)
        val bnCldr = DateTimeFormatter.ofPattern("BBBBB", Locale.forLanguageTag("bn"))
        val fb = Formatter(false, Numerals.WESTERN, TimeFormat.H12, bn)
        val coreBn = TextFormat(Langs.BN, Digits.WESTERN, false, bn)
        for (h in 0..23) {
            assertEquals("bn hour $h", bnCldr.format(LocalTime.of(h, 30)), bn.dayPeriod(h))
            for (m in listOf(0, 59)) {
                val t = fb.timeText(h * 60 + m)
                assertFalse(t, latin(t))
                assertEquals(coreBn.time(h * 60 + m).let { (a, b) -> "$a $b" }, t)
            }
        }
        assertEquals("5:34 ভোর", fb.timeText(5 * 60 + 34))
        assertEquals("7:05 সকাল", fb.timeText(7 * 60 + 5))
        assertEquals("6:54 সন্ধ্যা", fb.timeText(18 * 60 + 54))
        assertEquals("11:36 রাত্রি", fb.timeText(23 * 60 + 36))
        assertFalse(latin(bn.ampm(false) + bn.ampm(true)))
        // Every other language: its AM/PM, unchanged.
        for (lang in listOf(Langs.TR, Langs.MS, Langs.ES, Langs.FR, Langs.DE, Langs.RU, Langs.IN)) {
            val w = CoreWords.of(app, lang)
            for (h in 0..23) assertEquals("${lang.tag} $h", w.ampm(h >= 12), w.dayPeriod(h))
        }
        assertEquals("11:36 PM", Formatter(false, Numerals.WESTERN, TimeFormat.H12).timeText(23 * 60 + 36))
        assertEquals("11:36 م", Formatter(true, Numerals.WESTERN, TimeFormat.H12).timeText(23 * 60 + 36))

        // Place names.
        assertTrue(PlaceNaming.arabicStandsIn(Langs.UR))
        for (lang in listOf(Langs.EN, Langs.AR, Langs.BN, Langs.FR, Langs.TR)) assertFalse(lang.tag, PlaceNaming.arabicStandsIn(lang))
        val dubai = ResolvedPlace(GeoPoint(25.2, 55.3), ZoneId.of("Asia/Dubai"), "Dubai", "دبي", true, "AE", "AE-DU", 0L)
        assertEquals("دبي", dubai.name(Langs.UR))
        assertEquals("Dubai", dubai.name(Langs.FR))
        assertEquals("Dubai", dubai.copy(nameAr = null).name(Langs.UR))
        assertEquals("دبئی", dubai.copy(names = mapOf("ur" to com.noor.app.data.PlaceName("دبئی", null))).name(Langs.UR))
        val cfg = WatchConfig(GeoPoint(25.2, 55.3), "Asia/Dubai", "Dubai", "دبي", false, "mwl", null,
            HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, "ur", false, false, 0L)
        assertEquals("دبي", cfg.place(Langs.UR))
        assertEquals("Dubai", cfg.place(Langs.FR))
        assertEquals("Dubai", cfg.copy(placeAr = null).place(Langs.UR))
    }
}
