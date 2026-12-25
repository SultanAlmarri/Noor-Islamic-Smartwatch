package com.noor.wear

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.content.Intent
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.test.core.app.ActivityScenario
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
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
import java.time.LocalDate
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
    @get:Rule val rule = createEmptyComposeRule()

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
                if (at != null) for (p in listOf(LocationManager.NETWORK_PROVIDER, LocationManager.GPS_PROVIDER)) lm.simulateLocation(Location(p).apply {
                    latitude = at.latitude; longitude = at.longitude; accuracy = 12f
                    time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
                })
                shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle()
                if (done()) return true
                Thread.sleep(50)
            }
        }
        return done()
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
        // The Adhan's alarms are London's, each once, and none is left of Dubai's.
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("tomorrow's Fajr in London, armed once: ${alarms()}", 1, armedFor(c, tomorrow, Prayer.FAJR) + armedFor(c, tomorrow.minusDays(1), Prayer.FAJR))
        assertEquals("Dubai's Fajr still armed: ${alarms()}", 0, listOf(tomorrow.minusDays(1), tomorrow, tomorrow.plusDays(1)).sumOf { armedFor(before, it, Prayer.FAJR) })
        assertTrue("still the watch's own settings", runBlocking { app.config.state.first().source } == ConfigSource.WATCH)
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
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) lm.setProviderEnabled(p, false)
        var said = false
        open(null, 20) { said = said || shown("Dubai") && shown("No location yet"); said }
        assertTrue("the first screen says that Dubai is not where the watch is", said)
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

    /** A prayer that has rung does not ring again a few kilometres on, its time a few seconds later (alerts' rule). */
    @Test fun aPrayerThatHasRungDoesNotRingAgain() {
        zone("Asia/Dubai")
        runBlocking { app.config.saveSetup(dubai(hours = 25)) }
        val old = config()
        val days = (0L..2L).map { LocalDate.now(old.zone).plusDays(it) }
        // (As the Adhan keeps it when it has rung: AlertStore.markHandled.)
        val kept = app.createDeviceProtectedStorageContext().getSharedPreferences("noor_alert_state", Context.MODE_PRIVATE).edit()
        for (p in Prayer.entries) kept.putString("h." + p.name, days.joinToString(",") { d -> "$d@${old.day(d).instant(p)!!.toEpochMilli()}@25.20/55.27" })
        kept.commit()
        open(GeoPoint(25.2300, 55.3200), 20) { place().point.latitude > 25.22 }
        val c = config()
        assertEquals("looked again", 25.23, c.point.latitude, 0.001)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals("rung in Dubai, armed again 6 km on", emptyList<String>(), days.dropLast(1).flatMap { d -> Prayer.entries.filter { it.isPrayer && armedFor(c, d, it) > 0 }.map { "$it $d" } })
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
