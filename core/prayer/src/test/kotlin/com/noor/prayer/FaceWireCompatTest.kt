package com.noor.prayer

import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceDigits
import com.noor.prayer.face.FaceLanguage
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Langs
import java.time.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/**
 * 0.34 step B: Minhad Studio's design travels between phone and watch as before, both ways. The format did not
 * change (`FaceGoldenTest` locks the encodings byte for byte); this holds the language and digits fields to 0.33's
 * reading of them, kept here as a copy: a 0.33 watch reads what a 0.34 phone writes exactly as before, a 0.34 watch
 * reads what a 0.33 phone writes exactly as before, and a language or digit set a reader does not know (a later
 * phone's "tr", "persian") falls back to "follow" in both, as it always has.
 */
class FaceWireCompatTest {
    /** 0.33's reading of the two fields (FaceDesign.decode's `pick` over 0.33's enums), copied. */
    private fun lang033(v: String?): String = listOf("follow", "en", "ar").firstOrNull { it == v } ?: "follow"
    private fun digits033(v: String?): String = listOf("follow", "western", "arabic").firstOrNull { it == v } ?: "follow"

    private fun withFields(base: String, lang: String, digits: String): String =
        base.lineSequence().filter { it.isNotEmpty() }.joinToString("\n") {
            when {
                it.startsWith("lang=") -> "lang=$lang"
                it.startsWith("digits=") -> "digits=$digits"
                else -> it
            }
        } + "\n"

    @Test fun bothWays() {
        val langs = listOf("follow", "en", "ar", "tr", "in", "id", "ur", "bn", "fa", "", "AR", "en-US", "xx")
        val digits = listOf("follow", "western", "arabic", "persian", "bengali", "", "ARABIC")
        for (t in FaceTemplates.all) {
            // New phone -> old watch: what 0.34 writes, 0.33 reads as the same choice.
            for (l in FaceLanguage.entries) for (g in FaceDigits.entries) {
                val written = t.copy(language = l, digits = g).encode()
                val m = written.lines().filter { '=' in it }.associate { it.substringBefore('=') to it.substringAfter('=') }
                assertEquals(l.id, lang033(m["lang"]), "${t.id} $l")
                assertEquals(g.id, digits033(m["digits"]), "${t.id} $g")
                assertEquals(t.copy(language = l, digits = g), FaceDesign.decode(written))
            }
            // Old phone -> new watch (and a later phone's values -> either watch): every value read as 0.33 read it.
            val base = t.encode()
            for (l in langs) for (g in digits) {
                val d = FaceDesign.decode(withFields(base, l, g))!!
                assertEquals(lang033(l), d.language.id, "${t.id} lang=$l")
                assertEquals(digits033(g), d.digits.id, "${t.id} digits=$g")
                assertEquals(t.copy(language = d.language, digits = d.digits), d)
            }
        }
    }

    @Test fun theChoicesNameTheirLanguageAndDigits() {
        assertNull(FaceLanguage.FOLLOW.lang); assertEquals(Langs.EN, FaceLanguage.EN.lang); assertEquals(Langs.AR, FaceLanguage.AR.lang)
        // The stored id is the language's own tag, so a later language can be stored the same way.
        for (l in FaceLanguage.entries) if (l != FaceLanguage.FOLLOW) assertEquals(l.id, l.lang!!.tag)
        assertNull(FaceDigits.FOLLOW.set); assertEquals(Digits.WESTERN, FaceDigits.WESTERN.set); assertEquals(Digits.ARABIC_INDIC, FaceDigits.ARABIC.set)
    }

    /**
     * The face follows the app's language as the watch's text does: a language the watch does not ship, from a later
     * phone, is the watch's own language. (0.34: Turkish ships, so the example is now Persian, prepared but not offered;
     * "tr" itself now goes through, below.)
     */
    @Test fun followingALanguageTheWatchDoesNotHave() {
        val dubai = WatchConfig(
            GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", false, Profiles.DUBAI_IACAD.id, null,
            HighLatitudeRule.ANGLE_BASED, emptyMap(), 0, "en", false, false, 1L, countryCode = "AE",
        )
        val at = Instant.parse("2026-11-16T10:07:30Z")
        // What the readers make of an unknown language ("": the watch's own) and what a config holding it shows.
        assertEquals("", WatchConfig.decode(dubai.copy(language = "fa").encode())!!.language)
        assertEquals("tr", WatchConfig.decode(dubai.copy(language = "tr").encode())!!.language)
        assertEquals(Langs.TR, FaceData.build(FaceTemplates.HORIZON, dubai.copy(language = "tr"), at, deviceArabic = false).text.lang)
        for (deviceArabic in listOf(false, true)) {
            val own = FaceData.build(FaceTemplates.HORIZON, dubai.copy(language = ""), at, deviceArabic = deviceArabic)
            val tr = FaceData.build(FaceTemplates.HORIZON, dubai.copy(language = "fa"), at, deviceArabic = deviceArabic)
            assertEquals(own.text.lang, tr.text.lang)
            assertEquals(if (deviceArabic) Langs.AR else Langs.EN, tr.text.lang)
            assertEquals(own.date, tr.date); assertEquals(own.next!!.name, tr.next!!.name)
        }
    }
}
