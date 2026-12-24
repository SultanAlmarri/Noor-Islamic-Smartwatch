package com.noor.app.weather

import com.noor.app.ui.weather.WeatherReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.36, weather alerts) What Minhad's own weather alerts find in a forecast: the page's rain and dust word for word,
 * and the thresholds of thunder, fog, heat and wind (docs/WXALERTS_036_NOTES.md). Plain JUnit: no Android.
 */
class WeatherAlertsTest {
    private fun find(x: WxFixture, now: java.time.Instant) = WeatherAlerts.find(x.reading(now))
    private fun kinds(l: List<WxAlert>) = l.map { it.kind }

    @Test fun aCalmForecastHasNoAlerts() {
        val x = WxFixture()
        assertTrue(find(x, x.today(9, 10)).isEmpty())
    }

    @Test fun rainIsThePagesOwnNote() {
        val x = WxFixture()
        x.set(x.rainChance, x.today(15), 3, 70f)
        val now = x.today(9, 10)
        val r = x.reading(now)
        val page = r.insights().filterIsInstance<WeatherReading.Insight.Rain>().single()
        val a = WeatherAlerts.find(r).single()
        assertEquals(AlertKind.RAIN, a.kind)
        // The page says "70% chance from 3 PM": so does the alert.
        assertEquals(page.from, a.from); assertEquals(page.chance.toFloat(), a.value)
        // (25 December 2026) The chances written at 15:00 to 17:00 are those of the hours from 14:00 to 17:00: Open-Meteo's
        // documentation, hourly table, "Valid time": "Preceding hour". It was read as 15:00 to 18:00.
        assertEquals(x.today(14), a.from); assertEquals(70f, a.value)
        assertEquals(x.today(17), a.until)
        assertFalse(a.ongoing); assertTrue(a.interrupts)
    }

    @Test fun rainUnder40PercentOrMoreThanADayAheadIsNot() {
        val x = WxFixture()
        x.set(x.rainChance, x.today(15), 3, 30f)
        assertTrue(find(x, x.today(9, 10)).isEmpty())
        val y = WxFixture()
        y.set(y.rainChance, y.tomorrow(16), 2, 80f)     // 31 hours ahead
        assertTrue(find(y, y.today(9, 10)).isEmpty())
        // The page's own threshold: exactly 40% counts.
        val z = WxFixture()
        z.set(z.rainChance, z.today(15), 1, 40f)
        assertEquals(listOf(AlertKind.RAIN), kinds(find(z, z.today(9, 10))))
    }

    @Test fun thunderFromTheWeatherCodeAndRainFoldsIntoIt() {
        val x = WxFixture()
        x.set(x.rainChance, x.today(15), 4, 60f)
        x.set(x.code, x.today(16), 2, 95)
        val all = find(x, x.today(9, 10))
        assertEquals(listOf(AlertKind.THUNDER, AlertKind.RAIN), kinds(all))
        val t = all.first()
        // (The thunder written at 16:00 and 17:00 is that of 15:00 to 17:00, as above.)
        assertEquals(x.today(15), t.from); assertEquals(x.today(17), t.until); assertEquals(60f, t.value)
        // One notification for the storm, which gives the chance of rain ...
        assertEquals(listOf(AlertKind.THUNDER), kinds(WeatherAlerts.toNotify(all, AlertKind.entries.toSet())))
        // ... unless thunder's alerts are off: then rain's.
        assertEquals(listOf(AlertKind.RAIN), kinds(WeatherAlerts.toNotify(all, AlertKind.entries.toSet() - AlertKind.THUNDER)))
        // Rain far from the storm is its own.
        val y = WxFixture()
        y.set(y.rainChance, y.today(10), 1, 50f)
        y.set(y.code, y.today(23), 1, 99)
        assertEquals(listOf(AlertKind.THUNDER, AlertKind.RAIN), kinds(WeatherAlerts.toNotify(find(y, y.today(9, 10)), AlertKind.entries.toSet())))
        // Codes 95, 96 and 99 only: heavy showers (82) are rain, not thunder.
        val z = WxFixture()
        z.set(z.code, z.today(16), 2, 82)
        assertTrue(find(z, z.today(9, 10)).none { it.kind == AlertKind.THUNDER })
    }

    @Test fun dustIsThePagesNoteAndInterruptsOnlyWhenHeavyOrBlinding() {
        val x = WxFixture()
        x.set(x.dust, x.today(13), 3, 120f)
        val now = x.today(9, 10)
        val r = x.reading(now)
        val page = r.insights().filterIsInstance<WeatherReading.Insight.Dust>().single()
        val a = WeatherAlerts.find(r).single()
        assertEquals(AlertKind.DUST, a.kind)
        assertEquals(page.from, a.from); assertEquals(page.until, a.until)
        assertEquals(120f, a.value)
        // shown on the page, but not worth a notification
        assertFalse(a.interrupts)
        assertTrue(WeatherAlerts.toNotify(listOf(a), AlertKind.entries.toSet()).isEmpty())
        // heavy (200 µg/m³ and more): it interrupts
        val y = WxFixture(); y.set(y.dust, y.today(13), 3, 250f)
        assertTrue(find(y, now).single().interrupts)
        // light dust that brings visibility under 2 km: it interrupts
        val z = WxFixture(); z.set(z.dust, z.today(13), 3, 90f); z.set(z.visibility, z.today(14), 1, 1500f)
        val d = find(z, now).single { it.kind == AlertKind.DUST }
        assertTrue(d.interrupts); assertEquals(1500f, d.visibility)
        // dust already in the air: under way
        val w = WxFixture(); w.set(w.dust, w.today(8), 4, 250f)
        assertTrue(find(w, now).single().ongoing)
    }

    @Test fun fogAtDawnAroundFajr() {
        val x = WxFixture()
        x.set(x.visibility, x.tomorrow(4), 4, 600f)          // 04:00 to 08:00, Fajr 05:31
        val a = find(x, x.today(20, 30)).single()
        assertEquals(AlertKind.FOG, a.kind)
        assertEquals(x.tomorrow(4), a.from); assertEquals(x.tomorrow(8), a.until)
        assertEquals(600f, a.value); assertTrue(a.nearFajr); assertFalse(a.ongoing)
        // the weather code's fog alone (no visibility given): fog, its visibility unknown
        val y = WxFixture(); y.set(y.code, y.tomorrow(5), 2, 45)
        val b = find(y, y.today(20, 30)).single()
        assertEquals(AlertKind.FOG, b.kind); assertTrue(b.value.isNaN())
        // 1 km is not fog (WMO: under 1 km)
        val z = WxFixture(); z.set(z.visibility, z.tomorrow(4), 3, 1000f)
        assertTrue(find(z, z.today(20, 30)).isEmpty())
    }

    @Test fun lowVisibilityIsNotFogInDustRainOrTheAfternoon() {
        // in the afternoon (more than three hours after sunrise)
        val x = WxFixture(); x.set(x.visibility, x.today(13), 2, 500f)
        assertTrue(find(x, x.today(9, 10)).none { it.kind == AlertKind.FOG })
        // in dust: that is dust
        val y = WxFixture(); y.set(y.visibility, y.tomorrow(4), 3, 500f); y.set(y.dust, y.tomorrow(4), 3, 150f)
        assertTrue(find(y, y.today(20, 30)).any { it.kind == AlertKind.DUST })
        assertTrue(find(y, y.today(20, 30)).none { it.kind == AlertKind.FOG })
        // in rain: that is rain
        val z = WxFixture(); z.set(z.visibility, z.tomorrow(4), 3, 500f); z.set(z.rain, z.tomorrow(4), 3, 1.5f)
        assertTrue(find(z, z.today(20, 30)).none { it.kind == AlertKind.FOG })
    }

    @Test fun extremeHeatFromFeelsLikeOf50() {
        val x = WxFixture(); x.set(x.feels, x.today(12), 4, 49.5f)
        assertTrue(find(x, x.today(9, 10)).isEmpty())
        val y = WxFixture(); y.set(y.feels, y.today(12), 4, 50f); y.set(y.feels, y.today(13), 1, 52.4f)
        val a = find(y, y.today(9, 10)).single()
        assertEquals(AlertKind.HEAT, a.kind)
        assertEquals(y.today(12), a.from); assertEquals(y.today(16), a.until); assertEquals(52.4f, a.value)
        // already that hot: under way
        assertTrue(find(y, y.today(13, 20)).single().ongoing)
    }

    @Test fun strongWindFromAWindOf40OrGustsOf60() {
        val x = WxFixture(); x.set(x.wind, x.today(14), 3, 38f); x.set(x.gusts, x.today(14), 3, 58f)
        assertTrue(find(x, x.today(9, 10)).isEmpty())
        val y = WxFixture(); y.set(y.gusts, y.today(14), 2, 64f)
        val a = find(y, y.today(9, 10)).single()
        assertEquals(AlertKind.WIND, a.kind); assertEquals(64f, a.value); assertEquals(y.today(13), a.from)   // (gusts too: the hour before 14:00)
        val z = WxFixture(); z.set(z.wind, z.today(14), 2, 41f); z.set(z.gusts, z.today(14), 2, 52f)
        assertEquals(52f, find(z, z.today(9, 10)).single().value)
    }

    @Test fun onlyTheChosenKinds() {
        val x = WxFixture()
        x.set(x.rainChance, x.today(15), 2, 70f); x.set(x.gusts, x.today(14), 2, 70f)
        val all = find(x, x.today(9, 10))
        assertEquals(listOf(AlertKind.RAIN, AlertKind.WIND), kinds(all))
        assertEquals(listOf(AlertKind.WIND), kinds(WeatherAlerts.toNotify(all, setOf(AlertKind.WIND, AlertKind.HEAT))))
        assertTrue(WeatherAlerts.toNotify(all, emptySet()).isEmpty())
    }

    @Test fun theNightsQuiet() {
        val x = WxFixture()
        assertTrue(WeatherAlerts.quiet(x.today(22), x.zone)); assertTrue(WeatherAlerts.quiet(x.today(5, 59), x.zone))
        assertFalse(WeatherAlerts.quiet(x.today(6), x.zone)); assertFalse(WeatherAlerts.quiet(x.today(21, 59), x.zone))
        val far = WxAlert(AlertKind.RAIN, x.tomorrow(9), x.tomorrow(11), false, 70f)
        val close = WxAlert(AlertKind.RAIN, x.tomorrow(0), x.tomorrow(2), false, 70f)
        assertFalse(WeatherAlerts.imminent(far, x.today(23)))
        assertTrue(WeatherAlerts.imminent(close, x.today(23)))
        assertNull(WeatherAlerts.Record.decode(AlertKind.RAIN, "nonsense"))
    }
}
