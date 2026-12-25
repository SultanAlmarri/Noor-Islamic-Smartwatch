package com.noor.wear

import android.content.Intent
import android.os.BatteryManager
import android.os.Vibrator
import com.noor.alerts.AdhanService
import com.noor.alerts.AlertNotifications
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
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
 * (25 December 2026) A watch on its charger at a prayer. On the Wear OS 6 emulator, plugged in, Wear's system UI, which
 * vibrates for a notification in Android's place, did nothing for the playing notification: no vibration and no card,
 * for three prayers one after another; unplugged, the next two had both. The Adhan sounded, but a watch charging
 * beside the bed at Fajr with its sound low passed the prayer without a sign. So there the player vibrates itself, as
 * in theater mode, and only for a prayer set to vibrate; off the charger the notification alone does.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [33])
class WatchOnChargerTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val pattern = longArrayOf(0, 500, 250, 500, 250, 900)

    @Suppress("DEPRECATION")
    private fun plugged(how: Int) = app.sendStickyBroadcast(Intent(Intent.ACTION_BATTERY_CHANGED).putExtra(BatteryManager.EXTRA_PLUGGED, how))
    @After fun off() = plugged(0)

    /** The player's own vibration while a prayer's Adhan plays (null: none), and the channel of its notification. */
    private fun play(vibrate: Boolean): Pair<LongArray?, String> {
        val file = java.io.File("/data/ok/fajr.ogg").absolutePath
        ShadowMediaPlayer.addMediaInfo(DataSource.toDataSource(file), ShadowMediaPlayer.MediaInfo(15_000, 0))
        ShadowVibrator.reset()
        val c = Robolectric.buildService(AdhanService::class.java).create()
        c.get().onStartCommand(Intent(app, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY)
            .putExtra("id", 1).putExtra("title", "Fajr").putExtra("body", "Dubai").putExtra("at", 1_797_495_480_000L)
            .putExtra("stop", "Stop").putExtra("file", file).putExtra("volume", 80).putExtra("vibrate", vibrate).putExtra("keep", true), 0, 1)
        ShadowLooper.idleMainLooper(1, TimeUnit.SECONDS)
        val channel = shadowOf(c.get()).lastForegroundNotification.channelId
        c.destroy()
        return shadowOf(app.getSystemService(Vibrator::class.java)).pattern?.takeIf { it.isNotEmpty() } to channel
    }

    @Test fun onItsChargerThePlayerVibratesItself() {
        for (how in listOf(BatteryManager.BATTERY_PLUGGED_AC, BatteryManager.BATTERY_PLUGGED_USB, BatteryManager.BATTERY_PLUGGED_WIRELESS, BatteryManager.BATTERY_PLUGGED_DOCK)) {
            plugged(how)
            val (own, channel) = play(vibrate = true)
            assertArrayEquals("on the charger ($how): the player's vibration, once", pattern, own)
            assertEquals("the card with Stop stays asked for ($how)", AlertNotifications.CHANNEL_ADHAN_BUZZ, channel)
            assertTrue("a prayer set not to vibrate does not ($how)", play(vibrate = false).first == null)
        }
        plugged(0)
        assertTrue("off the charger the notification vibrates, the player does not (never twice)", play(vibrate = true).first == null)
    }
}
