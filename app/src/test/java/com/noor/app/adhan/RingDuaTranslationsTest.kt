package com.noor.app.adhan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (15 December 2026) The meaning of the du'a after the Adhan (Sahih al-Bukhari 614) in each of Minhad's eleven
 * languages: a published translation of the whole hadith, letter for letter, with where it was read; or, where none is
 * published, none (the card then shows the Arabic, the du'a's Latin spelling and the reference): never Minhad's own.
 * `RingDuaCardLanguagesTest` shows each on the card.
 */
class RingDuaTranslationsTest {
    companion object {
        val ALL = listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")
        /** Where each language's translation of the whole hadith was read (HadeethEnc, hadith 10635; its Indonesian is "id"). */
        val SOURCED = mapOf(
            "bn" to "https://hadeethenc.com/bn/browse/hadith/10635",
            "de" to "https://hadeethenc.com/de/browse/hadith/10635",
            "es" to "https://hadeethenc.com/es/browse/hadith/10635",
            "in" to "https://hadeethenc.com/id/browse/hadith/10635",
            "ru" to "https://hadeethenc.com/ru/browse/hadith/10635",
            "tr" to "https://hadeethenc.com/tr/browse/hadith/10635",
            "ur" to "https://hadeethenc.com/ur/browse/hadith/10635",
        )
        /** English and Arabic: their own parts. */
        val OWN = setOf("en", "ar")
        /**
         * No published translation found (15 December 2026): HadeethEnc has 10635 in neither (its API answers 404 for
         * both, and its mirror hadeeth.islamcontent.com lists neither among the hadith's translations); sunnah.com has
         * neither language.
         */
        val NONE = setOf("fr", "ms")
    }

    @Test fun everyLanguageHasAPublishedTranslationOrTheFallback() {
        assertEquals("every language is in exactly one group", ALL.sorted(), (SOURCED.keys + OWN + NONE).sorted())
        assertEquals("the groups do not overlap", ALL.size, SOURCED.size + OWN.size + NONE.size)
        for (lang in ALL) {
            val p = RingDuaText.published(lang)
            if (lang in SOURCED) {
                assertNotNull("$lang has its published translation", p)
                assertEquals(lang, p!!.lang)
                assertEquals("$lang says where it was read", SOURCED.getValue(lang), p.url)
                assertTrue("$lang is the whole hadith, not a word of it", p.text.length > 300)
            } else assertNull("$lang shows no meaning: never a translation of Minhad's own", p)
        }
        // Indonesian whichever code Android answers ("in" until Java 17 and newer Android, "id" since).
        assertSame(RingDuaText.published("in"), RingDuaText.published("id"))
        assertSame(RingDuaText.published("in"), RingDuaText.published("in-ID"))
        // The Urdu, as published, has no Latin letter in it.
        assertFalse(Regex("\\p{IsLatin}").containsMatchIn(RingDuaText.published("ur")!!.text))
        // (15 December 2026) It carries the du'a itself in Arabic, so the Urdu card needs no Latin spelling of it: its
        // words from «اللهم» to «وعدته», the vowel marks set aside (the two sources place them differently).
        fun bare(x: String) = x.replace(Regex("[\u064B-\u0652\u0670]"), "")
        val urdu = bare(RingDuaText.published("ur")!!.text)
        for (w in bare(com.noor.prayer.dua.DuaEvidence.adhanDua).replace("،", "").split(' ').filter { it.isNotBlank() })
            assertTrue("the published Urdu has the du'a's word $w", w in urdu)
    }

}
