package com.noor.wear.data

import android.content.Context
import android.util.Log
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.SoundIds
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Sounds the phone sends to the watch (full Adhans, imported sounds), kept in private storage.
 * Files the current settings no longer use are removed, so the watch's storage stays small.
 */
object ReceivedSounds {
    const val PATH_PREFIX = "/noor/sound/"
    private const val MAX_BYTES = 45L * 1024 * 1024
    private val allowedExt = setOf("ogg", "mp3", "m4a", "aac", "wav", "oga", "opus", "flac")

    fun dir(context: Context) = File(context.filesDir, "sounds/received")

    /** Ids present on the watch. */
    fun ids(context: Context): Set<String> =
        dir(context).listFiles().orEmpty().filter { it.isFile && it.length() > 0 && !it.name.endsWith(".part") }
            .map { it.name.substringBeforeLast('.') }.filter(SoundIds::isValid).toSet()

    /** Called on the listener's background thread when the phone opens a channel. Blocks until the file is stored. */
    fun receive(context: Context, channel: ChannelClient.Channel): Boolean {
        val rest = channel.path.removePrefix(PATH_PREFIX)
        val id = rest.substringBefore('/')
        val ext = rest.substringAfter('/', "").lowercase()
        val client = Wearable.getChannelClient(context)
        if (!SoundIds.isValid(id) || ext !in allowedExt) { client.close(channel); return false }
        val d = dir(context).apply { mkdirs() }
        val part = File(d, "$id.$ext.part")
        receiving += part.name
        // (0.33) How the phone ended the file: closed its stream (whole), or closed the channel (cut short: a phone from
        // 0.33 on closes it with an error code when a send stops at its limit or on an error).
        val ended = java.util.concurrent.CountDownLatch(1)
        val endReason = java.util.concurrent.atomic.AtomicInteger(NOT_SAID)
        val callback = object : ChannelClient.ChannelCallback() {
            override fun onInputClosed(c: ChannelClient.Channel, closeReason: Int, appSpecificErrorCode: Int) {
                endReason.compareAndSet(NOT_SAID, if (appSpecificErrorCode != 0) CUT_SHORT else closeReason); ended.countDown()
            }
            override fun onChannelClosed(c: ChannelClient.Channel, closeReason: Int, appSpecificErrorCode: Int) {
                endReason.compareAndSet(NOT_SAID, if (appSpecificErrorCode != 0) CUT_SHORT else closeReason); ended.countDown()
            }
        }
        runCatching { Tasks.await(client.registerChannelCallback(channel, callback), 10, TimeUnit.SECONDS) }
        return try {
            val input = Tasks.await(client.getInputStream(channel), 30, TimeUnit.SECONDS)
            var total = 0L
            input.use { inp ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        val n = inp.read(buf); if (n < 0) break
                        total += n
                        if (total > MAX_BYTES) throw java.io.IOException("too large")
                        out.write(buf, 0, n)
                    }
                }
            }
            if (total == 0L) throw java.io.IOException("empty")
            // (Said as the stream ends, or just after; an older phone's whole file is said to end normally too.)
            ended.await(3, TimeUnit.SECONDS)
            if (!whole(part, ext, endReason.get().takeIf { it != NOT_SAID })) throw java.io.IOException("cut short (${endReason.get()})")
            d.listFiles().orEmpty().filter { it.name.startsWith("$id.") && it != part }.forEach { it.delete() }
            part.renameTo(File(d, "$id.$ext"))
        } catch (e: Exception) {
            Log.w("NoorSounds", "Receiving $id failed", e)
            part.delete(); false
        } finally {
            receiving -= part.name
            runCatching { client.unregisterChannelCallback(channel, callback) }
            runCatching { client.close(channel) }
        }
    }

    /**
     * The files being written now ([receive]), which [prune] leaves alone. 0.35 (bug hunt): until 0.34 settings arriving
     * during a sound's transfer deleted the file being written: the transfer failed and the phone sent the sound again.
     */
    private val receiving: MutableSet<String> = java.util.concurrent.ConcurrentHashMap.newKeySet()

    /** (Tests) Marks [name] as being written, as [receive] does, or no longer. */
    internal fun receivingForTest(name: String, on: Boolean) { if (on) receiving += name else receiving -= name }

    private const val NOT_SAID = -1
    private const val CUT_SHORT = -2
    internal const val CUT_SHORT_FOR_TEST = CUT_SHORT

    /**
     * (0.33 bug hunt) Whether a received file is whole. Until 0.32 whatever came before the stream ended was kept as the
     * sound: a send the phone cut short (its 120 s limit, an error part way) left the watch a part of the Adhan, kept as
     * the whole and reported as held, so the phone never sent it again, and the Adhan stopped part way at the prayer.
     * Refused: a file whose send the phone ended with its error code, or whose connection was lost; and an Ogg file (every recording Minhad sends) whose last page is not complete and marked as
     * the end of the stream. [endReason] null: not said in time (accepted on the Ogg check, as an older phone's files).
     */
    internal fun whole(file: File, ext: String, endReason: Int?): Boolean {
        // (0.33 review) Refused only on what certainly means "not whole": the phone's own error code (a send it cut
        // short) or a lost connection. A remote close is how a phone may end a whole send on some watches (Play
        // services does not document which reason a normal end reports): refusing it could refuse every sound for
        // good, the phone resending for ever. The Ogg check below still catches a cut Ogg file whatever the reason.
        if (endReason == CUT_SHORT || endReason == ChannelClient.ChannelCallback.CLOSE_REASON_DISCONNECTED) return false
        if (ext !in oggExt) return true
        return oggEnds(file)
    }

    private val oggExt = setOf("ogg", "oga", "opus")

    /** Whether the last Ogg page of [file] is whole and carries the end-of-stream flag (its header's byte 5, 0x04). */
    internal fun oggEnds(file: File): Boolean = runCatching {
        val len = file.length()
        val tail = minOf(len, 256L * 1024).toInt()
        val b = ByteArray(tail)
        java.io.RandomAccessFile(file, "r").use { it.seek(len - tail); it.readFully(b) }
        var i = tail - 27
        while (i >= 0) {
            if (b[i] == 'O'.code.toByte() && b[i + 1] == 'g'.code.toByte() && b[i + 2] == 'g'.code.toByte() && b[i + 3] == 'S'.code.toByte() && b[i + 4].toInt() == 0) {
                val segments = b[i + 26].toInt() and 0xFF
                if (i + 27 + segments <= tail) {
                    var size = 27 + segments
                    for (k in 0 until segments) size += b[i + 27 + k].toInt() and 0xFF
                    // The last page: it must reach exactly to the end of the file, and say it is the end.
                    return@runCatching (b[i + 5].toInt() and 0x04) != 0 && i + size == tail
                }
            }
            i--
        }
        false
    }.getOrDefault(false)

    /** Removes received sounds that no prayer alerting on this watch uses any more. */
    fun prune(context: Context, config: WatchConfig?) {
        val keep = keep(config)
        dir(context).listFiles().orEmpty().filter { (it.name.substringBeforeLast('.') !in keep || it.name.endsWith(".part")) && it.name !in receiving }
            .forEach { it.delete() }
    }

    /**
     * The sounds the watch's alerts may play: what the phone sends it (WatchSoundSender.needed). With "Random" (0.21:
     * until 0.20 only the prayer's own sound id was kept, "random.favourites", so the voices the phone had sent for it
     * were deleted by the next settings to arrive, and the watch played the openings instead of the Adhan).
     */
    internal fun keep(config: WatchConfig?): Set<String> {
        val a = config?.alerts
        return if (a == null || !a.enabled || !a.device.includes(AlertDevice.WATCH)) emptySet() else
            Prayer.entries.filter { a.alertsOn(it, AlertDevice.WATCH) }.flatMap { p ->
                val x = a.alert(p)
                when {
                    x.mode != AlertMode.ADHAN && x.mode != AlertMode.CUSTOM -> emptyList()
                    x.soundId == SoundIds.RANDOM -> a.favourites
                    else -> listOfNotNull(x.soundId)
                }
            }.toSet() + setOf(SoundIds.DEFAULT_ADHAN, SoundIds.DEFAULT_FAJR_ADHAN)
    }
}
