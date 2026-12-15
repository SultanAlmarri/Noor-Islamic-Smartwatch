package com.noor.app.ui.weather.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (15 December 2026, the owner's preview of the clouds layer: its key was one flat white bar from 0 to 100 %.) Each
 * layer's key runs through visibly different colours from its first value to its last, always opaque; the clouds'
 * runs from the clear sky's dark to white, brighter at every step.
 */
class MapKeyTest {
    private fun lum(c: Int) = 0.2126f * (c shr 16 and 0xFF) + 0.7152f * (c shr 8 and 0xFF) + 0.0722f * (c and 0xFF)

    @Test fun everyKeyIsOpaqueAndChangesAlongItsValues() {
        for (layer in MapLayer.entries) {
            val ticks = keyTicks(layer)
            val colours = ticks.map { keyColor(layer, it) }
            assertTrue("$layer: opaque", colours.all { it ushr 24 == 0xFF })
            assertTrue("$layer: ${colours.map { Integer.toHexString(it) }}", colours.distinct().size >= ticks.size - 1)
        }
    }

    @Test fun theCloudsKeyRunsFromClearDarkToWhite() {
        val ticks = keyTicks(MapLayer.CLOUDS)
        val l = ticks.map { lum(keyColor(MapLayer.CLOUDS, it)) }
        assertEquals("0 %: the clear sky", KEY_CLEAR, keyColor(MapLayer.CLOUDS, 0f))
        for (i in 1 until l.size) assertTrue("brighter at ${ticks[i]} %: $l", l[i] > l[i - 1] + 10f)
        assertTrue("100 %: nearly white, ${l.last()}", l.last() > 200f)
    }
}
