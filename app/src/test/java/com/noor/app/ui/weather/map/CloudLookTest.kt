package com.noor.app.ui.weather.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Map round 17, the owner's review: the forecast's clouds "big soft blobs".) The clouds' look ([CloudLook]) adds shape,
 * never amount: the share of a region in cloud is the forecast's cover; no cover draws nothing, a full sky draws overcast;
 * the cells' edges are crisp; the texture meets itself round the Earth and moves with the wind.
 */
class CloudLookTest {
    private val w = 400; private val h = 300
    // (A region round the Gulf and Iran, 0.1° a pixel: three octaves show.)
    private val lons = DoubleArray(w) { 30.0 + it * 0.1 }
    private val lats = DoubleArray(h) { 40.0 - it * 0.1 }
    private fun paint(cover: Float) = CloudLook.paint(FloatArray(w * h) { cover }, w, h, lons, lats, 0.0, 0.0)
    private fun a(c: Int) = c ushr 24

    @Test fun theShareInCloudIsTheForecastsCover() {
        for (c in listOf(20f, 40f, 60f, 80f)) {
            val px = paint(c)
            // In cloud: a cell (not the faint veil between cells, at most a fifth opaque).
            val inCloud = px.count { a(it) > (0.21f * 255).toInt() }.toFloat() / px.size
            assertEquals("cover $c %", c / 100f, inCloud, 0.06f)
        }
    }

    @Test fun noCoverIsClearAndAFullSkyIsOvercast() {
        assertTrue(paint(0f).all { it == 0 })
        val full = paint(100f)
        assertTrue("overcast everywhere, nearly opaque", full.all { a(it) >= 0xD0 })
        // White, never a grey that would darken the map.
        assertTrue(full.all { (it shr 16 and 0xFF) >= 0xF0 && (it shr 8 and 0xFF) >= 0xF0 && (it and 0xFF) >= 0xF0 })
    }

    @Test fun cellsHaveCrispEdgesNotABlur() {
        val px = paint(50f)
        // Half cover: most pixels are clearly cloud or clearly the veil between; few are on an edge.
        val veil = (CloudLook.veil(0.5f) * 255).toInt() + 2
        val between = px.count { a(it) in (veil + 1) until 0xA0 }.toFloat() / px.size
        assertTrue("edge pixels: $between", between < 0.2f)
    }

    @Test fun theTextureMeetsItselfRoundTheEarthAndDrifts() {
        for (lat in listOf(-60.0, 0.0, 25.0, 70.0)) assertEquals(CloudLook.fbm(-180.0, lat, 5), CloudLook.fbm(180.0, lat, 5), 1e-4f)
        val still = paint(50f)
        val moved = CloudLook.paint(FloatArray(w * h) { 50f }, w, h, lons, lats, 0.8, 0.3)
        assertTrue("the wind moves the clouds", still.indices.count { still[it] != moved[it] } > still.size / 4)
    }
}
