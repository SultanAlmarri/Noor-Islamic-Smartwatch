package com.noor.alerts

import android.app.ForegroundServiceStartNotAllowedException
import android.app.Notification
import android.app.NotificationManager
import android.app.Service
import com.noor.prayer.Prayer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.ShadowService
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/** Android refusing the foreground, as Android 15 does ([ForegroundRefusedTest]), while [refuse]. */
@Implements(Service::class)
class RefusingService : ShadowService() {
    @Implementation
    override fun startForeground(id: Int, notification: Notification?, foregroundServiceType: Int) {
        if (refuse) throw ForegroundServiceStartNotAllowedException("FGS type mediaPlayback not allowed to start from BOOT_COMPLETED!")
        super.startForeground(id, notification, foregroundServiceType)
    }
    companion object { var refuse = false }
}

/**
 * (25 December 2026, a defect found here) From Android 15 a media-playback service may not go to the foreground in the 20
 * seconds after a restart's broadcast: startForegroundService is allowed, then startForeground itself throws
 * (ActiveServices.shouldAllowBootCompletedStart; the alarm's own allowance is shorter than the restart's, so the
 * restart's is the one that counts, FgsTempAllowList.add). A prayer that came while the phone was restarting (or in
 * those seconds) is delivered just then. The refusal was not caught: Minhad was closed by Android, with no Adhan, no
 * notification, and "starting" in the history. Now Android plays the backup Adhan, as when it refuses the start itself.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34], shadows = [RefusingService::class])
class ForegroundRefusedTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)

    @Before fun begin() { nothingPlaying(); AlertLog.clear(app); AlertNotifications.ensureChannels(app); RefusingService.refuse = true }
    @After fun end() { RefusingService.refuse = false; nothingPlaying() }

    private fun nothingPlaying() {
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as kotlinx.coroutines.flow.MutableStateFlow<AdhanService.Playing?>).value = null
    }

    private fun sound(name: String): SoundSource.LocalFile {
        val f = File("/data/ok/$name.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(180_000, 0))
        return SoundSource.LocalFile(f)
    }

    private fun adhan(p: Prayer, logId: Long) = PlayRequest(
        notificationId = AlertNotifications.idFor(p), title = "Time for ${p.en}", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop", source = sound("adhan_${p.name}"),
        volumePercent = 80, gradualSeconds = 0, maxSeconds = 0, vibrate = true, keepNotification = true, logId = logId, fallback = null, fallbackNote = "fallback", failedNote = "failed")

    private fun alarm(id: Int) = PlayRequest(
        notificationId = AlertNotifications.alarmId(id), title = "30 minutes before Fajr", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop", source = sound("ring"),
        volumePercent = 100, gradualSeconds = 0, maxSeconds = 600, vibrate = true, keepNotification = false, alarmId = id, snoozeMinutes = 10, loop = true,
        failedNote = "failed", snoozeLabel = "Snooze 10 min", alarmDate = "2027-03-01")

    private fun title(n: Notification) = n.extras.getCharSequence("android.title").toString()

    @Test fun aRefusedForegroundGivesTheBackupNotACrash() {
        // A prayer: the backup Adhan, and the history says so.
        AlertLog.add(app, AlertRecord(1L, Prayer.FAJR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        val c = Robolectric.buildService(AdhanService::class.java).create()
        c.get().onStartCommand(adhan(Prayer.FAJR, 1L).toIntent(app), 0, 1)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertEquals("Time for Fajr", title(shadowOf(nm).allNotifications.single { it.channelId == AlertNotifications.CHANNEL_BACKUP }))
        val r = AlertLog.all(app).single { it.id == 1L }
        assertEquals(AlertOutcome.BACKUP_SOUND, r.outcome)
        assertTrue(r.detail, r.detail!!.contains("ForegroundServiceStartNotAllowedException"))
        assertNull(AdhanService.nowPlaying.value)
        assertTrue("the service is ended", shadowOf(c.get()).isStoppedBySelf)
        c.destroy()

        // One of the user's alarms: the alarms' backup, never an Adhan.
        nm.cancelAll()
        val c2 = Robolectric.buildService(AdhanService::class.java).create()
        c2.get().onStartCommand(alarm(3).toIntent(app), 0, 1)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertEquals("30 minutes before Fajr", title(shadowOf(nm).allNotifications.single()))
        assertEquals(AlertNotifications.CHANNEL_ALARM_BACKUP, shadowOf(nm).allNotifications.single().channelId)
        assertNull(AdhanService.nowPlaying.value)
        c2.destroy()
    }

    @Test fun whatSoundsAlreadyGoesOn() {
        // Refused while an Adhan sounds (the foreground asked for again for an alarm that comes meanwhile): the Adhan goes
        // on and the alarm is a notification, as ever.
        RefusingService.refuse = false
        val c = Robolectric.buildService(AdhanService::class.java).create()
        c.get().onStartCommand(adhan(Prayer.FAJR, 0L).toIntent(app), 0, 1)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertEquals("Time for Fajr", AdhanService.nowPlaying.value?.title)
        RefusingService.refuse = true
        c.get().onStartCommand(alarm(4).toIntent(app), 0, 2)
        ShadowLooper.idleMainLooper(3, TimeUnit.SECONDS)
        assertEquals("Time for Fajr", AdhanService.nowPlaying.value?.title)
        assertTrue(shadowOf(nm).allNotifications.any { it.channelId == AlertNotifications.CHANNEL_NOTIFY && title(it) == "30 minutes before Fajr" })
        c.destroy()
    }
}
