package com.noor.alerts

import android.media.AudioManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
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
 * (26 December 2026) Android 15's first release refuses the sound's focus to an Adhan its alarm started: it sounds, and another
 * app's music plays on under it. The ringing screen, once in front, has the right to it: then it is asked for again; never
 * when it was given at once, and never for a sound that is over. (On Android itself: volume_keys.sh, "screen".)
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class FocusAskedAgainTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val audio get() = shadowOf(app.getSystemService(AudioManager::class.java))
    private val file = File("/data/ok/adhan.ogg")
    private var result: PlayResult? = null

    private fun play(answer: Int): AlertPlayer {
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        audio.setNextFocusRequestResponse(answer)
        return AlertPlayer(app).also { p -> p.play(SoundSource.LocalFile(file), 80, 0, maxSeconds = 0) { result = it }; ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS) }
    }

    @Test fun refusedAtFirstItIsAskedForAgainUntilItIsGiven() {
        val player = play(AudioManager.AUDIOFOCUS_REQUEST_FAILED)
        assertTrue("it sounds all the same", player.isPlaying)
        val first = audio.lastAudioFocusRequest
        player.askFocusAgain()
        val second = audio.lastAudioFocusRequest
        assertNotSame("not asked again", first, second)
        audio.setNextFocusRequestResponse(AudioManager.AUDIOFOCUS_REQUEST_GRANTED); player.askFocusAgain()
        val third = audio.lastAudioFocusRequest
        assertNotSame("asked only once more", second, third)
        player.askFocusAgain(); assertSame("asked again though it has it", third, audio.lastAudioFocusRequest)
        assertTrue(player.isPlaying)
        player.stop()
        assertSame("the other app's sound is not given back", third.audioFocusRequest, audio.lastAbandonedAudioFocusRequest)
        assertEquals(1, Regex("focus granted at \\d+ s, asked again").findAll(result!!.report!!).count())
        assertTrue(result!!.report, result!!.report!!.startsWith("focus refused"))
        player.askFocusAgain(); assertSame("asked for a sound that is over", third, audio.lastAudioFocusRequest)
    }

    @Test fun givenAtOnceItIsNotAskedForAgain() {
        val player = play(AudioManager.AUDIOFOCUS_REQUEST_GRANTED); val first = audio.lastAudioFocusRequest
        player.askFocusAgain(); assertSame(first, audio.lastAudioFocusRequest); player.stop()
    }
}
