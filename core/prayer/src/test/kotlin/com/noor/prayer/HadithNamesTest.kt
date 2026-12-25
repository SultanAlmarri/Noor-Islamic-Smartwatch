package com.noor.prayer

import com.noor.prayer.dua.Book
import com.noor.prayer.dua.GradeWord
import com.noor.prayer.dua.Scholar
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (25 December 2026) The hadiths' compilers, the grades' words and the graders in Minhad's eleven languages: exactly the
 * approved names, each printed by an Islamic publisher or a reference work of the language and compared with its page letter
 * by letter (docs/DUA_TIMES.md, section 9). Religious text: a letter changed, a name added or one lost fails here. null: no
 * page confirmed one, so the whole grading is in English.
 */
class HadithNamesTest {
    private fun row(en: String, ar: String, bn: String?, de: String?, es: String?, fr: String?, `in`: String?, ms: String?, ru: String?, tr: String?, ur: String?) =
        mapOf("en" to en, "ar" to ar, "bn" to bn, "de" to de, "es" to es, "fr" to fr, "in" to `in`, "ms" to ms, "ru" to ru, "tr" to tr, "ur" to ur)

    private val approved = mapOf(
        "BUKHARI" to row("al-Bukhari", "البخاري",
            bn = "বুখারী", de = "al-Bukhari", es = "al-Bujari", fr = "Al Bukhârî", `in` = "al-Bukhari",
            ms = "al-Bukhari", ru = "аль-Бухари", tr = "Buhârî", ur = "بخاری"),
        "MUSLIM" to row("Muslim", "مسلم",
            bn = "মুসলিম", de = "Muslim", es = "Muslim", fr = "Muslim", `in` = "Muslim",
            ms = "Muslim", ru = "Муслим", tr = "Müslim", ur = "مسلم"),
        "ABU_DAWUD" to row("Abu Dawud", "أبو داود",
            bn = "আবু দাউদ", de = "Abu Dawud", es = "Abu Dawud", fr = "Abû Dâwud", `in` = "Abu Dawud",
            ms = "Abu Daud", ru = "Абу Дауд", tr = "Ebû Dâvûd", ur = "ابو داود"),
        "TIRMIDHI" to row("at-Tirmidhi", "الترمذي",
            bn = "তিরমিযী", de = "at-Tirmidhi", es = "at-Tirmidhi", fr = "At-Tirmidhî", `in` = "Tirmidzi",
            ms = "al-Tirmizi", ru = "ат-Тирмизи", tr = "Tirmizî", ur = "ترمذی"),
        "NASAI" to row("an-Nasa’i", "النسائي",
            bn = "নাসাঈ", de = "an-Nasai", es = "an-Nasa’i", fr = "An-Nassâ'î", `in` = "Nasa’i",
            ms = "al-Nasa’i", ru = "ан-Насаи", tr = "Nesâî", ur = "نسائی"),
        "ALBANI" to row("al-Albani", "الألباني",
            bn = "আলবানী", de = "al-Albani", es = "al-Albani", fr = "Al Albânî", `in` = "Al-Albani",
            ms = "al-Albani", ru = "аль-Альбани", tr = "Elbânî", ur = "البانی"),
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
    )

    /** What the app has, by the same keys. */
    private fun shown(key: String, tag: String): String? =
        GradeWord.entries.firstOrNull { it.name == key }?.name(tag) ?: Scholar.entries.firstOrNull { it.name == key }?.name(tag)

    @Test fun everyNameInEveryLanguageIsTheApprovedOne() {
        assertEquals(approved.keys, (Scholar.entries.map { it.name } + GradeWord.entries.map { it.name }).toSet(), "a name without its row here")
        val wrong = approved.flatMap { (key, row) ->
            assertEquals(11, row.size)
            row.mapNotNull { (tag, name) -> shown(key, tag).let { if (it == name) null else "$key, $tag: \"$it\" instead of \"$name\"" } }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size} names of 110 are not the approved ones:\n" + wrong.joinToString("\n"))
    }

    /** No screen shows a book's title (the owner, 25 December 2026); the data keeps it, so that every text can be traced. */
    @Test fun everyBookKeepsItsTitleAndNamesItsCompiler() {
        assertEquals(
            listOf(
                "Sahih al-Bukhari, صحيح البخاري: al-Bukhari", "Sahih Muslim, صحيح مسلم: Muslim", "Sunan Abi Dawud, سنن أبي داود: Abu Dawud",
                "Jami’ at-Tirmidhi, جامع الترمذي: at-Tirmidhi", "Sunan an-Nasa’i, سنن النسائي: an-Nasa’i", "Sahih al-Jami’, صحيح الجامع: al-Albani",
            ),
            Book.entries.map { "${it.en}, ${it.ar}: ${it.by.en}" },
        )
        // The man standing alone, not as his book's title has him: Abu (not Abi) Dawud, «أبو» (not «أبي»).
        assertEquals(listOf("Abu Dawud", "أبو داود", "Ebû Dâvûd", "Абу Дауд", "ابو داود"), listOf("en", "ar", "tr", "ru", "ur").map { Book.ABU_DAWUD.by.name(it) })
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
