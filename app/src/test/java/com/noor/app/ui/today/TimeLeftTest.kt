package com.noor.app.ui.today

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/** (25 December 2026) The next prayer's row counts down to "in 1 min" and then says "Now", never "in 0 min" on the way. */
class TimeLeftTest {
    @Test fun neverNoMinutesLeft() {
        val at = Instant.parse("2026-12-25T11:18:00Z"); val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        for (ms in listOf(59_999L, 30_000L, 1_000L, 999L, 400L, 1L, 0L, -300L))
            assertEquals("$ms ms before the prayer", 0L to 1L, f.hoursMinutes(timeLeft(at.minusMillis(ms), at)))
        assertEquals(0L to 2L, f.hoursMinutes(timeLeft(at.minusSeconds(61), at)))
        assertEquals(2L to 22L, f.hoursMinutes(timeLeft(at.minusSeconds(2 * 3600 + 22 * 60), at)))
    }
}
