package com.noor.wear

import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

class WearTextTest {
    private val zone = ZoneId.of("Asia/Dubai")
    private val asr = ZonedDateTime.of(2026, 11, 4, 15, 14, 0, 0, zone).toInstant()

    @Test fun englishTwelveHour() {
        val t = WearText(TestConfigs.dubai("en"))
        assertEquals("3:14 PM", t.time(asr, zone))
        assertEquals("Asr", t.name(Prayer.ASR))
        assertEquals("23:07", t.countdown(Duration.ofSeconds(23 * 60 + 7)))
        assertEquals("1:02:03", t.countdown(Duration.ofSeconds(3723)))
        assertEquals("1 h 3 min", t.remaining(Duration.ofSeconds(3723)))
    }

    @Test fun arabicWithArabicIndicDigits() {
        val t = WearText(TestConfigs.dubai("ar", arabicDigits = true))
        assertEquals("٣:١٤ م", t.time(asr, zone))
        assertEquals("العصر", t.name(Prayer.ASR))
        assertEquals("دبي", t.place(TestConfigs.dubai()))
        assertEquals("٢٣:٠٧", t.countdown(Duration.ofSeconds(23 * 60 + 7)))
    }

    @Test fun followsWatchLanguageWhenPhoneSaysSystem() {
        // (0.34: the language is a Lang, not the Boolean `arabic`.)
        assertEquals(com.noor.prayer.text.Langs.AR, WearText(TestConfigs.dubai(""), Locale.forLanguageTag("ar")).lang)
        assertEquals(com.noor.prayer.text.Langs.EN, WearText(TestConfigs.dubai(""), Locale.ENGLISH).lang)
        assertEquals(com.noor.prayer.text.Langs.EN, WearText(null, Locale.ENGLISH).lang)
    }

    @Test fun twentyFourHour() {
        val t = WearText(TestConfigs.dubai().copy(use24h = true))
        assertEquals("15:14", t.time(asr, zone))
        val fajr = ZonedDateTime.of(2026, 11, 5, 5, 9, 0, 0, zone).toInstant()
        assertEquals("05:09", t.time(fajr, zone))
        assertEquals("05:09", t.timeShort(fajr, zone))
        assertEquals("5:09", WearText(TestConfigs.dubai()).timeShort(fajr, zone))
    }

    /** 0.9.8: the digits chosen, whatever the watch's default locale (an Arabic watch writes Arabic-Indic digits). */
    @org.junit.Test fun digitsWhateverTheDefaultLocale() {
        val saved = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-SA"))
            val w = WearText(TestConfigs.dubai("en", arabicDigits = false))
            org.junit.Assert.assertEquals("1:05:09", w.digits("%d:%02d:%02d".format(1, 5, 9)))
            val a = WearText(TestConfigs.dubai("ar", arabicDigits = true))
            org.junit.Assert.assertEquals("١:٠٥:٠٩", a.digits("1:05:09"))
        } finally { java.util.Locale.setDefault(saved) }
    }
}
