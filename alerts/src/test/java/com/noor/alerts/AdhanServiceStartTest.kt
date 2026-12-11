package com.noor.alerts

import android.app.NotificationManager
import android.content.Context
import android.media.AudioManager
import android.media.MediaPlayer
import com.noor.prayer.Prayer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * (Bug hunt, 11 December 2026: an ANR at Asr on a starved emulator, "executing service AdhanService, waited 21203ms".)
 *
 * 1 · Android allows the service's onCreate and onStartCommand 20 seconds together. The notification went up in time,
 * but the sound was then set up inside onStartCommand: the alarm volume (a dozen calls to Android's audio service and
 * two writes to the disk), audio focus and the player's opening, more than 16 seconds on that emulator. Now
 * onStartCommand puts the service in the foreground and returns; the sound starts in the next message.
 *
 * 2 · The emulator's decoder then failed four times in a row before any sound came out. Each failure was "recovered" as
 * though the Adhan had been sounding, and the history said it played for 3.5 minutes; neither the fallback nor
 * Android's backup Adhan came. Now only a sound whose place has moved counts as heard; a failure before goes on to the
 * fallback, then the backup, and the history says what happened.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AdhanServiceStartTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val audio get() = app.getSystemService(AudioManager::class.java)

    @Before fun nothingPlaying() {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as kotlinx.coroutines.flow.MutableStateFlow<AdhanService.Playing?>).value = null
    }

    @After fun reset() { AlarmVolume.fixedForTests = null }

    private fun sound(name: String, seconds: Int = 180): SoundSource.LocalFile {
        val f = File("/data/ok/$name.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(seconds * 1000, 0))
        return SoundSource.LocalFile(f)
    }

    private fun asr(source: SoundSource, logId: Long = 0L, fallback: SoundSource? = null) = PlayRequest(
        notificationId = AlertNotifications.idFor(Prayer.ASR), title = "Time for Asr", body = "3:16 PM · Dubai", atMs = 0L, detail = null,
        stopLabel = "Stop", source = source, volumePercent = 60, gradualSeconds = 0, maxSeconds = 0, vibrate = false, keepNotification = true,
        logId = logId, fallback = fallback, fallbackNote = "fallback note", failedNote = "failed note")

    private fun mediaPlayerOf(p: AlertPlayer): MediaPlayer? =
        AlertPlayer::class.java.getDeclaredField("player").apply { isAccessible = true }.get(p) as MediaPlayer?

    private fun mediaPlayer(s: AdhanService): MediaPlayer? =
        mediaPlayerOf(AdhanService::class.java.getDeclaredField("player").apply { isAccessible = true }.get(s) as AlertPlayer)

    /**
     * Runs the main thread on until [s]'s player holds a MediaPlayer other than [not] that has been told to start, with
     * as little time passing as can be (the service waits for the foreground in steps of 50 ms): its place has not moved.
     */
    private fun untilStarted(s: AdhanService, not: MediaPlayer? = null): MediaPlayer {
        ShadowLooper.idleMainLooper()
        repeat(40) {
            val mp = mediaPlayer(s)
            if (mp != null && mp !== not && shadowOf(mp).state == ShadowMediaPlayer.State.STARTED) return mp
            ShadowLooper.idleMainLooper(50, TimeUnit.MILLISECONDS)
        }
        throw AssertionError("the player was not started")
    }

    @Test fun onStartCommandShowsTheNotificationAndLeavesTheSoundToTheNextMessage() {
        AlarmVolume.fixedForTests = false
        val volumes = app.createDeviceProtectedStorageContext().getSharedPreferences(AlarmVolume.PREFS, Context.MODE_PRIVATE)
        val c = Robolectric.buildService(AdhanService::class.java).create()
        val service = c.get()
        service.onStartCommand(asr(sound("adhan_asr")).toIntent(app), 0, 1)

        // onStartCommand has returned: the service is in the foreground, with the Adhan's notification and Stop...
        assertEquals(AlertNotifications.ID_PLAYING, shadowOf(service).lastForegroundNotificationId)
        assertEquals(AlertNotifications.CHANNEL_ADHAN, shadowOf(service).lastForegroundNotification.channelId)
        assertEquals("Time for Asr", AdhanService.nowPlaying.value?.title)
        // ...and nothing of the sound's setting up was done inside it.
        assertNull("audio focus was asked inside onStartCommand", shadowOf(audio).lastAudioFocusRequest)
        assertFalse("the alarm volume was written down inside onStartCommand", volumes.contains("original"))
        assertNull("the player was opened inside onStartCommand", mediaPlayer(service))

        // The next message starts the sound.
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertNotNull(shadowOf(audio).lastAudioFocusRequest)
        assertTrue(volumes.contains("original"))
        assertNotNull(AdhanService.progress)
        c.destroy()
    }

    @Test fun stopBetweenTheNotificationAndTheSoundEndsIt() {
        AlertLog.clear(app)
        AlertLog.add(app, AlertRecord(21L, Prayer.ASR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        val c = Robolectric.buildService(AdhanService::class.java).create()
        val service = c.get()
        service.onStartCommand(asr(sound("adhan_asr2"), logId = 21L).toIntent(app), 0, 1)
        service.onStartCommand(android.content.Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_STOP), 0, 2)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertNull("no sound after Stop", mediaPlayer(service))
        assertNull(AdhanService.nowPlaying.value)
        val r = AlertLog.all(app).single { it.id == 21L }
        assertEquals(AlertOutcome.PLAYED, r.outcome)
        assertTrue(r.stoppedByUser)
        assertEquals(0L, r.playedMs)
        c.destroy()
    }

    @Test fun aDecoderThatFailsBeforeAnySoundIsNothingHeard() {
        // The player alone: told to start, the decoder fails before its place has moved: nothing heard, no recovery.
        val player = AlertPlayer(app)
        var result: PlayResult? = null
        player.play(sound("adhan_fails"), 80, 0, 0) { result = it }
        ShadowLooper.idleMainLooper()
        val mp = mediaPlayerOf(player)!!
        assertEquals(ShadowMediaPlayer.State.STARTED, shadowOf(mp).state)
        assertEquals(0, mp.currentPosition)
        assertEquals(0L, player.playedMs)
        shadowOf(mp).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, Int.MIN_VALUE)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertFalse("not recovered as if it had been sounding", player.isPlaying)
        val r = result!!
        assertFalse(r.played)
        assertEquals(0L, r.playedMs)
        assertTrue(r.error, r.error!!.contains("before any sound came out"))

        // Heard (its place has moved), then an error: recovered where it was, as before.
        var again: PlayResult? = null
        player.play(sound("adhan_heard"), 80, 0, 0) { again = it }
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertTrue(player.playedMs > 0)
        shadowOf(mediaPlayerOf(player)!!).invokeErrorListener(MediaPlayer.MEDIA_ERROR_SERVER_DIED, 0)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertTrue("recovered", player.isPlaying)
        assertNull(again)
        player.stop()
        assertTrue(again!!.played)
    }

    @Test fun aDecoderThatFailsBeforeAnySoundGoesToTheFallbackThenTheBackup() {
        val nm = app.getSystemService(NotificationManager::class.java)
        AlertLog.clear(app)

        // 1 · The chosen Adhan's decoder fails before any sound: Noor's short Adhan plays instead, and the history says so.
        AlertLog.add(app, AlertRecord(31L, Prayer.ASR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        val c = Robolectric.buildService(AdhanService::class.java).create()
        val service = c.get()
        service.onStartCommand(asr(sound("chosen"), logId = 31L, fallback = sound("default_short", 3)).toIntent(app), 0, 1)
        val chosen = untilStarted(service)
        shadowOf(chosen).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, Int.MIN_VALUE)
        val fallback = untilStarted(service, not = chosen)
        assertNotSame(chosen, fallback)
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS)
        val fb = AlertLog.all(app).single { it.id == 31L }
        assertEquals(AlertOutcome.PLAYED_FALLBACK, fb.outcome)
        assertTrue("the fallback sounded for a while", fb.playedMs > 0)
        assertTrue(fb.detail, fb.detail!!.startsWith("chosen sound: player error 1/${Int.MIN_VALUE} before any sound came out"))
        c.destroy()

        // 2 · The fallback's decoder fails too: Android's backup Adhan, with its notification, and the history says so.
        nm.cancelAll()
        AlertLog.add(app, AlertRecord(32L, Prayer.ASR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        val c2 = Robolectric.buildService(AdhanService::class.java).create()
        val service2 = c2.get()
        service2.onStartCommand(asr(sound("chosen2"), logId = 32L, fallback = sound("default_short2", 3)).toIntent(app), 0, 1)
        val chosen2 = untilStarted(service2)
        shadowOf(chosen2).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, Int.MIN_VALUE)
        val fallback2 = untilStarted(service2, not = chosen2)
        shadowOf(fallback2).invokeErrorListener(MediaPlayer.MEDIA_ERROR_UNKNOWN, -38)
        ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        assertNull(mediaPlayer(service2))
        val backup = AlertLog.all(app).single { it.id == 32L }
        assertEquals(AlertOutcome.BACKUP_SOUND, backup.outcome)
        assertEquals(0L, backup.playedMs)
        assertTrue(backup.detail, backup.detail!!.contains("before any sound came out"))
        assertTrue(shadowOf(nm).allNotifications.any { it.channelId == AlertNotifications.CHANNEL_BACKUP })
        c2.destroy()
    }
}
