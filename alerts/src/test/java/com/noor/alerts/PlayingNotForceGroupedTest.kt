package com.noor.alerts

import android.app.Notification
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * Alerts audit, 16 December 2026: on Android 16 (emulator, build BE2A.250530) the Adhan's screen did not open for Dhuhr,
 * with the screen off, while the morning's "Fajr" note was still in the shade. Android 16's notification force grouping
 * put the playing notification into the app's automatic group ("Aggregate_AlertingSection") as soon as two of Minhad's
 * notifications were in the shade, and marks every notification it groups that way FLAG_SILENT
 * (NotificationManagerService.addAutogroupKeyLocked); SystemUI then drops its full-screen intent ("FSI suppressed:
 * suppressive setSilent notification"). The Adhan still sounded, but its screen never came.
 *
 * Android never force-groups a colorized foreground-service notification (GroupHelper.isNotificationGroupable), which
 * is what the playing notification is (the player's service runs in the foreground with it): so it is colorized, for
 * the Adhan and for an alarm alike.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [33])
class PlayingNotForceGroupedTest {
    @Test fun thePlayingNotificationIsNeverForceGroupedAndSilenced() {
        val app = RuntimeEnvironment.getApplication()
        AlertNotifications.ensureChannels(app)
        val adhan = AlertNotifications.playing(app, "Dhuhr", "12:18 PM", Instant.now(), null, "Stop")
        val alarm = AlertNotifications.playing(app, "Wake", "5:10 AM", Instant.now(), null, "Stop", snoozeLabel = "Snooze")
        val again = AlertNotifications.playing(app, "Fajr", "5:35 AM", Instant.now(), null, "Stop", alertAgain = true)
        for ((name, n) in listOf("Adhan" to adhan, "alarm" to alarm, "alert taking another's place" to again)) {
            assertNotNull("$name: full-screen intent", n.fullScreenIntent)
            assertTrue("$name: colorized, so Android 16 never force-groups it (and marks it silent)",
                n.extras.getBoolean(Notification.EXTRA_COLORIZED))
            assertEquals("$name: Minhad's gold", AlertNotifications.GOLD, n.color)
            assertEquals("$name: no group of its own (a lone group child is force-grouped too)", null, n.group)
        }
    }

    /**
     * Night hunt, 25 December 2026: Android 7 to 15 group by themselves too, from the fourth of an app's notifications on
     * that has neither a group nor a sort key (StatusBarNotification.isAppGroup). On the Android 14 emulator Fajr's Adhan,
     * sounding, was one line of three in Minhad's folded group, with no Stop in sight.
     */
    @Test @Config(sdk = [34]) fun norByTheOlderAndroidsAutomaticGroup() {
        val app = RuntimeEnvironment.getApplication()
        AlertNotifications.ensureChannels(app)
        val adhan = AlertNotifications.playing(app, "Fajr", "5:39 AM", Instant.now(), null, "Stop")
        assertTrue("Android's automatic group takes it, and its Stop goes out of sight", adhan.group != null || adhan.sortKey != null)
        // (What has ended, and every other note, may be grouped as before.)
        assertEquals(null, AlertNotifications.placeholder(app).sortKey)
    }
}
