package com.noor.app.ui.adhan

import android.content.Context
import android.media.AudioFormat
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import com.noor.alerts.SoundSource
import com.noor.app.adhan.VoiceEnvelope
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import kotlin.coroutines.coroutineContext
import kotlin.math.log10
import kotlin.math.max

/**
 * (25 December 2026) The shape of a sound: how loud it is from its start to its end, as the player of the sound pickers
 * draws it in place of a plain line. It is the recording's own loudness: an Adhan's from the envelope that comes with it
 * ([VoiceEnvelope], the ringing screen's), a short alert sound's and the user's own files' read from the file on this phone.
 * The phone's own sounds are not opened, and keep the line. A file is read once, on one quiet thread, and what was found
 * is kept in the app's cache; nothing of it leaves the phone.
 */
internal object SoundShape {
    /** How many parts a sound is measured in; drawn, neighbours are put together where there is less room ([bars]). */
    const val PARTS = 128
    /** The quietest that is still drawn: so much under the loudest part. Speech in a room lies within about 30 dB. */
    const val RANGE_DB = 36f

    private val quiet by lazy {
        Executors.newSingleThreadExecutor { r -> Thread({ android.os.Process.setThreadPriority(android.os.Process.THREAD_PRIORITY_BACKGROUND); r.run() }, "sound-shape").apply { isDaemon = true } }.asCoroutineDispatcher()
    }
    private val known = ConcurrentHashMap<String, FloatArray>()

    /** What names [source]'s content: a recording replaced by another is measured again. Null: not one that is measured. */
    fun keyOf(context: Context, source: SoundSource): String? = when (source) {
        is SoundSource.Asset -> "a-${source.path}-${com.noor.app.BuildConfig.VERSION_CODE}"
        is SoundSource.LocalFile -> "f-${source.file.name}-${source.file.length()}-${source.file.lastModified()}"
        is SoundSource.System -> null
    }

    /** [source]'s shape if it is already in memory, for a first frame. */
    fun ready(context: Context, source: SoundSource): FloatArray? = keyOf(context, source)?.let { known[it] }

    /** [source]'s shape: [PARTS] levels from 0 (silent) to 1 (its loudest); null when it cannot be read. */
    suspend fun of(context: Context, source: SoundSource): FloatArray? {
        val key = keyOf(context, source) ?: return null
        known[key]?.let { return it }
        return withContext(quiet) {
            known[key] ?: run {
                val file = File(File(context.cacheDir, "shapes"), Integer.toHexString(key.hashCode()) + "-" + key.replace(Regex("[^A-Za-z0-9]"), "_").takeLast(80))
                val shape = voice(context, source) ?: read(file) ?: measure(context, source)?.also { write(file, it) }
                shape?.also { known[key] = it }
            }
        }
    }

    /** An Adhan's, from the envelope the app carries with it: nothing to decode (a whole one takes a weak phone seconds). */
    internal fun voice(context: Context, source: SoundSource): FloatArray? {
        val e = (source as? SoundSource.Asset)?.let { VoiceEnvelope.load(context, it.path) } ?: return null
        val step = 1000L / e.rate
        return FloatArray(PARTS) { i ->
            var sum = 0f; var n = 0
            var ms = i * e.lengthMs / PARTS
            do { sum += e.at(ms); n++; ms += step } while (ms < (i + 1) * e.lengthMs / PARTS)
            sum / n
        }
    }

    private fun read(file: File): FloatArray? = runCatching { file.takeIf { it.length() == PARTS.toLong() }?.readBytes()?.let { b -> FloatArray(PARTS) { (b[it].toInt() and 255) / 255f } } }.getOrNull()
    private fun write(file: File, shape: FloatArray) {
        runCatching {
            file.parentFile?.mkdirs()
            val part = File(file.path + ".part")
            part.writeBytes(ByteArray(PARTS) { (shape[it] * 255f + 0.5f).toInt().toByte() })
            if (!part.renameTo(file)) part.delete()
        }
    }

    /** [source] decoded from its start to its end and measured; given up as soon as nobody asks any more. */
    private suspend fun measure(context: Context, source: SoundSource): FloatArray? {
        val x = MediaExtractor()
        var codec: MediaCodec? = null
        try {
            when (source) {
                is SoundSource.Asset -> context.assets.openFd(source.path).use { x.setDataSource(it.fileDescriptor, it.startOffset, it.length) }
                is SoundSource.LocalFile -> x.setDataSource(source.file.absolutePath)
                is SoundSource.System -> return null
            }
            val track = (0 until x.trackCount).firstOrNull { x.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith("audio/") == true } ?: return null
            val format = x.getTrackFormat(track)
            val us = if (format.containsKey(MediaFormat.KEY_DURATION)) format.getLong(MediaFormat.KEY_DURATION) else 0L
            if (us <= 0 || us > LONGEST_US) return null
            x.selectTrack(track)
            val meter = LoudnessMeter(us, PARTS)
            codec = MediaCodec.createDecoderByType(format.getString(MediaFormat.KEY_MIME)!!)
            codec.configure(format, null, null, 0)
            codec.start()
            var rate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE); var channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT); var floats = false
            val info = MediaCodec.BufferInfo()
            var fed = false
            var idle = 0
            read@ while (true) {
                coroutineContext.ensureActive()
                // (As much in as the decoder takes, then all it has, and only then a wait: each question goes
                // to the decoder's own process and back.)
                while (!fed) {
                    val i = codec.dequeueInputBuffer(0)
                    if (i < 0) break
                    val n = x.readSampleData(codec.getInputBuffer(i)!!, 0)
                    if (n < 0) { codec.queueInputBuffer(i, 0, 0, 0, MediaCodec.BUFFER_FLAG_END_OF_STREAM); fed = true }
                    else { codec.queueInputBuffer(i, 0, n, x.sampleTime, 0); x.advance() }
                }
                var o = codec.dequeueOutputBuffer(info, WAIT_US)
                // (A decoder that gives nothing for 5 s is left: the line stays.)
                if (o == MediaCodec.INFO_TRY_AGAIN_LATER) { if (++idle > 5_000_000L / WAIT_US) return null else continue }
                idle = 0
                while (o != MediaCodec.INFO_TRY_AGAIN_LATER) {
                    if (o >= 0) {
                        if (info.size > 0) codec.getOutputBuffer(o)?.let { b -> b.position(info.offset); b.limit(info.offset + info.size); meter.add(b, info.presentationTimeUs, rate, channels, floats) }
                        codec.releaseOutputBuffer(o, false)
                        if (info.flags and MediaCodec.BUFFER_FLAG_END_OF_STREAM != 0) break@read
                    } else if (o == MediaCodec.INFO_OUTPUT_FORMAT_CHANGED) codec.outputFormat.let { f ->
                        rate = f.getInteger(MediaFormat.KEY_SAMPLE_RATE); channels = f.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                        floats = f.containsKey(MediaFormat.KEY_PCM_ENCODING) && f.getInteger(MediaFormat.KEY_PCM_ENCODING) == AudioFormat.ENCODING_PCM_FLOAT
                    }
                    o = codec.dequeueOutputBuffer(info, 0)
                }
            }
            return meter.shape()
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            android.util.Log.i("NoorSounds", "Shape of a sound not read: $e")
            return null
        } finally {
            codec?.let { c -> runCatching { c.stop() }; runCatching { c.release() } }
            runCatching { x.release() }
        }
    }
    private const val WAIT_US = 20_000L
    /** Longer recordings than this (ten minutes) are not read: the line stays. */
    private const val LONGEST_US = 600_000_000L

    /** [shape] in [n] bars: each the mean of the parts it stands for, or the part it lies in where there are more bars. */
    fun bars(shape: FloatArray, n: Int): FloatArray = FloatArray(n) { i ->
        val from = i * shape.size / n
        val to = max(from + 1, (i + 1) * shape.size / n)
        var sum = 0f
        for (k in from until to) sum += shape[k]
        sum / (to - from)
    }
}

/** Adds up a sound's energy in [parts] equal parts of its [durationUs]; [shape]: each part's loudness against the loudest. */
internal class LoudnessMeter(private val durationUs: Long, private val parts: Int) {
    private val energy = DoubleArray(parts)
    private val samples = LongArray(parts)

    /** [pcm], from its position to its limit, as decoded from [atUs] on: 16-bit samples, or [floats]; [channels] interleaved. */
    fun add(pcm: ByteBuffer, atUs: Long, rate: Int, channels: Int, floats: Boolean = false) {
        val b = pcm.slice().order(ByteOrder.nativeOrder())
        val frames = b.remaining() / (if (floats) 4 else 2) / channels
        val shorts = if (floats) null else b.asShortBuffer(); val reals = if (floats) b.asFloatBuffer() else null
        val row = ShortArray(if (floats) 0 else BLOCK * channels); val real = FloatArray(if (floats) BLOCK * channels else 0)
        var at = 0
        // (A few milliseconds at a time: where the block begins says which part it belongs to.)
        while (at < frames) {
            val n = minOf(BLOCK, frames - at)
            var sum = 0.0
            if (shorts != null) { shorts.get(row, 0, n * channels); for (i in 0 until n * channels) { val v = row[i] / 32768.0; sum += v * v } }
            else { reals!!.get(real, 0, n * channels); for (i in 0 until n * channels) { val v = real[i].toDouble(); sum += v * v } }
            val part = ((atUs + at * 1_000_000L / rate).coerceAtLeast(0) * parts / durationUs).toInt().coerceIn(0, parts - 1)
            energy[part] += sum; samples[part] += (n * channels).toLong()
            at += n
        }
    }

    fun shape(): FloatArray? {
        val mean = DoubleArray(parts) { if (samples[it] == 0L) 0.0 else energy[it] / samples[it] }
        val top = mean.max()
        if (top <= 1e-9) return null
        return FloatArray(parts) { i -> if (mean[i] <= 0.0) 0f else (1f + (10 * log10(mean[i] / top)).toFloat() / SoundShape.RANGE_DB).coerceIn(0f, 1f) }
    }
    private companion object { const val BLOCK = 256 }
}
