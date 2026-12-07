package com.noor.app

import com.noor.app.ui.feedback.FeedbackMail
import com.noor.app.ui.feedback.FeedbackTopic
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** (0.35) The feedback e-mail: tags a filter can sort by, the message first, the details after it, nothing else. */
class FeedbackMailTest {
    @Test fun theSubjectCarriesSortableTags() {
        val s = FeedbackMail.subject(FeedbackTopic.PROBLEM, "ar", "0.35.0", "  الأذان لم يعمل\n اليوم  ")
        assertEquals("[Minhad] [Problem] [ar] 0.35.0 · الأذان لم يعمل اليوم", s)
        // A long message: its first words only, cut at a word.
        val long = FeedbackMail.subject(FeedbackTopic.IDEA, "en", "0.35.0", "It would be wonderful to have a widget that shows the whole week of prayer times at once")
        assertTrue(long, long.startsWith("[Minhad] [Idea] [en] 0.35.0 · It would be wonderful to have a widget that") && long.endsWith("…"))
        assertEquals("[Minhad] [Praise] [en] 0.35.0", FeedbackMail.subject(FeedbackTopic.PRAISE, "en", "0.35.0", " "))
        // Every tag is English, whatever the app's language, and distinct.
        assertEquals(FeedbackTopic.entries.size, FeedbackTopic.entries.map { it.tag }.toSet().size)
        assertTrue(FeedbackTopic.entries.all { t -> t.tag.all { it.code < 128 } })
    }

    @Test fun theBodyIsTheMessageThenTheDetails() {
        val b = FeedbackMail.body(" Hello ", listOf("App" to "Minhad 0.35.0 (59)", "Times for" to "Dubai, AE"))
        assertEquals("Hello\n\n— — —\nApp: Minhad 0.35.0 (59)\nTimes for: Dubai, AE\n", b)
        assertEquals("Hello", FeedbackMail.body("Hello", null))
        assertFalse(FeedbackMail.body("Hello", emptyList()).contains("—"))
    }
}
