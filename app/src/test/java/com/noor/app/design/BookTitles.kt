package com.noor.app.design

import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule

/**
 * (The owner, 25 December 2026: "don't mention the book name, but keep the stuff like al-Bukhari and Muslim, stuff like that,
 * and of course the number.") The titles of the hadith books in Minhad's eleven languages, as publishers print them: none of
 * them may stand on a screen or be spoken by it.
 */
object BookTitles {
    private val whole = listOf(
        "Sahih al-Bukhari", "صحيح البخاري", "সহীহ বুখারী", "Sahih al-Bujari", "Sahîh Al Bukhârî", "Shahih Bukhari",
        "«Сахих» аль-Бухари", "Sahih-i Buhârî", "صحیح بخاری", "Sahih Muslim", "صحيح مسلم", "সহীহ মুসলিম", "Sahîh Muslim",
        "Shahih Muslim", "«Сахих» Муслима", "Sahih-i Müslim", "صحیح مسلم", "Sunan Abi Dawud", "سنن أبي داود",
        "সুনান আবু দাউদ", "Sunan Abû Dâwud", "«Сунан» Абу Дауда", "Sünen-i Ebî Dâvûd", "سنن ابی داود", "Jami’ at-Tirmidhi",
        "جامع الترمذي", "সুনানে তিরমিযী", "Sunan at-Tirmidhi", "Sunan At-Tirmidhî", "Sunan At-Tirmidzi", "Sunan al-Tirmidhi",
        "«Сунан» ат-Тирмизи", "Sünen-i Tirmizî", "جامع ترمذی", "Sunan an-Nasa’i", "سنن النسائي", "সুনান নাসায়ী",
        "Sunan an-Nasai", "Sunan An-Nasa’i", "Sunan an-Nasa'i", "«Сунан» ан-Насаи", "Sünen-i Nesâî", "سنن نسائی",
        "Sahih al-Jami’", "صحيح الجامع", "সহীহুল জামে‘", "Sahîh Al Jâmi'", "Sahîhu'l-Câmi'", "صحیح الجامع",
    )
    /** Sunan, Jami', and Sahih as a title (as a grade it stands alone or before a colon: "Sahih: al-Albani"). */
    private val forms = Regex("\\bSunan\\b|\\bJ[aâ]mi\\b|\\bSünen|\\bSah[iî]h-i\\b|\\b(Sahih|Shahih|Sahîh) (?!sahih)\\p{L}|«Сахих»|«Сунан»|সুনান|জামে|সহীহ (বুখারী|মুসলিম)|(^| )(سنن|جامع|الجامع) ")

    /** The titles on the screen now, in its texts and in what TalkBack says of it. */
    fun on(rule: ComposeTestRule, where: String): List<String> =
        rule.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            said(n).filter { t -> whole.any { t.contains(it, ignoreCase = true) } }.map { "$where: a book's title in \"$it\"" } +
                (if (n.config.getOrNull(SemanticsProperties.TestTag) in lines) said(n).filter { forms.containsMatchIn(it) }.map { "$where: a book's title in the line \"$it\"" } else emptyList())
        }

    private val lines = setOf("dua_reference", "ring_dua_reference")
    private fun said(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
        listOfNotNull(n.config.getOrNull(SemanticsProperties.StateDescription))
}
