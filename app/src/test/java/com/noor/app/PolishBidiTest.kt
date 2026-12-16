package com.noor.app

import com.noor.app.notify.CountdownFit
import com.noor.app.notify.StatusNotification
import com.noor.app.ui.adhan.upcomingTimes
import com.noor.app.ui.qibla.placeAndDistanceLine
import com.noor.app.ui.today.panelMoved
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

/**
 * (Polish hunt, 15 December 2026, seen on the emulator)
 *
 * 1 · The countdown notification in Arabic with a place named only in Latin letters wrote the Hijri date backwards
 *     ("Dubai International Financial Centre · 6 1448 رجب"): an Arabic line is now marked right to left and each part
 *     kept in its own direction. English lines are unchanged, character for character.
 * 2 · The Qibla's "place · distance" line keeps each half whole ("1,633 · Dubai … كم إلى الكعبة" before).
 * 3 · A prayer's alert page names the prayer's next time: tomorrow's once today's has passed ("Today at 5:34 AM" at 9 PM).
 * 4 · The real sky draws every frame while the weather's panel moves (a light band stood over the weather for 0.35 s).
 */
@RunWith(RobolectricTestRunner::class)
class PolishBidiTest {
    @Test
    fun linesKeepTheirOrderAndTimesAreTheNextOnes() {
        // 1. The notification's lines.
        val en = CountdownFit.joined(listOf("Dubai", "6 Rajab 1448 AH"), "  ·  ", rtl = CountdownFit.rightToLeft("6 Rajab 1448 AH"))
        assertEquals("Dubai  ·  6 Rajab 1448 AH", en)
        val hijriAr = "٦ رجب ١٤٤٨ هـ"
        assertTrue(CountdownFit.rightToLeft(hijriAr))
        assertFalse(CountdownFit.rightToLeft("6 Rajab"))
        val ar = CountdownFit.joined(listOf("Dubai International Financial Centre", hijriAr), "  ·  ", rtl = true)
        assertEquals("\u200F\u200FDubai International Financial Centre\u200F  ·  \u200F$hijriAr\u200F", ar)
        // A single part needs nothing.
        assertEquals(hijriAr, CountdownFit.joined(listOf(hijriAr), "  ·  ", rtl = true))
        // The shade's second line in Arabic: right to left, each part isolated, as much as fits.
        val shade = StatusNotification.shadeLine(null, "Dubai International Financial Centre", "Dubai International Financial Centre", hijriAr) { true }
        assertTrue(shade, shade.startsWith("\u200F\u200FDubai"))
        assertTrue(shade, shade.endsWith("\u200F$hijriAr\u200F"))
        // In English, exactly as before.
        assertEquals("Dubai  ·  6 Rajab 1448 AH", StatusNotification.shadeLine(null, "Dubai", "Dubai", "6 Rajab 1448 AH") { true })

        // 2. The Qibla's line.
        assertEquals("\u200F\u200FDubai\u200F  ·  \u200F١٬٦٣٣ كم إلى الكعبة\u200F", placeAndDistanceLine("Dubai", "١٬٦٣٣ كم إلى الكعبة"))

        // In English, left-to-right marks: an Arabic place keeps its number-free name, the distance its number.
        assertEquals("\u200E\u200Eدبي\u200E  ·  \u200E1,633 km to the Kaaba\u200E", placeAndDistanceLine("دبي", "1,633 km to the Kaaba"))
        // And as the eye sees them, left to right, on an Arabic line (the paragraph right to left, Western digits; the Arabic
        // words' letters in the order they are drawn): each number by its own words, the place apart.
        assertEquals(" كم إلى الكعبة".reversed() + "1,633  ·  Dubai", seenRightToLeft(placeAndDistanceLine("Dubai", "1,633 كم إلى الكعبة")))
        assertEquals(" هـ".reversed() + "1448" + " رجب ".reversed() + "6  ·  Dubai", seenRightToLeft(CountdownFit.joined(listOf("Dubai", "6 رجب 1448 هـ"), "  ·  ", rtl = true)))

        // 3. The prayers' next times: today's still to come, tomorrow's once passed.
        val now = Instant.parse("2026-12-15T17:23:00Z")              // 9:23 PM in Dubai
        val today = mapOf(Prayer.FAJR to Instant.parse("2026-12-15T01:34:00Z"), Prayer.ISHA to Instant.parse("2026-12-15T14:54:00Z"),
            Prayer.MAGHRIB to Instant.parse("2026-12-15T13:35:00Z"))
        val tomorrow = mapOf(Prayer.FAJR to Instant.parse("2026-12-16T01:34:00Z"), Prayer.ISHA to Instant.parse("2026-12-16T14:54:00Z"),
            Prayer.MAGHRIB to Instant.parse("2026-12-16T13:36:00Z"))
        val next = upcomingTimes(today, tomorrow, now)
        assertEquals(tomorrow[Prayer.FAJR], next[Prayer.FAJR])
        assertEquals(tomorrow[Prayer.ISHA], next[Prayer.ISHA])
        val morning = Instant.parse("2026-12-15T05:00:00Z")          // 9 AM
        assertEquals(today[Prayer.ISHA], upcomingTimes(today, tomorrow, morning)[Prayer.ISHA])
        assertEquals(tomorrow[Prayer.FAJR], upcomingTimes(today, tomorrow, morning)[Prayer.FAJR])

        // 4. The panel's movement is seen.
        assertTrue(panelMoved(Float.NaN, 0f))
        assertTrue(panelMoved(0.2f, 0.25f))
        assertFalse(panelMoved(1f, 1f))

        // 5. A temperature's degree sign on the right of Arabic-Indic digits even in a line laid out right to left
        //    whatever it holds (Compose's text on an Arabic page): java.text.Bidi with the paragraph forced right to left.
        val arabic = com.noor.app.util.Formatter(true, com.noor.app.data.Numerals.ARABIC_INDIC, com.noor.app.data.TimeFormat.H12)
        val t = com.noor.app.ui.weather.WxUnits(arabic, false).temp(22f)
        assertEquals("٢٢°", seenRightToLeft(t))
        // The day's high and low: each arrow by its own figure ("↑٢٥° / ↓١٨°" read right to left), not "↑١٨°" (seen).
        val units = com.noor.app.ui.weather.WxUnits(arabic, false)
        assertEquals("١٨°↓ / ٢٥°↑", seenRightToLeft(com.noor.app.util.bidiJoined(listOf("↑" + units.temp(25f), "↓" + units.temp(18f)), " / ", rtl = true)))
        assertEquals("22°", com.noor.app.ui.weather.WxUnits(com.noor.app.util.Formatter(false, com.noor.app.data.Numerals.WESTERN, com.noor.app.data.TimeFormat.H12), false).temp(22f))
    }

    /** [s] as it is seen, left to right, in a paragraph laid out right to left; the invisible marks dropped. */
    private fun seenRightToLeft(s: String): String {
        val bidi = java.text.Bidi(s, java.text.Bidi.DIRECTION_RIGHT_TO_LEFT)
        val runs = (0 until bidi.runCount).map { Triple(bidi.getRunStart(it), bidi.getRunLimit(it), bidi.getRunLevel(it)) }
        val levels = runs.map { it.third.toByte() }.toByteArray()
        val order = arrayOfNulls<Any>(runs.size).also { o -> runs.indices.forEach { o[it] = it } }
        java.text.Bidi.reorderVisually(levels, 0, order, 0, runs.size)
        return order.joinToString("") { i -> val (a, b, l) = runs[i as Int]; s.substring(a, b).let { if (l % 2 == 1) it.reversed() else it } }
            .filter { it !in "\u200E\u200F\u2066\u2067\u2068\u2069" }
    }
}
