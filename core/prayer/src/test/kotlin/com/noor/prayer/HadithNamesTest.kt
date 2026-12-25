package com.noor.prayer

import com.noor.prayer.dua.Book
import com.noor.prayer.dua.GradeWord
import com.noor.prayer.dua.Grader
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (25 December 2026) The hadith books, the grades and the graders in Minhad's eleven languages: exactly the names the owner
 * approved, each of them printed by an Islamic publisher or a reference work of the language and compared with its page letter
 * by letter (docs/DUA_TIMES.md, section 9). Religious text: a letter changed, a name added or one lost fails here. null:
 * no page confirmed one, so the app says it in English.
 */
class HadithNamesTest {
    private fun row(en: String, ar: String, bn: String?, de: String?, es: String?, fr: String?, `in`: String?, ms: String?, ru: String?, tr: String?, ur: String?) =
        mapOf("en" to en, "ar" to ar, "bn" to bn, "de" to de, "es" to es, "fr" to fr, "in" to `in`, "ms" to ms, "ru" to ru, "tr" to tr, "ur" to ur)

    private val approved = mapOf(
        "BUKHARI" to row("Sahih al-Bukhari", "صحيح البخاري",
            bn = "সহীহ বুখারী", de = "Sahih al-Bukhari", es = "Sahih al-Bujari", fr = "Sahîh Al Bukhârî", `in` = "Shahih Bukhari",
            ms = "Sahih al-Bukhari", ru = "«Сахих» аль-Бухари", tr = "Sahih-i Buhârî", ur = "صحیح بخاری"),
        "MUSLIM" to row("Sahih Muslim", "صحيح مسلم",
            bn = "সহীহ মুসলিম", de = "Sahih Muslim", es = "Sahih Muslim", fr = "Sahîh Muslim", `in` = "Shahih Muslim",
            ms = "Sahih Muslim", ru = "«Сахих» Муслима", tr = "Sahih-i Müslim", ur = "صحیح مسلم"),
        "ABU_DAWUD" to row("Sunan Abi Dawud", "سنن أبي داود",
            bn = "সুনান আবু দাউদ", de = "Sunan Abi Dawud", es = null, fr = "Sunan Abû Dâwud", `in` = "Sunan Abi Dawud",
            ms = null, ru = "«Сунан» Абу Дауда", tr = "Sünen-i Ebî Dâvûd", ur = "سنن ابی داود"),
        "TIRMIDHI" to row("Jami’ at-Tirmidhi", "جامع الترمذي",
            bn = "সুনানে তিরমিযী", de = "Sunan at-Tirmidhi", es = null, fr = "Sunan At-Tirmidhî", `in` = "Sunan At-Tirmidzi",
            ms = "Sunan al-Tirmidhi", ru = "«Сунан» ат-Тирмизи", tr = "Sünen-i Tirmizî", ur = "جامع ترمذی"),
        "NASAI" to row("Sunan an-Nasa’i", "سنن النسائي",
            bn = "সুনান নাসায়ী", de = "Sunan an-Nasai", es = "Sunan An-Nasa’i", fr = null, `in` = "Sunan an-Nasa'i",
            ms = null, ru = "«Сунан» ан-Насаи", tr = "Sünen-i Nesâî", ur = "سنن نسائی"),
        "SAHIH_JAMI" to row("Sahih al-Jami’", "صحيح الجامع",
            bn = "সহীহুল জামে‘", de = "Sahih al-Jami’", es = null, fr = "Sahîh Al Jâmi'", `in` = null,
            ms = null, ru = null, tr = "Sahîhu'l-Câmi'", ur = "صحیح الجامع"),
        "AGREED" to row("Agreed upon", "متفق عليه",
            bn = null, de = null, es = null, fr = null, `in` = "Muttafaq 'alaih",
            ms = "Muttafaqun ‘Alaih", ru = null, tr = "Muttefekun aleyh", ur = "متفق علیہ"),
        "SAHIH" to row("Sahih", "صحيح",
            bn = "সহীহ", de = "authentisch (sahih)", es = "auténtico", fr = "authentique", `in` = "shahih",
            ms = "sahih", ru = "достоверный", tr = "sahih", ur = "صحیح"),
        "HASAN" to row("Hasan", "حسن",
            bn = "হাসান", de = "gut (hasan)", es = "bueno (hasan)", fr = "bon", `in` = "hasan",
            ms = "hasan", ru = "хороший", tr = "hasen", ur = "حسن"),
        "HASAN_SAHIH" to row("Hasan sahih", "حسن صحيح",
            bn = "হাসান সহীহ", de = "hasan sahih", es = "hasan sahih", fr = null, `in` = null,
            ms = "hasan sahih", ru = null, tr = null, ur = "حسن صحیح"),
        "ALBANI" to row("al-Albani", "الألباني",
            bn = "আলবানী", de = "al-Albani", es = "al-Albani", fr = "Al Albânî", `in` = "Al-Albani",
            ms = "al-Albani", ru = "аль-Альбани", tr = "Elbânî", ur = "البانی"),
        "TIRMIDHI_MAN" to row("at-Tirmidhi", "الترمذي",
            bn = "তিরমিযী", de = "at-Tirmidhi", es = "at-Tirmidhi", fr = "At-Tirmidhî", `in` = "Tirmidzi",
            ms = "al-Tirmizi", ru = "ат-Тирмизи", tr = "Tirmizî", ur = "ترمذی"),
    )

    /** What the app has, by the same keys. */
    private fun shown(key: String, tag: String): String? = when (key) {
        "AGREED", "SAHIH", "HASAN", "HASAN_SAHIH" -> GradeWord.valueOf(key).name(tag)
        "ALBANI" -> Grader.ALBANI.name(tag)
        "TIRMIDHI_MAN" -> Grader.TIRMIDHI.name(tag)
        else -> Book.valueOf(key).name(tag)
    }

    @Test fun everyNameInEveryLanguageIsTheApprovedOne() {
        assertEquals(12, approved.size)
        assertEquals(12, Book.entries.size + GradeWord.entries.size + Grader.entries.size, "a name without its row here")
        val wrong = approved.flatMap { (key, row) ->
            assertEquals(11, row.size)
            row.mapNotNull { (tag, name) ->
                // (A book without a confirmed name says it in English; a grade's word or a grader: null, and the whole grade is in English.)
                val expected = name ?: if (key in Book.entries.map { it.name }) row["en"] else null
                val got = shown(key, tag)
                if (got == expected) null else "$key, $tag: \"$got\" instead of \"$expected\""
            }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} names of 132 are not the approved ones:\n" + wrong.joinToString("\n"))
    }

    @Test fun noNameHoldsWhatTheEyeCannotSeeAndUrduNoLatinLetter() {
        for ((key, row) in approved) for (tag in row.keys) {
            val name = shown(key, tag) ?: continue
            assertEquals(name.trim(), name, "$key, $tag")
            assertTrue(name.none { Character.getType(it) == Character.FORMAT.toInt() || it.isISOControl() }, "$key, $tag: an unseen character in \"$name\"")
            if (tag == "ur" || tag == "ar") assertTrue(!Regex("\\p{IsLatin}").containsMatchIn(name), "$key, $tag: a Latin letter in \"$name\"")
        }
        assertTrue(approved.values.all { it["ur"] != null }, "Urdu has every name: none may fall back to Latin letters")
    }
}
