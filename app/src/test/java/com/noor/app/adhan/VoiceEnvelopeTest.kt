package com.noor.app.adhan

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * (0.35) The light that follows the muezzin: every Adhan the phone bundles, each whole and each opening, has its loudness
 * envelope beside it (`tools/sounds/envelope.py`), as long as the file that plays (so it cannot be another file's, or
 * stale); each has phrases and pauses for the light to follow; and it is read as it was written. Also the light itself:
 * from half to full with the voice, never out, and the breath alone where there is no voice.
 */
class VoiceEnvelopeTest {
    private val assets = File("src/main/assets")

    @Test fun readAsWritten() {
        val e = VoiceEnvelope.parse(byteArrayOf('E'.code.toByte(), 'N'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte(), 20, 0, 255.toByte(), 51))
        assertNotNull(e)
        assertEquals(20, e!!.rate)
        assertEquals(150L, e.lengthMs)
        assertEquals(0f, e.at(0), 1e-4f)
        assertEquals("between two values", 0.5f, e.at(25), 0.01f)
        assertEquals(1f, e.at(50), 1e-4f)
        assertEquals(0.2f, e.at(100), 0.01f)
        assertEquals("past its end", 0f, e.at(5_000), 1e-4f)
        assertNull("not an envelope", VoiceEnvelope.parse("OggS....".toByteArray()))
        assertEquals("voice/adhan_makkah_short.env", VoiceEnvelope.assetFor("sounds/adhan_makkah_short.ogg"))
    }

    @Test fun everyAdhanHasItsOwn() {
        val library = File(assets, "sounds/library.json").readText()
        val files = Regex("\"file\": \"(sounds/adhan_[a-z_]+\\.ogg)\",\\s*\"seconds\": ([0-9.]+)").findAll(library).map { it.groupValues[1] to it.groupValues[2].toDouble() }.toList()
        assertTrue("the library's Adhans were found (${files.size})", files.size >= 10)
        for ((file, seconds) in files) {
            val e = VoiceEnvelope.parse(File(assets, VoiceEnvelope.assetFor(file)).readBytes())
            assertNotNull("$file has an envelope", e)
            assertEquals("$file's envelope is as long as it (${e!!.lengthMs} ms against $seconds s)", seconds * 1000.0, e.lengthMs.toDouble(), 120.0)
            if (seconds > 60) {
                // (A whole Adhan: phrases, and pauses between them.)
                val v = (0 until e.lengthMs.toInt() step 50).map { e.at(it.toLong()) }
                assertTrue("$file has loud phrases", v.count { it > 0.7f } > v.size / 10)
                assertTrue("$file has pauses", v.count { it < 0.25f } > v.size / 20)
            }
        }
        val all = File(assets, "voice").list()!!.toSet()
        val kept = all.filter { it.endsWith(".env") }.toSet()
        assertEquals("no envelope without its Adhan", files.map { VoiceEnvelope.assetFor(it.first).removePrefix("voice/") }.toSet(), kept)
        // (0.37) Beside them only the Adhans' phrases (AdhanWordsTest), each for an Adhan that is there.
        val phrases = all - kept
        assertTrue("nothing else in voice/: $phrases", phrases.all { it.endsWith(".phr") })
        assertTrue("no phrases without their Adhan", phrases.all { p -> files.any { VoiceEnvelope.assetFor(it.first).removePrefix("voice/").removeSuffix(".env") == p.removeSuffix(".phr") } })
    }

    @Test fun theLight() {
        // No voice (an alarm, a sound of the user's, before the player is heard): the breath alone.
        assertEquals(lightOf(1.2f, false, -1f, 0f), lightOf(1.2f, false, 0.9f, 0f), 1e-6f)
        assertEquals("an alarm keeps its beat", lightOf(0.4f, true, -1f, 0f), lightOf(0.4f, true, 1f, 1f), 1e-6f)
        // With the voice: half in a pause, full on a phrase.
        assertEquals(0.5f, lightOf(1f, false, 0f, 1f), 1e-6f)
        assertEquals(1f, lightOf(1f, false, 1f, 1f), 1e-6f)
        // Still (no motion): at its fullest.
        assertEquals(1f, lightOf(-1f, false, 0f, 1f), 1e-6f)
    }
}
