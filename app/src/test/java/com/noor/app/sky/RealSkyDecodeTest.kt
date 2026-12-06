package com.noor.app.sky

import org.junit.Assert.assertArrayEquals
import org.junit.Test
import java.nio.ByteBuffer

/**
 * (0.33) A one-channel picture of the real sky (a cloud set's shading, its distances) is taken out of its decoded RGBA
 * in bulk, in place ([RealSkyEngine.redChannel]); until 0.32 byte by byte between direct buffers. The bytes that reach
 * the GPU are the same.
 */
class RealSkyDecodeTest {
    @Test fun theSameBytesAsBefore() {
        val r = java.util.Random(33)
        for ((w, h) in listOf(1 to 1, 7 to 3, 572 to 451, 1144 to 902)) {
            val n = w * h
            val rgba = ByteArray(n * 4).also { r.nextBytes(it) }
            // As until 0.32.
            val direct = ByteBuffer.allocateDirect(n * 4).put(rgba).also { it.position(0) }
            val before = ByteBuffer.allocateDirect(n)
            for (i in 0 until n) before.put(i, direct.get(i * 4))
            val expected = ByteArray(n).also { before.position(0); before.get(it) }
            // As now (in an array larger than the picture, as a thread's array kept from a larger one is).
            val scratch = rgba.copyOf(n * 4 + 64)
            RealSkyEngine.redChannel(scratch, n)
            assertArrayEquals("${w}x$h", expected, scratch.copyOf(n))
        }
    }
}
