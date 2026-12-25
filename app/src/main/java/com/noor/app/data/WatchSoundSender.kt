package com.noor.app.data

import android.content.Context
import android.net.Uri
import android.util.Log
import com.google.android.gms.wearable.Wearable
import com.noor.alerts.CustomSounds
import com.noor.alerts.SoundLibrary
import com.noor.prayer.Prayer
import com.noor.prayer.WatchReport
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.SoundIds
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeout
import java.io.InputStream

/**
 * The watch carries the short Adhans and the alert sounds itself. A full Adhan or an imported sound chosen for a prayer
 * that alerts on the watch is sent from the phone over the Wear OS Data Layer (a channel per file), once; the watch
 * reports which sounds it holds, so nothing is sent twice.
 */
class WatchSoundSender(private val context: Context, private val custom: CustomSounds) {
    private val mutex = Mutex()
    /** (0.33) Sends begun and not finished, per watch: sent again whatever the watch reports. */
    internal val pending by lazy { Pending(context.getSharedPreferences("noor_watch_sounds", Context.MODE_PRIVATE)) }

    /** Sound ids the watch needs and cannot have bundled. */
    fun needed(alerts: AlertSettings?): Set<String> {
        if (alerts == null || !alerts.enabled || !alerts.device.includes(AlertDevice.WATCH)) return emptySet()
        val lib = SoundLibrary.get(context)
        return Prayer.entries.filter { alerts.alertsOn(it, AlertDevice.WATCH) }.flatMap { p ->
            val a = alerts.alert(p)
            when {
                // Random from favourites: the watch picks the same one as the phone would, so it needs all of them.
                a.mode == AlertMode.ADHAN && a.soundId == SoundIds.RANDOM ->
                    alerts.favourites.mapNotNull { lib.byId(it) }.filter { it.hasFullRecording }.map { it.id }
                a.mode == AlertMode.ADHAN -> listOfNotNull((lib.byId(a.soundId) ?: lib.byId(if (p == Prayer.FAJR) SoundIds.DEFAULT_FAJR_ADHAN else SoundIds.DEFAULT_ADHAN))
                    ?.takeIf { it.hasFullRecording }?.id)
                a.mode == AlertMode.CUSTOM -> listOfNotNull(a.soundId?.takeIf { custom.get(it) != null })
                else -> emptyList()
            }
        }.toSet()
    }

    /**
     * Sends whatever each Noor watch is missing. Safe to call often: it only transfers what a watch lacks, and the sounds
     * in [resend] (a recording the user replaced: same id, new file) whether the watch has them or not.
     */
    // (0.21: on a thread for files, whoever calls: a replaced recording was sent from the Adhan page's own scope, the
    // main thread, copying megabytes there.)
    suspend fun syncIfNeeded(alerts: AlertSettings?, resend: Set<String> = emptySet()): Unit = mutex.withLock {
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            val want = needed(alerts)
            if (want.isEmpty()) return@withContext
            // (0.33) A phone without Google Play services has no watch to send to.
            if (!PlayServices.available(context)) return@withContext
            runCatching {
                val nodes = Wearable.getCapabilityClient(context)
                    .getCapability(com.noor.prayer.WatchConfig.CAPABILITY_WATCH, com.google.android.gms.wearable.CapabilityClient.FILTER_REACHABLE)
                    .await().nodes
                val reports = reports()
                for (node in nodes) sendEach(node.id, toSend(want, reports[node.id]?.sounds.orEmpty(), resend + pending.of(node.id)), pending) { send(node.id, it) }
            }.onFailure { Log.i(TAG, "Sounds not sent to the watch now: ${it.message}") }
        }
    }

    private suspend fun reports(): Map<String, WatchReport> {
        val items = Wearable.getDataClient(context).getDataItems(Uri.parse("wear://*" + WatchReport.PATH)).await()
        return try {
            items.mapNotNull { item ->
                val host = item.uri.host ?: return@mapNotNull null
                com.google.android.gms.wearable.DataMapItem.fromDataItem(item).dataMap.getString(WatchReport.KEY)
                    ?.let(WatchReport::decode)?.let { host to it }
            }.toMap()
        } finally { items.release() }
    }

    private suspend fun send(nodeId: String, id: String) {
        val (ext, open) = source(id) ?: return
        val channels = Wearable.getChannelClient(context)
        val channel = channels.openChannel(nodeId, "$PATH_PREFIX$id/$ext").await()
        var out: java.io.OutputStream? = null
        try {
            out = channels.getOutputStream(channel).await()
            // Closing the stream marks the end of the file; the watch closes the channel once it has stored it.
            transfer(open, out, SEND_LIMIT_MS) { runCatching { channels.close(channel, ABORTED) } }
            Log.i(TAG, "Sent $id to $nodeId")
        } catch (e: Exception) {
            releaseAfterAbort({ channels.close(channel, ABORTED).await() }, out)
            throw e
        }
    }

    /** Sends begun and not finished ("node|id"), kept on the phone. */
    internal class Pending(private val prefs: android.content.SharedPreferences) {
        @Synchronized fun of(node: String): Set<String> = all().filter { it.startsWith("$node|") }.map { it.substringAfter('|') }.toSet()
        @Synchronized fun add(node: String, id: String) { prefs.edit().putStringSet(KEY, all() + "$node|$id").commit() }
        @Synchronized fun remove(node: String, id: String) { prefs.edit().putStringSet(KEY, all() - "$node|$id").commit() }
        private fun all(): Set<String> = prefs.getStringSet(KEY, null).orEmpty().toSet()
        private companion object { const val KEY = "pending" }
    }

    private fun source(id: String): Pair<String, () -> InputStream>? {
        if (SoundIds.isCustom(id)) {
            val s = custom.get(id) ?: return null
            val f = custom.file(s) ?: return null
            return s.ext to { f.inputStream() }
        }
        val e = SoundLibrary.get(context).byId(id) ?: return null
        val path = e.file ?: return null
        return "ogg" to { context.assets.open(path) }
    }

    companion object {
        private const val SEND_LIMIT_MS = 120_000L
        /** The code a send cut short closes its channel with. */
        private const val ABORTED = 1

        /**
         * Copies the file into [out] and only then closes [out], which tells the watch the file is whole. (0.33 bug hunt:
         * until 0.32 the stream was closed however the copy ended, so a send stopped by its 120 s limit, or by an error
         * part way, ended the file there, and the watch kept the part as the whole Adhan, which then stopped part way at
         * the prayer.) Cut short ([limitMs] passed, or an error), the stream is left open and [abort] is called (the
         * channel is closed, not the file ended), and the error is thrown. (0.36: the caller then closes the stream once
         * the channel is closed, [releaseAfterAbort].)
         */
        internal suspend fun transfer(open: () -> InputStream, out: java.io.OutputStream, limitMs: Long, abort: () -> Unit) {
            var whole = false
            try {
                withTimeout(limitMs) {
                    kotlinx.coroutines.runInterruptible { open().use { it.copyTo(out, 64 * 1024) }; out.flush() }
                }
                whole = true
            } finally {
                if (!whole) abort()
            }
            out.close()
        }

        /**
         * (0.36) A send cut short: the channel is closed as cut short ([closeChannel], waited for, even if the send itself
         * was cancelled), and only then is [out] closed, to let go of its file descriptor (until 0.35 it was never closed:
         * one descriptor leaked with every send cut short). Never before: closing the stream first would tell the watch
         * the file is whole ([transfer]). If the channel could not be closed, the stream is left as it is, for the same
         * reason (Android takes it back when the channel goes).
         */
        internal suspend fun releaseAfterAbort(closeChannel: suspend () -> Unit, out: java.io.OutputStream?) {
            val closed = runCatching { kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { closeChannel() } }.isSuccess
            if (closed) runCatching { out?.close() }
        }

        /**
         * Sends [ids] to [node] one after the other. (0.37 bug hunt: one that cannot be sent, a long recording past the
         * limit or a file that cannot be read, does not keep the others from the watch. Until 0.36 it ended the round,
         * and the next round began with the same ones again.)
         */
        internal suspend fun sendEach(node: String, ids: Set<String>, pending: Pending, send: suspend (String) -> Unit) {
            for (id in ids) {
                // (0.33) Marked before the first byte and cleared only once the whole file has gone: a send cut short
                // (the 120 s limit, the watch out of reach, Minhad ended) is sent again next time, even though the
                // watch may hold, and report, the part it got.
                pending.add(node, id)
                try {
                    send(id)
                    pending.remove(node, id)
                } catch (e: Exception) {
                    // (The round itself called off ends here; the send's own time limit does not call it off.)
                    kotlinx.coroutines.currentCoroutineContext().ensureActive()
                    Log.i(TAG, "$id not sent to the watch now: ${e.message}")
                }
            }
        }

        /** Channel path: /noor/sound/<id>/<extension>. */
        const val PATH_PREFIX = "/noor/sound/"
        private const val TAG = "NoorWatchSounds"

        /**
         * What one watch is sent: what it needs and lacks, and what it needs that was replaced on the phone (0.21: a
         * replaced recording keeps its id, so until 0.20 a watch that had the old one was never sent the new).
         */
        internal fun toSend(want: Set<String>, have: Set<String>, resend: Set<String>): Set<String> = (want - have) + (want intersect resend)
    }
}
