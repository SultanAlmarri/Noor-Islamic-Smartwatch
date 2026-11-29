package com.noor.wear

import com.google.android.gms.location.Priority
import com.noor.wear.data.WatchLocation
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/** 0.32, the watch's bug hunt (docs/BUGS_032_WATCH.md): the words and figures, on the JVM. */
class Bugs032TextTest {
    private val zone = ZoneId.of("Asia/Dubai")
    private val asr = ZonedDateTime.of(2026, 11, 4, 15, 14, 0, 0, zone).toInstant()

    /** The calendar's ranges say their year when it is not this year, as its single days do. */
    @Test fun aRangeNextYearSaysItsYear() {
        val today = LocalDate.of(2026, 11, 29)
        val en = WearText(TestConfigs.dubai("en"))
        assertEquals("17–19 May 2027", en.dateRange(LocalDate.of(2027, 5, 17), LocalDate.of(2027, 5, 19), today))
        assertEquals("Sat 15 May 2027", en.date(LocalDate.of(2027, 5, 15), today))
        // This year's, as before.
        assertEquals("22–24 Dec", en.dateRange(LocalDate.of(2026, 12, 22), LocalDate.of(2026, 12, 24), today))
        assertEquals("30 Nov – 2 Dec", en.dateRange(LocalDate.of(2026, 11, 30), LocalDate.of(2026, 12, 2), today))
        // Across the new year: the year of its end.
        assertEquals("30 Dec – 1 Jan 2027", en.dateRange(LocalDate.of(2026, 12, 30), LocalDate.of(2027, 1, 1), today))
        val ar = WearText(TestConfigs.dubai("ar", arabicDigits = true))
        val r = ar.dateRange(LocalDate.of(2027, 5, 17), LocalDate.of(2027, 5, 19), today)
        assertTrue(r, r.endsWith("٢٠٢٧") && r.none { it in '0'..'9' })
    }

    /** A bearing is whole degrees round the circle: 359.6° is 0°, never "360°". */
    @Test fun degreesRoundTheCircle() {
        val t = WearText(TestConfigs.dubai("en"))
        assertEquals("⁦" + "0°⁩", t.degrees(359.6))
        assertEquals("⁦" + "359°⁩", t.degrees(359.4))
        assertEquals("⁦" + "258°⁩", t.degrees(258.3))
        assertEquals(0L, wholeDegrees(359.5))
        assertEquals(180L, wholeDegrees(179.6))
    }

    /** On a watch whose own language writes other figures (Bengali, Marathi), the digits chosen for Minhad still win. */
    @Test fun digitsWhateverTheWatchsScript() {
        val saved = Locale.getDefault()
        try {
            for (tag in listOf("bn-BD", "mr-IN", "ar-EG", "fa-IR", "my-MM")) {
                Locale.setDefault(Locale.forLanguageTag(tag))
                val en = WearText(TestConfigs.dubai("en"))
                assertEquals(tag, "3:14 PM", en.time(asr, zone))
                assertEquals(tag, "1:02:03", en.countdown(java.time.Duration.ofSeconds(3723)))
                assertEquals(tag, "⁦" + "258°⁩", en.degrees(258.3))
                val ar = WearText(TestConfigs.dubai("ar", arabicDigits = true))
                assertEquals(tag, "٣:١٤ م", ar.time(asr, zone))
                // Whatever produced them.
                assertEquals(tag, "12", en.digits("%d".format(12)))
            }
        } finally { Locale.setDefault(saved) }
    }

    /** A spoken description uses the language's own comma. */
    @Test fun theCommaOfTheLanguage() {
        assertEquals(", ", WearText(TestConfigs.dubai("en")).comma)
        assertEquals("، ", WearText(TestConfigs.dubai("ar")).comma)
    }

    /** "Use my location" asks the watch's own GPS when the balanced request (a recent fix, the phone's) finds nothing. */
    @Test fun locatingFallsBackToTheWatchsGps() {
        val withGps = WatchLocation.attempts(hasGps = true)
        assertEquals(Priority.PRIORITY_BALANCED_POWER_ACCURACY, withGps.first().first)
        assertEquals(Priority.PRIORITY_HIGH_ACCURACY, withGps.last().first)
        assertTrue("at most about a minute in all", withGps.sumOf { it.second } <= 60)
        // Without GPS there is nothing more to ask for.
        assertTrue(WatchLocation.attempts(hasGps = false).none { it.first == Priority.PRIORITY_HIGH_ACCURACY })
    }
}
