package com.noor.wear

import android.app.NotificationManager
import android.content.Intent
import android.media.AudioAttributes
import android.os.Vibrator
import com.noor.alerts.AdhanService
import com.noor.alerts.AlertNotifications
import com.noor.wear.alert.WatchAdhanActivity
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
import org.robolectric.shadows.ShadowVibrator
import org.robolectric.shadows.util.DataSource
import java.util.concurrent.TimeUnit

/**
 * (Wear alerts audit, 16 December 2026) On Google's Wear OS 6 emulator the playing notification's full-screen intent is
 * never launched, asleep or awake, and the watch's own start of the screen is refused as a launch from the background.
 * What Wear OS does bring up is a heads-up, and only for a notification that vibrates (at once when the watch is awake,
 * when the wrist is raised when it is asleep). So on the watch a prayer set to vibrate has its notification vibrate,
 * through its own channel, with the player's single pattern, and the player does not vibrate as well; a tap on the
 * heads-up opens the Adhan screen, and the heads-up carries Stop. A prayer set not to vibrate, or a vibrating category
 * the user has turned down, keeps the quiet channel (and then the player vibrates, as before).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WatchAdhanHeadsUpTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val pattern = longArrayOf(0, 500, 250, 500, 250, 900)

    private fun play(vibrate: Boolean): android.app.Notification {
        val file = java.io.File("/data/ok/dhuhr.ogg").absolutePath
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file), ShadowMediaPlayer.MediaInfo(15_000, 0))
        ShadowVibrator.reset()
        val c = Robolectric.buildService(AdhanService::class.java).create()
        c.get().onStartCommand(Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY)
            .putExtra("id", 2).putExtra("title", "Dhuhr").putExtra("body", "Dubai").putExtra("at", 1_797_495_480_000L)
            .putExtra("stop", "Stop").putExtra("file", file).putExtra("volume", 80).putExtra("vibrate", vibrate).putExtra("keep", true), 0, 1)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        val n = shadowOf(c.get()).lastForegroundNotification
        chipWhilePlaying = shadowOf(nm).activeNotifications.firstOrNull { it.id == NoorWearApp.ID_CHIP }?.notification
        c.destroy()
        chipAfter = shadowOf(nm).activeNotifications.any { it.id == NoorWearApp.ID_CHIP }
        return n
    }
    private var chipWhilePlaying: android.app.Notification? = null
    private var chipAfter = false

    private val playerPattern get() = shadowOf(app.getSystemService(Vibrator::class.java)).pattern

    @Test fun aVibratingPrayerComesUpAsAHeadsUpThatOpensTheScreenAndCarriesStop() {
        // ---- The channel, made at the app's start beside the quiet one ----
        val buzz = nm.getNotificationChannel(AlertNotifications.CHANNEL_ADHAN_BUZZ)
        assertNotNull("the vibrating Adhan channel", buzz)
        assertNotNull("the quiet one stays", nm.getNotificationChannel(AlertNotifications.CHANNEL_ADHAN))
        assertEquals("Adhan · Vibrate", buzz.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_HIGH, buzz.importance)
        assertNull("no sound of its own: the player plays the Adhan", buzz.sound)
        assertTrue(buzz.shouldVibrate())
        assertArrayEquals("the player's single 2.4-second pattern", pattern, buzz.vibrationPattern)
        assertEquals("an alarm's vibration (Do Not Disturb treats it as an alarm)", AudioAttributes.USAGE_ALARM, buzz.audioAttributes.usage)

        // ---- Set to vibrate: the notification vibrates, the player does not, and a tap opens the Adhan screen ----
        val n = play(vibrate = true)
        assertEquals(AlertNotifications.CHANNEL_ADHAN_BUZZ, n.channelId)
        assertTrue("the player does not vibrate too (never twice)", playerPattern.let { it == null || it.isEmpty() })
        assertEquals("a tap on the heads-up opens the Adhan screen", WatchAdhanActivity::class.java.name,
            shadowOf(n.contentIntent).savedIntent.component?.className)
        val stop = n.actions.orEmpty().singleOrNull { it.title?.toString() == "Stop" }
        assertNotNull("Stop on the heads-up itself", stop)
        assertEquals(AdhanService.ACTION_STOP, shadowOf(stop!!.actionIntent).savedIntent.action)
        assertNotNull("the full-screen intent kept for a watch that opens it", n.fullScreenIntent)
        // The Ongoing Activity (the icon on the face) is a notification of its own: Wear OS never brings up one that is.
        assertTrue("the playing notification is not the Ongoing Activity", n.extras.keySet().none { it.contains("ongoing", ignoreCase = true) })
        val chip = chipWhilePlaying
        assertNotNull("the icon's notification while it plays", chip)
        assertEquals("quiet", AlertNotifications.CHANNEL_ADHAN, chip!!.channelId)
        assertTrue("it is the Ongoing Activity", chip.extras.keySet().any { it.contains("ongoing", ignoreCase = true) })
        assertEquals(WatchAdhanActivity::class.java.name, shadowOf(chip.contentIntent).savedIntent.component?.className)
        assertTrue("gone with the sound", !chipAfter)

        // ---- Set not to vibrate: the quiet channel, no vibration at all ----
        val quiet = play(vibrate = false)
        assertEquals(AlertNotifications.CHANNEL_ADHAN, quiet.channelId)
        assertTrue(playerPattern.let { it == null || it.isEmpty() })

        assertTrue("never bridged to a phone", n.flags and android.app.Notification.FLAG_LOCAL_ONLY != 0)
        assertTrue(chip.flags and android.app.Notification.FLAG_LOCAL_ONLY != 0)

        // ---- Theater mode (Wear's system UI did not vibrate for the notification on the Wear OS 6 emulator) and, to be
        // safe, Do Not Disturb (Bedtime): the player vibrates too, as an alarm (Android keeps one of the two); the
        // heads-up's channel stays ----
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_PRIORITY)
        val dnd = play(vibrate = true)
        assertEquals(AlertNotifications.CHANNEL_ADHAN_BUZZ, dnd.channelId)
        assertArrayEquals("Do Not Disturb: the player's vibration, once", pattern, playerPattern)
        nm.setInterruptionFilter(NotificationManager.INTERRUPTION_FILTER_ALL)
        android.provider.Settings.Global.putInt(app.contentResolver, "theater_mode_on", 1)
        play(vibrate = true)
        assertArrayEquals("theater mode: the player's vibration, once", pattern, playerPattern)
        android.provider.Settings.Global.putInt(app.contentResolver, "theater_mode_on", 0)

        // ---- The user turned the vibrating category's vibration off: the quiet one, and the player vibrates ----
        nm.getNotificationChannel(AlertNotifications.CHANNEL_ADHAN_BUZZ).enableVibration(false)
        val off = play(vibrate = true)
        assertEquals(AlertNotifications.CHANNEL_ADHAN, off.channelId)
        assertArrayEquals("the player's vibration, once", pattern, playerPattern)

        // ---- The first time: the user's own choice on the quiet category carries over (turned down: not popped up) ----
        // (A watch updated from 0.9.12: only the quiet category, which the user had turned down. Android restores a
        // deleted category with its old settings, as Robolectric does, so the categories are cleared for this.)
        org.robolectric.shadows.ShadowNotificationManager.reset()
        nm.createNotificationChannel(android.app.NotificationChannel(AlertNotifications.CHANNEL_ADHAN, "Adhan", NotificationManager.IMPORTANCE_LOW))
        AlertNotifications.ensureChannels(app)
        assertEquals(NotificationManager.IMPORTANCE_LOW, nm.getNotificationChannel(AlertNotifications.CHANNEL_ADHAN_BUZZ).importance)
        assertEquals("the quiet category is left as the user set it", NotificationManager.IMPORTANCE_LOW,
            nm.getNotificationChannel(AlertNotifications.CHANNEL_ADHAN).importance)
        assertEquals("turned down, it does not pop up: the quiet one", AlertNotifications.CHANNEL_ADHAN, play(vibrate = true).channelId)
    }
}
