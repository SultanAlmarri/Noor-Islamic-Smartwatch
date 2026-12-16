package com.noor.wear

import com.noor.wear.tile.ToolsTileService
import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * (Polish hunt, 16 December 2026) On the tools tile, the names under the three buttons lost the dots and tails of their
 * letters in Arabic and Urdu (the middle of the tile was taller than its room): seen on a 450 px round Wear OS emulator.
 * In Arabic script the buttons give up 6 dp (and the gaps 6 dp more, in the layout); Latin, Cyrillic and Bengali keep
 * the sizes that fitted.
 */
class ToolsTileRoomTest {
    @Test fun arabicScriptButtonsLeaveRoomForTheirNames() {
        assertEquals(50f, ToolsTileService.toolHeight(small = false, tallScript = false))
        assertEquals(40f, ToolsTileService.toolHeight(small = true, tallScript = false))
        assertEquals(44f, ToolsTileService.toolHeight(small = false, tallScript = true))
        assertEquals(34f, ToolsTileService.toolHeight(small = true, tallScript = true))
    }
}

/** (Polish hunt, 16 December 2026) The prayer tile's tall-line layout: Arabic script, Arabic-Indic digits and Bengali. */
class PrayerTileTallTest {
    @Test fun bengaliTakesTheTallLayout() {
        for (tag in listOf("ar", "ur", "fa", "bn")) org.junit.Assert.assertTrue(tag, com.noor.wear.tile.PrayerTileService.tallLines(tag, false))
        for (tag in listOf("en", "de", "es", "fr", "in", "ms", "ru", "tr")) org.junit.Assert.assertFalse(tag, com.noor.wear.tile.PrayerTileService.tallLines(tag, false))
        org.junit.Assert.assertTrue(com.noor.wear.tile.PrayerTileService.tallLines("in", true))
    }
}
