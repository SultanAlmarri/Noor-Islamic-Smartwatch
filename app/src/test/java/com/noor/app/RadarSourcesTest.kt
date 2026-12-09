package com.noor.app

import com.noor.app.weather.Radar
import com.noor.app.weather.RadarSources
import com.noor.prayer.GeoPoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * (Round 11) The rain map's sources: the times read from each kind of WMS capabilities (the forms the four servers
 * answered with on 9 December 2026), the frames kept, and which source serves which place.
 */
class RadarSourcesTest {
    private val now = Instant.parse("2026-12-09T11:40:00Z")

    @Test fun timesFromEveryForm() {
        // EUMETView: a span of four years every 15 minutes (only the last day is read).
        val span = RadarSources.times("""<Layer><Name>h63</Name><Dimension name="time" default="2026-12-09T11:00:00Z" units="ISO8601" nearestValue="1">2022-12-09T08:00:00.000Z/2026-12-09T11:00:00.000Z/PT15M</Dimension></Layer>""", "msg_iodc:h63")
        assertEquals(Instant.parse("2026-12-09T11:00:00Z"), span.last())
        assertEquals(97, span.size)
        // NOAA: a list.
        val list = RadarSources.times("""<Layer><Name>conus_bref_qcd</Name><Dimension name="time" units="ISO8601">2026-12-09T09:37:44.000Z,2026-12-09T09:39:56.000Z,2026-12-09T11:36:15.000Z</Dimension></Layer>""", "conus_bref_qcd")
        assertEquals(listOf("2026-12-09T09:37:44Z", "2026-12-09T09:39:56Z", "2026-12-09T11:36:15Z").map(Instant::parse), list)
        // Environment Canada: three hours every six minutes; the layer's own entry, not another's.
        val eccc = RadarSources.times("""<Layer><Name>OTHER</Name><Dimension name="time" units="ISO8601">2020-01-01T00:00:00Z/2020-01-01T01:00:00Z/PT1H</Dimension></Layer>
            <Layer><Name>RADAR_1KM_RRAI</Name><Dimension name="time" units="ISO8601" default="2026-12-09T11:30:00Z" nearestValue="0">2026-12-09T08:30:00Z/2026-12-09T11:30:00Z/PT6M</Dimension></Layer>""", "RADAR_1KM_RRAI")
        assertEquals(31, eccc.size)
        assertEquals(Instant.parse("2026-12-09T08:30:00Z"), eccc.first())
        assertTrue(RadarSources.times("<WMS_Capabilities/>", "x").isEmpty())
    }

    @Test fun theLastHoursAtMostThirteenFrames() {
        val src = RadarSources.sources.first { it.layer == "msg_iodc:h63" }
        val all = (0 until 200).map { now.minusSeconds(15 * 60L * it + 40 * 60) }
        val r = RadarSources.radar(src, all, now)!!
        assertTrue(r.frames.size <= RadarSources.MAX_FRAMES)
        assertTrue(r.frames.all { it.time >= now.epochSecond - 3 * 3600 && it.time <= now.epochSecond })
        assertEquals(now.epochSecond - 40 * 60, r.last)
        assertEquals(Radar.Kind.SATELLITE, r.kind)
        assertTrue(r.frames.first().tiles.contains("{bbox-epsg-3857}") && r.frames.first().tiles.contains("time=20"))
        // Nothing recent: no radar (the map shows the forecast alone).
        assertNull(RadarSources.radar(src, listOf(now.minusSeconds(6 * 3600)), now))
        // Frames picked in order, the one shown at a moment the latest taken at or before it.
        assertEquals(r.frames.size - 1, r.indexAt(now.epochSecond))
        assertEquals(0, r.indexAt(0L))
    }

    @Test fun eachPlaceItsSource() {
        fun at(lat: Double, lon: Double) = RadarSources.sources.firstOrNull { it.covers(GeoPoint(lat, lon)) }
        assertEquals("msg_iodc:h63", at(25.2048, 55.2708)?.layer)      // Dubai: satellite rain
        assertEquals("msg_iodc:h63", at(21.4225, 39.8262)?.layer)      // Makkah
        assertEquals("msg_fes:h60b", at(51.5072, -0.1276)?.layer)      // London
        assertEquals("conus_bref_qcd", at(40.7128, -74.0060)?.layer)   // New York: radar
        assertEquals("RADAR_1KM_RRAI", at(53.5461, -113.4938)?.layer)  // Edmonton: radar
        assertNull(at(-33.8688, 151.2093))                             // Sydney: the forecast alone
    }
}
