package com.noor.app

import com.noor.prayer.text.Words
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (Polish hunt, 16 December 2026) A whole hour is "in 2 h", "بعد ٢ س", never "2 h 0 min", on the phone, the watch and the
 * faces. The phone writes the alarms' own hours-only string (alarm_amount_h); the shared words (watch, faces) cut the
 * hours-and-minutes form before its minutes ([Words.hoursOnly]), with no wording of their own. In every language the
 * two must say the same.
 */
class WholeHoursTest {
    private val langs = listOf("", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")

    private fun value(file: File, name: String): String? =
        Regex("<string name=\"$name\"[^>]*>([^<]*)</string>").find(file.readText())?.groupValues?.get(1)
            ?.replace("&#160;", "\u00A0")

    @Test fun theCutHoursAreTheAlarmsHoursInEveryLanguage() {
        for (l in langs) {
            val dir = if (l.isEmpty()) "values" else "values-$l"
            val core = value(File("../shared/src/main/res/$dir/strings_core.xml"), "core_hours_minutes")
                ?: value(File("../shared/src/main/res/values/strings_core.xml"), "core_hours_minutes")!!
            val alarm = value(File("src/main/res/$dir/strings.xml"), "alarm_amount_h")!!
            val cut = Words.hoursOnly(core.replace("%1\$s", "2").replace("%2\$s", Words.MINUTES_MARK))
            assertEquals("'$l'", alarm.replace("%1\$s", "2").replace('\u00A0', ' '), cut.replace('\u00A0', ' '))
            assertTrue("'$l' has no minutes left", '\u0002' !in cut && !cut.endsWith(" "))
        }
        // Arabic's alarm form joins its minutes with "و": cut before it.
        assertEquals("٢\u00A0س", Words.hoursOnly("٢\u00A0س و${Words.MINUTES_MARK}\u00A0د"))
    }

    @Test fun theCountdownsSayWholeHoursAlone() {
        val en = com.noor.prayer.text.TextFormat(com.noor.prayer.text.Langs.EN, com.noor.prayer.text.Digits.WESTERN, h24 = false)
        assertEquals("in 2 h", en.remaining(java.time.Duration.ofHours(2)))
        assertEquals("in 2 h 1 min", en.remaining(java.time.Duration.ofMinutes(121)))
        assertEquals("in 1 h", en.remaining(java.time.Duration.ofMinutes(59).plusSeconds(30)))
        assertEquals("in 45 min", en.remaining(java.time.Duration.ofMinutes(45)))
    }
}
