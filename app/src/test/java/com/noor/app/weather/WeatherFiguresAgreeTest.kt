package com.noor.app.weather

import com.noor.app.ui.weather.SkyKind
import com.noor.app.ui.weather.dayRain
import com.noor.app.ui.weather.signedTenth
import com.noor.app.ui.weather.uvBand
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** (Night hunt, 25 December 2026) The same thing said the same way wherever the weather says it. Plain JUnit. */
class WeatherFiguresAgreeTest {
    /**
     * A day's rain is Open-Meteo's own total (its values at 00:00 to 23:00), the figure in the list of days. The Rain page
     * added up only 01:00 to 23:00: in Bergen on 29 December 2026 it would have said 21.1 mm over a list saying 22.6.
     */
    @Test fun theRainPagesTotalIsTheDaysOwn() {
        val x = WxFixture()
        x.set(x.rain, x.tomorrow(0), 1, 1.5f); x.set(x.rain, x.tomorrow(6), 3, 2f)
        x.dayRain[2] = 7.5f
        val day = x.day.plusDays(1)
        val hours = (0..23).map { x.tomorrow(it).epochSecond }
        assertEquals(7.5f, dayRain(x.reading(x.today(10)), day, hours), 1e-4f)
        // A day the forecast gives no total for: what its hours add up to.
        x.dayRain[2] = Float.NaN
        assertEquals(6f, dayRain(x.reading(x.today(10)), day, hours), 1e-4f)
    }

    /** "-0.0 hPa" in the pressure's tile: a change that rounds to nothing has no sign. */
    @Test fun aChangeOfNothingHasNoSign() {
        assertEquals("0.0", signedTenth(-0.04f)); assertEquals("0.0", signedTenth(0.04f)); assertEquals("0.0", signedTenth(0f))
        assertEquals("-0.1", signedTenth(-0.06f)); assertEquals("+1.2", signedTenth(1.2f)); assertEquals("-3.4", signedTenth(-3.4f))
    }

    /** The UV's word is that of the number shown (the index is a whole number): 5.6 is shown as 6, which is "High", not "Moderate". */
    @Test fun theUvsWordIsItsNumbers() {
        for (tenths in 0..150) { val uv = tenths / 10f; assertEquals("UV $uv", uvBand(Math.round(uv).toFloat()), uvBand(uv)) }
        assertEquals(2, uvBand(5.6f)); assertEquals(1, uvBand(2.6f)); assertEquals(0, uvBand(2.4f)); assertEquals(0, uvBand(Float.NaN))
    }

    /**
     * A day has one sign: the list of days showed a Sun (its daytime hours are clear) and the day's own page "Cloudy"
     * (its worst hour, at night). Mecca on 26 December 2026: the day's code 3, every hour from 9 AM to 3 PM code 0.
     */
    @Test fun theDaysPageShowsTheSignOfTheList() {
        val x = WxFixture()
        x.dayCode[2] = 3                                 // tomorrow: "overcast" at its worst
        x.set(x.cloud, x.tomorrow(1), 3, 100f)
        val r = x.reading(x.today(10))
        val listed = r.days().associate { it.date to it.dayKind }
        assertEquals(SkyKind.CLEAR, listed[x.day.plusDays(1)])
        for (j in 0 until r.fc.daily.size) listed[r.fc.daily.date[j]]?.let { assertEquals("day $j", it, r.daySign(j)) }
        // A day of rain is a day of rain on both.
        x.dayCode[2] = 63
        assertEquals(SkyKind.RAIN, x.reading(x.today(10)).let { q -> q.daySign(2) })
        assertTrue(x.reading(x.today(10)).days().any { it.dayKind == SkyKind.RAIN })
    }
}
