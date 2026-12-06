package com.noor.app.ui.qibla

import android.content.Context
import android.hardware.Sensor
import android.hardware.SensorManager
import com.noor.shared.compass.CompassAvailability
import com.noor.shared.compass.CompassSensor
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSensor

/**
 * (0.33 bug hunt) A phone with a magnetometer but neither a rotation-vector sensor nor an accelerometer cannot tell
 * which way it points: the Qibla page and Find the Moon say there is no compass, instead of "Starting the compass" for
 * ever (0.32 bug hunt, "found, not fixed"). Every other set of sensors is as before.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class CompassAvailabilityTest {
    @Test fun aMagnetometerAloneIsNoCompass() {
        // The rule, for every set of the three sensors.
        val a = CompassAvailability.Available; val none = CompassAvailability.NoSensor
        assertEquals(none, CompassSensor.availabilityOf(rotationVector = false, magnetometer = false, accelerometer = false))
        assertEquals(none, CompassSensor.availabilityOf(rotationVector = false, magnetometer = false, accelerometer = true))
        assertEquals(none, CompassSensor.availabilityOf(rotationVector = false, magnetometer = true, accelerometer = false))
        assertEquals(a, CompassSensor.availabilityOf(rotationVector = false, magnetometer = true, accelerometer = true))
        // (Merged with the compatibility audit's rule: a rotation vector without any magnetometer is not a compass.)
        assertEquals(none, CompassSensor.availabilityOf(rotationVector = true, magnetometer = false, accelerometer = false))
        assertEquals(a, CompassSensor.availabilityOf(rotationVector = true, magnetometer = true, accelerometer = false))
        assertEquals(a, CompassSensor.availabilityOf(rotationVector = true, magnetometer = true, accelerometer = true))

        // A phone with a magnetometer only, as Android describes it.
        val context = RuntimeEnvironment.getApplication()
        val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
        shadowOf(sm).addSensor(ShadowSensor.newInstance(Sensor.TYPE_MAGNETIC_FIELD))
        assertEquals(none, CompassSensor(context).availability)
        // With an accelerometer as well, a heading can be made.
        shadowOf(sm).addSensor(ShadowSensor.newInstance(Sensor.TYPE_ACCELEROMETER))
        assertEquals(a, CompassSensor(context).availability)
    }
}
