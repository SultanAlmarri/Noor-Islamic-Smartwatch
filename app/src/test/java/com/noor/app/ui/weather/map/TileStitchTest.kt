package com.noor.app.ui.weather.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Map round 16) The world forecast's tiles put together into one picture: the tiles chosen cover the view with a tile to
 * spare, at the detail the map would show, never more than the picture's limit, and round the Earth when it is wider.
 */
class TileStitchTest {
    private val width = 411f   // a phone's width, dp
    private val maxZoom = 5

    /** The longitudes and latitudes a span's picture spans. */
    private fun bounds(sp: TileStitch.Span): DoubleArray {
        val k = 1 shl sp.z
        return doubleArrayOf(TileStitch.latOfRow(sp.y1 + 1, k), sp.x0 * 360.0 / k - 180, TileStitch.latOfRow(sp.y0, k), (sp.x1 + 1) * 360.0 / k - 180)
    }

    @Test fun closeInTheTilesCoverTheViewWithATileToSpareAtTheMapsDetail() {
        // Dubai at zoom 3.5: some 25.6° across, a phone's height down.
        val w = 42.2; val e = 67.8; val s = 9.0; val n = 39.5
        val sp = TileStitch.span(s, w, n, e, width, maxZoom, 1)
        assertTrue("detail ${sp.z}", sp.z in 4..5)
        assertTrue(sp.cols <= TileStitch.MAX_COLS && sp.rows <= TileStitch.MAX_ROWS)
        val b = bounds(sp)
        val tileDeg = 360.0 / (1 shl sp.z)
        assertTrue("covers ${b.toList()}", b[0] <= s && b[1] <= w - tileDeg + 1e-9 && b[2] >= n && b[3] >= e + tileDeg - 1e-9)
        // A pan within the tile to spare needs no new picture; a pan beyond it does.
        val inside = TileStitch.spanAt(sp.z, s, w + tileDeg * 0.8, n, e + tileDeg * 0.8, 0)
        assertTrue(sp.covers(inside))
        val beyond = TileStitch.spanAt(sp.z, s, w + tileDeg * 2.2, n, e + tileDeg * 2.2, 0)
        assertFalse(sp.covers(beyond))
    }

    @Test fun zoomedOutTheWholeTurnOfTheEarthAndNoMore() {
        // The world at zoom 0.3: about 235° across.
        val sp = TileStitch.span(-60.0, -87.5, 75.0, 147.5, width, maxZoom, 1)
        val k = 1 shl sp.z
        assertTrue(sp.z <= 2)
        assertEquals(0, sp.y0); assertEquals(k - 1, sp.y1)
        assertTrue("one turn and a tile each side at most", sp.cols <= k + 2)
        // A view wider than the Earth (zoomed farther out) still takes one turn and a tile each side.
        val wide = TileStitch.spanAt(1, -80.0, -300.0, 80.0, 300.0, 1)
        assertEquals(2 + 2, wide.cols)
    }

    @Test fun neverMoreTilesThanThePictureHolds() {
        for (lonSpan in listOf(1.0, 5.0, 20.0, 60.0, 120.0, 240.0, 400.0)) for (lat in listOf(-70.0, 0.0, 60.0)) {
            val sp = TileStitch.span(lat - lonSpan, 30.0 - lonSpan / 2, (lat + lonSpan).coerceAtMost(85.0), 30.0 + lonSpan / 2, width, maxZoom, 1)
            assertTrue("$lonSpan $lat: $sp", sp.z == 0 || (sp.cols <= TileStitch.MAX_COLS && sp.rows <= TileStitch.MAX_ROWS))
            assertTrue(sp.y0 >= 0 && sp.y1 < (1 shl sp.z))
        }
    }

    @Test fun theDetailFollowsTheZoomAndStopsAtTheServicesLast() {
        // Each step in, twice the detail, until the service's last level.
        val z3 = TileStitch.level(360.0 * width / (512.0 * 8), width, maxZoom)
        val z4 = TileStitch.level(360.0 * width / (512.0 * 16), width, maxZoom)
        assertEquals(z3 + 1, z4)
        assertEquals(maxZoom, TileStitch.level(0.5, width, maxZoom))
        assertEquals(0, TileStitch.level(1000.0, width, maxZoom))
    }

    @Test fun aTilesAddressIsTakenRoundTheEarth() {
        val p = "https://tiles.yr.no/api/air-temperature/2026-12-11T12:00:00Z/{z}/{x}/{y}.png"
        assertEquals("https://tiles.yr.no/api/air-temperature/2026-12-11T12:00:00Z/3/7/2.png", TileStitch.address(p, 3, Math.floorMod(-1, 8), 2))
        // Rows: the top of row 0 is the map's edge, row k its bottom.
        assertEquals(MapLayer.MAP_EDGE, TileStitch.latOfRow(0, 8), 1e-3)
        assertEquals(-MapLayer.MAP_EDGE, TileStitch.latOfRow(8, 8), 1e-3)
        assertEquals(0.0, TileStitch.latOfRow(4, 8), 1e-9)
    }
}
