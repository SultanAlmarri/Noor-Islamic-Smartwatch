package com.noor.app.weather

import com.noor.app.ui.weather.map.MapLayer
import com.noor.app.ui.weather.map.MapTileLooks
import com.noor.app.ui.weather.map.RAIN_FROM
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (The owner, 10 December 2026: the map "switches between blue blobs and the real satellite picture ... just put the most
 * accurate one".) The rain seen before "now" and the rain forecast after it keep one look and one key.
 *
 * (Map round 13, the owner, 10 December 2026: rain showed as "pale lime-green blobs with hard edges"; it should look like
 * radar.) That one look is now the map's own radar colours: EUMETSAT H SAF's satellite rain, which EUMETView draws in a
 * pale yellow-green ramp, is read back to mm/h on the phone and redrawn in them, and the forecast is drawn in them too:
 * light blue through blue, green and yellow to red, clear where it is dry, fading in at its edges.
 */
class MapRainColoursTest {
    private fun a(c: Int) = (c ushr 24) and 0xFF
    private fun r(c: Int) = (c shr 16) and 0xFF
    private fun g(c: Int) = (c shr 8) and 0xFF
    private fun b(c: Int) = c and 0xFF

    @Test fun theRainSeenAndTheRainForecastShareTheMapsColours() {
        // Nothing drawn under a tenth of a millimetre, nor where there is no value.
        assertEquals(0, MapLayer.RAIN.color(0f))
        assertEquals(0, MapLayer.RAIN.color(0.05f))
        assertEquals(0, MapLayer.RAIN.color(Float.NaN))
        // Soft edges: from clear at the threshold the colour fades in, with no step.
        var last = 0
        var v = RAIN_FROM
        while (v <= 0.3f) { val al = a(MapLayer.RAIN.color(v)); assertTrue("$v: $al after $last", al >= last && al - last <= 40); last = al; v += 0.01f }
        assertTrue("light rain is plainly seen", last >= 0x80)
        // A radar's colours: blue for light rain, yellow for moderate, red for heavy.
        val light = MapLayer.RAIN.color(1f); val moderate = MapLayer.RAIN.color(5f); val heavy = MapLayer.RAIN.color(20f)
        assertTrue("1 mm blue", b(light) > r(light) + 80 && b(light) > g(light))
        assertTrue("5 mm yellow", r(moderate) > 200 && g(moderate) > 180 && b(moderate) < 100)
        assertTrue("20 mm red", r(heavy) > 200 && g(heavy) < 100 && b(heavy) < 100)

        // The satellite's picture read back to its rain, step by step along its own ramp...
        for ((mm, rgb) in MapTileLooks.HSAF_RAMP) {
            val seen = MapTileLooks.hsafRain(rgb or (0xFF shl 24))
            assertEquals("${Integer.toHexString(rgb)}", mm, seen, maxOf(0.15f, mm * 0.12f))
            // ...and drawn in the map's colours for that rain: the same colour as the forecast's for it.
            val drawn = MapTileLooks.rain(rgb or (0xFF shl 24))
            val forecast = MapLayer.RAIN.color(maxOf(seen, RAIN_FROM + 0.1f))
            assertEquals(forecast and 0xFFFFFF, drawn and 0xFFFFFF)
            assertTrue(a(drawn) > 0)
        }
        // Its lightest rain is drawn (faint), its clear sky stays clear, and its soft edges stay soft.
        assertTrue(a(MapTileLooks.rain(0xFFFFFFCC.toInt())) > 0)
        assertEquals(0, MapTileLooks.rain(0))
        val edge = MapTileLooks.rain(0x80A2DAB7.toInt())
        assertTrue(a(edge) in 1 until a(MapTileLooks.rain(0xFFA2DAB7.toInt())))
    }

    @Test fun everySatelliteSourceHasItsScale() {
        // The satellite's sources (the Gulf, the Middle East, Africa, Europe) carry their scale, so that their pictures
        // can be read back to rain and redrawn in the map's colours (and are).
        for (s in RadarSources.sources.filter { it.kind == Radar.Kind.SATELLITE }) {
            assertEquals(s.layer, true, s.scale != null)
            // (Each read as rain seen by its own satellite: Meteosat over the Indian Ocean for H63, at 0° for H60B.)
            val look = if (s.layer.startsWith("msg_iodc:")) MapTileLooks.Look.HSAF_RAIN_IODC else MapTileLooks.Look.HSAF_RAIN
            assertEquals(s.layer, look, s.look)
            assertTrue(s.layer, s.tiles(java.time.Instant.EPOCH).endsWith("&${MapTileLooks.MARK}=${look.code}"))
        }
    }

    /**
     * (Seen on the emulator, 10 December 2026: magenta wedges of "heavy rain" over Lapland and Novaya Zemlya.) Toward the
     * edge of the satellite's sight its rain is not rain: it is shown well within it, and fades out before the edge.
     */
    @Test fun satelliteRainIsShownOnlyWellWithinTheSatellitesSight() {
        val iodc = MapTileLooks.Look.HSAF_RAIN_IODC
        assertEquals(1f, MapTileLooks.rainSeen(55.3, 25.2, iodc.satellite), 1e-6f)   // Dubai
        assertEquals(1f, MapTileLooks.rainSeen(37.6, 55.8, iodc.satellite), 1e-6f)   // Moscow
        assertEquals(0f, MapTileLooks.rainSeen(55.0, 71.0, iodc.satellite), 1e-6f)   // Novaya Zemlya
        assertEquals(0f, MapTileLooks.rainSeen(20.0, 68.5, iodc.satellite), 1e-6f)   // Lapland
        assertEquals(0f, MapTileLooks.rainSeen(-10.0, -50.0, iodc.satellite), 1e-6f) // the Southern Ocean
        assertEquals(1f, MapTileLooks.rainSeen(-3.7, 40.4, MapTileLooks.Look.HSAF_RAIN.satellite), 1e-6f) // Madrid
        var last = 1f
        for (lat in 50..75) {
            val k = MapTileLooks.rainSeen(45.5, lat.toDouble(), iodc.satellite)
            assertTrue("lat $lat", k <= last && last - k < 0.4f); last = k
        }
        // A pixel of the heaviest rain the picture shows there is drawn clear; the same by Dubai is drawn.
        fun at(lon: Double, lat: Double): DoubleArray {
            val x = lon * 111319.49; val y = Math.log(Math.tan(Math.PI / 4 + Math.toRadians(lat) / 2)) * 6378137.0
            return doubleArrayOf(x, y, x + 100.0, y + 100.0)
        }
        val heavy = intArrayOf(0xFF0C2C85.toInt())
        MapTileLooks.redrawPixels(heavy, 1, 1, iodc, at(55.0, 71.0))
        assertEquals(0, heavy[0])
        val gulf = intArrayOf(0xFF0C2C85.toInt())
        MapTileLooks.redrawPixels(gulf, 1, 1, iodc, at(55.3, 25.2))
        assertTrue(a(gulf[0]) > 200)
    }
}
