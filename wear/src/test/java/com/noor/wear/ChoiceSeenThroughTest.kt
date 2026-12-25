package com.noor.wear

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.os.Looper
import com.noor.alerts.AlertScheduler
import com.noor.prayer.AsrSchool
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.wear.data.PlayServices
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.LocalDate
import java.util.TimeZone

/**
 * (25 December 2026) What is chosen on the watch is seen through: the Adhan's alarms are set by the new choice though the
 * screen it was made on is gone in the moment it is saved. Until then that work ended with the screen: the choice was kept,
 * the alarms stayed those of the old one (none at all where the alerts had just been turned on).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChoiceSeenThroughTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val zoneBefore: TimeZone = TimeZone.getDefault()
    private val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
    private val london = SetupPlace(GeoPoint(51.5074, -0.1278, 11.0), "Europe/London", "London", "لندن", "GB", "GB-ENG", fromGps = false)

    @Before fun start() {
        PlayServices.forget()
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        // (The settings' store keeps the first test's file, which Robolectric clears away some time after that test.)
        val store = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        store.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(store, null)
    }

    @After fun end() { TimeZone.setDefault(zoneBefore); PlayServices.forget() }

    private fun alarms(): Set<Long> = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms.map { it.triggerAtMs }.toSet()

    /** The next of the five prayers (or of [only]) by [c]. */
    private fun next(c: WatchConfig, only: Prayer? = null): Long = LocalDate.now(c.zone).let { d -> listOf(d, d.plusDays(1)) }
        .flatMap { d -> Prayer.entries.filter { it.isPrayer && (only == null || it == only) }.mapNotNull { c.day(d).instant(it) } }.filter { it > Instant.now().plusSeconds(60) }.min().toEpochMilli()

    private fun config(): WatchConfig = runBlocking { app.config.current()!! }

    /** The lock under which the alarms are set: held, it stops the work of a choice between the saving and the alarms. */
    private val arming = AlertScheduler::class.java.getDeclaredField("rescheduling").apply { isAccessible = true }.get(AlertScheduler) as Mutex

    /**
     * [choice] made on a screen that is left when it has just been [kept], before its alarms are set; then up to 10 s for
     * these to be [right].
     */
    private fun leaving(choice: (LocalSetup) -> LocalSetup, kept: (WatchConfig) -> Boolean, right: () -> Boolean): Boolean {
        val screen = CoroutineScope(Dispatchers.Default + Job())
        runBlocking { arming.lock() }
        try {
            screen.launch { app.config.updateSetup(transform = choice) }
            assertTrue("the choice is kept", within { kept(config()) })
            screen.cancel()
        } finally { arming.unlock() }
        return within(right)
    }

    private fun within(what: () -> Boolean): Boolean {
        val until = System.nanoTime() + 10_000_000_000L
        while (!what()) { if (System.nanoTime() > until) return false; shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(50) }
        return true
    }

    @Test fun aNewCityRingsThoughTheScreenIsLeftAtOnce() {
        runBlocking { app.config.saveSetup(LocalSetup(dubai, alertsOn = true)) }
        val before = config()
        assertTrue("armed for Dubai", next(before) in alarms())
        val armed = leaving({ it.copy(place = london) }, { it.placeEn == "London" }) { next(config()) in alarms() }
        val c = config()
        assertTrue("London's next prayer is armed: ${Instant.ofEpochMilli(next(c))} in ${alarms().map(Instant::ofEpochMilli)}", armed)
    }

    @Test fun alertsTurnedOnRingThoughTheScreenIsLeftAtOnce() {
        runBlocking { app.config.saveSetup(LocalSetup(dubai, alertsOn = false)) }
        val c = config()
        assertTrue("off: nothing is armed", next(c) !in alarms())
        val armed = leaving({ it.copy(alertsOn = true) }, { it.alerts?.enabled == true }) { next(c) in alarms() }
        assertTrue("on: the next prayer is armed: ${alarms().map(Instant::ofEpochMilli)}", armed)
    }

    @Test fun alertsTurnedOffAreDisarmedThoughTheScreenIsLeftAtOnce() {
        runBlocking { app.config.saveSetup(LocalSetup(dubai, alertsOn = true)) }
        val c = config()
        assertTrue("on: armed", next(c) in alarms())
        val gone = leaving({ it.copy(alertsOn = false) }, { it.alerts?.enabled != true }) { next(c) !in alarms() }
        assertTrue("off: nothing is armed: ${alarms().map(Instant::ofEpochMilli)}", gone)
    }

    @Test fun anotherWayToCalculateRingsThoughTheScreenIsLeftAtOnce() {
        val newYork = SetupPlace(GeoPoint(40.7128, -74.006, 10.0), "America/New_York", "New York", null, "US", "US-NY", fromGps = false)
        runBlocking { app.config.saveSetup(LocalSetup(newYork, asrSchool = AsrSchool.STANDARD, alertsOn = true)) }
        val before = config()
        assertTrue("armed for the first Asr", next(before, Prayer.ASR) in alarms())
        val armed = leaving({ it.copy(asrSchool = AsrSchool.HANAFI) }, { next(it, Prayer.ASR) != next(before, Prayer.ASR) }) { next(config(), Prayer.ASR) in alarms() }
        val c = config()
        assertTrue("the later Asr is armed: ${Instant.ofEpochMilli(next(c, Prayer.ASR))} in ${alarms().map(Instant::ofEpochMilli)}", armed)
    }
}
