package com.noor.app.ui.location

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import com.noor.app.NoorApplication
import com.noor.app.data.KnownLocation
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (0.33 bug hunt) The map's "my location" button asked Google's location service only: on a phone without Google Play
 * services (Robolectric has none, as Huawei's phones and the 0.32 emulator), or when it had no last position, the button
 * did nothing. It now takes Android's own last-known position, else the last automatic fix Minhad saved; without the
 * location permission, nothing, as before. One test method: DataStore is a per-process singleton.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class MapMyLocationTest {
    @Test fun myLocationWithoutGooglesService() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val vm = LocationViewModel(app)
        // No permission: nothing.
        assertNull(vm.lastPosition())

        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)
        // Nothing known anywhere: still nothing.
        assertNull(vm.lastPosition())

        // Minhad's own last automatic fix (Abu Dhabi).
        app.container.settings.saveLocation(KnownLocation(GeoPoint(24.4539, 54.3773), "Asia/Dubai", "Abu Dhabi", "AE", null, System.currentTimeMillis()))
        val saved = vm.lastPosition()
        assertNotNull("the saved fix was not used", saved)
        assertEquals(24.4539, saved!!.latitude, 1e-6)

        // Android's own last-known position (Dubai) comes before it.
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as LocationManager
        shadowOf(lm).setProviderEnabled(LocationManager.GPS_PROVIDER, true)
        shadowOf(lm).simulateLocation(Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 25.2048; longitude = 55.2708; time = System.currentTimeMillis(); accuracy = 5f
        })
        val p = vm.lastPosition()
        assertNotNull("Android's own position was not used", p)
        assertEquals(25.2048, p!!.latitude, 1e-6)
        assertEquals(55.2708, p.longitude, 1e-6)
    }
}
