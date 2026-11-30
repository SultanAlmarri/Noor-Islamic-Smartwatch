package com.noor.wear

import com.google.android.gms.wearable.ChannelClient
import com.noor.wear.data.ReceivedSounds
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/**
 * (0.33 bug hunt) A sound the phone sent and cut short is not kept as the whole sound. Until 0.32 the watch kept
 * whatever came before the stream ended, and reported the sound as held, so the phone never sent it again and the Adhan
 * stopped part way at the prayer. Refused now: a file whose channel the phone closed instead of ending it (a phone from
 * 0.33 on does that, with an error code, when a send is cut short), and an Ogg file whose last page is not whole or not
 * marked as the end of the stream (every recording Minhad sends is Ogg: this also catches the part an older phone
 * ended as if whole). Whole files, every one of the watch's own recordings among them, are kept as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ReceivedWholeTest {
    @Test fun aCutShortSoundIsNotKept() {
        val app = RuntimeEnvironment.getApplication()
        val dir = File(app.cacheDir, "whole").apply { mkdirs() }
        val normal = ChannelClient.ChannelCallback.CLOSE_REASON_NORMAL
        // Every Ogg recording the watch carries, whole: kept, whether the end was said or not.
        val names = app.assets.list("sounds").orEmpty().filter { it.endsWith(".ogg") }
        assertTrue(names.size >= 10)
        for (n in names) {
            val bytes = app.assets.open("sounds/$n").use { it.readBytes() }
            val f = File(dir, n).apply { writeBytes(bytes) }
            assertTrue("$n whole", ReceivedSounds.whole(f, "ogg", normal))
            assertTrue("$n whole, end not said", ReceivedSounds.whole(f, "ogg", null))
            // Closed by the phone rather than ended: refused, whole or not.
            assertTrue("$n closed by the phone after the whole file", ReceivedSounds.whole(f, "ogg", ChannelClient.ChannelCallback.CLOSE_REASON_REMOTE_CLOSE))
            assertFalse("$n cut short by the phone (its error code)", ReceivedSounds.whole(f, "ogg", ReceivedSounds.CUT_SHORT_FOR_TEST))
            assertFalse("$n disconnected", ReceivedSounds.whole(f, "ogg", ChannelClient.ChannelCallback.CLOSE_REASON_DISCONNECTED))
            // Cut at a third, at a half, nine tenths, and one byte short: refused, even when ended as if whole.
            for (k in listOf(bytes.size / 3, bytes.size / 2, bytes.size * 9 / 10, bytes.size - 1)) {
                val cut = File(dir, "cut_$n").apply { writeBytes(bytes.copyOf(k)) }
                assertFalse("$n cut at $k of ${bytes.size}", ReceivedSounds.whole(cut, "ogg", normal))
            }
        }
        // Another format cannot be checked: kept when ended normally, as before; refused when closed instead.
        val mp3 = File(dir, "x.mp3").apply { writeBytes(ByteArray(5000) { 1 }) }
        assertTrue(ReceivedSounds.whole(mp3, "mp3", normal))
        assertTrue(ReceivedSounds.whole(mp3, "mp3", null))
        assertTrue(ReceivedSounds.whole(mp3, "mp3", ChannelClient.ChannelCallback.CLOSE_REASON_REMOTE_CLOSE))
        assertFalse(ReceivedSounds.whole(mp3, "mp3", ReceivedSounds.CUT_SHORT_FOR_TEST))
        assertFalse(ReceivedSounds.whole(mp3, "mp3", ChannelClient.ChannelCallback.CLOSE_REASON_DISCONNECTED))
        dir.deleteRecursively()
    }
}
