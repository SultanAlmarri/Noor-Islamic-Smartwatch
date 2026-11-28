package com.noor.prayer

import com.noor.prayer.dua.DuaItem
import com.noor.prayer.dua.Typeset
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

/**
 * (0.27, review) Setting a hadith on screen changes typography only: no letter of any Arabic or English text changes,
 * and no typewriter mark is left (straight double quotes, backticks).
 */
class TypesetTest {
    private fun letters(s: String) = s.filter { it.isLetterOrDigit() }

    @Test fun noLetterChangesAndNoTypewriterMarkIsLeft() {
        val all = DuaItem.entries.flatMap { it.evidence }
        check(all.isNotEmpty())
        for (e in all) {
            val ar = Typeset.arabic(e.arabic)
            assertEquals(letters(e.arabic), letters(ar), "Arabic letters of ${e.sources}")
            assertFalse('"' in ar, "a straight quote in the Arabic of ${e.sources}: $ar")
            e.english?.let { en ->
                val t = Typeset.english(en)
                assertEquals(letters(en.replace('`', 'ʿ')), letters(t), "English letters of ${e.sources}")
                assertFalse('"' in t || '`' in t, "a typewriter mark in the English of ${e.sources}: $t")
            }
        }
    }

    @Test fun aQuotationInsideAQuotationIsSetSingle() {
        assertEquals("He said, “Our Lord says: ‘Is there anyone?’”", Typeset.english("He said, \"Our Lord says: \"Is there anyone?\"\""))
        assertEquals("Narrated ʿAbdullah", Typeset.english("Narrated `Abdullah"))
        assertEquals("أَعْطَاهُ إِيَّاهُ. وَأَشَارَ", Typeset.arabic("أَعْطَاهُ إِيَّاهُ \u200F\"\u200F\u200F.\u200F وَأَشَارَ"))
    }
}
