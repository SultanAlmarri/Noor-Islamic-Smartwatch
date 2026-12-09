package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (0.36, fog) Reading a METAR's text. The reports are real ones from aviationweather.gov, 9 December 2026 12:13 UTC
 * (the same as in the weather/fog JSON samples), plus US-style visibilities in statute miles written for the test.
 */
class MetarTextTest {
    private val omdb = "METAR OMDB 091200Z 27015KT 220V290 CAVOK 29/20 Q1010 TEMPO 29020G30KT"
    private val omsj = "METAR OMSJ 091200Z 25015KT CAVOK 29/18 Q1011 TEMPO 29020G30KT 4000 BLDU"
    private val omdw = "METAR OMDW 091212Z 29020KT 8000 NSC 28/21 Q1012 TEMPO 30020G30KT"
    private val lfok = "METAR LFOK 091200Z AUTO 25013KT 0400 0350E R28/0500N R10/0650N FG VV/// 06/06 Q1026 TEMPO 3000 DZRA BR BECMG VV///"
    private val lfbl = "METAR LFBL 091200Z AUTO 24003KT 210V280 0700 0500W R03/1000N R21/1900D FG OVC001 04/04 Q1032 REDZ TEMPO 1500 DZRA BECMG VV///"
    private val eppo = "METAR EPPO 091200Z 18005KT 1200 0900W R28/P2000U BCFG BR OVC001 M00/M01 Q1013"
    private val ekyt = "SPECI EKYT 091203Z AUTO 11002KT 1400 R08L///// R26R/P1500N -DZ BR OVC003/// 05/04 Q1005"
    private val lktb = "METAR LKTB 091200Z 21006KT 1200 R27/1400N SN BR BKN002 OVC005 00/M00 Q1017 NOSIG"

    @Test fun visibilityInMetres() {
        assertEquals(10000f to true, MetarText.visibility(omdb))
        assertEquals(8000f to false, MetarText.visibility(omdw))
        assertEquals(400f to false, MetarText.visibility(lfok))
        assertEquals(700f to false, MetarText.visibility(lfbl))
        assertEquals(1200f to false, MetarText.visibility(eppo))
        assertEquals(10000f to true, MetarText.visibility("METAR OMAA 091200Z 30014KT 9999 FEW030 28/20 Q1011"))
    }

    @Test fun visibilityInMiles() {
        assertEquals(10f * 1609.344f, MetarText.visibility("METAR KJFK 091151Z 27010KT 10SM FEW250 05/M03 A3012")!!.first, 0.1f)
        assertTrue(MetarText.visibility("METAR KJFK 091151Z 27010KT 10SM FEW250 05/M03 A3012")!!.second)
        assertEquals(0.25f * 1609.344f, MetarText.visibility("METAR KSFO 091156Z 00000KT 1/4SM FG VV001 10/10 A3001")!!.first, 0.1f)
        assertEquals(1.5f * 1609.344f, MetarText.visibility("METAR KSFO 091156Z 00000KT 1 1/2SM BR OVC003 10/10 A3001")!!.first, 0.1f)
        assertEquals(6f * 1609.344f to true, MetarText.visibility("KLAX 091200Z 25005KT P6SM SKC 15/08 A3000"))
        assertNull(MetarText.visibility("METAR XXXX 091200Z 25005KT 15/08 Q1000"))
    }

    @Test fun weatherOfTheMainPartOnly() {
        // Sharjah: dust in the TEMPO trend only, so nothing now.
        assertTrue(MetarText.weather(omsj).isEmpty())
        assertTrue(MetarText.weather(omdb).isEmpty())
        // Le Bourget area: fog now; drizzle and rain only in the trend, "REDZ" is recent weather.
        assertEquals(listOf(WxWord.FOG), MetarText.weather(lfok).map { MetarText.word(it) })
        assertEquals(listOf(WxWord.FOG), MetarText.weather(lfbl).map { MetarText.word(it) })
        assertEquals(listOf(WxWord.FOG_PATCHES, WxWord.MIST), MetarText.weather(eppo).map { MetarText.word(it) })
        assertEquals(listOf(WxWord.DRIZZLE_LIGHT, WxWord.MIST), MetarText.weather(ekyt).map { MetarText.word(it) })
        assertEquals(listOf(WxWord.SNOW, WxWord.MIST), MetarText.weather(lktb).map { MetarText.word(it) })
    }

    @Test fun groupsInWords() {
        fun w(g: String) = MetarText.word(MetarText.weather("METAR OMDB 091200Z 27015KT 3000 $g 29/20 Q1010").single())
        assertEquals(WxWord.THUNDER_RAIN_HEAVY, w("+TSRA"))
        assertEquals(WxWord.THUNDER_RAIN, w("-TSRA"))
        assertEquals(WxWord.THUNDER, w("TS"))
        assertEquals(WxWord.THUNDER_NEARBY, w("VCTS"))
        assertEquals(WxWord.THUNDER_HAIL, w("TSGR"))
        assertEquals(WxWord.SHOWERS_NEARBY, w("VCSH"))
        assertEquals(WxWord.SHOWERS_HEAVY, w("+SHRA"))
        assertEquals(WxWord.FOG_SHALLOW, w("MIFG"))
        assertEquals(WxWord.FOG_PARTIAL, w("PRFG"))
        assertEquals(WxWord.FOG_NEARBY, w("VCFG"))
        assertEquals(WxWord.FOG_FREEZING, w("FZFG"))
        assertEquals(WxWord.MIST, w("BR"))
        assertEquals(WxWord.HAZE, w("HZ"))
        assertEquals(WxWord.DUST, w("DU"))
        assertEquals(WxWord.DUST_BLOWING, w("BLDU"))
        assertEquals(WxWord.SAND_BLOWING, w("BLSA"))
        assertEquals(WxWord.SAND_DRIFTING, w("DRSA"))
        assertEquals(WxWord.DUSTSTORM_HEAVY, w("+DS"))
        assertEquals(WxWord.SANDSTORM, w("SS"))
        assertEquals(WxWord.STORM_NEARBY, w("VCSS"))
        assertEquals(WxWord.RAIN_LIGHT, w("-RA"))
        assertEquals(WxWord.RAIN_FREEZING, w("FZRA"))
        assertEquals(WxWord.SLEET, w("RASN"))
        assertEquals(WxWord.SMOKE, w("FU"))
        assertEquals(WxWord.WHIRLS, w("PO"))
        assertEquals(WxWord.TORNADO, w("+FC"))
    }

    @Test fun notWeather() {
        // Clouds, the vertical visibility, runway ranges, "no significant weather" and "AUTO" are not weather groups.
        assertTrue(MetarText.weather("METAR LFOK 091200Z AUTO 25013KT 9999 NSW SKC VV/// R28/0500N 06/06 Q1026").isEmpty())
        assertFalse(MetarText.weather(lfok).any { "VV" in it.phenomena })
    }
}
