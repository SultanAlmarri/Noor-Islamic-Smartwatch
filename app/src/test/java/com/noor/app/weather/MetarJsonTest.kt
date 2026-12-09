package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.time.Instant

/**
 * (0.36, fog) Reading aviationweather.gov's JSON answer: two real answers of 9 December 2026 12:13 UTC (the Data API,
 * `/api/data/metar?ids=...&format=json`, Minhad's User-Agent): four UAE airports as returned, and six European
 * airports in fog or mist picked from a wider answer (the objects themselves unchanged). Robolectric: Android's
 * org.json is only a stand-in in plain unit tests (one test, as the build's rule for Robolectric classes asks).
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class MetarJsonTest {
    private fun text(name: String) = javaClass.getResource("/weather/fog/$name")!!.readText()

    @Test fun readsTheAnswers() {
        val uae = Metar.parseList(text("metar_uae_20261209T1213Z.json")).associateBy { it.icao }
        assertEquals(setOf("OMAA", "OMDB", "OMDW", "OMSJ"), uae.keys)
        val dxb = uae.getValue("OMDB")
        assertEquals(Instant.parse("2026-12-09T12:00:00Z").epochSecond, dxb.observed)
        assertEquals(29f, dxb.temperature, 0f); assertEquals(20f, dxb.dewPoint, 0f)
        assertEquals(270, dxb.windFrom); assertEquals(15f, dxb.windKt, 0f); assertTrue(dxb.gustKt.isNaN())
        // CAVOK: 10 km or more (the API's own "visib" says "6+" miles; the report's text is read instead).
        assertEquals(10000f, dxb.visibility, 0f); assertTrue(dxb.visibilityAtLeast)
        assertTrue(dxb.weather.isEmpty()); assertFalse(dxb.fog)
        assertEquals(58f, dxb.humidity, 1f)
        assertEquals(25.254, dxb.latitude, 1e-6)
        // Al Maktoum: 8000 m, not the API's 4.97 miles rounded.
        assertEquals(8000f, uae.getValue("OMDW").visibility, 0f); assertFalse(uae.getValue("OMDW").visibilityAtLeast)

        val eu = Metar.parseList(text("metar_europe_fog_20261209T1213Z.json")).associateBy { it.icao }
        assertEquals(6, eu.size)
        val lfok = eu.getValue("LFOK")
        assertEquals(400f, lfok.visibility, 0f)
        assertTrue(lfok.fog)
        assertEquals(listOf(WxWord.FOG), lfok.words)
        assertEquals(100f, lfok.humidity, 0.5f)
        assertEquals(listOf(WxWord.FOG_PATCHES, WxWord.MIST), eu.getValue("EPPO").words)
        assertTrue(eu.getValue("EPPO").fog)
        assertFalse(eu.getValue("EIDL").fog)   // mist, not fog
        assertEquals(-1f, eu.getValue("EPPO").dewPoint, 0f)
        // An empty answer (the API's 204) is no reports.
        assertTrue(Metar.parseList("").isEmpty())
        assertTrue(Metar.parseList("[]").isEmpty())
    }
}
