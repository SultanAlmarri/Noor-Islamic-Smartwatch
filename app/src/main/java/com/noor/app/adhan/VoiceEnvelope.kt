package com.noor.app.adhan

import android.content.Context

/**
 * (0.35) An Adhan's loudness through its length, worked out once, offline, from the very file that plays
 * (`tools/sounds/envelope.py`, run by the sound pipeline): [rate] values a second, each 0..1, eased so that it follows
 * the muezzin's phrases rather than his syllables. The ringing screen's light swells with it. Nothing is listened to on
 * the phone: no microphone, no capture of what plays, no permission.
 */
internal class VoiceEnvelope(val rate: Int, private val values: ByteArray) {
    /** How long it runs, in milliseconds. */
    val lengthMs: Long get() = values.size * 1000L / rate

    /** The loudness at [ms] into the sound, between the two nearest values; 0 past its end. */
    fun at(ms: Long): Float {
        if (values.isEmpty() || ms < 0) return 0f
        val x = ms * rate / 1000f
        val i = x.toInt()
        if (i >= values.size - 1) return if (i == values.size - 1) (values[i].toInt() and 0xFF) / 255f else 0f
        val a = (values[i].toInt() and 0xFF) / 255f
        val b = (values[i + 1].toInt() and 0xFF) / 255f
        return a + (b - a) * (x - i)
    }

    companion object {
        private val MAGIC = byteArrayOf('E'.code.toByte(), 'N'.code.toByte(), 'V'.code.toByte(), '1'.code.toByte())

        /** Where the envelope of a bundled sound ("sounds/adhan_makkah.ogg") is kept. */
        fun assetFor(sound: String): String = "voice/" + sound.substringAfterLast('/').substringBeforeLast('.') + ".env"

        /** Read from its bytes; null if they are not an envelope. */
        fun parse(bytes: ByteArray): VoiceEnvelope? {
            if (bytes.size < 6 || (0 until 4).any { bytes[it] != MAGIC[it] }) return null
            val rate = bytes[4].toInt() and 0xFF
            if (rate == 0) return null
            return VoiceEnvelope(rate, bytes.copyOfRange(5, bytes.size))
        }

        /** The envelope of the bundled sound [asset], if it has one (an Adhan of the library); null for anything else. */
        fun load(context: Context, asset: String?): VoiceEnvelope? {
            if (asset == null) return null
            return runCatching { context.assets.open(assetFor(asset)).use { parse(it.readBytes()) } }.getOrNull()
        }
    }
}
