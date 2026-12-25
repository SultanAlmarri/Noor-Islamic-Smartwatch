package com.noor.app.ui.watch

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.noor.app.ui.watch.studio.StudioRepository
import com.noor.face.FaceFrame
import com.noor.face.FaceRenderer
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.face.Element
import com.noor.prayer.face.FaceData
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.DayOfWeek
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter

/**
 * 0.37 (night of 25 December 2026): "Today's times" outside the middle of a Studio face is a strip of the times that are
 * coming. It is read off the face as drawn, and held to the engine's own times: until 0.36 it went round to the start of
 * the same day after the day's last time, so after Isha it showed that day's Fajr, already past, as the next (London,
 * 5 April 2027: 4:27 where the next Fajr is 4:24), and on a Friday night Saturday's Dhuhr as Jumu'ah.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class FaceStripTest {
    private class Written(b: Bitmap) : Canvas(b) {
        val words = mutableListOf<String>()
        override fun drawText(text: String, x: Float, y: Float, paint: Paint) { words += text; super.drawText(text, x, y, paint) }
    }

    private fun config(zone: String, at: GeoPoint) = WatchConfig(at, zone, "Place", null, false, Profiles.MWL.id, null, HighLatitudeRule.ANGLE_BASED,
        emptyMap(), 0, "en", false, true, 0L, countryCode = "XX")

    private val london = config("Europe/London", GeoPoint(51.5074, -0.1278, 10.0))
    private val dubai = config("Asia/Dubai", GeoPoint(25.2048, 55.2708, 5.0))

    /** The strip as written on the face: name and time, one after the other. */
    private fun strip(c: WatchConfig, now: ZonedDateTime, slot: Slot): List<Pair<String, String>> {
        val app = RuntimeEnvironment.getApplication()
        val d = FaceDesign(slots = mapOf(slot to Placement(Element.PRAYER_TIMES)))
        val data = FaceData.build(d, c, now.toInstant(), now.zone)
        val bmp = Bitmap.createBitmap(450, 450, Bitmap.Config.ARGB_8888)
        val canvas = Written(bmp)
        FaceRenderer(app, StudioRepository.fonts(app)).draw(canvas, Rect(0, 0, 450, 450), d, data, FaceFrame().apply { set(now.hour, now.minute, now.second, false) })
        return canvas.words.chunked(2).map { (n, t) -> n to t }
    }

    /** What the engine says is coming from [now] on. */
    private fun coming(c: WatchConfig, now: ZonedDateTime, count: Int): List<Pair<String, String>> {
        val hm = DateTimeFormatter.ofPattern("H:mm")
        val names = mapOf(Prayer.FAJR to "Fajr", Prayer.SHURUQ to "Shuruq", Prayer.DHUHR to "Dhuhr", Prayer.ASR to "Asr", Prayer.MAGHRIB to "Maghrib", Prayer.ISHA to "Isha")
        return (-1L..2L).flatMap { i -> now.toLocalDate().plusDays(i).let { day -> Prayer.entries.mapNotNull { p -> c.day(day).instant(p)?.let { Triple(p, day, it) } } } }
            .filter { it.third.isAfter(now.toInstant()) }.sortedBy { it.third }.take(count)
            .map { (p, day, at) -> (if (p == Prayer.DHUHR && day.dayOfWeek == DayOfWeek.FRIDAY) "Jumu’ah" else names.getValue(p)) to hm.format(at.atZone(c.zone)).padStart(5, '0') }
    }

    private fun same(c: WatchConfig, now: ZonedDateTime, slot: Slot, count: Int) =
        assertEquals("$now $slot", coming(c, now, count), strip(c, now, slot).map { (n, t) -> n to t.padStart(5, '0') })

    @Test fun afterIshaTheStripGoesOnToTomorrow() {
        for ((c, fajr) in listOf(london to "04:24", dubai to "04:48")) {
            val now = ZonedDateTime.of(2027, 4, 5, 23, 0, 0, 0, c.zone)
            assertEquals("Fajr", strip(c, now, Slot.BOTTOM).first().first)
            assertEquals(fajr, strip(c, now, Slot.BOTTOM).first().second.padStart(5, '0'))
            same(c, now, Slot.BOTTOM, 3); same(c, now, Slot.LOWER, 2)
        }
    }

    @Test fun jumuahOnlyOnTheFridayShown() {
        // 5 November 2027 is a Friday: that night the next Dhuhr is Saturday's; the night before, Friday's.
        val friday = strip(dubai, ZonedDateTime.of(2027, 11, 5, 23, 0, 0, 0, dubai.zone), Slot.BOTTOM).map { it.first }
        val thursday = strip(dubai, ZonedDateTime.of(2027, 11, 4, 23, 0, 0, 0, dubai.zone), Slot.BOTTOM).map { it.first }
        assertEquals(listOf("Fajr", "Shuruq", "Dhuhr"), friday)
        assertEquals(listOf("Fajr", "Shuruq", "Jumu’ah"), thursday)
    }

    @Test fun atEveryHourOfAWeekItIsWhatTheEngineSaysIsComing() {
        for (c in listOf(london, dubai)) {
            var now = ZonedDateTime.of(2027, 11, 3, 0, 20, 0, 0, c.zone)
            repeat(7 * 24) { same(c, now, Slot.BOTTOM, 3); same(c, now, Slot.UPPER, 2); now = now.plusHours(1) }
        }
    }
}
