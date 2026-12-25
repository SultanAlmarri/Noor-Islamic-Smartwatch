package com.noor.wear

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.LocationServices
import com.google.android.gms.tasks.Tasks
import com.noor.wear.data.PlayServices
import com.noor.wear.data.WatchLocation
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import java.lang.reflect.Proxy
import java.time.Duration

/** Google's location service with no fresh position to give, only the last one it remembers. */
@Implements(LocationServices::class)
class ShadowLocationServices {
    companion object {
        var last: Location? = null

        @JvmStatic @Implementation fun getFusedLocationProviderClient(@Suppress("UNUSED_PARAMETER") context: Context): FusedLocationProviderClient =
            Proxy.newProxyInstance(FusedLocationProviderClient::class.java.classLoader, arrayOf(FusedLocationProviderClient::class.java)) { _, m, _ ->
                when (m.name) {
                    "getLastLocation" -> Tasks.forResult(last)
                    "getCurrentLocation" -> Tasks.forResult<Location?>(null)
                    else -> null
                }
            } as FusedLocationProviderClient
    }
}

/**
 * (25 December 2026) "Use my location" with no fresh position to be had: Google's service then gives the last one it
 * remembers, however old. Until then the watch took it as today's: landed in London, indoors, it could be set to Dubai
 * again, "just now". One hour at most, as with Android's own service from the start.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ShadowLocationServices::class])
class OldPositionTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val probe = PlayServices.probe

    @After fun end() { PlayServices.probe = probe; PlayServices.forget(); ShadowLocationServices.last = null }

    private fun ask(ageMinutes: Long): WatchLocation.Result {
        PlayServices.forget(); PlayServices.probe = { true }
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        ShadowLocationServices.last = Location(LocationManager.FUSED_PROVIDER).apply {
            latitude = 25.2048; longitude = 55.2708; accuracy = 20f
            time = System.currentTimeMillis() - ageMinutes * 60_000L
            elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - Duration.ofMinutes(ageMinutes).toNanos()
        }
        return runBlocking { app.location.locate() }
    }

    @Test fun aRememberedPositionIsAnHourOldAtMost() {
        org.robolectric.shadows.ShadowSystemClock.advanceBy(Duration.ofDays(10))
        for (age in listOf(0L, 30L, 59L)) {
            val r = ask(age)
            assertTrue("$age min old: $r", r is WatchLocation.Result.Found)
            assertEquals(25.2048, (r as WatchLocation.Result.Found).place.point.latitude, 1e-6)
        }
        for (age in listOf(61L, 6 * 60L, 3 * 24 * 60L)) assertEquals("$age min old", WatchLocation.Result.Unavailable, ask(age))
    }
}
