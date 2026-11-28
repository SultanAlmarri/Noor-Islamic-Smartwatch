package com.noor.app.ui.settings

import com.noor.app.data.WorldStore
import com.noor.prayer.Profiles
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.27) The calculation methods' search: a method is found by its name, its authority, a country it serves (where
 * Minhad chooses it by itself) and its angles, typed in English or Arabic, in either digits, without accents or case
 * mattering; every word typed must be found; nothing typed lists every method.
 */
class MethodSearchTest {
    private val hay = Profiles.ALL.associate { it.id to MethodSearch.haystack(it) { cc, ar -> WorldStore.countryName(cc, ar) } }
    private fun find(q: String) = Profiles.ALL.filter { MethodSearch.matches(hay.getValue(it.id), q) }.map { it.id }

    @Test fun findsByNameAuthorityCountryAndAngle() {
        assertEquals(Profiles.ALL.map { it.id }, find(""))
        assertEquals(Profiles.ALL.map { it.id }, find("   "))
        // By the method's own name, in either language and either case.
        assertTrue(Profiles.MWL.id in find("muslim world"))
        assertTrue(Profiles.MWL.id in find("رابطة العالم"))
        // By the authority that uses it, and by a word only its search keywords knew in Settings' own search.
        assertEquals(listOf(Profiles.DUBAI_IACAD.id), find("dulook"))
        assertTrue(Profiles.DUBAI_IACAD.id in find("IACAD"))
        // By a country it serves: Egypt, in English and in Arabic, with or without its hamza and case.
        assertTrue(Profiles.EGYPT.id in find("Egypt")); assertTrue(Profiles.EGYPT.id in find("مصر"))
        assertTrue("Egypt's own method only", Profiles.MWL.id !in find("egypt"))
        assertTrue(Profiles.UMM_AL_QURA.id in find("saudi")); assertTrue(Profiles.UMM_AL_QURA.id in find("السعودية"))
        assertTrue(Profiles.UMM_AL_QURA.id in find("السعوديه"))   // ta marbuta typed as ha
        // A country without an authority of its own is served by the Muslim World League, as Minhad chooses by itself.
        assertTrue(Profiles.MWL.id in find("Germany")); assertTrue(Profiles.MWL.id in find("ألمانيا")); assertTrue(Profiles.MWL.id in find("المانيا"))
        // By its ISO code.
        assertTrue(Profiles.SINGAPORE.id in find("SG"))
        // By an angle, in Western and in Arabic-Indic digits.
        assertTrue(Profiles.ISNA.id in find("15")); assertTrue(Profiles.ISNA.id in find("١٥"))
        assertEquals(find("18.5"), find("١٨.٥"))
        assertTrue(Profiles.UMM_AL_QURA.id in find("18.5"))
        // Every word must be found; a word found nowhere finds nothing.
        assertTrue(find("egypt germany").isEmpty())
        assertTrue(find("zzzz").isEmpty())
    }
}
