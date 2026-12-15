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
            for ((unit, meaning) in byUnit) {
                if (lang == "en" && unit in AdhanWords.ownSources) continue
                assertNotNull("$lang has a published Muslim 385 for its meanings", published)
                assertTrue("$lang $unit (\"$meaning\") is a part of the published translation", bare(published!!).contains(bare(meaning)))
            }
        }
        // The two English meanings from elsewhere say where they are from; nothing else is unsourced.
        assertEquals(setOf("HAWL", "F"), AdhanWords.ownSources.keys)
        assertEquals("There is no might nor power except with Allah", AdhanWords.meanings.getValue("en").getValue("HAWL"))
        assertEquals("Prayer is better than sleep", AdhanWords.meanings.getValue("en").getValue("F"))
        // Languages without a published translation of the phrases show none (Arabic and its Latin spelling only).
        for (lang in listOf("bn", "es", "fr", "in", "ms", "tr", "ur")) assertNull(lang, AdhanWords.meanings[lang])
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
        assertNull(AdhanWords.said(b, "tr").meaning)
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
