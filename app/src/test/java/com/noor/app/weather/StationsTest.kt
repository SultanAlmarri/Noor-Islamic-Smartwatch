package com.noor.app.weather

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (0.36, fog) Picking the nearest station on the phone, from the bundled lists (DWD's MOSMIX catalogue, read
 * 9 December 2026; aviationweather.gov's METAR airports, the same day). The expected distances were worked out
 * separately (haversine, in Python) from the same files.
 */
class StationsTest {
    private val mosmix = Stations.parseMosmix(File("src/main/assets/weather/mosmix_stations.txt").readText())
    private val metar = Stations.parseMetar(File("src/main/assets/weather/metar_stations.txt").readText())

    @Test fun listsAreWhole() {
        assertEquals(5649, mosmix.size)
        assertEquals(7751, metar.size)
        val dxb = mosmix.first { it.id == "41194" }
        // DWD's catalogue writes 25.15 55.20 (degrees and minutes): 25.25° and 55.333°, as the station's own file says.
        assertEquals(25.25, dxb.latitude, 1e-3); assertEquals(55.333, dxb.longitude, 1e-3); assertEquals("OMDB", dxb.icao)
        val omdb = metar.first { it.id == "OMDB" }
        assertEquals("Dubai International", omdb.name); assertEquals("مطار دبي الدولي", omdb.nameAr)
    }

    @Test fun dubaiKarama() {
        val m = Stations.nearest(mosmix, 25.2469, 55.3035)
        assertEquals(listOf("41194", "41196", "F9751"), m.map { it.first.id })
        assertEquals(2.99, m[0].second, 0.02)
        assertEquals(38.64, m[2].second, 0.05)
        val a = Stations.nearest(metar, 25.2469, 55.3035)
        assertEquals(listOf("OMDB", "OMSJ", "OMDM"), a.map { it.first.id })
        assertEquals(6.34, a[0].second, 0.02)
    }

    @Test fun abuDhabiAndMakkah() {
        assertEquals(listOf("41216", "41217"), Stations.nearest(mosmix, 24.4539, 54.3773).map { it.first.id })
        assertEquals(listOf("OMAD", "OMAA", "OMAM"), Stations.nearest(metar, 24.4539, 54.3773).map { it.first.id })
        // Makkah: one MOSMIX station within 50 km (Jeddah's are 65 and 73 km away), one airport.
        assertEquals(listOf("41030"), Stations.nearest(mosmix, 21.4225, 39.8262).map { it.first.id })
        assertEquals(listOf("OEMK"), Stations.nearest(metar, 21.4225, 39.8262).map { it.first.id })
    }

    @Test fun nothingInTheEmptyQuarter() {
        assertTrue(Stations.nearest(mosmix, 20.0, 50.0).isEmpty())
        assertTrue(Stations.nearest(metar, 20.0, 50.0).isEmpty())
    }

    @Test fun acrossTheDateLine() {
        // Taveuni's airport stands at 179.877° west; the place at 179.9° east is 27 km from it.
        val a = Stations.nearest(metar, -16.8, 179.9)
        assertEquals("NFNM", a[0].first.id)
        assertEquals(26.66, a[0].second, 0.05)
    }
}
