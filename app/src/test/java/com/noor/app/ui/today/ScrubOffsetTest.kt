package com.noor.app.ui.today

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant
import java.time.ZoneId

/**
 * (0.33, the bug hunt) While the Sun is dragged, the line under the time says how far it is from now ("5 min ago",
 * "Now", "in 1 h 5 min"): minute to minute, as the clocks show both. Until 0.32 it was worked out from the clock to the
 * second and rounded up, as the next prayer's "in 2 h 5 min" is (right for a time to come): at 10:00:20, 9:59 read "2 min
 * ago" and 9:55 "6 min ago", and 10:01 read "Now".
 */
class ScrubOffsetTest {
    private val zone = ZoneId.of("Asia/Dubai")
    private fun t(hhmmss: String) = java.time.LocalDate.of(2026, 11, 30).atTime(java.time.LocalTime.parse(hhmmss)).atZone(zone).toInstant()

    /** What the line says: "now", or minutes ago (negative) or to come, as ScrubReadout writes it. */
    private fun said(now: Instant, at: Instant): String {
        val d = scrubOffset(now, at)
        val f = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
        if (kotlin.math.abs(d.toMinutes()) < 1) return "now"
        val (h, m) = f.hoursMinutes(if (d.isNegative) d.negated() else d)
        val text = if (h > 0) "${h}h${m}m" else "${m}m"
        return if (d.isNegative) "$text ago" else "in $text"
    }

    @Test fun minuteToMinute() {
        for (sec in listOf("00", "01", "20", "59")) {
            val now = t("10:00:$sec")
            assertEquals("at 10:00:$sec", "1m ago", said(now, t("09:59:00")))
            assertEquals("at 10:00:$sec", "5m ago", said(now, t("09:55:00")))
            assertEquals("at 10:00:$sec", "now", said(now, t("10:00:00")))
            assertEquals("at 10:00:$sec", "in 1m", said(now, t("10:01:00")))
            assertEquals("at 10:00:$sec", "in 5m", said(now, t("10:05:00")))
            assertEquals("at 10:00:$sec", "in 1h5m", said(now, t("11:05:00")))
            assertEquals("at 10:00:$sec", "2h0m ago", said(now, t("08:00:00")))
        }
        // Across midnight and the hour, the same.
        assertEquals("1m ago", said(t("00:00:30"), t("00:00:00").minusSeconds(60)))
        assertEquals("in 1m", said(t("23:59:45"), t("23:59:00").plusSeconds(60)))
    }
}
