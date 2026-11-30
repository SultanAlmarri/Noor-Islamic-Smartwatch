package com.noor.alerts

import android.content.Context
import android.media.AudioManager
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
 * (0.33 bug hunt) A preview in the app gives way when another sound takes the audio: a prayer's Adhan that came while a
 * preview played was heard twice over (the preview went on under it). The Adhan itself keeps sounding when something
 * else takes the audio (a notification, music), as before; only a call stops it. A notification's short duck stops
 * neither.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class PreviewYieldsTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp

    private fun playing(yields: Boolean): Pair<AlertPlayer, () -> PlayResult?> {
        val file = File("/data/ok/adhan_full.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        val player = AlertPlayer(app, yields = yields)
        var result: PlayResult? = null
        player.play(SoundSource.LocalFile(file), 80, 0, maxSeconds = 0) { result = it }
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertTrue(player.isPlaying)
        return player to { result }
    }

    private fun focusChange(change: Int) {
        val am = app.getSystemService(Context.AUDIO_SERVICE) as AudioManager
        val req = shadowOf(am).lastAudioFocusRequest
        assertNotNull(req)
        req!!.listener.onAudioFocusChange(change)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }

    @Test fun aPreviewGivesWayTheAdhanDoesNot() {
        // A preview: a notification's duck leaves it; the Adhan's (or music's) taking the audio stops it.
        val (preview, previewEnd) = playing(yields = true)
        focusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK)
        assertTrue("a duck stopped the preview", preview.isPlaying)
        focusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        assertFalse("the preview went on under the Adhan", preview.isPlaying)
        assertTrue(previewEnd()!!.report!!.contains("another sound took over"))

        // The Adhan: plays on, as before.
        val (adhan, _) = playing(yields = false)
        focusChange(AudioManager.AUDIOFOCUS_LOSS_TRANSIENT)
        focusChange(AudioManager.AUDIOFOCUS_LOSS)
        assertTrue("the Adhan stopped for another sound", adhan.isPlaying)
        adhan.stop()
    }
}
