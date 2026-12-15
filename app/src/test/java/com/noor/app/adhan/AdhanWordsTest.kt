package com.noor.app.adhan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (0.37) The Adhan's words on the ringing screen: every meaning is a published translation's own words, every bundled
 * Adhan's phrases are whole and in the Adhan's order, and a sound without checked phrases shows none.
 */
class AdhanWordsTest {
    private val assets = File("src/main/assets").takeIf { it.isDirectory } ?: File("app/src/main/assets")

    /** Letters only, for comparing a meaning with the text it is taken from (quotation marks and case aside). */
    private fun bare(s: String) = s.lowercase().replace(Regex("[^\\p{L}\\p{N} ]"), "").replace(Regex(" +"), " ")

    @Test
    fun everyMeaningIsPublished() {
        for ((lang, byUnit) in AdhanWords.meanings) {
            val published = PublishedHadith.muslim385[lang]?.text
            val explained = AdhanWords.explained[lang].orEmpty()
            for ((unit, meaning) in byUnit) {
                if (lang == "en" && unit in AdhanWords.ownSources) continue
                // (15 December 2026) From HadeethEnc's explanation of the same hadith: its own words, exactly.
                if (unit in explained) {
                    val e = PublishedExplanation.muslim385[lang]
                    assertNotNull("$lang has HadeethEnc's explanation of Muslim 385 for its meaning of $unit", e)
                    assertTrue("$lang $unit (\"$meaning\") is HadeethEnc's explanation's own words, letter for letter", e!!.text.contains(meaning))
                    continue
                }
                assertNotNull("$lang has a published Muslim 385 for its meanings", published)
                assertTrue("$lang $unit (\"$meaning\") is a part of the published translation", bare(published!!).contains(bare(meaning)))
            }
        }
        // The two English meanings from elsewhere say where they are from; nothing else is unsourced.
        assertEquals(setOf("HAWL", "F"), AdhanWords.ownSources.keys)
        assertEquals("There is no might nor power except with Allah", AdhanWords.meanings.getValue("en").getValue("HAWL"))
        assertEquals("Prayer is better than sleep", AdhanWords.meanings.getValue("en").getValue("F"))
        // Which phrases have a published meaning in each language, and no more: the others show the Arabic and its Latin
        // spelling only (15 December 2026: docs/DUA_TIMES.md section 8). French and Malay: no Muslim 385 on HadeethEnc.
        val all = setOf("T", "S1", "S2", "H1", "H2", "L", "HAWL", "F")
        assertEquals(mapOf(
            "en" to all, "de" to all - "F", "ru" to all - "S1" - "F",
            "in" to setOf("T", "S1", "S2", "H1", "H2"), "tr" to setOf("T", "H1", "H2", "HAWL"),
            "es" to setOf("H1", "H2"), "bn" to setOf("H1", "H2"), "ur" to setOf("H1", "H2"),
        ), AdhanWords.meanings.mapValues { it.value.keys })
        for (lang in listOf("fr", "ms")) assertNull(lang, AdhanWords.meanings[lang])
        // Every meaning said to be from the explanation is one; the explanations are of Muslim 385 alone.
        for ((lang, units) in AdhanWords.explained) assertTrue(lang, AdhanWords.meanings[lang].orEmpty().keys.containsAll(units))
        for (p in PublishedExplanation.muslim385.values)
            assertEquals(p.lang, "https://hadeethenc.com/${if (p.lang == "in") "id" else p.lang}/browse/hadith/65086", p.url)
        // No Latin letter in an Urdu meaning, and none of a Latin comma where the app joins two: «، ».
        assertTrue(AdhanWords.meanings.getValue("ur").values.none { Regex("[A-Za-z,]").containsMatchIn(it) })
        assertEquals("نماز کی طرف آؤ، کام یابی کے سبب کی جانب آؤ", AdhanWords.said(AdhanPhrases.Breath(0, 1000, listOf("H1", "H2")), "ur").meaning)
        // Every published text says where it was read.
        // (HadeethEnc calls Indonesian "id"; Android, "in".)
        for (p in PublishedHadith.muslim385.values + PublishedHadith.bukhari614.values)
            assertTrue(p.url, p.url.startsWith("https://hadeethenc.com/${if (p.lang == "in") "id" else p.lang}/browse/hadith/"))
    }

    @Test
    fun theRepliesAreMuslim385s() {
        val b = AdhanPhrases.Breath(0, 1000, listOf("H1"))
        val en = AdhanWords.said(b, "en")
        assertEquals("Ḥayya ʿala-ṣ-ṣalāh", en.latin)
        assertEquals("Lā ḥawla wa lā quwwata illā billāh", en.replyLatin)
        assertEquals("There is no might nor power except with Allah", en.replyMeaning)
        assertEquals("لَا حَوْلَ وَلَا قُوَّةَ إِلَّا بِاللَّهِ", en.replyAr)
        // Elsewhere the reply is the same words.
        val t = AdhanWords.said(AdhanPhrases.Breath(0, 1000, listOf("T", "T")), "en")
        assertEquals(t.ar, t.replyAr); assertEquals("Allāhu akbar, Allāhu akbar", t.replyLatin)
        assertEquals("Allah is the Greatest, Allah is the Greatest", t.meaning)
        // Fajr's phrase, and a language with no published meaning: none, never a made-up one.
        val f = AdhanWords.said(AdhanPhrases.Breath(0, 1000, listOf("F")), "de")
        assertEquals("الصَّلَاةُ خَيْرٌ مِنَ النَّوْمِ", f.ar)
        assertNull(f.meaning)
        assertNull(AdhanWords.said(b, "fr").meaning)
        assertNull(AdhanWords.said(b, "ms").meaning)
        // (15 December 2026) Turkish, from HadeethEnc's explanation; Indonesian found under "id" too.
        assertEquals("Haydi namaza", AdhanWords.said(b, "tr").meaning)
        assertEquals("Allah'tan başka hiçbir güç ve kuvvet sahibi yoktur", AdhanWords.said(b, "tr").replyMeaning)
        assertEquals("Mari melaksanakan salat", AdhanWords.said(b, "id").meaning)
        assertNull("Indonesian's reply has no published meaning", AdhanWords.said(b, "in").replyMeaning)
        assertEquals("Es gibt keine Macht und keine Kraft außer bei Allah", AdhanWords.said(b, "de").replyMeaning)
    }

    @Test
    fun everyBundledAdhanHasWholePhrases() {
        val sounds = File(assets, "sounds").list()!!.filter { it.startsWith("adhan_") && it.endsWith(".ogg") }.map { it.removeSuffix(".ogg") }
        assertEquals(20, sounds.size)
        val with = sounds.filter { File(assets, "voice/$it.phr").isFile }
        // (adhan_dubai_fajr's phrases could not be told apart in the recording: it shows the scene alone.)
        assertEquals(sounds.toSet() - "adhan_dubai_fajr", with.toSet())
        for (name in with) {
            val p = AdhanPhrases.parse(File(assets, "voice/$name.phr").readText())
            assertNotNull("$name parses", p)
            val units = p!!.breaths.flatMap { it.units }
            // The Adhan in its order: takbir ×4, the two testimonies ×2, the two calls ×2, (Fajr: prayer is better than sleep ×2), takbir ×2, tahlil.
            val fajr = name.contains("fajr")
            // (A short Adhan is its opening takbir alone.)
            val want = if (name.endsWith("_short")) List(2) { "T" } else List(4) { "T" } + List(2) { "S1" } + List(2) { "S2" } + List(2) { "H1" } + List(2) { "H2" } +
                (if (fajr) List(2) { "F" } else emptyList()) + List(2) { "T" } + "L"
            assertEquals("$name says the Adhan's words in order", want, units)
            assertTrue("$name: its breaths are in time order", p.breaths.zipWithNext().all { (a, b) -> a.endMs <= b.startMs })
            assertTrue("$name: within the recording's length", p.endMs < 6 * 60_000)
        }
        // Only Minhad's own Adhans: never a sound of the user's.
        assertNull(AdhanPhrases.parse("0 100 X"))
        assertNull(AdhanPhrases.parse("100 50 T"))
        assertNull(AdhanPhrases.parse("0 100 T\n50 200 T"))
        assertEquals("voice/adhan_makkah.phr", AdhanPhrases.assetFor("sounds/adhan_makkah.ogg"))
    }

    @Test
    fun thePhraseShownFollowsTheVoice() {
        val p = AdhanPhrases.parse("1000 2000 T+T\n3000 4000 S1")!!
        assertEquals(-1, p.indexAt(-1))
        assertEquals(-1, p.indexAt(0))
        assertEquals("a little before the voice", 0, p.indexAt(1000 - AdhanPhrases.LEAD_MS))
        assertEquals("kept between breaths", 0, p.indexAt(2500))
        assertEquals(1, p.indexAt(3500))
        assertEquals(1, p.indexAt(99_000))
        assertEquals(4000, p.endMs)
        assertFalse(AdhanWords.UNITS.isEmpty())
    }
}
