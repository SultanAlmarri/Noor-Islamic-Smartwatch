package com.noor.app.compat

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import com.noor.app.NoorApplication
import com.noor.app.data.LocationRepository
import com.noor.app.data.PlayServices
import com.noor.app.data.WatchSetup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (0.33) A phone without Google Play services (Huawei's since 2019, phones sold in China, phones with Google removed).
 * Robolectric's Android has none, so this is that phone: the app starts, the Watch page has its calm "set up your watch
 * first" state at once, nothing is sent to a watch, and "Use my location" gets its position from Android itself.
 * One test method (DataStore allows one instance per process). No phone was used.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoPlayServicesTest {
    @Test fun thePhoneWorksWithoutGooglePlayServices() = runBlocking {
        // The app has started (its start publishes to the watch and re-arms the alerts): nothing was thrown.
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val container = app.container

        // Google's own check, on this Android without Play services.
        PlayServices.forget()
        assertFalse("Robolectric has no Google Play services", PlayServices.available(app))

        // The Watch page: "set up your watch first", at once (the page shows a spinner until the first state comes).
        val setup = WatchSetup(app)
        val first = withTimeout(2_000) { setup.states().first() }
        assertTrue(first.wearUnavailable); assertTrue(first.connected.isEmpty())
        assertTrue(withTimeout(2_000) { setup.snapshot() }.wearUnavailable)
        assertTrue(withTimeout(2_000) { container.wear.status() }.unavailable)
        // Nothing is sent, and nothing waits: the settings, a face, a design, the sounds, a screen opened on the watch.
        container.settings.setManualCity("dxb")
        assertFalse(withTimeout(2_000) { container.wear.syncNow() })
        assertFalse(withTimeout(2_000) { setup.sendFace(com.noor.prayer.WatchFaces.DEFAULT) })
        assertFalse(withTimeout(2_000) { setup.openNoorOnWatch("node") })
        withTimeout(5_000) { container.watchSounds.syncIfNeeded(container.settings.current().alerts.copy(enabled = true)) }
        // Google's library, asked on a phone without Play services, posts its own notification about them: none here.
        val notes = shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications
        assertTrue("a notification about Google Play services: " + notes.map { it.extras.getCharSequence("android.title") },
            notes.none { it.extras.getCharSequence("android.title")?.contains("Google Play", ignoreCase = true) == true })

        // "Use my location": from Android's own location service.
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofHours(1))
        val lm = shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
        lm.setLocationEnabled(true)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) lm.setProviderEnabled(p, true)
        // Indoors: GPS never answers, the network does. (Until 0.32 only the first provider, GPS, was asked: the answer
        // came after its 20 seconds had run out, from what Android remembered.)
        val started = System.nanoTime()
        val asked = async(Dispatchers.Default) { container.location.refresh() }
        val until = started + 40_000_000_000L
        while (!asked.isCompleted && System.nanoTime() < until) {
            lm.simulateLocation(Location(LocationManager.NETWORK_PROVIDER).apply {
                latitude = 21.4225; longitude = 39.8262; accuracy = 30f
                time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
            shadowOf(Looper.getMainLooper()).idle(); delay(40)
        }
        val result = asked.await()
        assertTrue("the network's answer was not used as it came", System.nanoTime() - started < 12_000_000_000L)
        assertTrue("no position without Play services: $result", result is LocationRepository.Result.Updated)
        val known = (result as LocationRepository.Result.Updated).location
        assertEquals(21.4225, known.point.latitude, 1e-6); assertEquals(39.8262, known.point.longitude, 1e-6)
        assertEquals("Makkah's country, named offline", "SA", known.countryCode)
        assertEquals(known.point, container.settings.current().lastLocation?.point)

        // And where Play services are there, they are what is asked (the probe is the only thing that differs).
        val original = PlayServices.probe
        try {
            var asks = 0
            PlayServices.probe = { asks++; true }
            PlayServices.forget()
            assertTrue(PlayServices.available(app)); assertTrue(PlayServices.available(app))
            assertEquals("the answer is kept for a minute", 1, asks)
        } finally { PlayServices.probe = original; PlayServices.forget() }
    }
}
