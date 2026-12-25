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
 * (Bug hunt, 25 December 2026) The shared timetable in Urdu: a day's row holds only numbers, so where the text is read
 * decides which way it runs, and on a phone in English it ran from the left, Fajr first; but a Friday's row ends with the
 * Urdu word for Jumu'ah and so ran from the right: read down the columns, Friday's Isha stood under the other days' Fajr.
 * The row of names over them runs from the right too. Every row now runs the way its language is read, as Arabic's did.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TimetableSharedOrderTest {
    /** Where each character of [line] stands, from the left, in an app that is not itself in a right-to-left language. */
    private fun places(line: String): IntArray {
        val bidi = Bidi(line, Bidi.DIRECTION_DEFAULT_LEFT_TO_RIGHT)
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
        for (lang in listOf(Langs.EN, Langs.DE, Langs.TR, Langs.AR, Langs.UR)) for (numerals in Numerals.entries) for (clock in listOf(TimeFormat.H12, TimeFormat.H24)) {
            val f = Formatter(lang == Langs.AR, numerals, clock, CoreWords.of(app, lang))
            for ((i, d) in table.days.withIndex()) {
                val row = TimetableText.row(table, i, f)
                val at = places(row)
                var from = 0
                val stands = Prayer.entries.map { p -> row.indexOf(TimetableText.time(d.minutes[p], f), from).also { from = it + 4 }.let { at[it] } }
                assertEquals("${lang.tag} ${d.date} ${d.date.dayOfWeek}: Fajr to Isha as they stand, \"$row\"",
                    if (lang.rtl) stands.sortedDescending() else stands.sorted(), stands)
            }
        }
    }
}
