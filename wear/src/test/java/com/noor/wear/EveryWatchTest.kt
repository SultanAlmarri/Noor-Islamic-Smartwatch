package com.noor.wear

import android.Manifest
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Looper
import android.os.SystemClock
import com.noor.wear.data.PhoneLink
import com.noor.wear.data.PlayServices
import com.noor.wear.data.StatusPublisher
import com.noor.wear.data.WatchLocation
import com.noor.wear.facepush.FacePush
import com.noor.wear.facepush.FaceState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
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
 * (0.33, the owner: "all types of watches") Watches that are not the owner's Galaxy Watch 5 Pro. What the watch app's
 * manifest asks of a watch, and a watch without Google Play services (those sold in China): no phone link, said at
 * once, and "Use my location" from Android's own location service. Robolectric (its Android has no Play services), no
 * watch. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EveryWatchTest {
    private val android = "http://schemas.android.com/apk/res/android"

    /** A tag of the app's manifest as built (every library's merged in): name to `required` (true when not said). */
    private fun declared(context: Context, tag: String): Map<String, Boolean> {
        val out = LinkedHashMap<String, Boolean>()
        context.assets.openXmlResourceParser("AndroidManifest.xml").use { x ->
            while (true) {
                val e = x.next()
                if (e == org.xmlpull.v1.XmlPullParser.END_DOCUMENT) break
                if (e == org.xmlpull.v1.XmlPullParser.START_TAG && x.name == tag)
                    x.getAttributeValue(android, "name")?.let { out[it] = x.getAttributeBooleanValue(android, "required", true) }
            }
        }
        return out
    }

    @Test fun aWatchOfAnyMakerWithOrWithoutGoogle() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorWearApp

        // ---- The manifest as built ----
        // Android refuses to install an app on a watch that lacks a library its manifest requires. The Watch Face Push
        // library requires Wear OS's "wear-sdk" (the released 0.32.0 watch APK says so: `aapt2 dump badging`,
        // "uses-library:'wear-sdk'"); Watch Face Push is only used on Wear OS 6, so the app must not require it.
        val libraries = declared(app, "uses-library")
        assertEquals("wear-sdk must be declared, and optional: $libraries", false, libraries["wear-sdk"])
        assertTrue("a required library: $libraries", libraries.none { it.value })
        // Only being a watch is required. Not GPS, not any location hardware (the location permissions would make
        // Google Play assume it), not a compass: Minhad works without each.
        val features = declared(app, "uses-feature")
        assertEquals(mapOf("android.hardware.type.watch" to true), features.filterValues { it })
        for (f in listOf("android.hardware.location", "android.hardware.location.gps", "android.hardware.location.network", "android.hardware.sensor.compass"))
            assertEquals("$f must be declared, and not required", false, features[f])

        // ---- Wear OS 4 and 5 (this is Android 14): no Watch Face Push, said as "unsupported", never an error ----
        assertEquals(FaceState.Unsupported, FacePush(app).state())
        assertEquals(FaceState.Unsupported, FacePush(app).installOrUpdate())

        // ---- A watch without Google Play services ----
        PlayServices.forget()
        assertFalse("Robolectric has no Google Play services", PlayServices.available(app))
        // No phone link, said at once (the settings page then offers what a watch on its own can do); nothing waits.
        assertEquals(PhoneLink.Phone.UNKNOWN, withTimeout(1_000) { app.phone.phone() })
        assertFalse(withTimeout(1_000) { app.phone.requestSync() })
        assertFalse(withTimeout(1_000) { app.phone.openDownloadOnPhone() })
        withTimeout(1_000) { StatusPublisher.publish(app) }
        withTimeout(1_000) { app.config.pullFromDataLayer() }

        // "Use my location": a fresh position from Android's own providers (until 0.32 only one Android happened to
        // remember from the last hour was looked for: on such a watch the place was found only by luck).
        shadowOf(app).grantPermissions(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
        org.robolectric.shadows.ShadowSystemClock.advanceBy(java.time.Duration.ofHours(3))
        val lm = shadowOf(app.getSystemService(Context.LOCATION_SERVICE) as LocationManager)
        lm.setLocationEnabled(true)
        for (p in listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)) lm.setProviderEnabled(p, true)
        // (What Android remembers is two hours old: not used, as before.)
        lm.setLastKnownLocation(LocationManager.GPS_PROVIDER, Location(LocationManager.GPS_PROVIDER).apply {
            latitude = 51.5; longitude = -0.12; accuracy = 10f
            time = System.currentTimeMillis() - 2 * 3_600_000L; elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos() - 2 * 3_600_000_000_000L
        })
        val asked = async(Dispatchers.Default) { app.location.locate() }
        // (A moment with nothing to give: a remembered fix alone must not be the answer.)
        delay(300)
        val until = System.nanoTime() + 30_000_000_000L
        while (!asked.isCompleted && System.nanoTime() < until) {
            lm.simulateLocation(Location(LocationManager.GPS_PROVIDER).apply {
                latitude = 24.4686; longitude = 39.6142; accuracy = 12f
                time = System.currentTimeMillis(); elapsedRealtimeNanos = SystemClock.elapsedRealtimeNanos()
            })
            shadowOf(Looper.getMainLooper()).idle(); delay(40)
        }
        val found = asked.await()
        assertTrue("no position without Play services: $found", found is WatchLocation.Result.Found)
        val place = (found as WatchLocation.Result.Found).place
        assertEquals(24.4686, place.point.latitude, 1e-6); assertEquals(39.6142, place.point.longitude, 1e-6)
        assertEquals("Madinah's country, named offline", "SA", place.countryCode)
    }
}
