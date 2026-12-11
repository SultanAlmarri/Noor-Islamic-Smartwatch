package com.noor.app.ui.weather.map

import com.noor.app.weather.RadarSources
import com.noor.app.weather.WorldTiles
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Map round 15, the owner, 11 December 2026: "When I click on a specific weather setting, I should be able to see the
 * entire world with that weather setting.") The temperature, the wind and the rain come as MET Norway's world tiles
 * (`tiles.yr.no`), numbers coded as colours, redrawn on the phone in the map's colours: how a pixel is read, where a tile
 * lies, the service's list of hours, and the rain seen kept apart from the forecast's around it.
 */
class MapWorldTilesTest {
    private fun rgb(r: Int, g: Int, b: Int) = (0xFF shl 24) or (r shl 16) or (g shl 8) or b

    @Test fun aPixelReadsAsItsValue() {
        // Temperature: red − 128, °C.
        assertEquals(23f, MapTileLooks.worldValue(MapTileLooks.Look.YR_TEMP, rgb(151, 0, 0)), 1e-4f)
        assertEquals(-30f, MapTileLooks.worldValue(MapTileLooks.Look.YR_TEMP, rgb(98, 40, 7)), 1e-4f)
        // Wind: east and north parts, (red or green − 128) / 2 m/s, its speed in km/h.
        assertEquals(0f, MapTileLooks.worldValue(MapTileLooks.Look.YR_WIND, rgb(128, 128, 0)), 1e-4f)
        assertEquals(5f * 3.6f, MapTileLooks.worldValue(MapTileLooks.Look.YR_WIND, rgb(134, 136, 0)), 1e-3f)
        // Rain: its colour's band (the nearest), none where black, nothing known where white.
        assertEquals(0f, MapTileLooks.worldValue(MapTileLooks.Look.YR_RAIN, rgb(0, 0, 0)), 0f)
        assertEquals(2.2f, MapTileLooks.worldValue(MapTileLooks.Look.YR_RAIN, rgb(0, 0x80, 0xFF)), 0f)
        assertEquals(25f, MapTileLooks.worldValue(MapTileLooks.Look.YR_RAIN, rgb(0x78, 0, 0x88)), 0f)
        assertTrue(MapTileLooks.worldValue(MapTileLooks.Look.YR_RAIN, rgb(255, 255, 255)).isNaN())
    }

    @Test fun aTileKnowsWhereItLies() {
        assertTrue(MapTileLooks.tileOf("/api/wind/abc/2026121106/tiles/5/21/13.png").contentEquals(intArrayOf(5, 21, 13)))
        assertNull(MapTileLooks.tileOf("/api/wind/available.json"))
        val world = MapTileLooks.tileBox(0, 0, 0)
        assertEquals(-20037508.34, world[0], 1.0); assertEquals(20037508.34, world[3], 1.0)
        // Zoom 1: the north-east quarter.
        val ne = MapTileLooks.tileBox(1, 1, 0)
        assertEquals(0.0, ne[0], 1e-6); assertEquals(0.0, ne[1], 1e-6); assertEquals(20037508.34, ne[2], 1.0)
    }

    @Test fun aWholeTileIsRedrawnInTheMapsColours() {
        val w = 8; val h = 8
        val px = IntArray(w * h) { rgb(150, 0, 0) }   // 22 °C everywhere
        MapTileLooks.worldPixels(px, w, h, MapTileLooks.Look.YR_TEMP, MapTileLooks.tileBox(3, 5, 3))
        val want = MapLayer.TEMP.color(22f)
        px.forEach { assertEquals(want, it) }
    }

    @Test fun theRainSeenAndTheForecastAroundItMeetWithoutOverlap() {
        // Satellite rain over the Gulf (Meteosat over the Indian Ocean): around it, the forecast's rain; under it, none.
        val gulf = RadarSources.sources.first { it.covers(GeoPoint(25.2, 55.3)) }
        val around = RadarSources.outside(gulf)
        assertNotNull(around)
        val rain = rgb(0, 0x80, 0xFF)
        fun shown(look: MapTileLooks.Look, lon: Double, lat: Double): Int {
            // One tile at zoom 6 around the place, all rain.
            val n = 1 shl 6
            val x = ((lon + 180) / 360 * n).toInt()
            val y = ((1 - Math.log(Math.tan(Math.toRadians(lat)) + 1 / Math.cos(Math.toRadians(lat))) / Math.PI) / 2 * n).toInt()
            val px = IntArray(4 * 4) { rain }
            MapTileLooks.worldPixels(px, 4, 4, look, MapTileLooks.tileBox(6, x, y))
            return px[5] ushr 24
        }
        assertEquals("under the satellite: the rain seen alone", 0, shown(around!!, 55.0, 25.0))
        assertTrue("far from it: the forecast's rain", shown(around, -120.0, 40.0) > 0)
        // The plain world rain (no source seen) shows everywhere.
        assertTrue(shown(MapTileLooks.Look.YR_RAIN, 55.0, 25.0) > 0)
    }

    /** The service's terms: every request names the app as `<app name>/<contact e-mail>`; the app's own address, no person's. */
    @Test fun theServiceIsToldWhoIsAsking() {
        assertTrue(WorldTiles.USER_AGENT, Regex("^Minhad/\\S+ minhad\\.app@gmail\\.com$").matches(WorldTiles.USER_AGENT))
        assertTrue(WorldTiles.BASE.startsWith("https://" + WorldTiles.HOST + "/"))
    }

    @Test fun theLayersFromTheWorldTilesAreTheThreeItHolds() {
        assertEquals(WorldTiles.Set.TEMP, MapLayer.TEMP.worldSet)
        assertEquals(WorldTiles.Set.WIND, MapLayer.WIND.worldSet)
        assertEquals(WorldTiles.Set.RAIN, MapLayer.RAIN.worldSet)
        assertNull(MapLayer.CLOUDS.worldSet); assertNull(MapLayer.DUST.worldSet); assertNull(MapLayer.AIR.worldSet)
    }
}
