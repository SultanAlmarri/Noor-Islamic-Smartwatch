package com.noor.alerts

import android.app.NotificationManager
import android.media.AudioManager
import com.noor.prayer.Prayer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ServiceController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Alerts audit, 16 December 2026: an alert taking the place of one still sounding (Fajr's Adhan replacing a ringing
 * alarm) only updated the playing notification. Android 16 decides on a notification's full-screen screen when it is
 * posted, not when it is updated (SystemUI logged only "PEEK suppressed: device not in use"): with the alarm's screen put
 * away and the phone asleep, Fajr sounded with no screen, and so no Volume-down Stop. Now the one taking the place is
 * posted anew, under the other of the two playing ids (4100 and 4101),
 * the service in the foreground with it before the old one goes; Stop and Snooze act on whichever is current.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class PlayingReplacedPostsAnewTest {
    private val app get() = org.robolectric.RuntimeEnvironment.getApplication() as TestHostApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)

    @Before @After fun nothingPlaying() {
        SimPhone.reset(); app.getSystemService(AudioManager::class.java).mode = AudioManager.MODE_NORMAL
        @Suppress("UNCHECKED_CAST")
        (AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as kotlinx.coroutines.flow.MutableStateFlow<AdhanService.Playing?>).value = null
    }

    private fun sound(name: String, seconds: Int = 180): SoundSource.LocalFile {
        val f = File("/data/ok/$name.ogg")
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(f.absolutePath), ShadowMediaPlayer.MediaInfo(seconds * 1000, 0))
        return SoundSource.LocalFile(f)
    }

    private fun adhan(p: Prayer, logId: Long) = PlayRequest(
        notificationId = AlertNotifications.idFor(p), title = "Time for ${p.en}", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop",
        source = sound(p.name.lowercase()), volumePercent = 80, gradualSeconds = 0, maxSeconds = 0, vibrate = false, keepNotification = true,
        logId = logId, fallback = null, fallbackNote = "fallback", failedNote = "failed")

    private fun alarm(id: Int) = PlayRequest(
        notificationId = AlertNotifications.alarmId(id), title = "25 minutes before Fajr", body = "Dubai", atMs = 0L, detail = null, stopLabel = "Stop",
        source = sound("ring$id", 600), volumePercent = 100, gradualSeconds = 0, maxSeconds = 600, vibrate = false, keepNotification = false, alarmId = id,
        snoozeMinutes = 10, loop = true, snoozeLabel = "Snooze 10 min", alarmDate = "2027-03-01")

    private fun play(c: ServiceController<AdhanService>, req: PlayRequest, startId: Int) {
        c.get().onStartCommand(req.toIntent(app), 0, startId); ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
    }
    private fun action(c: ServiceController<AdhanService>, a: String, startId: Int) {
        c.get().onStartCommand(android.content.Intent(app, AdhanService::class.java).setAction(a), 0, startId); ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
    }
    private fun foregroundId(c: ServiceController<AdhanService>) = shadowOf(c.get()).lastForegroundNotificationId
    private fun title(id: Int) = shadowOf(nm).getNotification(id)?.extras?.getCharSequence("android.title")?.toString()
    private fun record(id: Long) = AlertLog.all(app).single { it.id == id }

    @Test fun anAlertTakingAnothersPlaceIsPostedAnewAndStopActsOnIt() {
        AlertLog.clear(app)
        AlertLog.add(app, AlertRecord(1, Prayer.FAJR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        AlertLog.add(app, AlertRecord(2, Prayer.DHUHR, false, 0L, 0L, AlertOutcome.STARTING, "adhan.x"))
        val c = Robolectric.buildService(AdhanService::class.java).create()

        // An alarm rings: in the foreground with the first playing id.
        play(c, alarm(7), 1)
        val first = foregroundId(c)
        assertEquals(AlertNotifications.ID_PLAYING, first)
        assertEquals("25 minutes before Fajr", title(first))

        // Fajr's Adhan takes its place: posted anew under the other id (a new notification, so Android decides on its
        // full-screen screen again), the service in the foreground with it, the alarm's playing notification gone.
        play(c, adhan(Prayer.FAJR, 1), 2)
        val second = foregroundId(c)
        assertNotEquals("posted anew, not an update of the alarm's", first, second)
        assertEquals("Time for Fajr", title(second))
        // (Its full-screen intent is AdhanFullScreenTest's and PlayingNotForceGroupedTest's: Robolectric's API 34 does
        // not grant full-screen intents.) It alerts, not "only once".
        assertEquals(0, shadowOf(nm).getNotification(second)!!.flags and android.app.Notification.FLAG_ONLY_ALERT_ONCE)
        assertNull("the alarm's playing notification is gone", shadowOf(nm).getNotification(first))
        assertTrue("the alarm cut short stays in the shade as a note",
            shadowOf(nm).allNotifications.any { it.channelId == AlertNotifications.CHANNEL_SILENT && it.extras.getCharSequence("android.title").toString() == "25 minutes before Fajr" })
        assertEquals("Time for Fajr", AdhanService.nowPlaying.value?.title)

        // Snooze (the alarm's, pressed as the Adhan took its place) ends nothing; Stop acts on what sounds now, the Adhan.
        action(c, AdhanService.ACTION_SNOOZE, 3)
        assertEquals("Time for Fajr", AdhanService.nowPlaying.value?.title)
        assertNotNull(shadowOf(nm).getNotification(second))
        action(c, AdhanService.ACTION_STOP, 4)
        assertNull(AdhanService.nowPlaying.value)
        assertTrue("stopped by the user", record(1).stoppedByUser)
        assertEquals(AlertOutcome.PLAYED, record(1).outcome)
        assertNull("no playing notification left", shadowOf(nm).getNotification(second))
        assertNull(shadowOf(nm).getNotification(first))

        // The next replacement, in the same service, goes back to the first id: the two alternate.
        play(c, alarm(8), 5)
        val third = foregroundId(c)
        play(c, adhan(Prayer.DHUHR, 2), 6)
        assertNotEquals(third, foregroundId(c))
        assertEquals("Time for Dhuhr", title(foregroundId(c)))
        assertNull(shadowOf(nm).getNotification(third))
        c.destroy()
    }
}
