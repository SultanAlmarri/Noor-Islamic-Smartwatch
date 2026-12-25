package com.noor.app.ui.adhan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

/**
 * (25 December 2026) What the player's bar shows is the sound's own loudness: a tone's level in every part, by its decoded
 * samples, however these come (in pieces, one channel or two, whole numbers or fractions).
 */
@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34])
class SoundShapeTest {
    private val rate = 44_100

    /** Four seconds, a second each: silent, a tone at full strength, at a quarter of it (12 dB less), at a hundredth (40 dB less). */
    private fun tone(channels: Int, floats: Boolean, piece: Int): FloatArray? {
        val levels = listOf(0.0, 0.8, 0.2, 0.008)
        val meter = LoudnessMeter(4_000_000L, 40)
        var at = 0
        while (at < 4 * rate) {
            val n = minOf(piece, 4 * rate - at)
            val b = ByteBuffer.allocateDirect(8 + n * channels * (if (floats) 4 else 2)).order(ByteOrder.nativeOrder())
            b.position(8)
            for (i in at until at + n) { val v = levels[i / rate] * sin(2 * PI * 440 * i / rate); repeat(channels) { if (floats) b.putFloat(v.toFloat()) else b.putShort((v * 32767).toInt().toShort()) } }
            b.position(8)
            meter.add(b, at * 1_000_000L / rate, rate, channels, floats)
            at += n
        }
        return meter.shape()
    }

    @Test fun eachPartIsAsTallAsItIsLoud() {
        for ((channels, floats, piece) in listOf(Triple(1, false, 1024), Triple(2, false, 1024), Triple(2, true, 777), Triple(1, false, 4 * rate))) {
            val s = tone(channels, floats, piece)!!
            val what = "$channels channels, floats $floats, $piece at a time: ${s.toList()}"
            // (The part at a change holds some of both; a block is 6 ms, a part here 100 ms.)
            assertTrue(what, (0..8).all { s[it] == 0f })
            assertTrue(what, (11..18).all { s[it] > 0.99f })
            assertTrue(what, (21..28).all { kotlin.math.abs(s[it] - (1 - 12.04f / SoundShape.RANGE_DB)) < 0.02f })
            assertTrue(what, (31..38).all { s[it] == 0f })
        }
    }

    @Test fun silenceHasNoShape() {
        val meter = LoudnessMeter(1_000_000L, 40)
        meter.add(ByteBuffer.allocateDirect(2 * rate), 0L, rate, 1)
        assertNull(meter.shape())
    }

    /** Every Adhan of the library has its shape without being decoded: voice and pauses, from its first word to its last. */
    @Test fun anAdhanBringsItsOwn() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val files = app.assets.list("sounds")!!.filter { it.startsWith("adhan_") }
        assertEquals(20, files.size)
        for (f in files) {
            val s = SoundShape.voice(app, com.noor.alerts.SoundSource.Asset("sounds/$f"))
            assertTrue("$f: ${s?.toList()}", s != null && s.size == SoundShape.PARTS && s.max() > 0.75f && s.min() < 0.35f && s.all { it in 0f..1f })
        }
        assertNull("a chime has none", SoundShape.voice(app, com.noor.alerts.SoundSource.Asset("sounds/fx_chime.ogg")))
    }

    @Test fun drawnInFewerOrMoreBars() {
        val s = floatArrayOf(0f, 1f, 0.5f, 0.5f)
        assertEquals(listOf(0.5f, 0.5f), SoundShape.bars(s, 2).toList())
        assertEquals(listOf(0f, 0f, 1f, 1f, 0.5f, 0.5f, 0.5f, 0.5f), SoundShape.bars(s, 8).toList())
        assertEquals(s.toList(), SoundShape.bars(s, 4).toList())
        assertEquals(3, SoundShape.bars(s, 3).size)
    }
}
