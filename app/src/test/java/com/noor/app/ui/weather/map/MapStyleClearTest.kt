package com.noor.app.ui.weather.map

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * (Polish hunt, 16 December 2026) The weather card's picture kept the place's own name under its dot ("D●ai"). The
 * style it is drawn from now lays an unseen square over the place, as the top layer, so the names under it make way.
 */
@RunWith(RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class MapStyleClearTest {
    @Test fun theCardKeepsItsPlaceClearOfNames() {
        for (arabic in listOf(false, true)) {
            val style = JSONObject(MapStyle.json(arabic, clearAt = 55.30930 to 25.07720))
            val layers = style.getJSONArray("layers")
            val top = layers.getJSONObject(layers.length() - 1)
            assertEquals("the clear square is above every name", MapStyle.CLEAR_ID, top.getString("id"))
            val layout = top.getJSONObject("layout")
            assertTrue(layout.getBoolean("text-allow-overlap"))
            assertFalse("it must take its place, so the names under it make way", layout.getBoolean("text-ignore-placement"))
            assertEquals(0.0, top.getJSONObject("paint").getDouble("text-opacity"), 0.0)
            val at = style.getJSONObject("sources").getJSONObject(MapStyle.CLEAR_ID).getJSONObject("data").getJSONArray("coordinates")
            assertEquals(55.3093, at.getDouble(0), 1e-4); assertEquals(25.0772, at.getDouble(1), 1e-4)

            // The full map's style is unchanged: it keeps the place clear from code (keepPlaceClear).
            val plain = JSONObject(MapStyle.json(arabic))
            assertFalse(plain.getJSONObject("sources").has(MapStyle.CLEAR_ID))
            val names = (0 until plain.getJSONArray("layers").length()).map { plain.getJSONArray("layers").getJSONObject(it).getString("id") }
            assertFalse(MapStyle.CLEAR_ID in names)
        }
    }
}
