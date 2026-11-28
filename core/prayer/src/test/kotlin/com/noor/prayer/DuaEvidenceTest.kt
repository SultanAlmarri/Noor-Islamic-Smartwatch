package com.noor.prayer

import com.noor.prayer.dua.Book
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.DuaTime
import com.noor.prayer.dua.Grade
import com.noor.prayer.dua.Role
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** (0.27) The evidence the app shows keeps to what docs/DUA_TIMES.md lists, and to the owner's rules for it. */
class DuaEvidenceTest {
    private val all = DuaItem.entries.flatMap { it.evidence }

    @Test fun everyItemHasVoweledArabicAReferenceAndAGrade() {
        for (item in DuaItem.entries) {
            val ev = item.evidence
            assertTrue(ev.isNotEmpty(), "$item has no evidence")
            assertEquals(Role.TEXT, ev.first().role, "$item: its first text is the evidence itself")
            for (e in ev) assertTrue(e.sources.isNotEmpty() && e.arabic.isNotBlank() && e.chainAr.isNotBlank())
        }
        // Every hadith from the six books is quoted with its harakat, as the checks copied it.
        all.filter { e -> e.sources.none { it.book == Book.SAHIH_JAMI } }
            .forEach { assertTrue(Regex("[ً-ْ]").containsMatchIn(it.arabic), it.arabic) }
        // Every timed window has its item.
        DuaTime.entries.forEach { DuaItem.of(it) }
    }

    @Test fun englishIsAPublishedTranslationOrNothing() {
        for (e in all) {
            if (e.english != null) assertNotNull(e.translator, "an English text without its translator: ${e.english}")
            else assertNull(e.translator)
            e.english?.let { assertTrue(Regex("[ء-ي]").find(it) == null, it) }
            assertTrue(Regex("[A-Za-z]").find(e.arabic + e.chainAr) == null, e.arabic)
        }
        // al-Albani's Sahih al-Jami' has no published English translation: Arabic only.
        assertNull(DuaItem.FASTING.evidence.single().english)
    }

    @Test fun whatTheChecksLeftOutStaysOut() {
        val arabic = all.joinToString("\n") { it.arabic }
        val english = all.mapNotNull { it.english }.joinToString("\n")
        // The Laylat al-Qadr du'a without «كريم» (al-Albani: a copyist's addition), in both languages.
        assertTrue("عَفُوٌّ تُحِبُّ الْعَفْوَ" in arabic)
        assertTrue("كَرِيم" !in arabic && "كريم" !in arabic)
        assertTrue("Generous" !in english && "Karīm" !in english)
        // Abu Dawud 2540 without its addition on rain (al-Albani: sahih except it).
        assertTrue("الْمَطَرِ" !in arabic && "raining" !in english)
        assertEquals(Grade.SAHIH_WITHOUT_RAIN, all.single { e -> e.sources.any { it.book == Book.ABU_DAWUD && it.number == 2540 } }.grade)
        // Tirmidhi 3594's "ask for 'afiyah", mid-Sha'ban and Rajab are not among the texts.
        assertTrue("الْعَافِيَةَ" !in arabic && "شَعْبَانَ" !in arabic && "رَجَبٍ" !in arabic)
        // The moment of iftar (Ibn Majah 1753, disputed) is not claimed.
        assertTrue("فِطْرِهِ" !in arabic && "يُفْطِرَ" !in arabic)
        // The Friday hour's second view (Muslim 853) is shown as a view, not as the evidence.
        assertEquals(Role.VIEW, DuaItem.FRIDAY.evidence.single { e -> e.sources.any { it.number == 853 } }.role)
    }
}
