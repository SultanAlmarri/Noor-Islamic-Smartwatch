package com.noor.alerts

import android.app.NotificationChannel
import android.app.NotificationManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (0.32 bug hunt) The backup Adhan's channel names its sound by the resource's name, never its number: Android keeps a
 * channel's sound as first saved, and the number of `raw/noor_backup_adhan` has changed with every raw file added since
 * 0.9.0 (on the emulator, 0.31's channel held "…/2131755011" while that number had become another file). The old
 * channel, created by 0.9.0 to 0.31 with a number, is deleted, and the new one plays the file by name.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class BackupChannelTest {
    @Test fun backupChannelNamesItsSoundAndReplacesTheOldOne() {
        val app = org.robolectric.RuntimeEnvironment.getApplication()
        val nm = app.getSystemService(NotificationManager::class.java)
        // A phone updated from 0.31: the old channel, with the sound saved as a number.
        nm.createNotificationChannel(NotificationChannel(AlertNotifications.CHANNEL_BACKUP_OLD, "Backup", NotificationManager.IMPORTANCE_HIGH).apply {
            setSound(android.net.Uri.parse("android.resource://${app.packageName}/2131755011"), null)
        })

        AlertNotifications.ensureChannels(app)

        assertNull("the old channel is gone", nm.getNotificationChannel(AlertNotifications.CHANNEL_BACKUP_OLD))
        val channel = nm.getNotificationChannel(AlertNotifications.CHANNEL_BACKUP)
        assertNotNull(channel)
        assertEquals("android.resource://${app.packageName}/raw/noor_backup_adhan", channel.sound.toString())
        // The name resolves to the bundled file (Android's own lookup for android.resource://package/type/name).
        assertEquals(R.raw.noor_backup_adhan, app.resources.getIdentifier("noor_backup_adhan", "raw", app.packageName))
    }
}
