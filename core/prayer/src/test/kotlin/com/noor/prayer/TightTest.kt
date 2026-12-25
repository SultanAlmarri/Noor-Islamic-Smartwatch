package com.noor.prayer

import com.noor.prayer.text.Tight
import kotlin.test.Test
import kotlin.test.assertEquals

class TightTest {
    /** (26 December 2026) Only what Android spaces may be drawn closer: one Arabic digit in a text is enough to leave it as it is. */
    @Test fun onlyWhatAndroidSpaces() {
        for (t in listOf("5:39", "5:39 AM", "−1:10:34", "+04:12", "Maghrib", "İmsak", "Öğle", "Магриб", "25°", "–", "", "\u200E-3\u200E°", "\u2066258°\u2069", "5:39\u00A0PM"))
            assertEquals(true, Tight.may(t), t)
        for (t in listOf("٥:٣٩", "5:39 ص", "٢٥٨°", "المغرب", "مغرب", "منهاد", "মাগরিব", "१५", "۵:۳۹", "\uFE8E", "10 دقائق"))
            assertEquals(false, Tight.may(t), t)
        assertEquals(-0.02f, Tight.of("15", -0.02f)); assertEquals(0f, Tight.of("١٥", -0.02f))
    }
}
