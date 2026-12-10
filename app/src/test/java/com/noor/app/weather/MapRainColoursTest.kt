package com.noor.app.weather

import com.noor.app.ui.weather.map.MapLayer
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * (The owner, 10 December 2026: the map "switches between blue blobs and the real satellite picture ... just put the most
 * accurate one".) Where the rain picture before "now" has a known colour scale (EUMETSAT H SAF's), the forecast rain after
 * it is drawn in that scale's own steps, so the map keeps one look and one key from the last picture into the forecast.
 */
class MapRainColoursTest {
    private val scale = listOf(0f to 0xFFE3F4C0.toInt(), 1f to 0xFFC6E8B3.toInt(), 2f to 0xFFA2DAB7.toInt(), 10f to 0xFF2FA4C2.toInt(), 50f to 0xFF0C2C85.toInt())

    @Test fun theForecastRainTakesThePicturesOwnSteps() {
        // Nothing drawn under a tenth of a millimetre, nor where the forecast has no value.
        assertEquals(0, MapLayer.stepped(scale, 0f))
        assertEquals(0, MapLayer.stepped(scale, 0.05f))
        assertEquals(0, MapLayer.stepped(scale, Float.NaN))
        // Each value in the step whose lower edge it reached, nearly opaque as the picture's own pixels.
        assertEquals(0xF2E3F4C0.toInt(), MapLayer.stepped(scale, 0.1f))
        assertEquals(0xF2E3F4C0.toInt(), MapLayer.stepped(scale, 0.99f))
        assertEquals(0xF2C6E8B3.toInt(), MapLayer.stepped(scale, 1f))
        assertEquals(0xF2A2DAB7.toInt(), MapLayer.stepped(scale, 9.9f))
        assertEquals(0xF22FA4C2.toInt(), MapLayer.stepped(scale, 10f))
        assertEquals(0xF20C2C85.toInt(), MapLayer.stepped(scale, 120f))
    }

    @Test fun everySatelliteSourceHasItsScale() {
        // The satellite's sources (the Gulf, the Middle East, Africa, Europe) carry their scale, so the forecast after
        // their pictures is drawn in it.
        for (s in RadarSources.sources.filter { it.kind == Radar.Kind.SATELLITE }) assertEquals(s.layer, true, s.scale != null)
    }
}
