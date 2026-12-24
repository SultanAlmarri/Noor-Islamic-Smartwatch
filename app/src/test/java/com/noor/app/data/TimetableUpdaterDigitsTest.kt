package com.noor.app.data

import java.util.Locale
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test

/** (Night hunt, 25 December 2026) The feed's times are kept in plain digits whatever the phone's language (Arabic as in Egypt has its own). */
class TimetableUpdaterDigitsTest {
    private val usual = Locale.getDefault()
    @After fun back() = Locale.setDefault(usual)

    @Test fun plainDigitsOnAnArabicPhone() {
        Locale.setDefault(Locale.forLanguageTag("ar-EG"))
        assertEquals("05:44", TimetableUpdater.am("5:44"))
        assertEquals("16:34", TimetableUpdater.pm("04:34"))
        assertEquals("13:09", TimetableUpdater.noon("1:09"))
    }
}
