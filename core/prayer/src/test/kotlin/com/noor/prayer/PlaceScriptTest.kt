package com.noor.prayer

import com.noor.prayer.geo.AddressParts
import com.noor.prayer.geo.GazPlace
import com.noor.prayer.geo.PlaceLabel
import com.noor.prayer.geo.PlaceNaming
import com.noor.prayer.geo.PlaceScript
import com.noor.prayer.text.Langs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * (0.35, the owner: "even though I have the app language set in Arabic, the area that I'm in is still displayed in
 * English") A place's name is kept as a language's name only if it is written in that language's script.
 */
class PlaceScriptTest {
    @Test fun eachLanguageHasItsScript() {
        assertTrue(PlaceScript.fits("البرشاء", Langs.AR))
        assertTrue(PlaceScript.fits("البرشاء 1", Langs.AR))
        assertTrue(PlaceScript.fits("دبي، الإمارات", Langs.AR))
        assertFalse(PlaceScript.fits("Al Barsha First", Langs.AR))
        assertFalse(PlaceScript.fits("JLT أبراج", Langs.AR), "a name in two scripts is not Arabic")
        assertFalse(PlaceScript.fits("123", Langs.AR), "no letter")
        assertFalse(PlaceScript.fits("", Langs.AR)); assertFalse(PlaceScript.fits(null, Langs.AR))
        assertTrue(PlaceScript.fits("کراچی", Langs.UR))
        assertTrue(PlaceScript.fits("Москва", Langs.RU)); assertFalse(PlaceScript.fits("Moskva", Langs.RU))
        assertTrue(PlaceScript.fits("ঢাকা", Langs.BN)); assertFalse(PlaceScript.fits("Dhaka", Langs.BN))
        for (l in listOf(Langs.EN, Langs.IN, Langs.MS, Langs.TR, Langs.FR, Langs.DE, Langs.ES)) {
            assertTrue(PlaceScript.fits("Za’abeel", l)); assertTrue(PlaceScript.fits("İstanbul", l)); assertTrue(PlaceScript.fits("Dubaï", l))
            assertFalse(PlaceScript.fits("دبي", l)); assertFalse(PlaceScript.fits("Москва", l)); assertFalse(PlaceScript.fits("北京", l))
        }
    }

    @Test fun aGeocodersPartsInAnotherScriptAreLeftOut() {
        // Asked for Arabic, the geocoder names the district in Latin letters and the city in Arabic: the district has
        // no Arabic name, so none (the English one is shown; the owner, 7 December 2026: never the city in its place).
        val ar = AddressParts("Al Barsha First", "دبي", null, "دبي", "AE", "الإمارات العربية المتحدة")
        assertNull(PlaceNaming.label(ar, precise = true, lang = Langs.AR))
        // Approximate: the city, named in Arabic.
        assertEquals(PlaceLabel("دبي", "الإمارات العربية المتحدة"), PlaceNaming.label(ar, precise = false, lang = Langs.AR))
        // An Arabic district beside a Latin city: the context is left out, never two scripts.
        assertEquals(PlaceLabel("البرشاء", "الإمارات"), PlaceNaming.label(AddressParts("البرشاء", "Dubai", null, "Dubai", "AE", "الإمارات"), true, Langs.AR))
        // Nothing in the script: no name (the offline list is asked instead).
        assertNull(PlaceNaming.label(AddressParts("Al Barsha First", "Dubai", null, "Dubai", "AE", "United Arab Emirates"), true, Langs.AR))
        // In its script, as before.
        assertEquals(PlaceLabel("البرشاء", "دبي"), PlaceNaming.label(AddressParts("البرشاء", "دبي", null, "دبي", "AE", null), true, Langs.AR))
        // Asked for English, a village named in its own script only: no English name.
        assertNull(PlaceNaming.label(AddressParts(null, "Москва", null, null, "RU", null), true, Langs.EN))
    }

    @Test fun theGazetteerNeverGivesALatinNameAsArabic() {
        fun g(name: String, ar: String?) = GazPlace(1, name, ar, GeoPoint(25.1, 55.2), "AE", "03", "Dubai", 0, "Asia/Dubai")
        assertNull(PlaceNaming.label(g("Al Barsha First", null), arabic = true), "until 0.34: \"Al Barsha First\" as the Arabic name")
        assertNull(PlaceNaming.label(g("Al Barsha First", "Al Barsha"), arabic = true), "a Latin \"Arabic\" name is not one")
        assertEquals(PlaceLabel("البرشاء", null), PlaceNaming.label(g("Al Barsha", "البرشاء"), arabic = true))
        assertEquals(PlaceLabel("Al Barsha", "Dubai"), PlaceNaming.label(g("Al Barsha", "البرشاء"), arabic = false))
    }

    @Test fun theWatchReceivesTheNameInItsLanguage() {
        val c = WatchConfig(GeoPoint(25.1, 55.2), "Asia/Dubai", "Al Barsha", "البرشاء", true, Profiles.MWL.id, null, HighLatitudeRule.ANGLE_BASED,
            emptyMap(), 0, "fr", false, false, 1L, "AE", placeNames = mapOf("en" to "Al Barsha", "ar" to "البرشاء", "fr" to "Al Barsha (Dubaï)"))
        val back = WatchConfig.decode(c.encode())!!
        assertEquals(c.placeNames, back.placeNames)
        assertEquals("Al Barsha (Dubaï)", back.place(Langs.FR))
        assertEquals("البرشاء", back.place(Langs.AR))
        assertEquals("Al Barsha", back.place(Langs.RU), "no Russian name: the English one")
        // A phone of 0.34 sends no names: the watch reads its two as before.
        val old = WatchConfig.decode(c.copy(placeNames = emptyMap()).encode())!!
        assertEquals(emptyMap(), old.placeNames)
        assertEquals("البرشاء", old.place(Langs.AR)); assertEquals("Al Barsha", old.place(Langs.FR))
        assertFalse(c.copy(placeNames = emptyMap()).encode().contains("names="))
    }
    @Test fun theOwnersRuleForALine() {
        // The owner, 7 December 2026: the name in the user's language where a real source has one, else the English
        // name. Never translated, never the city in its place, never two scripts in one line.
        val ar = Langs.AR
        assertEquals(PlaceLabel("البرشاء", "دبي"), PlaceNaming.shown(ar, "البرشاء", "دبي", "Al Barsha", "Dubai"))
        assertEquals(PlaceLabel("Al Barsha First", "Dubai"), PlaceNaming.shown(ar, null, "دبي", "Al Barsha First", "Dubai"))
        // An Arabic name with a Latin context: the context is left out, never "البرشاء، Dubai".
        assertEquals(PlaceLabel("البرشاء", null), PlaceNaming.shown(ar, "البرشاء", "Dubai", "Al Barsha", "Dubai"))
        // A Latin name stored in the Arabic slot by 0.34 is not shown as Arabic: the English line instead.
        assertEquals(PlaceLabel("Al Barsha First", "Dubai"), PlaceNaming.shown(ar, "Al Barsha First", "دبي", "Al Barsha First", "Dubai"))
        // In English too, a name the source has in its own script keeps no context in another.
        assertEquals(PlaceLabel("Москва", null), PlaceNaming.shown(Langs.EN, null, null, "Москва", "Moscow Oblast"))
        assertEquals(PlaceLabel("Al Barsha First", "Dubai"), PlaceNaming.shown(Langs.RU, null, "Дубай", "Al Barsha First", "Dubai"))
        assertEquals(PlaceLabel("Dubaï", null), PlaceNaming.shown(Langs.FR, "Dubaï", null, "Dubai", "United Arab Emirates"))
        assertTrue(PlaceNaming.sameScript("Dubai", "Émirats")); assertFalse(PlaceNaming.sameScript("دبي", "Dubai"))
    }
}
