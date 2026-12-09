package com.noor.app.data

import android.content.Context
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.ByteArrayOutputStream
import java.io.InputStream

/**
 * (0.33 bug hunt, found by the watch's helper) A full Adhan sent to the watch and cut short (its 120 s limit, an error
 * part way) was ended as if whole: the stream to the watch was closed however the copy ended, the watch stored the part
 * as the whole file and reported having it, and the phone never sent it again, so the Adhan stopped part way at the
 * prayer. Now the file is ended only when all of it has gone; cut short, the channel is closed instead (the watch keeps
 * nothing whole from it), and the send is remembered and made again next time whatever the watch reports.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WatchSoundTransferTest {
    /** A stream that records whether it was closed (closing it is what tells the watch the file is whole). */
    private open class Out : ByteArrayOutputStream() { var closed = false; override fun close() { closed = true; super.close() } }

    @Test fun aSendCutShortIsNotEndedAndIsSentAgain() = runBlocking {
        val file = ByteArray(300_000) { (it % 251).toByte() }

        // Whole: every byte, then the end.
        val ok = Out(); var aborted = false
        WatchSoundSender.transfer({ file.inputStream() }, ok, 10_000) { aborted = true }
        assertArrayEquals(file, ok.toByteArray()); assertTrue(ok.closed); assertFalse(aborted)

        // An error part way: not ended, the channel closed instead, the error passed on.
        val broken = Out(); aborted = false
        val failing = object : InputStream() {
            var n = 0
            override fun read(): Int { if (n++ > 100_000) throw java.io.IOException("cut"); return 1 }
        }
        val e = runCatching { WatchSoundSender.transfer({ failing }, broken, 10_000) { aborted = true } }.exceptionOrNull()
        assertTrue(e is java.io.IOException); assertFalse("a broken send was ended as whole", broken.closed); assertTrue(aborted)

        // The limit passed (a slow link): not ended either.
        val slow = Out(); aborted = false
        val trickle = object : InputStream() {
            var n = 0
            override fun read(): Int { if (n++ % 1000 == 0) Thread.sleep(20); return if (n > 200_000) -1 else 2 }
        }
        val t = runCatching { WatchSoundSender.transfer({ trickle }, slow, 300) { aborted = true } }.exceptionOrNull()
        assertTrue(t is kotlinx.coroutines.TimeoutCancellationException)
        assertFalse("a send stopped by its limit was ended as whole", slow.closed); assertTrue(aborted)

        // (0.36) The stream of a send cut short is let go of, but only once the channel is closed as cut short (closed
        // first, it would tell the watch the file is whole); if the channel could not be closed, it is left alone.
        val order = ArrayList<String>()
        val released = object : Out() { override fun close() { order += "stream"; super.close() } }
        WatchSoundSender.releaseAfterAbort({ order += "channel" }, released)
        assertEquals(listOf("channel", "stream"), order); assertTrue(released.closed)
        val kept = Out()
        WatchSoundSender.releaseAfterAbort({ throw java.io.IOException("no channel") }, kept)
        assertFalse("the channel could not be closed: the stream is not ended", kept.closed)
        WatchSoundSender.releaseAfterAbort({ }, null)

        // What was begun and not finished is sent again whatever the watch reports, per watch, until it goes whole.
        val prefs = RuntimeEnvironment.getApplication().getSharedPreferences("noor_watch_sounds_test", Context.MODE_PRIVATE)
        val pending = WatchSoundSender.Pending(prefs)
        pending.add("watchA", "adhan.madinah")
        val want = setOf("adhan.madinah", "custom.a")
        val have = setOf("adhan.madinah", "custom.a") // the watch reports the cut-off file as held
        assertEquals(setOf("adhan.madinah"), WatchSoundSender.toSend(want, have, pending.of("watchA")))
        assertEquals(emptySet<String>(), WatchSoundSender.toSend(want, have, pending.of("watchB")))
        // Kept on the phone (Minhad ended meanwhile).
        assertEquals(setOf("adhan.madinah"), WatchSoundSender.Pending(prefs).of("watchA"))
        pending.remove("watchA", "adhan.madinah")
        assertEquals(emptySet<String>(), WatchSoundSender.toSend(want, have, pending.of("watchA")))
    }
}
