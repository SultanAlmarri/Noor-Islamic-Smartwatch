package com.noor.alerts

import android.media.MediaPlayer
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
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
 * (0.32 bug hunt) A sound's time limit holds however many times the player is recovered. Until 0.31 a recovery opened
 * the new player with no limit and passed that on, so after a second player error (the media server restarting, say)
 * an alarm's 10 minutes or an Adhan's "Stop after" no longer applied: it rang until stopped by hand.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class PlayerLimitAfterRecoveryTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp

    private fun mediaPlayerOf(p: AlertPlayer): MediaPlayer =
        AlertPlayer::class.java.getDeclaredField("player").apply { isAccessible = true }.get(p) as MediaPlayer

    @Test fun theTimeLimitHoldsAfterTwoRecoveries() {
        val file = File("/data/ok/alarm_loop.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        val player = AlertPlayer(app)
        var result: PlayResult? = null
        player.play(SoundSource.LocalFile(file), 80, 0, maxSeconds = 30, loop = true) { result = it }
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertTrue(player.isPlaying)

        // Two player errors, a few seconds apart: each is recovered (the sound goes on where it was).
        shadowOf(mediaPlayerOf(player)).invokeErrorListener(MediaPlayer.MEDIA_ERROR_SERVER_DIED, 0)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertTrue("recovered once", player.isPlaying)
        shadowOf(mediaPlayerOf(player)).invokeErrorListener(MediaPlayer.MEDIA_ERROR_SERVER_DIED, 0)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertTrue("recovered twice", player.isPlaying)

        // The 30 s limit still ends it (with its 1.5 s fade), counted from the first start.
        ShadowLooper.idleMainLooper(40, TimeUnit.SECONDS)
        assertFalse("stopped by its time limit", player.isPlaying)
        assertNotNull(result)
        assertTrue(result!!.report, result!!.report!!.contains("time limit"))
    }
}
