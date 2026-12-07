package com.noor.app.sky

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * (0.35) Each land's distance picture is a LOSSLESS WebP (g.webp: one VP8L picture, no lossy VP8 one), so that the
 * renderer reads the very distances the bake wrote (until 0.34 a PNG; tools/size/shrink_assets.py turns the bake's PNG
 * into this WebP and checks every pixel). A lossy distance would put haze and fog in the wrong places, so a lossy file
 * here must fail.
 */
class LandDistanceFormatTest {
    private val land = listOf(File("src/main/assets/sky2/land"), File("app/src/main/assets/sky2/land")).first { it.isDirectory }

    private fun chunks(d: ByteArray): List<String> {
        val out = mutableListOf<String>()
        var p = 12
        val b = ByteBuffer.wrap(d).order(ByteOrder.LITTLE_ENDIAN)
        while (p + 8 <= d.size) {
            out += String(d, p, 4, Charsets.US_ASCII)
            val n = b.getInt(p + 4)
            p += 8 + n + (n and 1)
        }
        return out
    }

    @Test fun everyLandsDistancesAreALosslessWebP() {
        val lands = land.listFiles()!!.filter { File(it, "land.json").exists() }.sortedBy { it.name }
        assertEquals(listOf("arctic", "canyon", "dunes", "meadow", "ocean", "pnw"), lands.map { it.name })
        for (dir in lands) {
            val f = File(dir, "g.webp")
            assertTrue("${dir.name}: no g.webp", f.isFile)
            assertFalse("${dir.name}: a g.png is left (the app reads g.webp: run tools/size/shrink_assets.py)", File(dir, "g.png").exists())
            val d = f.readBytes()
            assertEquals("${dir.name}: not a WebP", "RIFFWEBP", String(d, 0, 4, Charsets.US_ASCII) + String(d, 8, 4, Charsets.US_ASCII))
            val kinds = chunks(d)
            assertTrue("${dir.name}: g.webp is not lossless ($kinds)", "VP8L" in kinds && "VP8 " !in kinds)
        }
    }
}
