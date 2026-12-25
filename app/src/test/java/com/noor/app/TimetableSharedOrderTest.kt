package com.noor.app

import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.TimeFormat
import com.noor.app.ui.timetable.TableMonth
import com.noor.app.ui.timetable.TimetableText
import com.noor.app.ui.timetable.Timetables
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.text.Bidi
import java.time.YearMonth

/**
 * (Bug hunt, 25 December 2026) The shared timetable: a day's row holds only numbers, so nothing in it said which way it
 * runs. In Urdu the days ran from the left (on a phone in English) but the Fridays, which end in the Urdu word for
 * Jumu'ah, from the right; in English with Arabic-Indic digits every day ran from the right under names that run from the
 * left: Isha's time stood under "Fajr". Every row now runs the way its language is read, as the row of names does,
 * whatever the digits and whichever way the phone it is read on writes.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimetableSharedOrderTest {
    /** Where each character of [line] stands, from the left, by Unicode's rules, on a phone whose own language runs [phone]. */
    private fun places(line: String, phone: Int): IntArray {
        val bidi = Bidi(line, phone)
        val levels = ByteArray(line.length) { bidi.getLevelAt(it).toByte() }
        val order = Array<Any>(line.length) { it }
        Bidi.reorderVisually(levels, 0, order, 0, line.length)
        return IntArray(line.length).also { at -> order.forEachIndexed { place, i -> at[i as Int] = place } }
    }

    @Test fun everyRowRunsTheWayItsLanguageIsRead() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val place = PrayerProvider.place(s)!!
        val table = Timetables.build(TableMonth.Gregorian(YearMonth.of(2027, 1)), place, PrayerProvider.profile(s, place), s, app.container.timetables)
        val wrong = ArrayList<String>()
        for (lang in listOf(Langs.EN, Langs.DE, Langs.TR, Langs.AR, Langs.UR)) for (numerals in Numerals.entries) for (clock in listOf(TimeFormat.H12, TimeFormat.H24)) {
            val f = Formatter(lang == Langs.AR, numerals, clock, CoreWords.of(app, lang))
            for ((i, d) in table.days.withIndex()) {
                val row = TimetableText.row(table, i, f)
                for (phone in listOf(Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT, Bidi.DIRECTION_DEFAULT_RIGHT_TO_LEFT)) {
                    val at = places(row, phone)
                    var from = 0
                    // The day's number, then Fajr to Isha: from the left, or from the right.
                    val stands = listOf(at[row.indexOfFirst(Char::isDigit)]) + Prayer.entries.map { p -> row.indexOf(TimetableText.time(d.minutes[p], f), from).also { from = it + 4 }.let { at[it] } }
                    if ((if (lang.rtl) stands.sortedDescending() else stands.sorted()) != stands) wrong += "${lang.tag} $numerals ${d.date.dayOfWeek} \"$row\""
                }
            }
        }
        assertEquals("rows whose times do not stand in order: ${wrong.size}, such as ${wrong.distinctBy { it.substringBefore('"') }}", 0, wrong.size)
    }
}
