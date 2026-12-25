package com.noor.app

import android.app.NotificationManager
import com.noor.app.data.Language
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (Journeys, 25 December 2026) Android 12 and older, an English phone, Minhad in Arabic: started with no screen (an
 * alarm, the restart), Minhad named its categories in Android's settings in English, since AppCompat knows the app's
 * language there only once a screen has been made. They follow the language chosen in Minhad, and back to the phone's.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31], qualifiers = "en")
class ChannelLanguageTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private fun name() = app.getSystemService(NotificationManager::class.java).getNotificationChannel("noor_adhan")?.name?.toString()
    private fun follows(what: String) {
        for (i in 0 until 200) { if (name() == what) return; Thread.sleep(20) }
        assertEquals(what, name())
    }

    @Test fun theCategoriesAreNamedInTheAppsLanguageWithNoScreen() {
        app.container
        follows("Adhan")
        runBlocking { app.container.settings.setLanguage(Language.ARABIC) }
        com.noor.alerts.AlertNotifications.ensureChannels(app)
        follows("الأذان")
        // As the next alarm in the same process does it, whatever came first.
        com.noor.alerts.AlertNotifications.ensureChannels(app)
        assertEquals("الأذان", name())
        runBlocking { app.container.settings.setLanguage(Language.SYSTEM) }
        follows("Adhan")
    }
}
