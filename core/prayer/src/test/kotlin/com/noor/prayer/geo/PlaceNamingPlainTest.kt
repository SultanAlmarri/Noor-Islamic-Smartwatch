package com.noor.prayer.geo

import kotlin.test.Test
import kotlin.test.assertEquals

/** (25 December 2026) How an English name is shown ([PlaceNaming.plain]): the same on every screen, phone and watch. */
class PlaceNamingPlainTest {
    @Test fun aRomanisedNameLosesTheMapMakersMarks() {
        assertEquals("Al Buraymi", PlaceNaming.plain("Al Buraym\u012B", "OM"))
        assertEquals("Hayy al Burayj", PlaceNaming.plain("\u1E28ayy al Burayj", "jo"))
        assertEquals("Al Khadra al Jadidah", PlaceNaming.plain("Al Kha\u1E11r\u0101\u2019 al Jad\u012Bdah", "OM"))
    }

    @Test fun namesOfOtherLanguagesKeepTheirLetters() {
        for ((n, cc) in listOf("K\u00F6ln" to "DE", "\u015Eanl\u0131urfa" to "TR", "S\u00E3o Paulo" to "BR", "Al Karama" to "AE", "23.12345\u00B0 N, 54.45678\u00B0 E" to "AE"))
            assertEquals(n, PlaceNaming.plain(n, cc))
        assertEquals("Al Buraym\u012B", PlaceNaming.plain("Al Buraym\u012B", null))
    }

    /** A place known only by its Arabic name (hayy al-Andalus, al-Awir with their hamzas): never a letter of it. */
    @Test fun anArabicNameIsLeftAsItIs() {
        for (n in listOf("\u062D\u064A \u0627\u0644\u0623\u0646\u062F\u0644\u0633", "\u0627\u0644\u0622\u062F\u0627\u0628", "\u0639\u064E\u0645\u0651\u0627\u0646"))
            assertEquals(n, PlaceNaming.plain(n, "AE"))
    }
}
