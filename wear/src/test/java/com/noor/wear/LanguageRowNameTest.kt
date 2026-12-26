package com.noor.wear

import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.File

/**
 * (26 December 2026) The watch's settings row that holds the language, the numbers and the clock is called what the phone calls
 * the same row, "Language & numerals" (the owner's own word for it, 28 November). It was "Language", and in it stood a row
 * "Language" again.
 */
class LanguageRowNameTest {
    private fun string(res: String, folder: String, name: String): String? = File(res, folder).listFiles().orEmpty().filter { it.extension == "xml" }
        .firstNotNullOfOrNull { Regex("<string name=\"$name\">(.*?)</string>").find(it.readText())?.groupValues?.get(1) }

    @Test fun theWatchsRowHasThePhonesName() {
        val phone = "../app/src/main/res"; val watch = "src/main/res"
        val folders = listOf("values", "values-ar", "values-bn", "values-de", "values-es", "values-fr", "values-in", "values-ms", "values-ru", "values-tr", "values-ur")
        val names = folders.associateWith { string(phone, it, "settings_language") }
        assertEquals("the phone's name in every language", emptyList<String>(), names.filterValues { it.isNullOrBlank() }.keys.toList())
        assertEquals(names, folders.associateWith { string(watch, it, "settings_display") })
    }
}
