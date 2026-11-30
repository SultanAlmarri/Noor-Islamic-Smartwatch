package com.noor.app.ui.moon

import com.noor.app.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33 bug hunt; 0.32's "found, not fixed") Find the Moon said "Rises tomorrow" of any rise after today: a rise two
 * days away (just before midnight, a few minutes a month; or far north) read as tomorrow's. The day is now counted at
 * the place, and from the second day on the rise and the set are given their weekday, in English and in Arabic.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MoonRiseDayTest {
    @Test fun aRiseTwoDaysAwayIsNotTomorrow() {
        val dubai = ZoneId.of("Asia/Dubai")
        val now = ZonedDateTime.of(2026, 12, 3, 23, 58, 0, 0, dubai).toInstant()
        fun at(d: Int, h: Int, m: Int) = ZonedDateTime.of(2026, 12, d, h, m, 0, 0, dubai).toInstant()
        assertEquals(0L, daysAhead(at(3, 23, 59), now, dubai))
        assertEquals(1L, daysAhead(at(4, 0, 1), now, dubai))
        assertEquals(1L, daysAhead(at(4, 23, 59), now, dubai))
        assertEquals(2L, daysAhead(at(5, 0, 40), now, dubai))
        // The day is the place's: in London the same moments are the 3rd at 19:58 and the 4th at 20:40.
        assertEquals(1L, daysAhead(at(5, 0, 40), now, ZoneId.of("Europe/London")))

        val app = RuntimeEnvironment.getApplication()
        val en = app.getString(R.string.moon_find_rises_on, "Saturday", "12:40 AM", "east", "88°")
        assertEquals("Rises on Saturday at 12:40 AM in the east (88°)", en)
        assertEquals("Sets on Saturday at 1:15 PM", app.getString(R.string.moon_find_sets_on, "Saturday", "1:15 PM"))
        val arContext = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale("ar")) })
        val ar = arContext.getString(R.string.moon_find_rises_on, "السبت", "١٢:٤٠ ص", "شرقًا", "٨٨°")
        assertTrue(ar, ar.startsWith("يطلع يوم السبت الساعة") && !ar.contains("غداً"))
        assertTrue(arContext.getString(R.string.moon_find_sets_on, "السبت", "١:١٥ م").startsWith("يغيب يوم السبت"))
    }
}
