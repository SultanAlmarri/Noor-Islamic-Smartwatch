package com.noor.prayer.geo

import java.text.Normalizer
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 26 December 2026: the first name folded in a process made the folding of all 65,536 letters (77 to 115 ms of the main
 * thread on an emulator, whenever the place was a saved or a found one). Now 256 at a time, when one of them is met.
 */
class FoldPagesTest {
    @Test fun aNameMakesOnlyThePagesOfItsOwnLetters() {
        for (name in listOf("Umm Suqeim Second", "أم سقيم الثانية", "Tromsø", "Łódź")) {
            val before = WorldPlaces.pagesMade()
            WorldPlaces.fold(name)
            val own = name.map { it.code shr 8 }.distinct().size
            assertTrue(WorldPlaces.pagesMade() - before <= own, "$name made ${WorldPlaces.pagesMade() - before} pages, its letters lie on $own")
        }
    }

    /** Every letter there is, asked for from high to low and from many threads at once, folds as by the rule said in words. */
    @Test fun everyLetterFoldsAsBefore() {
        val got = CharArray(65536)
        (65535 downTo 0).toList().parallelStream().forEach { got[it] = WorldPlaces.folded(it) }
        val named = mapOf('أ' to 'ا', 'إ' to 'ا', 'آ' to 'ا', 'ٱ' to 'ا', 'ة' to 'ه', 'ى' to 'ي', 'ئ' to 'ي', 'ؤ' to 'و', 'ک' to 'ك', 'ی' to 'ي', 'ے' to 'ي',
            'ۓ' to 'ي', 'ہ' to 'ه', 'ۂ' to 'ه', 'ۃ' to 'ه', 'ھ' to 'ه', 'ە' to 'ه', 'ۀ' to 'ه', '\u2019' to '\'', '\u2018' to '\'', '\u02BC' to '\'', '\u02BB' to '\'',
            'ı' to 'i', 'ø' to 'o', 'Ø' to 'o', 'ł' to 'l', 'Ł' to 'l', 'đ' to 'd', 'Đ' to 'd', 'ħ' to 'h', 'Ħ' to 'h')
        fun mark(ch: Char) = ch.category in setOf(CharCategory.NON_SPACING_MARK, CharCategory.COMBINING_SPACING_MARK, CharCategory.ENCLOSING_MARK)
        for (c in 0 until 65536) {
            val ch = c.toChar()
            val want = when {
                c == 0 || ch == '\u0640' || mark(ch) -> '\u0000'
                ch in named -> named.getValue(ch)
                ch.isSurrogate() -> ch
                else -> Normalizer.normalize(ch.toString(), Normalizer.Form.NFD).let { d -> (if (d.length > 1 && d.drop(1).all(::mark)) d[0] else ch).lowercaseChar() }
            }
            assertEquals(want, got[c], "U+%04X".format(c))
        }
    }
}
