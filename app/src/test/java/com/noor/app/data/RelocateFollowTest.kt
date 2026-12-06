package com.noor.app.data

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import com.noor.alerts.AlertScheduler
import com.noor.app.NoorApplication
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (0.34) The locate button's place reaches everything that follows the place, as any change of place does: the times
 * (the configuration the pages, the notification, the widgets and the watch are all given, DailyConfig) and the alarms,
 * re-armed by the app's own follower of the settings for the new place's times. Then the phone's side of it
 * ([LocationRepository] as the button's source, on Robolectric's Android without Google Play services): location off is
 * seen; a remembered position, however recent it looked to the old refresh, is never taken for "now"; a position that
 * comes is. One test method (DataStore allows one instance per process). Software, not a phone: no real GPS, no real alarm.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RelocateFollowTest {
    @Test fun theTimesAndTheAlarmsFollowTheNewPlace() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val container = app.container
        val settings = container.settings
        settings.setManualCity("dxb"); settings.setOnboardingDone()
        settings.updateAlerts { it.copy(enabled = true) }
        val dubai = AlertScheduler.reschedule(app).next
        assertNotNull("an alarm armed for Dubai", dubai)
        val dubaiProfile = PrayerProvider.place(settings.current())!!.let { PrayerProvider.profile(settings.current(), it).id }

        // The button, with a stand-in for the GPS: the phone is in Makkah now.
        val makkah = KnownLocation(GeoPoint(21.4225, 39.8262), java.time.ZoneId.systemDefault().id, "Makkah", "SA", null, System.currentTimeMillis(), "مكة", precise = true)
        val source = object : Relocator.Source {
            override fun permitted() = true
            override fun servicesOn() = true
            override suspend fun freshFix(timeoutMs: Long) = Relocator.Fix(makkah.point, true, System.currentTimeMillis())
            override suspend fun describe(fix: Relocator.Fix, previous: KnownLocation?) = makkah.copy(fixedAtEpochMs = fix.atEpochMs)
        }
        val adapter = object : Relocator.Settings {
            override suspend fun current() = settings.current()
            override suspend fun saveAutomatic(l: KnownLocation) { settings.saveLocation(l, automatic = true) }
        }
        val o = Relocator(source, adapter, container.scope).run() as Relocator.Outcome.Found
        assertTrue(o.switched); assertTrue(o.moved); assertEquals("Makkah", o.place.nameEn)

        val s = settings.current()
        assertEquals(LocationMode.AUTO, s.locationMode)
        val place = PrayerProvider.place(s)!!
        assertEquals(21.4225, place.point.latitude, 1e-9)
        assertNotEquals("Makkah's own authority, not Dubai's", dubaiProfile, PrayerProvider.profile(s, place).id)
        val config = DailyConfig.get(s, container.timetables)!!
        assertEquals("the configuration every follower is given is Makkah's", 21.4225, config.point.latitude, 1e-9)

        // The alarms: re-armed by the app's follower (debounced), each at Makkah's time for its day.
        // (AlertScheduler.lastStatus: the last arming's next prayer alarm; the test armed Dubai's itself above.)
        fun matches(n: com.noor.prayer.alerts.PlannedAlert?) = n != null && n.at != dubai!!.at && config.day(n.date).instant(n.prayer) == n.at
        val until = System.currentTimeMillis() + 20_000
        while (!matches(AlertScheduler.lastStatus?.next) && System.currentTimeMillis() < until) { shadowOf(Looper.getMainLooper()).idle(); delay(100) }
        val next = AlertScheduler.lastStatus?.next
        assertTrue("the alarms were re-armed at Makkah's times (Dubai's next: ${dubai!!.prayer} ${dubai.at}; now: $next)", matches(next))
        val am = shadowOf(app.getSystemService(android.app.AlarmManager::class.java))
        assertTrue("Android holds an alarm at Makkah's next prayer", am.scheduledAlarms.any { it.triggerAtTime == next!!.at.toEpochMilli() })
        assertFalse("and none at Dubai's", am.scheduledAlarms.any { it.triggerAtTime == dubai.at.toEpochMilli() })

        // The phone's side: LocationRepository as the button's source.
        val repo = container.location
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        val lm = shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
        lm.setLocationEnabled(false)
        assertFalse("location off is seen", repo.servicesOn())
        lm.setLocationEnabled(true)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) lm.setProviderEnabled(p, true)
        assertTrue(repo.servicesOn())
        // A position Android remembers from an hour ago (the city left behind): never "now".
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofHours(2))
        val old = Location(LocationManager.NETWORK_PROVIDER).apply {
            latitude = 25.2048; longitude = 55.2708; accuracy = 30f
            time = System.currentTimeMillis() - 3_600_000L; elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - 3_600_000_000_000L
        }
        lm.setLastKnownLocation(LocationManager.NETWORK_PROVIDER, old)
        lm.setLastKnownLocation(LocationManager.GPS_PROVIDER, old)
        val none = async(Dispatchers.Default) { repo.freshFix(3_000) }
        while (!none.isCompleted) { shadowOf(Looper.getMainLooper()).idle(); delay(40) }
        assertNull("a remembered position is not taken for now", none.await())
        // A position that comes now is.
        val asked = async(Dispatchers.Default) { repo.freshFix(10_000) }
        val stop = System.currentTimeMillis() + 15_000
        while (!asked.isCompleted && System.currentTimeMillis() < stop) {
            lm.simulateLocation(Location(LocationManager.NETWORK_PROVIDER).apply {
                latitude = 24.4539; longitude = 54.3773; accuracy = 30f
                time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
            shadowOf(Looper.getMainLooper()).idle(); delay(40)
        }
        val fix = asked.await()
        assertNotNull("a position that came now", fix)
        assertEquals(24.4539, fix!!.point.latitude, 1e-6)
    }
}
