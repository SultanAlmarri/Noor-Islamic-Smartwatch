package com.noor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (26 December 2026) In a pattern, `\s`, `\d`, `\w` and `\b` mean more on Android than on a PC, where the tests run: there `\s`
 * is also the no-break space and `\d` also a Bengali or an Arabic digit. So a fault they cause on a phone is seen by no test:
 * "Isha 6:59 PM", written as one piece, passed for three words and was broken inside "PM" (`WholeWords.kt`), and a position
 * typed in Bengali digits stopped the app (`Coordinates.kt`).
 *
 * Every place that uses one of them is listed here with the reason why it does no harm. A new one fails: write what is meant
 * (the failure says how), or look at it with a phone's meaning in mind and list it.
 */
class PatternsOnAndroidTest {
    private val asciiFromAService = "a service's or a file's own format, plain ASCII"
    private val digitsMadePlain = "every digit is made 0 to 9 just before"
    private val anySpaceWanted = "words of a text parted or joined at any space, the no-break one too: wanted"

    /** By file: the reason, then the parts of its lines that were looked at (as written in the source). */
    private val lookedAt: Map<String, Pair<String, List<String>>> = mapOf(
        "Coordinates.kt" to ("has its own test for a phone's digits" to listOf(ALL)),
        "WorldStore.kt" to ("a name of digits and spaces is no name, whichever they are" to listOf("""^[0-9\\s\\-]+""")),
        "Gazetteer.kt" to ("a name of digits and spaces is no name, whichever they are" to listOf("""^[0-9\\s\\-]+""")),
        "RealSky.kt" to ("the graphics chip's own name, plain ASCII" to listOf("""\\s*(?:\\(tm\\)\\s*)?(\\d{3,4})""", """mali-g(\\d{2,3})""")),
        "FeedbackScreen.kt" to (anySpaceWanted to listOf("""replace(Regex("\\s+"), " ")""")),
        "PlaceText.kt" to (anySpaceWanted to listOf("""WHITESPACE = Regex("\\s+")""")),
        "SettingsScreen.kt" to (anySpaceWanted to listOf("""MethodSearch.fold(q).split(Regex("\\s+"))""")),
        "PrivacyScreen.kt" to ("our own policy's text: it has no no-break space, and a list may be numbered in any digits"
            to listOf("""]\\*\\*\\s*|\\[(CHECK|""", """)]\\s*")""", """numbered = Regex("^\\d+\\. ")""", """whitespace = Regex("\\s+")""")),
        "Typeset.kt" to ("only the space beside a quotation mark" to listOf("""Regex("\\s*""", """?\\s*"), " ")""")),
        "CloudField.kt" to (asciiFromAService to listOf("""line.split(Regex("\\s+"))""")),
        "MapTileLooks.kt" to (asciiFromAService to listOf("""/(\\d+)/(\\d+)/(\\d+)\\.(png|webp)""")),
        "WatchFinder.kt" to (digitsMadePlain to listOf("""\d{1,3}(\.\d{1,3}){3}""")),
        "Metar.kt" to (asciiFromAService to listOf("""raw.trim().split(Regex("\\s+"))""", """^\\d{4}(NDV)?""", """^(P|M)?(\\d+)?(?:/(\\d+))?SM""", """Regex("^\\d$").matches(b[k - 1])""")),
        "Mosmix.kt" to (asciiFromAService to listOf("""s.trim().split(Regex("\\s+"))""")),
        "OfficialWarnings.kt" to ("$asciiFromAService; an area's name keeps its words" to
            listOf("""s.trim().split(Regex("\\s+"))""", """a.text("references")?.split(Regex("\\s+"))""", """it.text("areaDesc")?.replace(Regex("\\s+"), " ")""")),
        "RadarSources.kt" to (asciiFromAService to listOf("""(?:[\\w-]+:)?""")),
        "HealthSlots.kt" to (digitsMadePlain to listOf("""\d{1,3}(?:[""", """]\d{3})+(?!\d)|\d{1,2}(?:[""", """]\d{2})+[""", """]\d{3}(?!\d)|\d+""")),
    )

    @Test fun everyPatternWasLookedAtWithAPhonesMeaning() {
        val modules = listOf("app", "wear", "alerts", "shared", "face", "core/prayer")
        val new = mutableListOf<String>()
        for (m in modules) {
            val files = File("../$m/src").walkTopDown().filter { it.extension == "kt" || it.extension == "java" }
                .filterNot { f -> f.invariantSeparatorsPath.let { "/src/test" in it || "/src/androidTest" in it } }.toList()
            assertTrue("no sources found for $m", files.isNotEmpty())
            for (f in files) {
                val known = lookedAt[f.name]?.second.orEmpty()
                if (ALL in known) continue
                for ((line, text) in classesIn(f.readText(), known)) new += "${f.invariantSeparatorsPath.removePrefix("../")}:$line: $text"
            }
        }
        assertTrue("on a phone \\s, \\d, \\w and \\b mean more than here. Write what is meant: where a line may end, LineEnds; any space, " +
            "[\\t\\n\\r\\p{Z}]; 0 to 9, [0-9]; any digit, \\p{Nd}; a letter, \\p{L}. Or look at it and list it in PatternsOnAndroidTest:\n" + new.joinToString("\n"), new.isEmpty())
    }

    @Test fun theyAreFoundHoweverTheyAreWritten() {
        fun lines(source: String) = classesIn(source, emptyList()).map { it.first }
        val q = "\"\"\""
        assertEquals("the line that broke \"6:59 PM\"", listOf(1), lines("""text.split(Regex("(?<=\u200B)|\\s+"))"""))
        assertEquals("in a raw string", listOf(2), lines("val a = 1\nval b = Regex($q\\d+$q)"))
        assertEquals("in a raw string of several lines", listOf(2), lines("val b = Regex($q(?x)\n  \\bword\n$q)"))
        assertEquals("a backspace, a backslash, a comment, and what is meant", emptyList<Int>(),
            lines("val a = \"\\b\"\nval b = \"\\\\\\\\server\"\n// \\\\s\n * \\\\d\nval c = Regex(\"[ \\\\t]+\")\nval d = Regex($q\\\\d$q)"))
    }

    /** The lines of [source] with such a class in a string, by number, but for the parts [known]. */
    private fun classesIn(source: String, known: List<String>): List<Pair<Int, String>> {
        val found = mutableListOf<Pair<Int, String>>()
        var raw = false
        source.lines().forEachIndexed { i, line ->
            val inRaw = raw || "\"\"\"" in line
            if (line.split("\"\"\"").size % 2 == 0) raw = !raw
            val start = line.trimStart()
            if (!inRaw && (start.startsWith("//") || start.startsWith("*") || start.startsWith("/*"))) return@forEachIndexed
            val left = known.fold(line) { l, k -> l.replace(k, "") }
            // (In a plain string a pattern's backslash is written twice, in a raw one once; an even number of them is a backslash itself.)
            val hit = Regex("""(\\+)[sdwbSDWB]""").findAll(left).any { h ->
                val n = h.groupValues[1].length
                if (inRaw) n % 2 == 1 else n % 2 == 0 && n / 2 % 2 == 1
            }
            if (hit) found += (i + 1) to line.trim()
        }
        return found
    }

    private companion object { const val ALL = "*" }
}
