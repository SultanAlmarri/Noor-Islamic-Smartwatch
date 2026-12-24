package com.noor.prayer

import com.noor.prayer.authority.Timetable
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals

/**
 * (Night hunt, 25 December 2026) A published table cut off anywhere (the app ended while the new year's table was being
 * written, a download that broke) never gives a time that was not published. Cut one character before its end the last
 * line read "...,19:10,20:2", and the day's Isha was taken as 20:02.
 */
class TimetableHalfWrittenTest {
    private val text = "2026-12-29,05:43,07:06,13:08,16:32,19:09,20:24\n2026-12-30,05:43,07:07,13:09,16:33,19:10,20:24\n2026-12-31,05:44,07:07,13:10,16:34,19:10,20:25"

    @Test fun aTableCutOffAnywhereHoldsOnlyPublishedTimes() {
        val whole = Timetable.parse("x", text)
        assertEquals(3, whole.size)
        for (end in 0..text.length) {
            val cut = Timetable.parse("x", text.substring(0, end))
            var d = whole.first!!
            while (!d.isAfter(whole.last!!)) {
                cut.minutes(d)?.let { assertContentEquals(whole.minutes(d), it, "cut at $end, $d") }
                d = d.plusDays(1)
            }
        }
    }

    /** A phone set to Arabic as in Egypt wrote the table with Arabic digits (to its file, and to the watch): still read. */
    @Test fun aTableWrittenWithArabicDigitsIsReadTheSame() {
        val usual = java.util.Locale.getDefault()
        try {
            val whole = Timetable.parse("x", text)
            java.util.Locale.setDefault(java.util.Locale.forLanguageTag("ar-EG"))
            assertEquals(text, whole.encode(), "written in plain digits")
            val old = text.lines().joinToString("\n") { l -> l.take(11) + l.drop(11).map { c -> if (c in '0'..'9') '٠' + (c - '0') else c }.joinToString("") }
            assertEquals("2026-12-29,٠٥:٤٣", old.take(16))
            assertEquals(text, Timetable.parse("x", old).encode())
        } finally { java.util.Locale.setDefault(usual) }
    }
}
