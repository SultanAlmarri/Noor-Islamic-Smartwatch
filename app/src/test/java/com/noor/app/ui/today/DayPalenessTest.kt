package com.noor.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (25 December 2026) The header's letters get their second shade by day only, and it comes and goes gently with the Sun. */
class DayPalenessTest {
    @Test fun byDayOnlyAndGently() {
        for (el in listOf(-90.0, -20.0, -6.0, -2.0)) assertEquals("the Sun at $el", 0f, dayPaleness(el), 0f)
        for (el in listOf(10.0, 40.0, 90.0)) assertEquals("the Sun at $el", 1f, dayPaleness(el), 0f)
        var before = 0f; var el = -3.0
        while (el < 12) {                                             // a quarter of a degree: about a minute
            el += 0.25
            val now = dayPaleness(el)
            assertTrue("the Sun at $el: $before to $now", now >= before && now - before <= 0.0501f)
            before = now
        }
    }
}
