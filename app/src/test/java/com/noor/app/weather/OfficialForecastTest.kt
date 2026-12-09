package com.noor.app.weather

import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * (0.36, official forecast) The UAE National Center of Meteorology's forecast for Dubai as WMO WWIS published it on
 * 9 December 2026, in English and Arabic, read exactly as given; and which WWIS city stands for a place.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class OfficialForecastTest {
    private fun text(name: String) = javaClass.getResource("/weather/warnings/$name")!!.readText()

    @Test fun readsWwisAndPicksTheCity() {
        val dubai = OfficialForecasts.CITIES.first { it.id == 1190 }
        val today = LocalDate.of(2026, 12, 9)
        val en = OfficialForecast.parse(text("wwis_1190_en.json"), dubai, 12.0, arabic = false, today = today)!!
        assertEquals("Dubai", en.cityName)
        assertEquals("The National Center of Meteorology", en.org)
        assertEquals(LocalDateTime.of(2026, 12, 8, 12, 0), en.issued)
        assertEquals(5, en.days.size)
        val d0 = en.days[0]
        assertEquals(today, d0.date); assertEquals("Partly Cloudy", d0.weather)
        assertEquals("23", d0.minC); assertEquals("30", d0.maxC); assertEquals("73", d0.minF); assertEquals("86", d0.maxF)
        assertEquals("Rain", en.days[1].weather)
        assertEquals("https://worldweather.wmo.int/en/city.html?cityId=1190", en.page)
        // (The days already past are left out; none left, nothing shown.)
        assertEquals(3, OfficialForecast.parse(text("wwis_1190_en.json"), dubai, 0.0, false, today.plusDays(2))!!.days.size)
        assertNull(OfficialForecast.parse(text("wwis_1190_en.json"), dubai, 0.0, false, today.plusDays(5)))

        val ar = OfficialForecast.parse(text("wwis_1190_ar.json"), dubai, 12.0, arabic = true, today = today)!!
        assertEquals("دبي", ar.cityName)
        assertEquals("المركز الوطني للأرصاد الجوية", ar.org)
        assertEquals("غائم جزئيا", ar.days[0].weather)
        assertEquals("مطر", ar.days[1].weather)
        assertEquals("https://worldweather.wmo.int/ar/city.html?cityId=1190", ar.page)

        // Which city: the nearest within 50 km, in the place's own country.
        val (c1, km1) = OfficialForecasts.nearest(GeoPoint(25.0805, 55.1403), "AE")!!   // Dubai Marina
        assertEquals(1190, c1.id); assertTrue(km1 in 20.0..30.0)
        assertEquals(700, OfficialForecasts.nearest(GeoPoint(21.4225, 39.8262), "SA")!!.first.id)   // Makkah
        assertNull(OfficialForecasts.nearest(GeoPoint(24.2075, 55.7447), "AE"))                     // Al Ain: no city within 50 km
        assertNull(OfficialForecasts.nearest(GeoPoint(25.2854, 51.5310), "SA"))                     // Doha, but said to be in Saudi Arabia
        assertEquals(221, OfficialForecasts.nearest(GeoPoint(25.2854, 51.5310), "QA")!!.first.id)
        assertNull(OfficialForecasts.nearest(GeoPoint(51.5, -0.12), "GB"))
    }
}
