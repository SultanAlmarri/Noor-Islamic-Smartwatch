package com.noor.app.ui.location

import android.Manifest
import android.app.AlarmManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import com.noor.alerts.AlertScheduler
import com.noor.app.NoorApplication
import com.noor.app.data.DailyConfig
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Relocator
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.util.TimeZone
import java.util.concurrent.CopyOnWriteArrayList

/**
 * (25 December 2026) "Use my current location" with a city chosen by hand: the city, its times and its alarms stay until
 * the phone's position is there, and then give way in one step. Until now the place was automatic at once and the
 * position looked for afterwards: with none ever saved the place was gone, and every alarm with it, until one came,
 * perhaps never (indoors); with an old one saved, the times and the alarms were meanwhile a city's left long ago.
 * The app's own container on Robolectric's Android (no Google Play services): no real GPS, no real alarm.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ChosenPlaceStaysTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val container get() = app.container
    private val locations get() = shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
    private val problems = ArrayList<String>()

    private fun pump(ms: Long, until: () -> Boolean = { false }): Boolean {
        val end = System.currentTimeMillis() + ms
        while (System.currentTimeMillis() < end) { if (until()) return true; shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(25) }
        return until()
    }
    private fun now() = runBlocking { container.settings.current() }
    private fun shown() = now().let { "${it.locationMode} ${PrayerProvider.place(it)?.nameEn}" }
    private fun armedAt() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms.map { it.triggerAtTime }
    /** The next prayer's alarm for the settings as they are, or null where nothing can be armed. */
    private fun nextAlarm() = runBlocking { AlertScheduler.reschedule(app).next?.at?.toEpochMilli() }

    private fun positionComes() = locations.simulateLocation(Location(LocationManager.NETWORK_PROVIDER).apply {
        latitude = 24.4539; longitude = 54.3773; accuracy = 30f
        time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
    })

    @Test fun theChosenCityStaysUntilThePositionIsThere() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        runBlocking {
            container.settings.setManualCity("dxb"); container.settings.setOnboardingDone()
            container.settings.updateAlerts { it.copy(enabled = true) }
        }
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        locations.setLocationEnabled(true)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) locations.setProviderEnabled(p, true)
        val dubai = nextAlarm()
        assertNotNull("an alarm armed for Dubai", dubai)
        assertEquals("MANUAL Dubai", shown())
        // Every place the app's followers are given while this runs.
        val places = CopyOnWriteArrayList<String>()
        val watching = CoroutineScope(Dispatchers.Default)
        watching.launch { container.settings.settings.collect { s -> val p = PrayerProvider.place(s)?.nameEn ?: "no place"; if (places.lastOrNull() != p) places += p } }
        pump(3_000) { places.isNotEmpty() }
        val vm = LocationViewModel(app)
        var closed = 0

        // No position was ever saved, and none comes.
        val first = vm.useAutomatic { closed++ }
        pump(4_000)
        if (shown() != "MANUAL Dubai") problems += "while it looks: ${shown()}"
        if (dubai !in armedAt()) problems += "while it looks: Dubai's alarm is gone, ${armedAt().size} armed"
        pump(20_000) { container.relocator.last.value != null }
        if (container.relocator.last.value?.outcome != Relocator.Outcome.NoFix) problems += "nothing says that no position came: ${container.relocator.last.value}"
        if (shown() != "MANUAL Dubai") problems += "after none came: ${shown()}"
        if (dubai !in armedAt()) problems += "after none came: Dubai's alarm is gone, ${armedAt().size} armed"
        if (places.toList() != listOf("Dubai")) problems += "the places meanwhile: $places"
        // (The answer is there a moment before that search has ended: the next touch comes after it.)
        pump(5_000) { first.isCompleted }
        assertTrue("the first search has ended", first.isCompleted)
        assertEquals("the page stays open when nothing was found", 0, closed)

        // A position saved long ago in another city, and a new one that comes after some seconds: from Dubai straight there.
        // The button touched twice in a row: one search, and the page closes once.
        runBlocking {
            container.settings.setManualCity("dxb")
            container.settings.saveLocation(KnownLocation(GeoPoint(21.4225, 39.8262), "Asia/Riyadh", "Makkah", "SA", null, System.currentTimeMillis() - 40L * 86_400_000L, "مكة", precise = true))
        }
        pump(3_000) { places.lastOrNull() == "Dubai" }
        places.clear(); places += "Dubai"; closed = 0
        vm.useAutomatic { closed++ }
        vm.useAutomatic { closed++ }
        pump(5_000)
        if (shown() != "MANUAL Dubai") problems += "with an old position, while it looks: ${shown()}"
        if (nextAlarm() != dubai) problems += "with an old position, while it looks: another city's alarm"
        pump(15_000) { positionComes(); now().let { it.locationMode == LocationMode.AUTO && it.lastLocation?.point?.latitude == 24.4539 } }
        pump(1_500)
        val s = now()
        assertEquals("the position that came", LocationMode.AUTO to 24.4539, s.locationMode to s.lastLocation?.point?.latitude)
        if (places.size != 2 || places[0] != "Dubai") problems += "from Dubai to the new place in one step, but: $places"
        assertEquals("the page closes once, with the new place", 1, closed)
        val there = runBlocking { DailyConfig.get(s, container.timetables) }!!
        assertEquals("the times are the new place's", 24.4539, there.point.latitude, 1e-9)
        val next = nextAlarm()
        if (next == dubai || next !in armedAt()) problems += "the alarms did not follow to the new place"
        watching.cancel()

        // A search the home screen's button began: the page waits for that one, and closes too.
        runBlocking { container.settings.setManualCity("dxb") }
        pump(5_000) { !container.relocator.running.value }
        closed = 0
        container.scope.launch { container.relocator.run(Relocator.Asker.HOME) }
        pump(3_000) { container.relocator.running.value }
        val waiting = vm.useAutomatic { closed++ }
        pump(15_000) { positionComes(); waiting.isCompleted }
        assertEquals("the page closes with the home screen's search", 1 to LocationMode.AUTO, closed to now().locationMode)
        assertEquals("", problems.joinToString("\n"))
    }
}
