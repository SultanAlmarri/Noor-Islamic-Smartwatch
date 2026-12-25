package com.noor.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (26 December 2026) No letters are drawn closer together except where the text is asked first (`TextStyle.tight`, `Tight`):
 * a spacing below nothing on Arabic digits cost a time its last one from Android 15 on. This reads the source of all the
 * phone draws, so that a new page cannot forget it.
 */
class TightOnlyHereTest {
    @Test fun noSpacingBelowNothingWithoutItsText() {
        val roots = listOf("src/main", "../shared/src/main", "../alerts/src/main").map(::File)
        assertTrue("the sources are not here", roots.all { it.isDirectory })
        val files = roots.flatMap { r -> r.walkTopDown().filter { it.isFile && (it.extension == "kt" || it.extension == "xml") } }
        assertTrue("a tight style is not found: does this test still look in the right place?", files.any { "tight(" in it.readText() })
        val offenders = files.flatMap { f -> offending(f.readText()).map { (line, text) -> "${f.invariantSeparatorsPath}:$line: $text" } }
        assertTrue("letters drawn closer whatever the text (use TextStyle.tight(text, by)):\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    @Test fun whatWasThereWouldBeFound() {
        for (s in listOf("x.copy(letterSpacing = (-1.5).sp)", "letterSpacing = (if (hero) -0.01 else -0.025).em", "letterSpacing = if (arabic) 0.sp else (-0.8).sp", "letterSpacing = -0.01f",
            "letterSpacing = androidx.compose.ui.unit.TextUnit(if (arabic) 0f else -0.4f, Sp)", "android:letterSpacing=\"-0.02\"", "letterSpacing =\n    (-0.3).sp"))
            assertTrue(s, offending(s).isNotEmpty())
        for (s in listOf("letterSpacing = 0.sp, x = (-1).dp", "letterSpacing = 2.sp", "letterSpacing = Tight.of(r.text, -0.01f)", "letterSpacing = if (Tight.may(text)) by else 0.sp", "android:letterSpacing=\"0.02\" android:x=\"-1dp\""))
            assertTrue(s, offending(s).isEmpty())
    }

    /** Each spacing in [source] with a minus in its own value (up to the comma or bracket that ends it), unless it asks [Tight]. */
    private fun offending(source: String): List<Pair<Int, String>> = Regex("letterSpacing\\s*=\\s*").findAll(source).mapNotNull { m ->
        var depth = 0; var i = m.range.last + 1; val from = i; var quote = false
        while (i < source.length) {
            val ch = source[i]
            if (ch == '"') { if (quote) break; quote = true }
            else if (ch == '(') depth++ else if (ch == ')') { if (depth == 0) break; depth-- }
            else if ((ch == ',' || ch == ';') && depth == 0 || ch == '\n' && depth == 0 && source.substring(from, i).isNotBlank()) break
            i++
        }
        val value = source.substring(from, i)
        if (Regex("-\\s*[0-9.]").containsMatchIn(value) && "Tight." !in value) source.substring(0, m.range.first).count { it == '\n' } + 1 to value.trim() else null
    }.toList()
}
