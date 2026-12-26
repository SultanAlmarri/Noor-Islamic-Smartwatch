package com.noor.app.watchinstall

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.Wearable
import com.noor.app.data.PlayServices
import com.noor.app.data.WatchSoundSender
import com.noor.prayer.WatchUpdate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import java.io.FilterInputStream
import java.io.InputStream

/**
 * (0.35) Sends the watch app this phone carries to a watch whose Minhad is older, over the Wear OS Data Layer (a channel,
 * as [WatchSoundSender] sends sounds): /noor/apk/<version code>/<SHA-256>. The watch app checks it and installs it itself
 * (wear: update/ApkUpdate.kt), and reports where it stands ([com.noor.prayer.WatchReport.updateState]).
 */
class WatchApkSender(private val context: Context) {
    /** Sends [app] to [nodeId]; [progress] goes from 0 to 1. True once the whole file has gone (not yet installed). */
    suspend fun send(nodeId: String, app: CarriedWatchApp, progress: (Float) -> Unit): Boolean = withContext(Dispatchers.IO) {
        if (!PlayServices.available(context)) return@withContext false
        runCatching {
            val channels = Wearable.getChannelClient(context)
            val channel = withTimeout(OPEN_LIMIT_MS) { channels.openChannel(nodeId, WatchUpdate.channelPath(app.versionCode, app.sha256)).await() }
            var out: java.io.OutputStream? = null
            try {
                out = channels.getOutputStream(channel).await()
                // Closing the stream marks the file whole (WatchSoundSender.transfer); cut short, the channel is closed
                // with an error code instead, and the watch throws away what it got.
                WatchSoundSender.transfer({ Counting(app.open(context), app.size, progress) }, out, SEND_LIMIT_MS) {
                    runCatching { channels.close(channel, ABORTED) }
                }
                Log.i(TAG, "Sent the watch app ${app.versionName} to $nodeId")
            } catch (e: Exception) {
                // (26 December 2026: and the stream let go of, once the channel is closed. It was left open.)
                WatchSoundSender.releaseAfterAbort({ channels.close(channel, ABORTED).await() }, out)
                throw e
            }
            true
        }.onFailure { Log.w(TAG, "The watch app was not sent to $nodeId", it) }.getOrDefault(false)
    }

    /** An input stream that says how far through [size] bytes it has been read. */
    internal class Counting(inner: InputStream, private val size: Long, private val progress: (Float) -> Unit) : FilterInputStream(inner) {
        private var read = 0L
        private var said = -1
        private fun count(n: Int) {
            if (n <= 0) return
            read += n
            val pct = (100 * read / size.coerceAtLeast(1)).toInt().coerceIn(0, 100)
            if (pct != said) { said = pct; progress(pct / 100f) }
        }
        override fun read(): Int = super.read().also { if (it >= 0) count(1) }
        override fun read(b: ByteArray, off: Int, len: Int): Int = super.read(b, off, len).also { count(it) }
    }

    companion object {
        private const val TAG = "NoorWatchApk"
        private const val OPEN_LIMIT_MS = 30_000L
        /** Over Bluetooth the watch app (about 12 MB) takes minutes; over the watch's Wi-Fi, seconds. */
        private const val SEND_LIMIT_MS = 20 * 60_000L
        private const val ABORTED = 1
    }
}
