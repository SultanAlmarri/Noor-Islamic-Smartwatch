package com.noor.app.weather

import com.noor.app.ui.weather.map.MapLayer
import com.noor.app.ui.weather.map.MapTileLooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Map round 13, the owner, 10 December 2026: the clouds were "blurry grey-white blobs with big dark round holes".) Clouds
 * on the map, seen or forecast, are white and as opaque as they are thick, and clear where the sky is clear: nothing is
 * ever laid darker than white over the map, and a clear sky leaves no hole of colour.
 */
class MapLooksTest {
    private fun a(c: Int) = (c ushr 24) and 0xFF
    private fun minChannel(c: Int) = minOf((c shr 16) and 0xFF, (c shr 8) and 0xFF, c and 0xFF)
    private fun grey(g: Int) = (0xFF shl 24) or (g shl 16) or (g shl 8) or g

    @Test fun satelliteCloudsAreWhiteAndClearOverWarmGround() {
        // Warm ground and sea (grey under the cloud's threshold in the infrared picture) leave the map clear.
        for (g in 0..MapTileLooks.CLOUD_FROM) assertEquals("grey $g", 0, MapTileLooks.cloud(grey(g)))
        // Colder is more opaque, and every cloud is white or a pale grey-white, never dark.
        var last = 0
        for (g in MapTileLooks.CLOUD_FROM..255) {
            val c = MapTileLooks.cloud(grey(g))
            assertTrue("grey $g", a(c) >= last); last = a(c)
            if (a(c) > 0) assertTrue("grey $g: ${Integer.toHexString(c)}", minChannel(c) >= 0xC9)
        }
        assertTrue("thick cloud nearly opaque", a(MapTileLooks.cloud(grey(240))) >= 220)
        assertTrue("thick cloud white", minChannel(MapTileLooks.cloud(grey(240))) >= 0xF8)
        // What the source left clear (outside its disc) stays clear.
        assertEquals(0, MapTileLooks.cloud(0x00FFFFFF))
    }

    @Test fun twoSatellitesMeetWithoutASeam() {
        // Meteosat over the Indian Ocean has the Gulf to itself; the world's picture the Americas and the Pacific.
        assertEquals(1f, MapTileLooks.iodcShare(55.3, 25.2), 1e-6f)
        assertEquals(0f, MapTileLooks.iodcShare(-75.0, 40.0), 1e-6f)
        assertEquals(0f, MapTileLooks.iodcShare(140.0, 35.0), 1e-6f)
        assertEquals(0f, MapTileLooks.iodcShare(55.0, 75.0), 1e-6f)
        // Between, each fades smoothly into the other.
        var last = 0f
        var lon = MapTileLooks.IODC_WEST - 10.0
        while (lon <= MapTileLooks.IODC_WEST + 2.0) {
            val k = MapTileLooks.iodcShare(lon, 10.0)
            assertTrue(k >= last && k - last < 0.1f); last = k; lon += 0.5
        }
        // Drawn from the two pictures, a cloud in both is as thick as in either across the band.
        val px = IntArray(64) { grey(220) }
        val box = doubleArrayOf(-35.0 * 111319.49, 0.0, -20.0 * 111319.49, 1000.0)
        val inside = px.copyOf(); val around = px.copyOf()
        MapTileLooks.redrawPixels(inside, 64, 1, MapTileLooks.Look.CLOUDS_IODC, box)
        MapTileLooks.redrawPixels(around, 64, 1, MapTileLooks.Look.CLOUDS_AROUND_IODC, box)
        val full = a(MapTileLooks.cloud(grey(220)))
        for (i in 0 until 64) assertEquals("pixel $i", full.toFloat(), (a(inside[i]) + a(around[i])).toFloat(), 2f)
    }

    @Test fun theWorldsPictureFadesBeforeItsEdge() {
        // Seen well by some satellite: London, Dubai, Tokyo, New York, the Pacific.
        for ((lon, lat) in listOf(-0.1 to 51.5, 55.3 to 25.2, 139.7 to 35.7, -74.0 to 40.7, -160.0 to 0.0))
            assertEquals("$lon,$lat", 1f, MapTileLooks.worldSeen(lon, lat), 1e-6f)
        // Past the satellites' sight, where the picture has nothing: gone, not a hard edge.
        for ((lon, lat) in listOf(0.0 to 80.0, 100.0 to 75.0, -30.0 to -78.0)) assertEquals("$lon,$lat", 0f, MapTileLooks.worldSeen(lon, lat), 1e-6f)
        // Between, smooth: no step bigger than a tenth for half a degree north.
        var last = 1f; var lat = 50.0
        while (lat <= 80.0) {
            val k = MapTileLooks.worldSeen(20.0, lat)
            assertTrue("$lat", k <= last && last - k < 0.1f); last = k; lat += 0.5
        }
        // Drawn: a cold pixel near the edge is fainter than the same pixel well within sight.
        val near = intArrayOf(grey(220)); val well = intArrayOf(grey(220))
        MapTileLooks.redrawPixels(near, 1, 1, MapTileLooks.Look.CLOUDS, doubleArrayOf(20.0 * 111319.49, 68.0 * 111319.49 * 1.8, 20.1 * 111319.49, 68.1 * 111319.49 * 1.8))
        MapTileLooks.redrawPixels(well, 1, 1, MapTileLooks.Look.CLOUDS, doubleArrayOf(20.0 * 111319.49, 0.0, 20.1 * 111319.49, 1000.0))
        assertTrue("${a(near[0])} < ${a(well[0])}", a(near[0]) < a(well[0]))
    }

    @Test fun forecastCloudsAreWhiteAndClearWhereClear() {
        val r = WeatherGrid.Region.around(20.0, 50.0, 30.0, 60.0)
        val n = r.rows * r.cols
        // Clear in the west half, overcast in the east, a gap the service left in the middle.
        val cover = FloatArray(n) { i -> if (i % r.cols < r.cols / 2) 0f else 100f }
        cover[n / 2] = Float.NaN
        val g = WeatherGrid(r.south, r.west, r.step, r.rows, r.cols, longArrayOf(0L), mapOf(WeatherGrid.Field.CLOUD to cover), 0L)
        val (px, w, h) = MapLayer.colours(g, MapLayer.CLOUDS, 0f, 200)
        var clear = 0; var cloud = 0
        for (c in px) {
            if (a(c) == 0) clear++ else { cloud++; assertTrue(Integer.toHexString(c), minChannel(c) >= 0xF0) }
        }
        assertTrue("clear sky is clear: $clear of ${w * h}", clear > w * h / 3)
        assertTrue("overcast is drawn: $cloud", cloud > w * h / 3)
        // The east edge (overcast) is nearly opaque white.
        assertTrue(a(px[(h / 2) * w + w - 1]) >= 0xD0)
    }

    /**
     * (The owner: satellite rain at the Gulf in "large blocky square pixels"; it should look as smooth as radar.) Close in,
     * a tile is drawn from the satellite's own pixels on one grid for the world, enlarged smoothly: a lone pixel becomes a
     * soft round dot, not a square, and two neighbouring tiles meet without a seam.
     */
    @Test fun satellitePixelsAreEnlargedSmoothlyAndWithoutSeams() {
        val half = 20037508.342789244
        fun tile(z: Int, x: Int, y: Int): DoubleArray {
            val s = 2 * half / (1 shl z)
            return doubleArrayOf(-half + x * s, half - (y + 1) * s, -half + (x + 1) * s, half - y * s)
        }
        // At zoom 5 and out, a tile's pixels are the satellite's own: asked for as they are.
        assertEquals(null, MapTileLooks.dataGrid(tile(5, 20, 13), 256))
        // At zoom 8 (by Dubai), a tile spans 32 of the satellite's pixels, asked for with a margin of 2 all round.
        val left = tile(8, 167, 110); val right = tile(8, 168, 110)
        val gl = MapTileLooks.dataGrid(left, 256)!!; val gr = MapTileLooks.dataGrid(right, 256)!!
        assertEquals(36, gl.cols); assertEquals(36, gl.rows)
        assertEquals(gl.box[0] + 32 * (gl.box[2] - gl.box[0]) / 36, gr.box[0], 1e-3)
        // The rain as the satellite saw it: one heavy pixel, and a patch of light rain across the two tiles' edge.
        val dataPx = 2 * half / (256 shl 5)
        fun seen(g: MapTileLooks.DataGrid) = IntArray(g.cols * g.rows) { k ->
            val col = Math.round((g.box[0] + half) / dataPx).toInt() + k % g.cols
            val row = Math.round((half - g.box[3]) / dataPx).toInt() + k / g.cols
            val x = col - 167 * 32; val y = row - 110 * 32
            when {
                x == 10 && y == 10 -> 0xFFFF0000.toInt()
                x in 28..37 && y in 20..25 -> 0xFF3C78F0.toInt()
                else -> 0
            }
        }
        val l = MapTileLooks.enlarge(seen(gl), gl, left, 256, 256)
        val r = MapTileLooks.enlarge(seen(gr), gr, right, 256, 256)
        // The lone pixel: a soft dot, strongest at its middle, fading all round, with no step a square's edge would make.
        val mid = 10 * 8 + 4
        var maxStep = 0
        for (j in 0 until 256) for (i in 1 until 256) {
            maxStep = maxOf(maxStep, kotlin.math.abs(a(l[j * 256 + i]) - a(l[j * 256 + i - 1])))
            if (j > 0) maxStep = maxOf(maxStep, kotlin.math.abs(a(l[j * 256 + i]) - a(l[(j - 1) * 256 + i])))
        }
        assertTrue("no hard edge: $maxStep", maxStep <= 24)
        assertTrue("the dot shows", a(l[mid * 256 + mid]) >= 80)
        assertTrue("round: its diagonal fades sooner than its side",
            a(l[(mid + 10) * 256 + mid + 10]) < a(l[mid * 256 + mid + 10]))
        assertEquals("clear well away", 0, a(l[(mid + 24) * 256 + mid]))
        assertEquals("red", 0xFF, (l[mid * 256 + mid] shr 16) and 0xFF)
        // The two tiles meet without a seam: across their edge, as smooth as within either.
        for (j in 0 until 256) {
            val across = kotlin.math.abs(a(l[j * 256 + 255]) - a(r[j * 256]))
            assertTrue("row $j: $across", across <= 24)
        }
        assertTrue("the patch reaches across", a(l[(22 * 8 + 4) * 256 + 255]) > 200 && a(r[(22 * 8 + 4) * 256]) > 200)
    }
}
