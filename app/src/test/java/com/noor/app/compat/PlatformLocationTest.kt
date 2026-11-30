package com.noor.app.compat

import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import com.noor.shared.location.PlatformLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
 * (0.33) A position from Android's own location service, for phones and watches without Google Play services
 * ([PlatformLocation]). Robolectric's location service, no phone. On Android 14, and on Android 10: Huawei's phones
 * without Google run it, and it has no "current location" call (until 0.32 such a phone was given only a position
 * Android happened to remember, or nothing).
 */
abstract class PlatformLocationCases {
    protected val app: Context get() = RuntimeEnvironment.getApplication()
    private val lm get() = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager

    private fun fix(provider: String, lat: Double, lon: Double, accuracy: Float, ageMs: Long = 0L) = Location(provider).apply {
        latitude = lat; longitude = lon; this.accuracy = accuracy
        time = System.currentTimeMillis() - ageMs
        elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - ageMs * 1_000_000L
    }

    /** Runs [ask] on another thread while this one (Robolectric's main thread) plays the location service. */
    private fun <T> answering(ask: suspend () -> T, service: () -> Unit): T = runBlocking {
        val asked = async(Dispatchers.Default) { ask() }
        val until = System.nanoTime() + 20_000_000_000L
        while (!asked.isCompleted && System.nanoTime() < until) {
            service(); shadowOf(Looper.getMainLooper()).idle(); delay(40)
        }
        assertTrue("no answer in 20 s", asked.isCompleted)
        asked.await()
    }

    /** Time passes: what Android remembers is no longer "current" (a fix under ten seconds old counts as one). */
    private fun later() = org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofMinutes(2))

    @Test fun aFixFromAndroidsOwnProviders() {
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofHours(2))
        val s = shadowOf(lm)
        s.setLocationEnabled(true)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) s.setProviderEnabled(p, true)

        // No provider answers in time: the newest position Android remembers, if it is not too old.
        s.setLastKnownLocation(LocationManager.NETWORK_PROVIDER, fix(LocationManager.NETWORK_PROVIDER, 24.0, 54.0, 50f, ageMs = 20 * 60_000L))
        s.setLastKnownLocation(LocationManager.GPS_PROVIDER, fix(LocationManager.GPS_PROVIDER, 24.5, 54.5, 10f, ageMs = 5 * 60_000L))
        val remembered = answering({ PlatformLocation.current(app, precise = true, timeoutMs = 300) }) { }
        assertEquals("the newer of the two", 24.5, remembered!!.latitude, 1e-6)
        assertEquals(24.5, PlatformLocation.lastKnown(app)!!.latitude, 1e-6)
        assertNull("older than asked for", PlatformLocation.lastKnown(app, maxAgeMs = 60_000L))
        assertNull("older than asked for", runBlocking { PlatformLocation.current(app, precise = true, timeoutMs = 100, lastKnownMaxAgeMs = 60_000L) })

        // Indoors: GPS never answers, the network does. The first answer is used (0.32 asked GPS alone and waited).
        val net = answering({ PlatformLocation.current(app, precise = false, timeoutMs = 15_000) }) {
            s.simulateLocation(fix(LocationManager.NETWORK_PROVIDER, 25.2048, 55.2708, 40f))
        }
        assertNotNull("the network's fix", net)
        assertEquals(25.2048, net!!.latitude, 1e-6); assertEquals(55.2708, net.longitude, 1e-6)

        // With the precise permission a rough first answer waits a moment for a sharper one.
        later()
        var sent = 0
        val sharp = answering({ PlatformLocation.current(app, precise = true, timeoutMs = 15_000, graceMs = 10_000) }) {
            if (sent++ < 5) s.simulateLocation(fix(LocationManager.NETWORK_PROVIDER, 25.30, 55.30, 1500f))
            else s.simulateLocation(fix(LocationManager.GPS_PROVIDER, 25.2048, 55.2708, 8f))
        }
        assertEquals("the sharper fix is the one used", 8f, sharp!!.accuracy, 0.01f)
        // ... but not for ever: when none comes, the rough one is the answer.
        later()
        val rough = answering({ PlatformLocation.current(app, precise = true, timeoutMs = 15_000, graceMs = 300) }) {
            s.simulateLocation(fix(LocationManager.NETWORK_PROVIDER, 25.30, 55.30, 1500f))
        }
        assertEquals(1500f, rough!!.accuracy, 0.01f)

        // Location switched off: no provider is asked, so there is no waiting for one.
        later()
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) s.setProviderEnabled(p, false)
        s.setLocationEnabled(false)
        val started = System.nanoTime()
        answering({ PlatformLocation.current(app, precise = true, timeoutMs = 15_000) }) { }
        assertTrue("it did not wait for providers that are off", System.nanoTime() - started < 5_000_000_000L)
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PlatformLocationTest : PlatformLocationCases()

/** Android 10: no `LocationManager.getCurrentLocation`; a single update is asked for instead. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
class PlatformLocationAndroid10Test : PlatformLocationCases()
