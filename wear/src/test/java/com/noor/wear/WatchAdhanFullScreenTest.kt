package com.noor.wear

import android.app.NotificationManager
import android.content.Intent
import android.os.Looper
import android.view.KeyEvent
import com.noor.alerts.AdhanService
import com.noor.prayer.Prayer
import com.noor.wear.alert.WatchAdhanActivity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowMediaPlayer
import org.robolectric.shadows.util.DataSource
import java.util.concurrent.TimeUnit

/**
 * (Wear alerts audit, 16 December 2026) On a Wear OS emulator the watch's Adhan sounded with the screen dark: the watch
 * had no Adhan screen, and Wear OS wakes the screen only for a notification that makes its own sound or vibration. Now
 * the playing notification carries a full-screen intent to the watch's Adhan screen (as Wear OS's own Clock shows a
 * ringing alarm), the Ongoing Activity's icon opens that screen, and the screen's Stop, a watch's extra button, and the
 * sound ending each do what they must.
 *
 * Android 13 here (Wear OS 4): on 14 and later Android first asks whether full-screen intents are allowed for the app,
 * which Robolectric cannot answer (allowed for an app installed outside Google Play; checked on the Wear OS 6 emulator).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WatchAdhanFullScreenTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp

    @Suppress("UNCHECKED_CAST")
    private val playing get() = AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null) as kotlinx.coroutines.flow.MutableStateFlow<AdhanService.Playing?>

    @Test fun theAdhanOpensTheWatchsScreenAndItsStopEndsIt() {
        // ---- The manifest as built: the permission, and the screen over the watch face, waking it ----
        val declared = app.packageManager.getPackageInfo(app.packageName, android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        assertTrue("USE_FULL_SCREEN_INTENT declared", "android.permission.USE_FULL_SCREEN_INTENT" in declared)
        val info = app.packageManager.getActivityInfo(android.content.ComponentName(app, WatchAdhanActivity::class.java), 0)
        assertFalse("not open to other apps", info.exported)
        assertTrue("excluded from Recents", info.flags and android.content.pm.ActivityInfo.FLAG_EXCLUDE_FROM_RECENTS != 0)
        // Direct Boot (as the phone since 0.22): before the first unlock after a restart, the alarms are armed again,
        // ring, and show their screen. Until the audit the watch armed nothing until it was unlocked with its PIN.
        assertTrue("the Adhan screen before the first unlock", info.directBootAware)
        val pm = app.packageManager
        for (r in listOf("com.noor.alerts.SystemEventsReceiver", "com.noor.alerts.AlertReceiver"))
            assertTrue("$r before the first unlock", pm.getReceiverInfo(android.content.ComponentName(app.packageName, r), 0).directBootAware)
        assertTrue("the Adhan's service before the first unlock", pm.getServiceInfo(android.content.ComponentName(app, AdhanService::class.java), 0).directBootAware)
        assertTrue("re-armed at the locked boot", pm.queryBroadcastReceivers(Intent(Intent.ACTION_LOCKED_BOOT_COMPLETED).setPackage(app.packageName), 0)
            .any { it.activityInfo.name == "com.noor.alerts.SystemEventsReceiver" })

        // ---- The playing notification (the service as a prayer's alarm starts it) ----
        // (As the player opens it: the absolute path, which on Windows starts with the drive.)
        val file = java.io.File("/data/ok/maghrib.ogg").absolutePath
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file), ShadowMediaPlayer.MediaInfo(15_000, 0))
        val play = Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY)
            .putExtra("id", 3).putExtra("title", "Maghrib").putExtra("body", "Dubai").putExtra("at", 1_797_428_100_000L)
            .putExtra("stop", "Stop").putExtra("file", file).putExtra("volume", 80).putExtra("vibrate", true).putExtra("keep", true)
        val c = Robolectric.buildService(AdhanService::class.java).create()
        c.get().onStartCommand(play, 0, 1); ShadowLooper.idleMainLooper(2, TimeUnit.SECONDS)
        val n = shadowOf(c.get()).lastForegroundNotification
        assertNotNull("the playing notification", n)
        assertEquals(android.app.Notification.CATEGORY_ALARM, n.category)
        val fsi = n.fullScreenIntent
        assertNotNull("a full-screen intent", fsi)
        assertEquals("it opens the watch's Adhan screen", WatchAdhanActivity::class.java.name, shadowOf(fsi).savedIntent.component?.className)
        assertTrue(shadowOf(fsi).isActivityIntent)
        // The Ongoing Activity's icon (on the face, in Recents) opens the same screen.
        val ongoing = androidx.wear.ongoing.OngoingActivity.recoverOngoingActivity(app)
        assertNotNull("the Ongoing Activity", ongoing)
        assertEquals(WatchAdhanActivity::class.java.name, shadowOf(ongoing!!.touchIntent).savedIntent.component?.className)
        // (Its channel still makes no sound of its own: the player plays the Adhan.)
        val ch = app.getSystemService(NotificationManager::class.java).getNotificationChannel(n.channelId)
        assertNull(ch.sound)
        assertEquals("Maghrib", AdhanService.nowPlaying.value?.title)
        c.destroy()

        // ---- The screen: Stop ends the sound and the screen goes ----
        playing.value = AdhanService.Playing("Maghrib", "Dubai", 1_797_428_100_000L, prayer = Prayer.MAGHRIB)
        val a = Robolectric.buildActivity(WatchAdhanActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        assertFalse(a.get().isFinishing)
        shadowOf(app).clearStartedServices()
        // A watch's extra button (STEM_1) does what Stop does, as the phone's volume keys do; its release is taken too.
        assertTrue(a.get().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_STEM_1)))
        assertTrue(a.get().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_STEM_1)))
        assertEquals(AdhanService.ACTION_STOP, shadowOf(app).nextStartedService?.action)
        assertTrue("the screen goes", a.get().isFinishing)

        // ---- The screen goes by itself when the sound has ended ----
        playing.value = AdhanService.Playing("Isha", "Dubai", 1_797_432_840_000L, prayer = Prayer.ISHA)
        val b = Robolectric.buildActivity(WatchAdhanActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(5, TimeUnit.SECONDS)
        assertFalse("open while it sounds", b.get().isFinishing)
        // A key that is not one of the stopping ones (Back is the system's: it puts the screen away) does nothing here.
        assertFalse(b.get().dispatchKeyEvent(KeyEvent(KeyEvent.ACTION_DOWN, KeyEvent.KEYCODE_A)))
        shadowOf(app).clearStartedServices()
        playing.value = null
        shadowOf(Looper.getMainLooper()).idleFor(1, TimeUnit.SECONDS)
        assertTrue("gone once the sound ended", b.get().isFinishing)
        assertNull("nothing was stopped by it", shadowOf(app).nextStartedService)

        // ---- Opened while nothing sounds (the sound ended as the icon was tapped): gone after a moment ----
        val d = Robolectric.buildActivity(WatchAdhanActivity::class.java).setup()
        shadowOf(Looper.getMainLooper()).idleFor(WatchAdhanActivity.START_GRACE_MS + 500, TimeUnit.MILLISECONDS)
        assertTrue(d.get().isFinishing)
    }
}
