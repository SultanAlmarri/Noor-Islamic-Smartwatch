package com.noor.app.ui.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (0.27) The privacy policy the app shows is docs/PRIVACY.md, read by [PrivacyPolicy]: in each language the whole of
 * that language's half and nothing else (not the notes for the owner, not the other language), with its review marks
 * and its blanks still to be filled in left out, its lists and its table whole. The two halves have the same parts.
 */
class PrivacyPolicyTest {
    private val md = File("../docs/PRIVACY.md").readText()

    @Test fun eachLanguageShowsItsWholeHalfAndNothingUnfinished() {
        val en = PrivacyPolicy.parse(md, arabic = false)
        val ar = PrivacyPolicy.parse(md, arabic = true)
        for ((name, policy) in listOf("English" to en, "Arabic" to ar)) {
            assertTrue("$name: nothing read", policy.size >= 8)
            val all = policy.flatMap { s -> listOfNotNull(s.title) + s.blocks.flatMap { b -> when (b) {
                is PrivacyPolicy.Block.Text -> listOf(b.text)
                is PrivacyPolicy.Block.Item -> listOf(b.mark, b.text)
                is PrivacyPolicy.Block.Entry -> listOf(b.title) + b.lines.flatMap { listOf(it.first, it.second) }
            } } }
            for (t in all) {
                assertTrue("$name: a review mark is shown: $t", "CHECK" !in t && "للمراجعة" !in t)
                assertTrue("$name: a blank or a code mark is shown: $t", '`' !in t && '[' !in t && ']' !in t)
                assertTrue("$name: the owner's notes are shown: $t", "Delete this box" !in t && "Notes for the owner" !in t)
                assertTrue("$name: mark-up is shown: $t", !t.startsWith("#") && !t.startsWith("|") && !t.startsWith("- "))
                assertEquals("$name: unbalanced bold in: $t", 0, Regex("\\*\\*").findAll(t).count() % 2)
            }
            // The other language is not shown (the policy's own title, which names Minhad in both scripts, is left out).
            val other = if (policy === en) Regex("[\\u0600-\\u06FF]") else Regex("\\b(the|and|your)\\b")
            assertTrue("$name: the other language is shown", all.none { other.containsMatchIn(it) })
        }
        // The same parts in both: sections (the first without a title), numbered items 1 to 10 (0.35: Send feedback; 0.36: Real weather), the permissions' table.
        assertEquals(en.size, ar.size)
        assertEquals(null, en.first().title); assertEquals(null, ar.first().title)
        assertEquals("The short version", en[1].title); assertEquals("الخلاصة", ar[1].title)
        for (p in listOf(en, ar)) {
            val numbered = p.flatMap { it.blocks }.filterIsInstance<PrivacyPolicy.Block.Item>().map { it.mark }.filter { it != "•" }
            assertEquals((1..10).map { "$it." }, numbered)
            val table = p.flatMap { it.blocks }.filterIsInstance<PrivacyPolicy.Block.Entry>()
            assertEquals(9, table.size)
            assertTrue(table.all { it.lines.size == 2 })
        }
        // What the policy says about the publisher is not invented: a blank still to be filled in (the date) is left
        // out, not shown with brackets; the publisher and the contact address the owner gave (28 November 2026: منهاد,
        // Minhad in English) are shown, in the line under the title and in the contact section, in both languages.
        val address = "minhad.app@gmail.com"
        assertEquals("Publisher: Minhad · Contact: $address", (en.first().blocks.first() as PrivacyPolicy.Block.Text).text)
        assertEquals("الناشر: منهاد · للتواصل: $address", (ar.first().blocks.first() as PrivacyPolicy.Block.Text).text)
        assertEquals(listOf(PrivacyPolicy.Block.Text("Minhad · $address")), en.last().blocks.takeLast(1))
        assertEquals(listOf(PrivacyPolicy.Block.Text("منهاد · $address")), ar.last().blocks.takeLast(1))
        assertTrue(en.any { it.title == "Contact" })
        // A line of the policy, word for word.
        assertTrue(en.flatMap { it.blocks }.any { it is PrivacyPolicy.Block.Item && it.text.startsWith("Minhad has **no accounts, no advertising, no analytics and no tracking**.") })
    }
}
