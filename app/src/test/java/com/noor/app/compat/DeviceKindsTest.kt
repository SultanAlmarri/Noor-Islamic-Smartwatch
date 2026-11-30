package com.noor.app.compat

import android.content.ActivityNotFoundException
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.app.ActivityOptionsCompat
import com.noor.app.ui.components.launchSafely
import com.noor.shared.compass.CompassAvailability
import com.noor.shared.compass.CompassSensor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

/**
 * (0.33) Phones that are not the owner's: what the app's manifest asks of a device, a phone with no compass, and a
 * phone without Android's file picker. Robolectric, no phone. One test method (DataStore, one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DeviceKindsTest {
    @Test fun nothingOptionalIsRequiredAndMissingPartsAreSaidCalmly() {
        val app = RuntimeEnvironment.getApplication()

        // ---- The manifest as built (merged with every library's): no hardware is required to install Minhad. ----
        // Google Play hides an app from every device that lacks a feature its manifest requires, and a permission
        // requires one silently: the location permissions made "android.hardware.location" required until 0.32 (the
        // released 0.32.0 APK says so: `aapt2 dump badging`, "uses-implied-feature"), and a touchscreen is assumed.
        val features = Manifests.features(app)
        for (name in listOf(
            "android.hardware.location", "android.hardware.location.gps", "android.hardware.location.network",
            "android.hardware.touchscreen", "android.hardware.sensor.compass", "android.hardware.sensor.accelerometer",
        )) assertEquals("$name must be declared, and not required", false, features[name])
        assertTrue("a required feature: " + features.filterValues { it }, features.none { it.value })
        // (Features that permissions would imply if they were ever added, each of which hides the app from devices.)
        val permissions = app.packageManager.getPackageInfo(app.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty().toSet()
        val implying = mapOf(
            "android.permission.CAMERA" to "android.hardware.camera", "android.permission.RECORD_AUDIO" to "android.hardware.microphone",
            "android.permission.BLUETOOTH" to "android.hardware.bluetooth", "android.permission.BLUETOOTH_CONNECT" to "android.hardware.bluetooth",
            "android.permission.BLUETOOTH_SCAN" to "android.hardware.bluetooth", "android.permission.CALL_PHONE" to "android.hardware.telephony",
            "android.permission.READ_PHONE_STATE" to "android.hardware.telephony", "android.permission.SEND_SMS" to "android.hardware.telephony",
            "android.permission.ACCESS_WIFI_STATE" to "android.hardware.wifi", "android.permission.CHANGE_WIFI_STATE" to "android.hardware.wifi",
            "android.permission.BODY_SENSORS" to "android.hardware.sensor.heartrate",
        )
        for ((permission, feature) in implying) if (permission in permissions)
            assertEquals("$permission implies $feature: declare it not required", false, features[feature])
        // (Nor any system library: the phone app must install on a phone that has none of Wear OS's.)
        assertTrue("a required library: " + Manifests.libraries(app), Manifests.libraries(app).none { it.value })
        // (Every screen size and density is supported: no <supports-screens> or <compatible-screens> narrows it.)
        assertFalse(Manifests.tags(app).any { it == "supports-screens" || it == "compatible-screens" })

        // ---- A phone with no compass ----
        val none: CompassAvailability = CompassAvailability.NoSensor
        // A magnetometer with the rotation-vector sensor, or with the accelerometer: a compass.
        assertEquals(CompassAvailability.Available, CompassSensor.availability(anyMagnetometer = true, rotationVector = true, ownFusion = false))
        assertEquals(CompassAvailability.Available, CompassSensor.availability(anyMagnetometer = true, rotationVector = false, ownFusion = true))
        // No magnetometer: no compass, whatever else the phone reports (until 0.32 a rotation-vector sensor alone, which
        // some phones make of the accelerometer and gyroscope, counted: its "north" is not north).
        assertEquals(none, CompassSensor.availability(anyMagnetometer = false, rotationVector = true, ownFusion = false))
        assertEquals(none, CompassSensor.availability(anyMagnetometer = false, rotationVector = false, ownFusion = false))
        // A magnetometer and nothing to level it with: no heading can come (until 0.32 the screen waited for ever).
        assertEquals(none, CompassSensor.availability(anyMagnetometer = true, rotationVector = false, ownFusion = false))

        // The same through Android's sensor service.
        val sensors = shadowOf(app.getSystemService(SensorManager::class.java))
        assertEquals("a phone with no sensors", none, CompassSensor(app).availability)
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ROTATION_VECTOR))
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        assertEquals("a rotation vector without a magnetometer is not a compass", none, CompassSensor(app).availability)
        sensors.addSensor(ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD))
        assertEquals(CompassAvailability.Available, CompassSensor(app).availability)

        // ---- A phone without Android's file picker: "Import a sound" does nothing, and Minhad stays open ----
        fun <I> launcher(c: ActivityResultContract<I, *>, fail: Boolean, launched: MutableList<I>) = object : ActivityResultLauncher<I>() {
            override val contract: ActivityResultContract<I, *> get() = c
            override fun launch(input: I, options: ActivityOptionsCompat?) {
                if (fail) throw ActivityNotFoundException("No Activity found to handle Intent { act=android.intent.action.OPEN_DOCUMENT }")
                launched += input
            }
            override fun unregister() {}
        }
        val launched = mutableListOf<Array<String>>()
        assertFalse(launcher(ActivityResultContracts.OpenDocument(), fail = true, launched).launchSafely(arrayOf("audio/*")))
        assertTrue(launcher(ActivityResultContracts.OpenDocument(), fail = false, launched).launchSafely(arrayOf("audio/*")))
        assertEquals(1, launched.size)
    }
}

/** The app's own manifest as it was built (every library's merged in), read from the package itself. */
internal object Manifests {
    private const val ANDROID = "http://schemas.android.com/apk/res/android"

    private fun <T> walk(context: android.content.Context, visit: (android.content.res.XmlResourceParser) -> T?): List<T> {
        val out = ArrayList<T>()
        context.assets.openXmlResourceParser("AndroidManifest.xml").use { xml ->
            while (true) {
                val e = xml.next()
                if (e == org.xmlpull.v1.XmlPullParser.END_DOCUMENT) break
                if (e == org.xmlpull.v1.XmlPullParser.START_TAG) visit(xml)?.let { out += it }
            }
        }
        return out
    }

    /** Every tag's name. */
    fun tags(context: android.content.Context): List<String> = walk(context) { it.name }

    /** `<uses-feature>`: name to whether it is required (the default when not said). */
    fun features(context: android.content.Context): Map<String, Boolean> = walk(context) { x ->
        if (x.name != "uses-feature") null
        else x.getAttributeValue(ANDROID, "name")?.let { it to x.getAttributeBooleanValue(ANDROID, "required", true) }
    }.toMap()

    /** `<uses-library>`: name to whether it is required. */
    fun libraries(context: android.content.Context): Map<String, Boolean> = walk(context) { x ->
        if (x.name != "uses-library") null
        else x.getAttributeValue(ANDROID, "name")?.let { it to x.getAttributeBooleanValue(ANDROID, "required", true) }
    }.toMap()
}
