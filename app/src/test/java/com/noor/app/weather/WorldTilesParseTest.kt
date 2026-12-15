package com.noor.app.weather

import com.noor.app.ui.weather.map.MapTileLooks
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (Map round 15) MET Norway's list of a world forecast's hours (`tiles.yr.no/api/<set>/available.json`): read oldest
 * first, only the service's own tile addresses kept, the nearest hour found. (Robolectric: Android's own JSON.)
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WorldTilesParseTest {
    @Test fun theServicesListOfHoursIsRead() {
        val json = """{"bounds":[-180,-85.06,180,85.06],"minzoom":0,"maxzoom":5,"name":"wind","times":[
            {"time":"2026-12-11T04:00:00Z","tiles":{"png":"https://tiles.yr.no/api/wind/x/2026121104/tiles/{z}/{x}/{y}.png"}},
            {"time":"2026-12-11T03:00:00Z","tiles":{"png":"https://tiles.yr.no/api/wind/x/2026121103/tiles/{z}/{x}/{y}.png"}},
            {"time":"2026-12-11T05:00:00Z","tiles":{"png":"https://elsewhere.example.org/{z}/{x}/{y}.png"}}]}"""
        val f = WorldTiles.parse(json, 0L)!!
        // Oldest first; only the service's own addresses.
        assertEquals(2, f.times.size)
        assertEquals(1_796_958_000L, f.times[0])
        assertEquals(5f, f.maxZoom, 0f)
        assertEquals(1, f.nearest(f.times[1] + 1200))
        assertEquals(0, f.nearest(0L))
        assertTrue(f.url(0, MapTileLooks.Look.YR_WIND).endsWith("/tiles/{z}/{x}/{y}.png?minhad=yw1"))
        assertNull(WorldTiles.parse("""{"times":[]}""", 0L))
        assertNull(WorldTiles.parse("not json", 0L))
    }

}
