package com.noor.wear

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.os.Looper
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.wear.complication.NextPrayerComplicationService
import com.noor.wear.data.PlayServices
import com.noor.wear.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone

/**
 * (25 December 2026) The Adhan's alarms are put right when the watch app is opened, and when the next prayer's complication
 * is made anew (every six hours at the latest). Until then alarms once lost stayed so until a setting, the clock or a
 * restart set them again: opening the app did nothing for them.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class AlarmsAtOpeningTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val am get() = app.getSystemService(Context.ALARM_SERVICE) as AlarmManager
    private val zoneBefore: TimeZone = TimeZone.getDefault()
    private val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)

    @Before fun start() {
        PlayServices.forget()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // (AndroidX keeps the first test's Application for the view models of all, and the settings' store its file.)
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == factory }.forEach { it.isAccessible = true; it.set(null, null) }
        val store = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        store.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(store, null)
    }

    @After fun end() { TimeZone.setDefault(zoneBefore); PlayServices.forget() }

    /** The alarms set for a prayer's time of today or tomorrow, and those times that are still to come (five, one of each prayer). */
    private fun armed(): Set<Long> = shadowOf(am).scheduledAlarms.map { it.triggerAtMs }.toSet().let { set -> prayers().filter { it in set }.toSet() }
    private fun prayers(): List<Long> = runBlocking { app.config.current()!! }.let { c ->
        LocalDate.now(c.zone).let { d -> listOf(d, d.plusDays(1)) }.flatMap { d -> Prayer.entries.filter { it.isPrayer }.mapNotNull { c.day(d).instant(it) } }
            .filter { it > Instant.now() }.map { it.toEpochMilli() }.take(5) }

    /** Behind the app's back. */
    private fun loseThem() {
        assertEquals("armed when chosen", 5, armed().size)
        for (a in shadowOf(am).scheduledAlarms.toList()) a.operation?.let(am::cancel)
        assertEquals("taken away", 0, armed().size)
    }

    private fun opened(seconds: Int, done: () -> Boolean): Boolean {
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use {
            val until = System.nanoTime() + seconds * 1_000_000_000L
            // (The screen's clock goes on with the real one: the app waits a second on it after the first picture.)
            while (System.nanoTime() < until) { shadowOf(Looper.getMainLooper()).idleFor(50, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle(); if (done()) return true; Thread.sleep(50) }
        }
        return done()
    }

    @Test fun lostAlarmsAreThereAgainWhenTheAppIsOpened() {
        runBlocking { app.config.saveSetup(LocalSetup(dubai, alertsOn = true)) }
        loseThem()
        assertTrue("all five again: ${armed().map(Instant::ofEpochMilli)}", opened(10) { armed().size == 5 })
    }

    @Test fun withTheAlertsOffOpeningSetsNone() {
        runBlocking { app.config.saveSetup(LocalSetup(dubai, alertsOn = false)) }
        opened(4) { false }
        assertEquals(emptySet<Long>(), armed())
    }

    @Test fun lostAlarmsAreThereAgainWhenTheComplicationIsMadeAnew() {
        runBlocking { app.config.saveSetup(LocalSetup(dubai, alertsOn = true)) }
        loseThem()
        val service = Robolectric.buildService(NextPrayerComplicationService::class.java).create().get()
        runBlocking { service.onComplicationRequest(ComplicationRequest(7, ComplicationType.SHORT_TEXT, false)) }
        assertEquals("all five again", 5, armed().size)
    }
}
