package com.noor.app.ui.weather.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Map round 17, the owner's review: the forecast's clouds "big soft blobs".) The clouds' look ([CloudLook]) adds shape,
 * never amount: the share of a region in cloud, and its mean density, are the forecast's cover; no cover draws nothing,
 * a full sky draws a deck that still lets the map show a little; edges thin out over a narrow band; the texture meets
 * itself round the Earth and moves with the wind.
 */
class CloudLookTest {
    private val w = 400; private val h = 300
    // (A region round the Gulf and Iran, 0.1° a pixel: three octaves show.)
    private val lons = DoubleArray(w) { 30.0 + it * 0.1 }
    private val lats = DoubleArray(h) { 40.0 - it * 0.1 }
    private fun flat(c: Float) = FloatArray(w * h) { c }
    private fun paint(cover: Float) = CloudLook.paint(flat(cover), w, h, lons, lats, 0.0, 0.0)
    private fun a(c: Int) = c ushr 24

    @Test fun theShareInCloudIsTheForecastsCover() {
        for (c in listOf(20f, 40f, 60f, 80f)) {
            val d = CloudLook.densities(flat(c), w, h, lons, lats, 0.0, 0.0)
            val atLeastHalf = d.count { it >= 0.5f }.toFloat() / d.size
            assertEquals("cover $c %: share at least half dense", c / 100f, atLeastHalf, 0.06f)
            assertEquals("cover $c %: mean density", c / 100f, d.average().toFloat(), 0.06f)
        }
    }

    @Test fun noCoverIsClearAndAFullSkyIsADeckThatLetsTheMapShow() {
        assertTrue(paint(0f).all { it == 0 })
        val full = paint(100f)
        assertTrue("overcast everywhere", full.all { a(it) >= (0.6f * 255).toInt() })
        assertTrue("never quite opaque", full.all { a(it) <= (CloudLook.PEAK * 255).toInt() + 1 })
        assertTrue("with structure inside", full.map { a(it) }.distinct().size > 10)
        // White, never a grey that would darken the map.
        assertTrue(full.all { (it shr 16 and 0xFF) >= 0xF0 && (it shr 8 and 0xFF) >= 0xF0 && (it and 0xFF) >= 0xF0 })
    }

    @Test fun edgesThinOutOverANarrowBand() {
        val d = CloudLook.densities(flat(50f), w, h, lons, lats, 0.0, 0.0)
        val thin = d.count { it > 0.1f && it < 0.9f }.toFloat() / d.size
        // (Some soft edge, so the land shows through them; not a blur over everything.)
        assertTrue("edge pixels: $thin", thin in 0.05f..0.35f)
    }

    @Test fun theTextureMeetsItselfRoundTheEarthAndDrifts() {
        for (lat in listOf(-60.0, 0.0, 25.0, 70.0)) {
            assertEquals(CloudLook.fbm(-180.0, lat, 5), CloudLook.fbm(180.0, lat, 5), 1e-4f)
            assertEquals(CloudLook.texture(-180.0, lat, 5), CloudLook.texture(180.0, lat, 5), 1e-4f)
        }
        val still = paint(50f)
        val moved = CloudLook.paint(flat(50f), w, h, lons, lats, 0.8, 0.3)
        assertTrue("the wind moves the clouds", still.indices.count { still[it] != moved[it] } > still.size / 4)
    }
}
