package com.noor.prayer

import com.noor.prayer.geo.WorldPlaces
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * (0.33) world.bin was re-encoded to be smaller (NWP1 -> NWP2, tools/geo/worldbin.py: the large number columns as byte
 * planes, gzip by zopfli): 9.08 MB -> 8.16 MB. The places read must be exactly those of 0.32's file: the same count and
 * the same CRC-32 over every name, region, coordinate, population, zone, elevation and kind, in order (1934397060 is
 * `worldbin.py digest` of the 0.32 world.bin, and WorldPlaces.digest() of it read by the NWP1 reader).
 */
class WorldBinTest {
    @Test fun theSamePlacesAsInRelease032() {
        val began = System.nanoTime()
        val world = File("../../app/src/main/assets/world.bin").inputStream().use { WorldPlaces.read(it) }
        println("world.bin read in ${(System.nanoTime() - began) / 1_000_000} ms")
        assertEquals(839_301, world.size)
        assertEquals(1_934_397_060L, world.digest())
    }
}
