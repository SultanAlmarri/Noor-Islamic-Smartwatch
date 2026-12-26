package com.noor.app.watchinstall

import android.content.Context
import android.net.Uri
import android.os.Parcel
import com.google.android.gms.common.api.GoogleApi
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.Wearable
import com.noor.app.data.PlayServices
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream

/** The Wear OS channel of this test, in the place of Google's. */
@Implements(value = Wearable::class, isInAndroidSdk = false)
class WearableWithAChannel {
    companion object {
        lateinit var client: ChannelClient
        @JvmStatic @Implementation fun getChannelClient(context: Context): ChannelClient = client
    }
}

/**
 * (26 December 2026) The watch app sent over Bluetooth and cut short: the channel is closed as cut short, and then the
 * stream is let go of, as with the sounds since 0.36 ([com.noor.app.data.WatchSoundSender.releaseAfterAbort]). Until then
 * it was left open: one file descriptor more with every send cut short, for as long as Minhad ran.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], instrumentedPackages = ["com.google.android.gms.wearable"], shadows = [WearableWithAChannel::class])
class WatchApkStreamTest {
    private val app get() = RuntimeEnvironment.getApplication()
    private val probe = PlayServices.probe
    /** What happened to the channel and its stream, in order. */
    private val done = java.util.concurrent.CopyOnWriteArrayList<String>()

    /** A stream to the watch that breaks after [breaksAt] bytes. */
    private inner class Out(private val breaksAt: Int) : OutputStream() {
        private var sent = 0
        override fun write(b: Int) { if (++sent > breaksAt) throw IOException("the watch is out of reach (test)") }
        override fun close() { done += "stream" }
    }

    private inner class Client(private val out: OutputStream) : ChannelClient(app as Context, GoogleApi.Settings.DEFAULT_SETTINGS) {
        private val channel = object : Channel {
            override fun getNodeId() = "watch"
            override fun getPath() = "/noor/apk"
            override fun describeContents() = 0
            override fun writeToParcel(p: Parcel, flags: Int) = Unit
        }
        override fun openChannel(node: String, path: String): Task<Channel> = Tasks.forResult(channel)
        override fun getOutputStream(c: Channel): Task<OutputStream> = Tasks.forResult(out)
        override fun close(c: Channel): Task<Void> { done += "channel"; return Tasks.forResult(null) }
        override fun close(c: Channel, code: Int): Task<Void> { done += "channel $code"; return Tasks.forResult(null) }
        override fun getInputStream(c: Channel): Task<InputStream> = throw UnsupportedOperationException()
        override fun receiveFile(c: Channel, uri: Uri, append: Boolean): Task<Void> = throw UnsupportedOperationException()
        override fun sendFile(c: Channel, uri: Uri): Task<Void> = throw UnsupportedOperationException()
        override fun sendFile(c: Channel, uri: Uri, from: Long, length: Long): Task<Void> = throw UnsupportedOperationException()
        override fun registerChannelCallback(cb: ChannelCallback): Task<Void> = throw UnsupportedOperationException()
        override fun registerChannelCallback(c: Channel, cb: ChannelCallback): Task<Void> = throw UnsupportedOperationException()
        override fun unregisterChannelCallback(cb: ChannelCallback): Task<Boolean> = throw UnsupportedOperationException()
        override fun unregisterChannelCallback(c: Channel, cb: ChannelCallback): Task<Boolean> = throw UnsupportedOperationException()
    }

    @Before fun aWatchInReach() { PlayServices.forget(); PlayServices.probe = { true } }
    @After fun end() { PlayServices.probe = probe; PlayServices.forget() }

    private fun send(breaksAt: Int): Boolean {
        val file = File.createTempFile("watch", ".apk").apply { writeBytes(ByteArray(300_000)); deleteOnExit() }
        val carried = CarriedWatchApp("com.noor.smartwatch", 1, "1", file.length(), "0".repeat(64), file)
        WearableWithAChannel.client = Client(Out(breaksAt))
        return runBlocking { WatchApkSender(app).send("watch", carried) {} }
    }

    @Test fun cutShortTheStreamIsLetGoOfAfterTheChannel() {
        assertEquals(false, send(breaksAt = 100_000))
        assertTrue("closed as cut short, not as whole: $done", done.first() == "channel 1")
        assertEquals("the stream is closed, once, and last: $done", listOf("stream"), done.dropWhile { it == "channel 1" })
    }

    @Test fun aWholeFileIsEndedByItsStream() {
        assertEquals(true, send(breaksAt = Int.MAX_VALUE))
        assertEquals(listOf("stream"), done.toList())
    }
}
