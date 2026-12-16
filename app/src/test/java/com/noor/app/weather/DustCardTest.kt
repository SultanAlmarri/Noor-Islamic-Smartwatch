package com.noor.app.weather

import com.noor.app.ui.weather.SkyKind
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.ui.weather.dayTime
import com.noor.app.ui.weather.dustHours
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * (Polish hunt, 15 December 2026, the emulator in Arabic at 10:39 PM) The weather's dust card said "١ س" (1 h) and
 * "في الأجواء ١٢:٠٠ م – ١:٠٠ م": dust starting at noon tomorrow, the last hour the page looks ahead, was cut off
 * there (an hour), and nothing said the noon was tomorrow's. Plain JUnit.
 */
class DustCardTest {
    @Test fun dustFoundAtTheEdgeOfTheLookAheadKeepsItsWholeLength() {
        val x = WxFixture()
        x.set(x.dust, x.tomorrow(12), 4, 120f)            // noon to 4 PM tomorrow
        val now = x.today(22, 39)
        val d = x.reading(now).insights().filterIsInstance<WeatherReading.Insight.Dust>().single()
        assertEquals(x.tomorrow(12), d.from)
        assertEquals(x.tomorrow(16), d.until)                // not 1 PM, where the look-ahead ends
        assertEquals(4, dustHours(now, d))
        // Dust that starts after the 14-hour look-ahead is still not shown.
        val y = WxFixture(); y.set(y.dust, y.tomorrow(14), 3, 120f)
        assertEquals(emptyList<Any>(), y.reading(now).insights().filterIsInstance<WeatherReading.Insight.Dust>())
    }

    @Test fun aTimeOnTheNextDaySaysTomorrow() {
        val x = WxFixture()
        val now = x.today(22, 39)
        val tomorrow = { s: String -> "$s tomorrow" }
        assertEquals("12:00 PM tomorrow", dayTime("12:00 PM", x.tomorrow(12), now, x.zone, tomorrow))
        assertEquals("11:00 PM", dayTime("11:00 PM", x.today(23), now, x.zone, tomorrow))
        // The end of a window on the same day as its start: no second "tomorrow".
        assertEquals("1:00 PM", dayTime("1:00 PM", x.tomorrow(13), x.tomorrow(12), x.zone, tomorrow))
        // A window across midnight: its end is tomorrow's.
        assertEquals("2:00 AM tomorrow", dayTime("2:00 AM", x.tomorrow(2), x.today(23), x.zone, tomorrow))
    }

    /** The page's line said "Dusty tonight" for hours partly cloudy then clear, with no dust in the forecast. */
    @Test fun noDustInTheHoursIsNeverDusty() {
        val k = WeatherReading.Companion
        val partlyThenClear = List(2) { SkyKind.PARTLY } + List(5) { SkyKind.CLEAR }
        assertEquals(SkyKind.CLEAR, k.rule(partlyThenClear))
        assertEquals(SkyKind.PARTLY, k.rule(List(3) { SkyKind.PARTLY } + List(3) { SkyKind.CLEAR }))
        // Dust where it is: half the dry hours or more.
        assertEquals(SkyKind.HAZE, k.rule(List(4) { SkyKind.HAZE } + List(3) { SkyKind.CLEAR }))
        assertEquals(SkyKind.CLEAR, k.rule(List(1) { SkyKind.HAZE } + List(6) { SkyKind.CLEAR }))
        // Rain still wins from a quarter of the hours.
        assertEquals(SkyKind.RAIN, k.rule(List(2) { SkyKind.RAIN } + List(6) { SkyKind.HAZE }))
    }
}
