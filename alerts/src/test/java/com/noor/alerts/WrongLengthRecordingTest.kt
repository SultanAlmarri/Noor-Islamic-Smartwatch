package com.noor.alerts

import android.media.MediaPlayer
import android.os.Looper
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * (25 December 2026, a defect found on emulator-5558) An mp3 of the user's without the header that says how long it is
 * (one cut with a sound editor, say) has a length Android guesses from its first moments, often far too long. Such a
 * recording runs to its end and "completes" long before that length: it was taken as cut off by the system and opened
 * again three times, so the end of the Adhan was heard again and again (a 40 s file: 42 s, then its last 6, 4 and 2).
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class WrongLengthRecordingTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val real = AlertPlayer.lastSoundMs

    @After fun putBack() { AlertPlayer.lastSoundMs = real }

    private fun mediaPlayerOf(p: AlertPlayer): MediaPlayer? =
        AlertPlayer::class.java.getDeclaredField("player").apply { isAccessible = true }.get(p) as MediaPlayer?

    /** What the player does (from its other thread too) for up to two seconds, or until [done]. */
    private fun settle(done: () -> Boolean) {
        val until = System.currentTimeMillis() + 2_000
        while (!done() && System.currentTimeMillis() < until) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(5) }
    }

    /** A recording said to be 160 s long that completes at 40 s, its last sound at [lastMs]: the player before and after, and the result. */
    private fun completesAt40(name: String, lastMs: Long?): Triple<MediaPlayer, AlertPlayer, () -> PlayResult?> {
        AlertPlayer.lastSoundMs = { lastMs }
        val file = File("/data/ok/$name.mp3")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file.absolutePath), ShadowMediaPlayer.MediaInfo(160_000, 0))
        val player = AlertPlayer(app)
        var result: PlayResult? = null
        player.play(SoundSource.LocalFile(file), 80, 0, maxSeconds = 0) { result = it }
        ShadowLooper.idleMainLooper(40, TimeUnit.SECONDS)
        val first = mediaPlayerOf(player)!!
        shadowOf(first).invokeCompletionListener()
        return Triple(first, player) { result }
    }

    @Test fun aRecordingShorterThanItsStatedLengthEndsAtItsEnd() {
        val (first, player, result) = completesAt40("cut", lastMs = 39_980L)
        settle { result() != null || mediaPlayerOf(player) !== first }
        assertNull("not opened again: it had run to its end", mediaPlayerOf(player))
        assertNotNull(result())
        assertTrue(result()!!.played)
        assertTrue(result()!!.report, result()!!.report!!.contains("completed"))
    }

    @Test fun oneReallyCutOffGoesOnFromThere() {
        for ((name, last) in listOf("cut_off" to 159_900L, "unreadable" to null)) {
            val (first, player, result) = completesAt40(name, last)
            settle { mediaPlayerOf(player) !== first }
            assertNull(name, result())
            assertNotSame(name, first, mediaPlayerOf(player))
            ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
            assertTrue("$name: from where it was", mediaPlayerOf(player)!!.currentPosition >= 40_000)
            player.stop(notify = false)
        }
    }

    @Test fun aStopWhileItIsLookedAtIsAStop() {
        val (_, player, result) = completesAt40("stopped", lastMs = 39_980L)
        if (result() == null) player.stop()
        settle { false }
        assertNull(mediaPlayerOf(player))
        assertNotNull(result())
    }
}
