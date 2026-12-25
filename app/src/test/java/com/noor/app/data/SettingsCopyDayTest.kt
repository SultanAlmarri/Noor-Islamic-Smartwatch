package com.noor.app.data

import android.os.Looper
import com.noor.alerts.AlertScheduler
import com.noor.app.NoorApplication
import com.noor.app.notify.StatusNotification
import com.noor.app.widget.Widgets
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicInteger

/**
 * (25 December 2026) How often an ordinary day writes the settings' copy ([SettingsCopy]), in the app as it runs: never for
 * the notification, the widgets, the alarms' re-arming or a prayer; once for each change that has settled, a new position
 * (at most every six hours in the background, and as Minhad is opened) among them.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsCopyDayTest {
    @Before fun start() {
        // (The settings' store keeps the first test's file, which Robolectric clears away some time after that test.)
        val delegate = Class.forName("com.noor.app.data.SettingsRepositoryKt").getDeclaredField("dataStore${'$'}delegate").apply { isAccessible = true }.get(null)!!
        delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, null)
    }

    @After fun over() { SettingsCopy.whileWriting = {} }

    @Test fun anOrdinaryDayWritesOnlyWhatChanged() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val copy = SettingsCopy.file(app); val copies = AtomicInteger()
        SettingsCopy.whileWriting = { if (it == copy) copies.incrementAndGet() }
        suspend fun until(n: Int) { val end = System.nanoTime() + 60_000_000_000L; while (copies.get() < n && System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idle(); delay(100) } }
        suspend fun rest() { repeat(35) { shadowOf(Looper.getMainLooper()).idle(); delay(100) } }

        val settings = app.container.settings
        val dubai = KnownLocation(GeoPoint(25.2048, 55.2708), "Asia/Dubai", "Dubai", "AE", "AE-DU", 1_798_000_000_000L, "دبي", precise = true)
        settings.saveLocation(dubai, automatic = true); settings.updateAlerts { it.copy(enabled = true) }; settings.setOnboardingDone()
        until(1); rest()
        assertTrue("copied once set up", copies.get() >= 1)
        val setUp = copies.get()

        repeat(24) { StatusNotification.refresh(app); Widgets.refresh(app) }
        repeat(5) { app.onPrayerAlarm(app); AlertScheduler.reschedule(app) }
        rest()
        assertEquals("a day of the notification, the widgets, the prayers and the alarms", setUp, copies.get())

        for (i in 1..4) { settings.saveLocation(dubai.copy(fixedAtEpochMs = dubai.fixedAtEpochMs + i * 21_600_000L), automatic = true); until(setUp + i); rest() }
        settings.setHijriAdjust(1); until(setUp + 5); rest()
        assertEquals("four positions and one change", setUp + 5, copies.get())
        println("SettingsCopyDay: ${copies.get() - setUp} copies in the day, ${copy.length()} bytes each")
    }
}
