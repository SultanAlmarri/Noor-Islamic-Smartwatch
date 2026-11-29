package com.noor.prayer

import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.calendar.IslamicDays
import com.noor.prayer.calendar.IslamicEvent
import com.noor.prayer.calendar.evidence
import com.noor.prayer.dua.Book
import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.Grade
import com.noor.prayer.dua.Role
import com.noor.prayer.dua.Translator
import com.noor.prayer.dua.Typeset
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** (0.30) The evidence of the Islamic days keeps to docs/ISLAMIC_DAYS_030.md and to the owner's rules for it. */
class IslamicDaysTest {
    private val all = IslamicEvent.entries.flatMap { it.evidence }

    @Test fun everyDayHasItsEvidenceWithEverythingTheSheetShows() {
        for (e in IslamicEvent.entries) {
            val ev = IslamicDays.of(e)
            assertTrue(ev.isNotEmpty(), "$e has no evidence")
            assertEquals(Role.TEXT, ev.first().role, "$e: its first text is the evidence itself")
            for (x in ev) {
                assertTrue(x.sources.isNotEmpty(), "$e: a text without its reference")
                assertTrue(x.arabic.isNotBlank() && x.chainAr.isNotBlank(), "$e: a text without its Arabic or whose words they are")
                // Each with its harakat, as the datasets carry it.
                assertTrue(Regex("[ً-ْ]").containsMatchIn(x.arabic), x.arabic)
                // A published English translation, with its translator (every one of these books has one).
                assertNotNull(x.english, "$e: ${x.sources} without its published English")
                assertNotNull(x.translator, "$e: ${x.sources} without its translator")
                assertTrue(Regex("[ء-ي]").find(x.english!!) == null, x.english!!)
                assertTrue(Regex("[A-Za-z]").find(x.arabic + x.chainAr) == null, x.arabic)
                // Graded: in one of the two Sahihs, or by a named grader.
                assertTrue(x.grade in Grade.entries)
            }
        }
    }

    @Test fun onlyFromTheSahihsOrGradedByAlAlbani() {
        for (x in all) {
            val inSahih = x.sources.all { it.book == Book.BUKHARI || it.book == Book.MUSLIM }
            if (inSahih) assertTrue(x.grade in setOf(Grade.AGREED, Grade.IN_BUKHARI, Grade.IN_MUSLIM), "${x.sources}: ${x.grade}")
            else assertTrue("al-Albani" in x.grade.en && "الألباني" in x.grade.ar, "${x.sources} outside the Sahihs without its grader")
            // "Agreed upon" only for what is in both.
            if (x.grade == Grade.IN_BUKHARI) assertTrue(x.sources.all { it.book == Book.BUKHARI })
            if (x.grade == Grade.IN_MUSLIM) assertTrue(x.sources.all { it.book == Book.MUSLIM })
            // The translator is the one sunnah.com carries for the first book cited.
            val expected = when (x.sources.first().book) {
                Book.BUKHARI -> Translator.MUHSIN_KHAN
                Book.MUSLIM -> Translator.SIDDIQUI
                Book.ABU_DAWUD -> Translator.AHMAD_HASAN
                Book.TIRMIDHI, Book.NASAI -> Translator.DARUSSALAM
                Book.SAHIH_JAMI -> null
            }
            assertEquals(expected, x.translator, "${x.sources}")
        }
    }

    @Test fun theReferencesAreTheOnesTheChecksRead() {
        fun refs(e: IslamicEvent) = e.evidence.flatMap { x -> x.sources.map { "${it.book.name} ${it.number}${it.letter}" } }
        assertEquals(listOf("MUSLIM 1134b"), refs(IslamicEvent.TASUA))
        assertEquals(listOf("MUSLIM 1162a", "BUKHARI 2004"), refs(IslamicEvent.ASHURA))
        assertEquals(listOf("BUKHARI 38", "MUSLIM 760a", "BUKHARI 1909"), refs(IslamicEvent.RAMADAN))
        assertEquals(listOf("BUKHARI 2024", "MUSLIM 1174", "BUKHARI 2017", "TIRMIDHI 3513"), refs(IslamicEvent.LAST_TEN_NIGHTS))
        assertEquals(listOf("ABU_DAWUD 1134", "BUKHARI 1503", "BUKHARI 953", "BUKHARI 1990", "MUSLIM 1137"), refs(IslamicEvent.EID_AL_FITR))
        assertEquals(listOf("ABU_DAWUD 2438", "TIRMIDHI 757", "MUSLIM 1977c"), refs(IslamicEvent.FIRST_TEN_DHUL_HIJJAH))
        assertEquals(listOf("MUSLIM 1162a", "MUSLIM 1348", "TIRMIDHI 3585"), refs(IslamicEvent.DAY_OF_ARAFAH))
        assertEquals(listOf("ABU_DAWUD 1134", "BUKHARI 951", "BUKHARI 1990", "MUSLIM 1137"), refs(IslamicEvent.EID_AL_ADHA))
        assertEquals(listOf("MUSLIM 1141a", "MUSLIM 1141b", "BUKHARI 1997"), refs(IslamicEvent.DAYS_OF_TASHREEQ))
        assertEquals(listOf("TIRMIDHI 761", "BUKHARI 1981"), refs(IslamicEvent.WHITE_DAYS))
        // The texts the times of du'a already show are the same texts, not copies.
        assertTrue(DuaItem.ARAFAH.evidence.single() in IslamicEvent.DAY_OF_ARAFAH.evidence)
        assertTrue(IslamicEvent.LAST_TEN_NIGHTS.evidence.containsAll(DuaItem.LAST_TEN.evidence))
    }

    @Test fun whatWasLeftOutStaysOut() {
        // Compared without the vowels (their order in the published text is the dataset's, not this file's).
        val arabic = all.joinToString("\n") { it.arabic }.replace(Regex("[\u064B-\u0652\u0670\u200F]"), "")
        // Al-Bukhari's own note after 1990, at-Tirmidhi's after 761, Sufyan's after Muslim 1977c are not the hadith.
        assertFalse("عيينة" in arabic, "al-Bukhari's note after 1990")
        assertFalse("وفي الباب" in arabic, "at-Tirmidhi's note after 761")
        assertFalse("لسفيان" in arabic, "Sufyan's remark after Muslim 1977c")
        // Muslim 1134b without the narrator's gloss «يعني يوم عاشوراء» (read alone it can be taken for Ibn 'Abbas's view).
        assertFalse("يعني يوم عاشوراء" in arabic, "the gloss after Muslim 1134b")
        // Nothing for mid-Sha'ban, Rajab or Muharram's first (no authentic text marks them: 0.27); Sha'ban only in Bukhari 1909.
        assertFalse("رجب" in arabic || "المحرم" in arabic, "Rajab or al-Muharram")
        assertEquals(1, Regex("شعبان").findAll(arabic).count(), "Sha'ban, other than in Bukhari 1909")
        // A text cut at its end says so, and one cut at its start too.
        assertTrue(all.any { it.trails } && all.any { it.excerpt })
    }

    @Test fun settingTheTextsChangesNoLetter() {
        fun letters(s: String) = s.filter { it.isLetterOrDigit() }
        for (x in all) {
            val ar = Typeset.arabic(x.arabic)
            assertEquals(letters(x.arabic), letters(ar), "Arabic letters of ${x.sources}")
            assertFalse('"' in ar, "a straight quote in the Arabic of ${x.sources}: $ar")
            val en = Typeset.english(x.english!!)
            assertEquals(letters(x.english!!.replace('`', 'ʿ')), letters(en), "English letters of ${x.sources}")
            assertFalse('"' in en || '`' in en, "a typewriter mark in the English of ${x.sources}: $en")
        }
    }

    @Test fun theComingDaysAreTheGreatDaysSoonestFirst() {
        val today = LocalDate.of(2026, 11, 29) // 19 Jumada al-Akhirah 1448
        val list = IslamicCalendar.coming(today)
        assertEquals(IslamicCalendar.MAJOR.toSet(), list.map { it.event }.toSet())
        assertEquals(list.sortedBy { it.date }, list)
        assertEquals(IslamicEvent.RAMADAN, list.first().event)
        assertEquals(IslamicCalendar.gregorian(1448, 9, 1), list.first().date)
        assertEquals(IslamicCalendar.gregorian(1448, 12, 9), list.first { it.event == IslamicEvent.DAY_OF_ARAFAH }.date)
        // Ashura comes after Eid al-Adha: it is in the next Hijri year.
        assertEquals(IslamicCalendar.gregorian(1449, 1, 10), list.last().date)
        for (e in list) assertEquals(java.time.temporal.ChronoUnit.DAYS.between(today, e.date), e.daysUntil)
        // On Eid itself, it is today; the user's adjustment moves them all.
        val eid = IslamicCalendar.gregorian(1448, 10, 1)!!
        assertEquals(0L, IslamicCalendar.coming(eid).first { it.event == IslamicEvent.EID_AL_FITR }.daysUntil)
        assertEquals(IslamicCalendar.gregorian(1448, 9, 1, 1), IslamicCalendar.coming(today, 1).first().date)
    }
}
