package com.noor.app

import android.content.res.Configuration
import androidx.test.core.app.ApplicationProvider
import com.noor.app.util.hourString
import com.noor.prayer.text.SpanishHour
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.util.Locale

/**
 * (26 December 2026) "Probable desde las 1:00 p. m.": Spanish says "la 1:00". One rule, [SpanishHour], and every Spanish sentence written with
 * "las" before an hour goes through it: the sentences are found in the resources and each place that uses one in the source, so that a new one
 * cannot be forgotten.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class OneOClockInSpanishTest {
    private val root: File = generateSequence(File("").absoluteFile) { it.parentFile }.first { File(it, "settings.gradle.kts").exists() }
    private val main = listOf("app", "alerts", "shared", "wear").map { File(root, "$it/src/main") }.filter { it.exists() }

    @Test fun theRule() {
        for ((given, want) in listOf(
            "Probable desde las 1:00 p. m." to "Probable desde la 1:00 p. m.", "a las 01:30" to "a la 01:30", "Desde las 1:59" to "Desde la 1:59",
            "Las 1:00" to "La 1:00", "hacia las\u00A01:00 a. m." to "hacia la\u00A01:00 a. m.", "hasta las ١:٠٠" to "hasta la ١:٠٠",
            "Salida del sol a las 1:10 y puesta a las 11:10" to "Salida del sol a la 1:10 y puesta a las 11:10",
            "a las 2:00" to "a las 2:00", "a las 10:00" to "a las 10:00", "a las 11:00" to "a las 11:00", "a las 12:00" to "a las 12:00", "a las 13:00" to "a las 13:00",
            "a las 21:00" to "a las 21:00", "a las 00:30" to "a las 00:30", "Rachas de hasta 1 km/h" to "Rachas de hasta 1 km/h", "Las rachas llegan a 1" to "Las rachas llegan a 1",
            "Tomorrow at 1:00 PM" to "Tomorrow at 1:00 PM"))
            assertEquals(given, want, SpanishHour.set(given))
    }

    @Test fun everySentenceGoesThroughIt() {
        val said = main.flatMap { m -> File(m, "res").walk().filter { it.parentFile.name == "values-es" && it.extension == "xml" } }
            .flatMap { x -> Regex("""<string name="([^"]+)"[^>]*>([^<]*)</string>""").findAll(x.readText()).filter { Regex("""\b[Ll]as %""").containsMatchIn(it.groupValues[2]) } }
            .associate { it.groupValues[1] to it.groupValues[2] }
        assertTrue("sentences found: ${said.size}", said.size >= 35)
        // Each, with one o'clock in it.
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        val es = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag("es")) })
        val wrong = mutableListOf<String>()
        for (name in said.keys) {
            val id = es.resources.getIdentifier(name, "string", app.packageName); if (id == 0) { wrong += "$name: no such string"; continue }
            val s = es.hourString(id, *Array(5) { "1:00 p. m." }); if (Regex("""\b[Ll]as 1:""").containsMatchIn(s) || !Regex("""\b[Ll]a 1:""").containsMatchIn(s)) wrong += "$name: $s"
        }
        // And each place that says one.
        var places = 0
        for (f in main.flatMap { m -> m.walk().filter { it.extension == "kt" } }) {
            val s = f.readText(); if ("R.string." !in s) continue
            for (m in Regex("""R\.string\.(\w+)""").findAll(s)) if (m.groupValues[1] in said) {
                places++
                val calls = calls(s, m.range.first)
                if (calls.none { it == "hourString" || it.endsWith("hourString") || it.endsWith("SpanishHour.set") }) wrong += "${f.name}:${s.take(m.range.first).count { it == '\n' } + 1} says ${m.groupValues[1]} without it"
            }
        }
        println("${said.size} sentences, said in $places places")
        assertTrue("places found: $places", places >= 35); assertEquals("\"las 1:00\"", emptyList<String>(), wrong)
    }

    /** The calls that [at] stands inside, from the innermost out, within its statement. */
    private fun calls(s: String, at: Int): List<String> {
        val out = mutableListOf<String>(); var depth = 0; var i = at - 1
        while (i >= 0 && at - i < 600) {
            when (s[i]) {
                ')', ']', '}' -> depth++
                '(', '[', '{' -> if (depth > 0) depth-- else if (s[i] == '{') return out else { val name = s.take(i).takeLastWhile { it.isLetterOrDigit() || it == '.' }; out += name; out += name.substringAfterLast('.') }
            }
            i--
        }
        return out
    }
}
