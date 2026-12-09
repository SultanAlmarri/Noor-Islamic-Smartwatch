package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.36, fog) The fog window: which night and morning is looked at, which hours make the fog, the chance, the time and
 * the least visibility; the model's stand-in where no station is near. Real MOSMIX files (MosmixParseTest's) and
 * forecasts made up for the cases.
 */
class FogOutlookTest {
    private val dubaiZone = ZoneId.of("Asia/Dubai")
    private fun utc(s: String) = Instant.parse(s)
    private fun kmz(name: String) = javaClass.getResourceAsStream("/weather/fog/$name")!!.use { Mosmix.parseKmz(it) }

    /** A station forecast hour by hour from [first] (UTC), with the fog chances given and everything else plain. */
    private fun station(first: Instant, fog: List<Float>, vis: List<Float> = fog.map { if (it >= 50f) 300f else 8000f }, thunder: List<Float> = fog.map { 0f }): Mosmix {
        val n = fog.size
        return Mosmix("41194", "DUBAI", 25.25, 55.33, first.epochSecond - 3600, LongArray(n) { first.epochSecond + it * 3600L },
            vis.toFloatArray(), fog.toFloatArray(), FloatArray(n), thunder.toFloatArray(), FloatArray(n) { 0.5f }, FloatArray(n) { 20f }, FloatArray(n) { 18f })
    }

    @Test fun theWindowIsTheComingNightAndMorning() {
        // 22:00 in Dubai: until 11:00 tomorrow.
        assertEquals(utc("2026-12-10T07:00:00Z"), FogOutlook.window(utc("2026-12-09T18:00:00Z"), dubaiZone).second)
        // 07:00: this morning still, until 11:00.
        assertEquals(utc("2026-12-10T07:00:00Z"), FogOutlook.window(utc("2026-12-10T03:00:00Z"), dubaiZone).second)
        // 08:30: the morning is nearly over (under three hours left): until 11:00 tomorrow.
        assertEquals(utc("2026-12-11T07:00:00Z"), FogOutlook.window(utc("2026-12-10T04:30:00Z"), dubaiZone).second)
        // 14:00: until 11:00 tomorrow.
        assertEquals(utc("2026-12-11T07:00:00Z"), FogOutlook.window(utc("2026-12-10T10:00:00Z"), dubaiZone).second)
    }

    @Test fun dawnFogInDubai() {
        // From 19 UTC (23:00 in Dubai), forty hours: fog builds after 3 AM, peaks at 4–5 AM, clears by 8 AM; and a
        // thicker fog the next noon, outside the window, which must not count.
        val fog = MutableList(40) { 0f }
        val at = { s: String -> ((utc(s).epochSecond - utc("2026-12-09T19:00:00Z").epochSecond) / 3600).toInt() }
        fog[at("2026-12-09T23:00:00Z")] = 15f
        fog[at("2026-12-10T00:00:00Z")] = 30f
        fog[at("2026-12-10T01:00:00Z")] = 60f
        fog[at("2026-12-10T02:00:00Z")] = 55f
        fog[at("2026-12-10T03:00:00Z")] = 25f
        fog[at("2026-12-10T04:00:00Z")] = 5f
        fog[at("2026-12-10T08:00:00Z")] = 80f   // 11 AM to noon in Dubai: after the window
        val m = station(utc("2026-12-09T19:00:00Z"), fog)
        val d = FogOutlook.dawnFog(m, null, utc("2026-12-09T18:00:00Z"), dubaiZone)
        assertNotNull(d); d!!
        assertEquals(60, d.chance)
        assertTrue(d.likely)
        assertEquals(FogOutlook.Source.MOSMIX, d.source)
        // The steps from 00 to 03 UTC reach 20 %: the hours from 23:00 UTC (3 AM in Dubai) to 03:00 UTC (7 AM).
        assertEquals(utc("2026-12-09T23:00:00Z"), d.from)
        assertEquals(utc("2026-12-10T03:00:00Z"), d.until)
        // The likeliest hour is the one ending at 01 UTC: from 4 AM in Dubai.
        assertEquals(utc("2026-12-10T00:00:00Z"), d.peakAt)
        assertEquals(300f, d.lowestVisibility, 0f)
        // A higher bar: only the two likeliest hours.
        val strict = FogOutlook.dawnFog(m, null, utc("2026-12-09T18:00:00Z"), dubaiZone, minChance = 50)!!
        assertEquals(utc("2026-12-10T00:00:00Z"), strict.from); assertEquals(utc("2026-12-10T02:00:00Z"), strict.until)
        // Too high a bar: nothing.
        assertNull(FogOutlook.dawnFog(m, null, utc("2026-12-09T18:00:00Z"), dubaiZone, minChance = 61))
        // At 9 AM the morning is nearly over: the window runs to 11 AM tomorrow, so the late-morning fog still to come
        // today is the one named (the hour from 11 AM in Dubai).
        val later = FogOutlook.dawnFog(m, null, utc("2026-12-10T05:00:00Z"), dubaiZone)!!
        assertEquals(80, later.chance); assertEquals(utc("2026-12-10T07:00:00Z"), later.peakAt)
    }

    @Test fun aFogUnderwayStartsNow() {
        val m = station(utc("2026-12-10T01:00:00Z"), listOf(70f, 70f, 40f, 10f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f, 0f))
        val now = utc("2026-12-10T00:20:00Z")
        val d = FogOutlook.dawnFog(m, null, now, dubaiZone)!!
        assertEquals(now, d.from)
        assertEquals(now, d.peakAt)
        assertEquals(utc("2026-12-10T03:00:00Z"), d.until)
    }

    @Test fun realFilesLeipzigEveningAndDubaiClear() {
        // Leipzig, 10:30 local on 9 December: a 22 % chance in the evening (the hours ending 17, 18 and 19 UTC reach 20 %).
        val leipzig = kmz("MOSMIX_L_2026120909_10469.kmz")
        val d = FogOutlook.dawnFog(leipzig, null, utc("2026-12-09T09:30:00Z"), ZoneId.of("Europe/Berlin"))!!
        assertEquals(22, d.chance)
        assertFalse(d.likely)
        assertEquals(utc("2026-12-09T16:00:00Z"), d.from)
        assertEquals(utc("2026-12-09T19:00:00Z"), d.until)
        assertEquals(utc("2026-12-09T17:00:00Z"), d.peakAt)
        assertEquals(4000f, d.lowestVisibility, 0f)
        assertNull(FogOutlook.dawnFog(leipzig, null, utc("2026-12-09T09:30:00Z"), ZoneId.of("Europe/Berlin"), minChance = 23))
        // Dubai the same day: no fog chance worth a word.
        val dubai = kmz("MOSMIX_L_2026120909_41194.kmz")
        assertNull(FogOutlook.dawnFog(dubai, null, utc("2026-12-09T09:30:00Z"), dubaiZone))
        assertEquals(10900f, FogOutlook.peakOf(dubai, dubai.visibility, utc("2026-12-09T09:00:00Z"), utc("2026-12-19T17:00:00Z")), 0f)
        val (lowAt, low) = FogOutlook.lowestVisibility(dubai, utc("2026-12-16T20:00:00Z"), utc("2026-12-17T08:00:00Z"))!!
        assertEquals(4000f, low, 0f); assertEquals(utc("2026-12-17T02:00:00Z"), lowAt)
        assertNull(FogOutlook.thunder(dubai, utc("2026-12-09T09:00:00Z"), utc("2026-12-19T17:00:00Z")))
        assertNull(FogOutlook.thunder(leipzig, utc("2026-12-09T09:00:00Z"), utc("2026-12-19T17:00:00Z")))
    }

    @Test fun thunder() {
        val m = station(utc("2026-12-10T10:00:00Z"), List(10) { 0f }, thunder = listOf(0f, 5f, 15f, 35f, 20f, 0f, 0f, 0f, 0f, 0f))
        val (at, c) = FogOutlook.thunder(m, utc("2026-12-10T09:00:00Z"), utc("2026-12-10T20:00:00Z"))!!
        assertEquals(35, c); assertEquals(utc("2026-12-10T12:00:00Z"), at)
        assertNull(FogOutlook.thunder(m, utc("2026-12-10T09:00:00Z"), utc("2026-12-10T20:00:00Z"), minChance = 36))
    }

    /** An Open-Meteo forecast of [n] hours from [first], with visibility, humidity and codes as given. */
    private fun model(first: Instant, n: Int, vis: (Int) -> Float, hum: (Int) -> Float, code: (Int) -> Int): Forecast {
        fun fa(v: (Int) -> Float) = FloatArray(n) { v(it) }
        val h = Forecast.Hourly(LongArray(n) { first.epochSecond + it * 3600L }, fa { 20f }, fa { 20f }, fa(hum), fa { 18f },
            fa { 0f }, fa { 0f }, IntArray(n) { code(it) }, fa { 0f }, fa { 0f }, fa { 0f }, fa { 0f }, fa(vis), fa { 5f }, fa { 90f }, fa { 8f }, fa { 0f }, fa { 1015f })
        val d = Forecast.Daily(arrayOf(LocalDate.of(2026, 12, 10)), intArrayOf(45), floatArrayOf(28f), floatArrayOf(18f), floatArrayOf(0f), floatArrayOf(0f),
            floatArrayOf(5f), longArrayOf(0L), longArrayOf(0L), floatArrayOf(10f))
        return Forecast(25.25, 55.3, dubaiZone, first.epochSecond, h, d, null, null)
    }

    @Test fun theModelStandsInWithoutAStation() {
        val first = utc("2026-12-09T18:00:00Z")
        // Hours from 18 UTC: humid fog at 01 and 02 UTC (800 m, then 500 m), the fog code at 03 UTC (2 km), and a dusty
        // 600 m at 05 UTC in dry air, which is not fog.
        val fc = model(first, 30,
            vis = { i -> when (i) { 7 -> 800f; 8 -> 500f; 9 -> 2000f; 11 -> 600f; else -> 9000f } },
            hum = { i -> if (i == 11) 40f else 95f },
            code = { i -> if (i == 9) 45 else 1 })
        val d = FogOutlook.dawnFog(null, fc, utc("2026-12-09T18:00:00Z"), dubaiZone)!!
        assertNull(d.chance)
        assertFalse(d.likely)
        assertEquals(FogOutlook.Source.MODEL, d.source)
        assertEquals(utc("2026-12-10T01:00:00Z"), d.from)
        assertEquals(utc("2026-12-10T04:00:00Z"), d.until)
        assertEquals(utc("2026-12-10T02:00:00Z"), d.peakAt)
        assertEquals(500f, d.lowestVisibility, 0f)
        // A station whose forecast no longer reaches the window gives way to the model.
        val old = station(utc("2026-12-08T00:00:00Z"), List(10) { 90f })
        assertEquals(FogOutlook.Source.MODEL, FogOutlook.dawnFog(old, fc, utc("2026-12-09T18:00:00Z"), dubaiZone)!!.source)
        // A clear model night: nothing.
        assertNull(FogOutlook.dawnFog(null, model(first, 30, { 9000f }, { 60f }, { 0 }), utc("2026-12-09T18:00:00Z"), dubaiZone))
    }
}
