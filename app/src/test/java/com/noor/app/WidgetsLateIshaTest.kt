package com.noor.app

import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.TimeFormat
import com.noor.app.data.WearSync
import com.noor.app.widget.Built
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (Night hunt, 25 December 2026) A summer's Isha that comes after midnight (A Coruña in July: about a quarter past
 * twelve). The widgets chose the day they list by the clock's date at the prayer counted to, so from the evening on they
 * listed the next day: its times beside the countdown to tonight's Isha (each a minute or two out, and "Jumu'ah" on a
 * Thursday night). The day listed is the counted prayer's own, before and after midnight.
 *
 * Software (Robolectric), not a phone. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsLateIshaTest {
    @After fun restore() { Widgets.clock = Instant::now }

    @Test fun theListIsTheDayOfTheIshaCountedTo() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        val zone = ZoneId.of("Europe/Madrid")
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setTimeFormat(TimeFormat.H24)
        repo.setManualPlace(KnownLocation(GeoPoint(43.3623, -8.4115, 20.0), "Europe/Madrid", "A Coruña", "ES", null, 0L))
        val thursday = LocalDate.of(2027, 7, 15)
        val config = WearSync.configFor(repo.current(), thursday.atTime(12, 0).atZone(zone).toInstant().toEpochMilli(), app.container.timetables)!!
        val isha = config.day(thursday).instant(Prayer.ISHA)!!
        val fajr = config.day(thursday.plusDays(1)).instant(Prayer.FAJR)!!
        assertEquals("this Isha comes after midnight: $isha", thursday.plusDays(1), isha.atZone(zone).toLocalDate())
        fun clock(at: Instant?) = at!!.atZone(zone).toLocalTime().let { "%02d:%02d".format(it.hour, it.minute) }

        val wrong = ArrayList<String>()
        val moments = listOf(
            "an hour before it" to isha.minusSeconds(3600) to thursday,
            "five minutes before it, after midnight" to isha.minusSeconds(300) to thursday,
            "ten minutes after it" to isha.plusSeconds(600) to thursday,
            "an hour before Fajr" to fajr.minusSeconds(3600) to thursday.plusDays(1),
        )
        var lists = 0
        for ((moment, day) in moments) {
            val (what, at) = moment
            val counted = if (day == thursday) Prayer.ISHA else Prayer.FAJR
            for (kind in WidgetKind.entries.filter { it.prayers }) for (layout in kind.layouts) {
                var built: Built? = null
                Widgets.previewBuilt(app, kind, kind.defaults.copy(layout = layout), layout.baseW.toInt(), layout.baseH.toInt(), at) { built = it }
                val drawn = built!!.design.drawn
                val times = drawn.filter { it.role.startsWith("row_time") || it.role.startsWith("col_time") }
                if (times.isEmpty()) continue
                lists++
                val name = "${kind.name} ${layout.name}, $what"
                val expected = Prayer.entries.map { clock(config.day(day).instant(it)) }.toSet()
                val shown = times.map { it.text }.toSet()
                if (!expected.containsAll(shown)) wrong += "$name: lists $shown, not the times of $day $expected"
                val marked = times.filter { it.role.endsWith("_marked") }.map { it.text }
                if (marked != listOf(clock(config.day(day).instant(counted)))) wrong += "$name: marks $marked, not ${clock(config.day(day).instant(counted))}"
                val friday = drawn.filter { (it.role.startsWith("row_name") || it.role.startsWith("col_name")) && it.text.startsWith("Jum") }
                if (friday.isEmpty() != (day == thursday)) wrong += "$name: Friday's name ${if (friday.isEmpty()) "missing" else "on Thursday's list"}"
            }
        }
        assertTrue("lists drawn: $lists", lists >= 12)
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
