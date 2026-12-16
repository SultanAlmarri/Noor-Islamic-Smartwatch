package com.noor.alerts

import android.provider.Settings
import com.noor.prayer.Prayer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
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
 * (Wear alerts audit, 16 December 2026) In Wear's theater mode Android mutes Noor's sound (its "play audio" app op): the
 * player ran to the end and the history said "played" at alarm volume 0, though nothing was heard. It now says the alert
 * was quiet, muted by theater mode. Without theater mode the history is as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class TheaterModeHistoryTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp

    @Before fun nothingPlaying() {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as kotlinx.coroutines.flow.MutableStateFlow<AdhanService.Playing?>).value = null
        AlarmVolume.fixedForTests = false
    }

    @After fun reset() {
        AlarmVolume.fixedForTests = null
        Settings.Global.putInt(app.contentResolver, "theater_mode_on", 0)
    }

    private fun playToTheEnd(logId: Long, name: String): AlertRecord {
        AlertLog.add(app, AlertRecord(logId, Prayer.FAJR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        val f = File("/data/ok/$name.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(3_000, 0))
        val req = PlayRequest(
            notificationId = AlertNotifications.idFor(Prayer.FAJR), title = "Time for Fajr", body = "5:31 AM · Dubai", atMs = 0L,
            detail = null, stopLabel = "Stop", source = SoundSource.LocalFile(f), volumePercent = 60, gradualSeconds = 0,
            maxSeconds = 0, vibrate = false, keepNotification = true, logId = logId, fallback = null, fallbackNote = null,
            failedNote = null,
        )
        val c = Robolectric.buildService(AdhanService::class.java).create()
        c.get().onStartCommand(req.toIntent(app), 0, 1)
        ShadowLooper.idleMainLooper(10, TimeUnit.SECONDS)
        c.destroy()
        return AlertLog.all(app).single { it.id == logId }
    }

    @Test fun anAdhanInTheaterModeIsRecordedAsMutedByIt() {
        AlertLog.clear(app)
        Settings.Global.putInt(app.contentResolver, "theater_mode_on", 1)
        val r = playToTheEnd(41L, "theater_fajr")
        assertEquals(AlertOutcome.QUIET_BY_CHOICE, r.outcome)
        assertTrue(r.detail, r.detail!!.startsWith(AdhanService.THEATER_MUTED))
    }

    @Test fun withoutTheaterModeItIsRecordedAsPlayed() {
        AlertLog.clear(app)
        val r = playToTheEnd(42L, "plain_fajr")
        assertEquals(AlertOutcome.PLAYED, r.outcome)
        assertTrue(r.detail, r.detail?.contains(AdhanService.THEATER_MUTED) != true)
    }

    @Test fun onlyAPlayedRecordChanges() {
        val played = AlertRecord(1L, Prayer.ASR, false, 0L, 0L, AlertOutcome.PLAYED, "adhan.x", playedMs = 180_000)
        assertEquals(played, AdhanService.mutedByTheater(played, muted = false))
        val muted = AdhanService.mutedByTheater(played.copy(detail = "volume 0"), muted = true)
        assertEquals(AlertOutcome.QUIET_BY_CHOICE, muted.outcome)
        assertEquals("muted by theater mode; volume 0", muted.detail)
        val backup = played.copy(outcome = AlertOutcome.BACKUP_SOUND)
        assertEquals(backup, AdhanService.mutedByTheater(backup, muted = true))
    }
}
