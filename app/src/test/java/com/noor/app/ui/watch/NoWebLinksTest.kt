package com.noor.app.ui.watch

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (0.32, the owner: "I don't want any button in my app to take you to an outside link") No source file of the Galaxy
 * Watch page, its install guide or Minhad Studio holds a web address; the one way out is the phone's store app
 * (market://), for Samsung's Galaxy Wearable. (Plain JUnit: it reads the sources.)
 */
class NoWebLinksTest {
    @Test fun noWebAddressOnTheWatchPages() {
        val dir = File("src/main/java/com/noor/app/ui/watch")
        val files = dir.walkTopDown().filter { it.isFile && it.extension == "kt" }.toList()
        assertTrue("the watch pages' sources were not found", files.size >= 5)
        val web = Regex("\"[^\"]*https?://")
        val problems = files.flatMap { f -> f.readLines().withIndex().filter { (_, l) -> web.containsMatchIn(l) }.map { (i, l) -> "${f.name}:${i + 1}: ${l.trim()}" } }
        assertTrue("A web address on the Galaxy Watch page, its guide or Minhad Studio:\n" + problems.joinToString("\n"), problems.isEmpty())
        // The store's own app, never its website; or (0.35) Minhad's own update screen on the watch, by its own scheme.
        assertTrue(com.noor.prayer.WatchUpdate.LINK.startsWith("noor://"))
        val store = files.flatMap { it.readLines() }.filter { "ACTION_VIEW" in it }
        assertTrue(store.any { "market://" in it })
        assertTrue(store.joinToString("\n"), store.all { "market://" in it || "WatchUpdate.LINK" in it })
    }
}
