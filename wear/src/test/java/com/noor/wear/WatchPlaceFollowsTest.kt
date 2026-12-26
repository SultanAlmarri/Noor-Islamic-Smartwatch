package com.noor.wear

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.onAllNodesWithText
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.testing.steadyEmptyComposeRule
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.PlayServices
import com.noor.wear.ui.MainActivity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/**
 * (25 December 2026) A watch set up on its own with "Use my location" looks for its place again when it has travelled.
 * Until then only the button did: from Dubai to London the watch took London's clock and went on calculating for Dubai,
 * Fajr in the middle of the night, without a word. The app is opened as on a watch, the position comes from Android's
 * own location service (no Google Play services in Robolectric).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WatchPlaceFollowsTest {
    @get:Rule val rule = steadyEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val lm get() = shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
    private val zoneBefore: TimeZone = TimeZone.getDefault()
    private val hour = 3_600_000L

    private val dubaiAt = GeoPoint(25.2048, 55.2708, 5.0)
    private val londonAt = GeoPoint(51.5074, -0.1278, 11.0)

    @Before fun start() {
        PlayServices.forget()
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.POST_NOTIFICATIONS)
        lm.setLocationEnabled(true)
        // (AndroidX keeps the first test's Application for the view models of all: each test would drive the first one's app.)
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        val kept = factory.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == factory }
        check(kept.isNotEmpty()) { "where the factory is kept has changed" }
        kept.forEach { it.isAccessible = true; it.set(null, null) }
        // (And the settings' store keeps the first test's file, which Robolectric clears away some time after that test.)
        val store = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        store.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(store, null)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) lm.setProviderEnabled(p, true)
    }

    @After fun end() { TimeZone.setDefault(zoneBefore); PlayServices.forget() }

    /** Dubai by the watch's own position, [hours] ago, with the Adhan on. */
    private fun dubai(hours: Long, fromGps: Boolean = true) = LocalSetup(
        SetupPlace(dubaiAt, "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = fromGps, fixedAtEpochMs = System.currentTimeMillis() - hours * hour), alertsOn = true)

    private fun zone(id: String) = TimeZone.setDefault(TimeZone.getTimeZone(id))
    private fun config(): WatchConfig = runBlocking { app.config.current()!! }
    private fun place(): SetupPlace = runBlocking { app.config.state.first().setup!!.place!! }
    private fun shown(text: String) = rule.onAllNodesWithText(text, substring = true, useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()

    /** Opens the app with the watch at [at] (null: no position to be had) until [done], at most [seconds]. */
    private fun open(at: GeoPoint?, seconds: Int, done: () -> Boolean): Boolean {
        ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use {
            val until = System.nanoTime() + seconds * 1_000_000_000L
            while (System.nanoTime() < until) {
                if (at != null) fix(at)
                shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle()
                if (done()) return true
                last = state()
                Thread.sleep(50)
            }
        }
        return false
    }

    /** What the screen and the settings said last: for the message when a test fails. */
    private var last = ""
    private fun state(): String = runBlocking { app.config.state.first() }.let { st -> "source ${st.source}, zone ${st.config?.zoneId}, place ${st.setup?.place?.zoneId}, left ${st.placeLeft}, the clock's ${TimeZone.getDefault().id}, on: ${app.getSystemService(LocationManager::class.java).let { m -> m.allProviders.filter { m.isProviderEnabled(it) } }}, " } +
        "words: " + rule.onAllNodes(androidx.compose.ui.test.hasText("", substring = true), useUnmergedTree = true).fetchSemanticsNodes().take(14).joinToString { n -> n.config.getOrNull(androidx.compose.ui.semantics.SemanticsProperties.Text)?.joinToString().orEmpty() }

    private fun fix(at: GeoPoint) = listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER).forEach { p ->
        lm.simulateLocation(Location(p).apply {
            latitude = at.latitude; longitude = at.longitude; accuracy = 12f
            time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
        })
    }

    /** Until the alarms are set again after the new place (written first, armed after). */
    private fun waitFor(what: () -> Boolean) {
        val until = System.nanoTime() + 10_000_000_000L
        while (!what() && System.nanoTime() < until) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(50) }
    }

    /** The moments the watch's alarms are set to, ms. */
    private fun alarms(): List<Long> = shadowOf(app.getSystemService(Context.ALARM_SERVICE) as AlarmManager).scheduledAlarms.map { it.triggerAtMs }
    private fun armedFor(c: WatchConfig, date: LocalDate, p: Prayer) = c.day(date).instant(p)!!.toEpochMilli().let { at -> alarms().count { kotlin.math.abs(it - at) < 5_000 } }

    @Test fun afterAJourneyTheWatchCalculatesForWhereItIs() {
        zone("Asia/Dubai")
        runBlocking { app.config.saveSetup(dubai(hours = 2)) }
        val before = config()
        // Landed in London: the clock follows the network, the app is opened.
        zone("Europe/London")
        open(londonAt, 20) { place().zoneId == "Europe/London" }
        val c = config()
        assertEquals("the place the watch calculates for", londonAt.latitude, c.point.latitude, 0.01)
        assertEquals(londonAt.longitude, c.point.longitude, 0.01)
        assertEquals("Europe/London", c.zoneId); assertEquals("GB", c.countryCode)
        val tomorrow = LocalDate.now(c.zone).plusDays(1)
        val fajr = c.day(tomorrow).instant(Prayer.FAJR)!!.atZone(c.zone).toLocalTime()
        assertTrue("Fajr in London at $fajr", fajr.hour in 2..6)
        // (The example told to the owner: 25 December 2026 by London's clock, calculated for Dubai and for London.)
        val told = LocalDate.of(2026, 12, 25)
        File("build/screenshots").apply { mkdirs() }.resolve("place_example.txt").writeText(listOf("Dubai's place" to before, "London's place" to c).joinToString("\n") { (what, w) ->
            what + ", " + w.profileId + ": " + Prayer.entries.joinToString { p -> "$p ${w.day(told).instant(p)!!.atZone(c.zone).toLocalTime().withNano(0)}" } })
        // The Adhan's alarms are London's, each once, and none is left of Dubai's.
        waitFor { armedFor(c, tomorrow, Prayer.FAJR) + armedFor(c, tomorrow.minusDays(1), Prayer.FAJR) > 0 }
        assertEquals("tomorrow's Fajr in London, armed once: ${alarms()}", 1, armedFor(c, tomorrow, Prayer.FAJR) + armedFor(c, tomorrow.minusDays(1), Prayer.FAJR))
        assertEquals("Dubai's Fajr still armed: ${alarms()}", 0, listOf(tomorrow.minusDays(1), tomorrow, tomorrow.plusDays(1)).sumOf { armedFor(before, it, Prayer.FAJR) })
        assertTrue("still the watch's own settings", runBlocking { app.config.state.first().source } == ConfigSource.WATCH)
    }

    /**
     * Found, and the watch's storage does not take it: nothing ends the app, Dubai's times stand and the first screen says
     * that the new place was not saved. The position is asked for once; as soon as there is room it is saved, unasked.
     */
    @Test fun aPlaceFoundThatCannotBeSavedYet() {
        zone("Asia/Dubai")
        val s = dubai(hours = 2)
        runBlocking { app.config.saveSetup(s) }
        val before = config()
        val crashes = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
        val handler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> crashes += e }
        val store = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        val kept = store.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") val real = kept.get(store) as DataStore<Preferences>
        val full = java.util.concurrent.atomic.AtomicBoolean(true); val refused = java.util.concurrent.atomic.AtomicInteger()
        kept.set(store, object : DataStore<Preferences> {
            override val data = real.data
            override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
                if (full.get()) { refused.incrementAndGet(); throw java.io.IOException("write failed: ENOSPC (No space left on device) (test)") }
                return real.updateData(transform)
            }
        })
        try {
            zone("Europe/London")
            var said = false; var found = false
            ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java)).use {
                fun until(seconds: Int, at: GeoPoint?, done: () -> Boolean): Boolean {
                    val end = System.nanoTime() + seconds * 1_000_000_000L
                    while (System.nanoTime() < end) {
                        if (at != null) fix(at)
                        shadowOf(Looper.getMainLooper()).idleFor(50, java.util.concurrent.TimeUnit.MILLISECONDS); rule.waitForIdle()
                        if (done()) return true
                        last = state(); Thread.sleep(50)
                    }
                    return false
                }
                said = until(20, londonAt) { shown("Could not be saved.") && shown("Dubai") }
                assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
                assertTrue("the first screen says it: $last", said)
                assertEquals(s.place, place())
                assertEquals("the times stay those of the place shown", before.point, config().point)
                // (No position to be had from now on: the one found is what is saved.)
                for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER)) lm.setProviderEnabled(p, false)
                val tries = refused.get()
                assertTrue("written again", until(40, null) { refused.get() > tries + 1 })
                full.set(false)
                found = until(40, null) { place().zoneId == "Europe/London" && !shown("Could not be saved.") }
            }
            assertTrue("saved once there is room: $last", found)
            assertEquals(londonAt.latitude, config().point.latitude, 0.01)
            assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(handler)
            kept.set(store, null)
        }
    }

    @Test fun afterADayTheWatchLooksAgain() {
        zone("Asia/Dubai")
        runBlocking { app.config.saveSetup(dubai(hours = 25)) }
        // Abu Dhabi: the same clock.
        open(GeoPoint(24.4539, 54.3773), 20) { place().point.latitude < 25 }
        assertEquals(24.4539, config().point.latitude, 0.01); assertEquals(54.3773, config().point.longitude, 0.01)
    }

    @Test fun aPlaceOfTodayIsNotLookedForAgain() {
        zone("Asia/Dubai")
        val s = dubai(hours = 2)
        runBlocking { app.config.saveSetup(s) }
        open(GeoPoint(24.4539, 54.3773), 4) { place() != s.place }
        assertEquals(s.place, place())
    }

    @Test fun aPlaceChosenByHandStays() {
        zone("Asia/Dubai")
        val s = dubai(hours = 24 * 60, fromGps = false)
        runBlocking { app.config.saveSetup(s) }
        zone("Europe/London")
        open(londonAt, 4) { place() != s.place }
        assertEquals(s.place, place()); assertEquals("Asia/Dubai", config().zoneId)
    }

    @Test fun aWatchThatFollowsItsPhoneStays() {
        zone("Asia/Dubai")
        val s = dubai(hours = 24 * 60)
        runBlocking { app.config.saveSetup(s); app.config.save(TestConfigs.dubai("en").copy(placeEn = "Dubai Marina").encode()); app.config.useWatchSettings(false) }
        zone("Europe/London")
        open(londonAt, 4) { place() != s.place }
        assertEquals("the phone's settings stay in use", ConfigSource.PHONE, runBlocking { app.config.state.first().source })
        assertEquals("Dubai Marina", config().placeEn); assertEquals("Asia/Dubai", config().zoneId)
        assertEquals(s.place, place())
    }

    @Test fun withoutANewPositionThePlaceStaysAndTheFirstScreenSaysSo() {
        zone("Asia/Dubai")
        val s = dubai(hours = 2)
        runBlocking { app.config.saveSetup(s) }
        zone("Europe/London")
        // (All that are asked: one that is on and never answers is waited for, 45 s at most, with "Finding your location...".)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER, LocationManager.FUSED_PROVIDER)) lm.setProviderEnabled(p, false)
        var said = false
        open(null, 20) { said = said || shown("Dubai") && shown("No location yet"); said }
        assertTrue("the first screen says that Dubai is not where the watch is: $last", said)
        assertEquals(s.place, place())
        // Location not allowed any more ("only this time"): said too, and nothing is asked.
        shadowOf(app).denyPermissions(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        said = false
        open(londonAt, 20) { said = said || shown("Dubai") && shown("Location is off"); said }
        assertTrue("the first screen says that location is off", said)
        assertEquals(s.place, place())
    }

    @Test fun aPlaceThatIsRightSaysNothing() {
        zone("Asia/Dubai")
        runBlocking { app.config.saveSetup(dubai(hours = 2)) }
        var said = false
        open(null, 3) { said = said || shown("No location yet") || shown("Location is off") || shown("Finding your location"); false }
        assertEquals("nothing to say in Dubai", false, said)
    }

    /** A place at [lon] with the clock of its own meridian, and the day it is there. */
    private inner class Noon(val lon: Double, now: Long) {
        // (Etc/GMT+3 is three hours BEHIND: the names count the other way.)
        val zone: ZoneId = Math.round(lon / 15).toInt().let { h -> ZoneId.of(if (h == 0) "UTC" else "Etc/GMT%+d".format(java.util.Locale.ROOT, -h)) }
        val date: LocalDate = Instant.ofEpochMilli(now).atZone(zone).toLocalDate()
        fun setup(now: Long) = LocalSetup(SetupPlace(GeoPoint(10.0, lon), zone.id, "Here", null, null, null, fromGps = true, fixedAtEpochMs = now - 25 * hour), alertsOn = true)
        fun dhuhr(now: Long): Long = setup(now).toConfig(now, zone, true) { null }!!.day(date).instant(Prayer.DHUHR)!!.toEpochMilli()
    }

    /**
     * Where Dhuhr is ten minutes from [now]. Its own clock stands near noon there, so no day turns while the test runs, at
     * whatever minute that is. (On UTC's clock, until 26 December 2026, the place wanted in the last ten minutes before
     * midnight lay over the date line, and its Dhuhr a day away.)
     */
    private fun tenMinutesBeforeDhuhr(now: Long): Noon {
        fun round(lon: Double) = if (lon < -180) lon + 360 else if (lon >= 180) lon - 360 else lon
        val near = Noon(round((720 - 10 - now / 60_000 % 1440) / 4.0), now)
        return Noon(round(near.lon + (near.dhuhr(now) - now - 10 * 60_000L) / 240_000.0), now)
    }

    /** The sum the next test stands on, at every minute of the day and through the year. */
    @Test fun thePlaceIsFoundAtEveryMinute() {
        val wrong = mutableListOf<String>(); var n = 0
        for (month in 1..12) for (day in listOf(1, 11, 21)) for (minute in 0 until 1440 step (if (day == 1) 1 else 13)) {
            val now = LocalDate.of(2026, month, day).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() + minute * 60_000L + 41_000L
            val noon = tenMinutesBeforeDhuhr(now); n++
            val away = noon.dhuhr(now) - now; val clock = Instant.ofEpochMilli(now).atZone(noon.zone).toLocalTime()
            if (kotlin.math.abs(away - 10 * 60_000L) > 30_000 || clock.hour !in 10..13) wrong += "$month/$day %02d:%02d UTC: Dhuhr in ${away / 1000} s, the clock there $clock".format(java.util.Locale.ROOT, minute / 60, minute % 60)
        }
        println("a place ten minutes before its Dhuhr: $n moments, ${wrong.size} wrong")
        assertTrue("${wrong.size} of $n:\n" + wrong.take(30).joinToString("\n"), wrong.isEmpty())
    }

    @Test fun oldSum() {
        val wrong = mutableListOf<String>(); var n = 0
        for (month in 1..12) for (minute in 0 until 1440) {
            val date = LocalDate.of(2026, month, 25); val now = date.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() + minute * 60_000L + 41_000L
            fun dhuhr(lon: Double) = LocalSetup(SetupPlace(GeoPoint(10.0, lon), "UTC", "Here", null, null, null, fromGps = true, fixedAtEpochMs = now - 25 * hour), alertsOn = true).toConfig(now, ZoneId.of("UTC"), true) { null }!!.day(date).instant(Prayer.DHUHR)!!.toEpochMilli()
            val lon = ((dhuhr(0.0) - now - 10 * 60_000L) / 240_000.0).let { if (it > 180) it - 360 else if (it < -180) it + 360 else it }
            n++; if (dhuhr(lon) - now !in 5 * 60_000L..15 * 60_000L) wrong += "$month/25 %02d:%02d (%d min)".format(java.util.Locale.ROOT, minute / 60, minute % 60, (dhuhr(lon) - now) / 60_000)
        }
        assertTrue("${wrong.size} of $n:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    /** A prayer that has rung does not ring again a few kilometres on, its time a few seconds later (alerts' rule). */
    @Test fun aPrayerThatHasRungDoesNotRingAgain() {
        // The place where Dhuhr is ten minutes from now, on that place's own clock (the watch's runs in it).
        val now = System.currentTimeMillis(); val noon = tenMinutesBeforeDhuhr(now); val lon = noon.lon; val today = noon.date
        zone(noon.zone.id)
        runBlocking { app.config.saveSetup(noon.setup(now)) }
        val rang = config().day(today).instant(Prayer.DHUHR)!!.toEpochMilli()
        assertTrue("(the test's own sum: Dhuhr in ${(rang - now) / 60_000} min)", rang - now in 5 * 60_000L..15 * 60_000L)
        waitFor { armedFor(config(), today, Prayer.DHUHR) > 0 }
        assertEquals("(armed before it has rung)", 1, armedFor(config(), today, Prayer.DHUHR))
        // It has rung (as the Adhan keeps it: AlertStore.markHandled), and the watch finds itself three kilometres on.
        app.createDeviceProtectedStorageContext().getSharedPreferences("noor_alert_state", Context.MODE_PRIVATE).edit()
            .putString("h.DHUHR", "$today@$rang@" + "%.2f/%.2f".format(java.util.Locale.ROOT, 10.0, lon)).commit()
        open(GeoPoint(10.02, lon), 20) { place().point.latitude > 10.01 }
        val c = config()
        assertEquals("looked again", 10.02, c.point.latitude, 0.001)
        // (Armed for the new place: its Asr, a few seconds from the old one's.)
        waitFor { armedFor(c, today, Prayer.DHUHR) == 0 && armedFor(c, today, Prayer.ASR) + armedFor(c, today.plusDays(1), Prayer.ASR) > 0 }
        assertEquals("rung, and armed again three kilometres on", 0, armedFor(c, today, Prayer.DHUHR))
        assertEquals("the next prayer is armed", 1, armedFor(c, today, Prayer.ASR) + armedFor(c, today.plusDays(1), Prayer.ASR))
    }

    /** The zone changes with the app closed: only the clock follows (Android gives no position then); the place is looked for when the app is opened. */
    @Test fun withTheAppClosedNothingIsLookedFor() {
        zone("Asia/Dubai")
        val s = dubai(hours = 2)
        runBlocking { app.config.saveSetup(s) }
        zone("Europe/London")
        runBlocking { app.config.refreshLocal() }
        assertEquals(s.place, place()); assertEquals("Europe/London", config().zoneId)
        open(londonAt, 20) { place().zoneId == "Europe/London" }
        assertEquals(londonAt.latitude, config().point.latitude, 0.01)
    }
}
