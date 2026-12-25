package com.noor.prayer

import com.noor.prayer.dua.Grade
import com.noor.prayer.dua.Translator
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** (25 December 2026) The gradings put together from the approved names ([HadithNamesTest]): each wholly in one language. */
class HadithGradeNamesTest {
    private val others = listOf("bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")
    private val shown = Grade.entries - Grade.IN_BUKHARI - Grade.IN_MUSLIM

    @Test fun englishAndArabicAreUnchanged() {
        for (g in Grade.entries) { assertEquals(g.en, g.name("en")); assertEquals(g.ar, g.name("ar")) }
        assertEquals("Hasan: at-Tirmidhi, al-Albani", Grade.HASAN_TIRMIDHI_ALBANI.en)
        assertEquals("حسن: الترمذي، الألباني", Grade.HASAN_TIRMIDHI_ALBANI.ar)
    }

    @Test fun aGradingIsNeverHalfTranslated() {
        // Where the word has no confirmed name, the grader's name is in English beside it, though the language has one for him.
        for (t in listOf("fr", "in", "ru", "tr")) assertEquals("Hasan sahih: al-Albani", Grade.HASAN_SAHIH_ALBANI.name(t), t)
        for (t in listOf("bn", "de", "es", "fr", "ru")) assertEquals("Agreed upon", Grade.AGREED.name(t), t)
        assertEquals("Authentique\u00A0: Al Albânî", Grade.SAHIH_ALBANI.name("fr"))
        assertEquals("Hasen: Tirmizî, Elbânî", Grade.HASAN_TIRMIDHI_ALBANI.name("tr"))
        assertEquals("حسن: ترمذی، البانی", Grade.HASAN_TIRMIDHI_ALBANI.name("ur"))
    }

    @Test fun whatNoPublisherWordsIsMinhadsOwnUnchanged() {
        for (g in listOf(Grade.SAHIH_WITHOUT_RAIN, Grade.SAHIH_WITHOUT_KARIM)) for (t in others) assertEquals(if (t == "ur") g.ar else g.en, g.name(t), "$g, $t")
    }

    @Test fun urduHasNoLatinLetterButTheOneTranslatorNoUrduPageNames() {
        val latin = Regex("\\p{IsLatin}")
        for (g in shown) assertTrue(!latin.containsMatchIn(g.name("ur")), "$g: ${g.name("ur")}")
        assertEquals(listOf(Translator.AHMAD_HASAN), Translator.entries.filter { latin.containsMatchIn(it.name("ur")) })
        // Nobody's credit is dropped, and the other languages name the translators as before.
        for (tr in Translator.entries) for (t in others + "en") { assertTrue(tr.name(t).isNotBlank()); if (t != "ur") assertEquals(tr.en, tr.name(t)) }
    }
}
