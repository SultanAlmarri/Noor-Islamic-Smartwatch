package com.noor.app

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate

/**
 * (25 December 2026) Short dates, as home, the coming days, the Moon, the du'a times, the weather and the widgets write
 * them: each place put day and month together as English does, so that German had "Mo. 8 Feb. 2027" without its dot and
 * comma, Russian no "г." after a year, and Turkish the weekday first. One function writes them all now.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ShortDatesTest {
    private val day = LocalDate.of(2027, 2, 8)

    @Test fun everyLanguageWritesItsOwn() {
        val app = RuntimeEnvironment.getApplication()
        val want = mapOf(
            Langs.EN to "8 Feb | Mon 8 Feb | Mon 8 Feb 2027", Langs.AR to "8 فبراير | الاثنين 8 فبراير | الاثنين 8 فبراير 2027",
            Langs.DE to "8. Feb. | Mo., 8. Feb. | Mo., 8. Feb. 2027", Langs.ES to "8 feb. | lun., 8 feb. | lun., 8 feb. 2027",
            Langs.FR to "8 févr. | lun. 8 févr. | lun. 8 févr. 2027", Langs.RU to "8 февр. | Пн, 8 февр. | Пн, 8 февр. 2027\u00A0г.",
            Langs.TR to "8 Şub | 8 Şub Pzt | 8 Şub 2027 Pzt", Langs.IN to "8 Feb | Sen, 8 Feb | Sen, 8 Feb 2027",
            Langs.MS to "8 Feb | Isn, 8 Feb | Isn, 8 Feb 2027", Langs.BN to "8 ফেব | সোম, 8 ফেব | সোম, 8 ফেব 2027",
            Langs.UR to "8 فروری | پیر، 8 فروری | پیر، 8 فروری 2027",
        )
        assertEquals("every language", Langs.all.filter { it.offered }.toSet(), want.keys)
        val got = want.keys.associateWith { l ->
            val f = Formatter(l == Langs.AR, Numerals.WESTERN, TimeFormat.H12, CoreWords.of(app, l))
            listOf(f.shortDate(day), f.shortDate(day, weekday = true), f.shortDate(day, weekday = true, year = true)).joinToString(" | ")
        }
        assertEquals(want.entries.joinToString("\n") { "${it.key.tag} ${it.value}" }, got.entries.joinToString("\n") { "${it.key.tag} ${it.value}" })
        assertEquals("٨ فبراير ٢٠٢٧", Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12, CoreWords.of(app, Langs.AR)).shortDate(day, year = true))
    }

    /** No screen puts a day and a short month together by hand again (the calendar's cell in English and Arabic, cut to fit, aside). */
    @Test fun noScreenWritesItsOwn() {
        val byHand = File("src/main/java").walk().filter { it.extension == "kt" && it.name != "Format.kt" }.flatMap { file ->
            file.readLines().withIndex().filter { (_, l) -> "monthShort(" in l && "dayOfMonth" in l && ".take(" !in l }.map { (i, _) -> "${file.name}:${i + 1}" }
        }.toList()
        assertEquals(emptyList<String>(), byHand)
    }
}
