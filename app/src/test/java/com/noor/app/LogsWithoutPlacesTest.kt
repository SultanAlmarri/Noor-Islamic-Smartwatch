package com.noor.app

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import com.noor.app.adhan.RingPicture
import java.io.File

/**
 * (25 December 2026) What Minhad writes into the phone's log never says where the person is. Two lines of the ringing screen
 * wrote a picture's look, whose first two parts are the place's latitude and longitude, whenever the picture kept for a
 * ring was not the one wanted. Read from the sources: a log line that names a position, or something that holds one.
 */
class LogsWithoutPlacesTest {
    private val holdsAPlace = Regex("""latitude|longitude|\blat\b|\blon\b|\.point\b|\blook\b(?!\.code)|nameEn|nameAr|placeName|Coordinates|lastLocation|manualPlace""")

    @Test fun noLogLineHoldsAPlace() {
        val roots = listOf("app", "alerts", "shared", "wear").map { File("../$it/src/main") }
        val files = roots.flatMap { it.walkTopDown().filter { f -> f.extension == "kt" }.toList() }
        assertTrue("the sources are read: ${files.size}", files.size > 200)
        var lines = 0
        val bad = files.flatMap { f ->
            f.readLines().mapIndexedNotNull { i, l ->
                val at = Regex("""\bLog\.[diwev]\(|MapTrace\.note\(""").find(l)?.range?.first ?: return@mapIndexedNotNull null
                lines++
                // (The words of the message itself may say "look" or "place"; what is put into it may not.)
                val said = Regex("""\$\{[^}]*\}|\$\w+""").findAll(l.substring(at)).joinToString(" ") { it.value }
                if (holdsAPlace.containsMatchIn(said)) "${f.name}:${i + 1} $said" else null
            }
        }
        assertTrue("log lines are found: $lines", lines > 60)
        assertEquals(bad.joinToString("\n"), 0, bad.size)
    }

    /** What a ring's picture and its scene differ in is told by the names of the parts, never by what they hold. */
    @Test fun aRingsPictureNamesWhatDiffersAndNoMore() {
        val a = "24.12345|54.45678|Asia/Dubai|DUNES|HIGH|0|7|false|false|HIGH|0|0"
        assertEquals("place", RingPicture.apart(a, a.replace("24.12345", "24.99999").replace("54.45678", "54.1")))
        assertEquals("place, scenery, weather", RingPicture.apart(a, "24.2|54.45678|Asia/Dubai|LAKE|HIGH|0|7|false|false|HIGH|3|0"))
        assertEquals("nothing", RingPicture.apart(a, a))
        assertEquals("another form", RingPicture.apart(a, "$a|1"))
    }
}
