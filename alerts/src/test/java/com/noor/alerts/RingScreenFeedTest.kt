package com.noor.alerts

import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * (0.33) What the phone's ringing screen reads from the service, and only reads: which prayer sounds, what was asked to
 * play, its rise, its limit, an alarm's Snooze, and where the player is in the sound. None of it is there once the
 * sound is over.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class RingScreenFeedTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp

    @Test fun theScreenIsToldWhatSoundsAndWhereItIs() {
        assertNull(AdhanService.progress)
        assertNull(AdhanService.nowPlaying.value)
        val file = File("/data/ok/adhan_makkah.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))

        // The Adhan of Maghrib, a recording of the user's, rising over ten seconds, stopped after a minute.
        val adhan = PlayRequest(AlertNotifications.idFor(Prayer.MAGHRIB), "Time for Maghrib", "5:33 PM · Dubai", 1_000L, "Makkah", "Stop",
            SoundSource.LocalFile(file), volumePercent = 80, gradualSeconds = 10, maxSeconds = 60, vibrate = false, keepNotification = true)
        val first = Robolectric.buildService(AdhanService::class.java, adhan.toIntent(app)).create().startCommand(0, 1)
        var p = AdhanService.nowPlaying.value!!
        assertEquals(Prayer.MAGHRIB, p.prayer)
        assertEquals(0, p.alarmId)
        assertEquals(file.absolutePath, p.file)
        assertNull(p.asset)
        assertEquals(10, p.gradualSeconds)
        assertEquals(60, p.maxSeconds)
        assertFalse(p.loop)
        assertEquals(0, p.snoozeMinutes)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        val at = AdhanService.progress!!
        assertEquals(180_000, at.durationMs)
        assertTrue("the player's place is read as it goes (${at.positionMs} ms)", at.positionMs in 1..3_500)
        first.destroy()
        assertNull(AdhanService.progress)
        assertNull(AdhanService.nowPlaying.value)

        // One of the user's alarms, played over and over, Snooze 10 minutes: no prayer.
        val ring = File("/data/ok/ring.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(ring.absolutePath), ShadowMediaPlayer.MediaInfo(9_000, 0))
        val alarm = PlayRequest(AlertNotifications.alarmId(3), "25 minutes before Fajr", "Fajr 5:12 AM · Dubai", 2_000L, null, "Stop",
            SoundSource.LocalFile(ring), volumePercent = 100, gradualSeconds = 0, maxSeconds = 600, vibrate = false, keepNotification = false,
            alarmId = 3, snoozeMinutes = 10, loop = true, snoozeLabel = "Snooze 10 min")
        val second = Robolectric.buildService(AdhanService::class.java, alarm.toIntent(app)).create().startCommand(0, 1)
        p = AdhanService.nowPlaying.value!!
        assertNull(p.prayer)
        assertEquals(3, p.alarmId)
        assertEquals(ring.absolutePath, p.file)
        assertTrue(p.loop)
        assertEquals(10, p.snoozeMinutes)
        assertEquals("Snooze 10 min", p.snoozeLabel)
        second.destroy()
        assertNull(AdhanService.nowPlaying.value)
    }
}
