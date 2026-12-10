package com.noor.app

import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (0.32, the owner, 29 November 2026: "I don't want any button in my app to take you to an outside link") No page opens
 * a web address or a store page: the sound library's "Source" and "Licence" opened the browser until 0.31; they are
 * text now. Android's own settings pages and the share sheet are not outside links.
 *
 * Not checked here: the Galaxy Watch page (`ui/watch/`, changed by another helper in 0.32) and `WatchSetup`, which asks
 * the watch itself to open its own store page for Minhad.
 */
class NoOutsideLinksTest {
    @Test fun noPageOpensTheBrowser() {
        val root = File("src/main/java/com/noor/app")
        val offenders = root.walkTopDown().filter { it.isFile && it.extension == "kt" }
            .filterNot { it.invariantSeparatorsPath.contains("/ui/watch/") || it.name == "WatchSetup.kt" }
            .flatMap { f -> f.readLines().mapIndexedNotNull { i, line -> if (opensOutside(line)) "${f.invariantSeparatorsPath}:${i + 1}: ${line.trim()}" else null } }
            .toList()
        assertTrue("pages that open an outside link:\n" + offenders.joinToString("\n"), offenders.isEmpty())
    }

    private fun opensOutside(line: String): Boolean {
        val code = line.substringBefore("//")
        // (The owner, 10 Dec 2026: "I really don't want anything in my app to open an external link or just copy a link to a
        // website") Copying a web address for the user to paste elsewhere is the same outside link (the official
        // warnings did until then).
        return "Intent.ACTION_VIEW" in code || "LocalUriHandler" in code || "openUri(" in code || "CustomTabsIntent" in code ||
            "setPrimaryClip" in code || "ClipData.newPlainText" in code
    }
}
