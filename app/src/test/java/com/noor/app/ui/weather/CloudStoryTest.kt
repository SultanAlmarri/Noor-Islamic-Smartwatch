package com.noor.app.ui.weather

import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.app.weather.WxFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (Round 13 critique) The Clouds page's sentence tells today from this hour on: in the evening it said "Clear skies
 * until 3 AM, then some cloud", a morning already gone. Another day is told whole.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CloudStoryTest {
    @Test fun todayIsToldFromNowOn() {
        val x = WxFixture()
        val res = RuntimeEnvironment.getApplication().resources
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        val evening = x.reading(x.today(20))
        assertEquals(listOf("Clear skies for the rest of the day."), cloudStory(x.day, evening, units, res))
        assertEquals(listOf("Clear skies all day."), cloudStory(x.day.plusDays(1), evening, units, res))
        // Under three hours of the day left: nothing worth a sentence.
        assertTrue(cloudStory(x.day, x.reading(x.today(22, 30)), units, res).isEmpty())
        // In the day's first hour, the whole day is still ahead.
        assertEquals(listOf("Clear skies all day."), cloudStory(x.day, x.reading(x.today(0, 20)), units, res))
    }
}
