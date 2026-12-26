package com.noor.prayer.geo

import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (26 December 2026) Which hour and which day it is at a place is asked of one spot, [clockIn] and the few beside it
 * (PlaceClock.kt), in the phone's app, the watch's and the engine: there a phone's old zone data can be put right, and a page
 * that asked java.time itself would go on showing the old hour. This reads the sources of all five modules, without their
 * comments and texts, and names every line that asks java.time or Android's own calendars directly.
 *
 * A line named here: use dayIn, clockIn, todayIn, startIn, momentIn, daysOn or offsetAt instead.
 */
class OneClockTest {
    /** The only places that may, and why. */
    private val allowed = mapOf(
        "core/prayer/src/main/kotlin/com/noor/prayer/geo/PlaceClock.kt" to null, // the one spot
        // The watch face's pictures show the clock of the watch that wears it, and are handed on with its zone.
        "app/src/main/java/com/noor/app/ui/watch/studio/StudioHome.kt" to 1,
        "app/src/main/java/com/noor/app/ui/watch/studio/StudioPreview.kt" to 3,
        "wear/src/main/java/com/noor/wear/ui/StudioScreen.kt" to 1,
        // The time zone's name in words, which Android keeps with its own class; no hour is asked.
        "app/src/main/java/com/noor/app/ui/location/LocationScreen.kt" to 1,
    )

    private val direct = listOf(
        Regex("""\.atZone\s*\("""), Regex("""\.atStartOfDay\s*\(\s*[^)\s]"""), Regex("""::(atZone|atStartOfDay)\b"""),
        Regex("""\b(LocalDate|LocalTime|LocalDateTime|ZonedDateTime|OffsetDateTime|OffsetTime|Year|YearMonth|MonthDay)\s*(\.|::)\s*now\b"""),
        Regex("""\bofInstant\b"""), Regex("""\bZonedDateTime\s*\.\s*of"""), Regex("""\bwithZone(SameInstant|SameLocal)?\s*\("""), Regex("""\.withEarlierOffsetAtOverlap|\.withLaterOffsetAtOverlap"""),
        Regex("""\.rules\b"""), Regex("""\bZoneRules\b"""), Regex("""\bClock\s*\.\s*(system|tick|fixed|offset)"""),
        Regex("""\bTimeZone\s*\.\s*getTimeZone\b"""), Regex("""\b(Calendar\s*\.\s*getInstance|GregorianCalendar\s*\(|SimpleDateFormat\s*\(|DateUtils\s*\.|TextClock\s*\()"""), Regex("""\bDateFormat\s*\.\s*(getTimeFormat|getDateFormat|format|getTimeInstance|getDateInstance|getDateTimeInstance)\b"""),
        Regex("""\bcurrentLocalDate(Time)?\b"""),
    )

    @Test fun `a place's clock is asked in one spot`() {
        val root = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
        val sources = listOf("core/prayer", "alerts", "shared", "app", "wear").flatMap { m ->
            File(root, "$m/src").listFiles().orEmpty().filter { it.isDirectory && !it.name.contains("test", ignoreCase = true) }.flatMap { d -> d.walkTopDown().filter { it.extension == "kt" || it.extension == "java" } }
        }
        assertTrue(sources.size > 300, "only ${sources.size} sources read under $root")
        val found = sources.associate { f -> f.relativeTo(root).invariantSeparatorsPath to asks(f.readText()) }.filterValues { it.isNotEmpty() }
        val wrong = found.flatMap { (path, lines) ->
            if (path in allowed && (allowed[path] == null || allowed[path] == lines.size)) emptyList() else lines.map { (n, l) -> "$path:$n: $l" }
        }
        println("ONE CLOCK: ${sources.size} sources, ${found.values.sumOf { it.size }} lines that ask directly, ${wrong.size} of them not allowed")
        assertEquals("", wrong.joinToString("\n"), "these lines ask the phone's zone data themselves (see PlaceClock.kt)")
        for ((path, n) in allowed) if (n != null) assertEquals(n, found[path]?.size ?: 0, "allowed for no line that is still there: $path")
    }

    @Test fun `what counts as a direct question`() {
        for (l in listOf(
            "val d = now.atZone(zone).toLocalDate()", "x?.atZone (z)", "day.atStartOfDay(zone).toInstant()", "LocalDate.now(zone)", "java.time.LocalDate.now()", "list.map(LocalDate::now)",
            "ZonedDateTime.ofInstant(a, z)", "ZonedDateTime.of(a, b, z)", "zone.rules.getOffset(t)", "f.withZone(zone)", "Clock.system(zone)", "java.util.TimeZone.getTimeZone(zone)", "Calendar.getInstance()",
            "SimpleDateFormat(\"HH\")", "val s = \"at \${now.atZone(zone).hour}\"",
        )) assertEquals(1, asks(l).size, l)
        for (l in listOf(
            "val d = now.dayIn(zone)", "day.atStartOfDay().toEpochSecond(offset)", "Instant.now()", "HomeClock.now()", "// now.atZone(zone)", "/* LocalDate.now() */ val a = 1", "\"now.atZone(zone)\"", "\"\"\"LocalDate.now()\"\"\"",
            "t.atOffset(ZoneOffset.UTC).year", "ZoneId.systemDefault()", "val rules = 3; f(rules)",
        )) assertEquals(0, asks(l).size, l)
    }

    /** The lines of [source] with a direct question, by number. */
    private fun asks(source: String): List<Pair<Int, String>> {
        val code = CodeOnly(source).lines; val whole = source.split('\n')
        return code.indices.filter { i -> direct.any { it.containsMatchIn(code[i]) } && !code[i].startsWith("import ") }.map { it + 1 to whole[it].trim().take(160) }
    }

    /** Source text with its comments and texts blanked, line for line; what stands in a text's "${...}" is code and stays. */
    private class CodeOnly(private val s: String) {
        private val out = StringBuilder(s.length)
        private var i = 0
        val lines: List<String> by lazy { code(inText = false); out.split('\n') }

        private fun blank(n: Int = 1) = repeat(n) { if (i < s.length) out.append(if (s[i++] == '\n') '\n' else ' ') }

        private fun code(inText: Boolean) {
            var open = 0
            while (i < s.length) when {
                s.startsWith("//", i) -> while (i < s.length && s[i] != '\n') blank()
                s.startsWith("/*", i) -> { var deep = 0; do when { s.startsWith("/*", i) -> { deep++; blank(2) }; s.startsWith("*/", i) -> { deep--; blank(2) }; else -> blank() } while (deep > 0 && i < s.length) }
                s.startsWith("\"\"\"", i) -> text("\"\"\"")
                s[i] == '"' -> text("\"")
                s[i] == '\'' -> { val end = s.indexOf('\'', i + if (s.getOrNull(i + 1) == '\\') 3 else 2); if (end in i..i + 8) blank(end - i + 1) else blank() }
                inText && s[i] == '}' && open == 0 -> return
                else -> { if (s[i] == '{') open++ else if (s[i] == '}') open--; out.append(s[i++]) }
            }
        }

        private fun text(quote: String) {
            blank(quote.length)
            while (i < s.length && !s.startsWith(quote, i)) when {
                s[i] == '\\' && quote.length == 1 -> blank(2)
                s.startsWith("\${", i) -> { blank(2); code(inText = true); blank() }
                else -> blank()
            }
            blank(quote.length)
        }
    }
}
