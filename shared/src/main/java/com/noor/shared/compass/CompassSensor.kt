package com.noor.shared.compass

import android.content.Context
import android.hardware.GeomagneticField
import android.hardware.Sensor
import android.hardware.SensorEvent
import android.hardware.SensorEventListener
import android.hardware.SensorManager
import android.hardware.display.DisplayManager
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface
import android.view.Display
import com.noor.prayer.GeoPoint
import com.noor.prayer.qibla.CompassAssessment
import com.noor.prayer.qibla.CompassAssessor
import com.noor.prayer.qibla.CompassMath
import com.noor.prayer.qibla.CompassTracker
import com.noor.prayer.qibla.HeadingFilter
import com.noor.prayer.qibla.Qibla
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate

/** One compass reading, already corrected to true north. */
data class CompassReading(
    /** Heading of the screen's top edge (the phone's top, the watch's 12 o'clock), degrees clockwise from true north, smoothed. */
    val trueHeadingDeg: Double,
    /** Magnetic declination applied (east positive), from the World Magnetic Model for this place and date. */
    val declinationDeg: Double,
    /** The sensor's own estimate of heading accuracy, when the device reports one (rotation-vector sensor). */
    val headingAccuracyDeg: Double?,
    val magnetometerStatus: Int?,
    val fieldMicroTesla: Double?,
    val expectedFieldMicroTesla: Double,
    val tiltDeg: Double,
    val assessment: CompassAssessment,
    /** Which sensors produced the heading. */
    val source: Source,
    /** The accuracy estimate as shown, in steady steps (0.9.7, phone); null: shown from [headingAccuracyDeg]. */
    val shownAccuracyDeg: Int? = null,
) {
    enum class Source { ROTATION_VECTOR, ACCELEROMETER_MAGNETOMETER }
}

sealed interface CompassAvailability {
    data object Available : CompassAvailability
    /** No magnetometer: the device cannot measure direction at all. */
    data object NoSensor : CompassAvailability
}

/**
 * Wraps Android's motion sensors. Sensors are registered only while the flow is collected (the Qibla screen is on
 * screen), so the compass costs no battery otherwise. [samplingUs] is the rotation-vector rate (the watch asks for a
 * slower one than the phone). [steady] (0.9.7, the phone): the verdict from a [CompassTracker], which does not flicker
 * when a reading sits near a limit; otherwise each reading is judged on its own, as before (the watch).
 */
class CompassSensor(private val context: Context, private val samplingUs: Int = SensorManager.SENSOR_DELAY_GAME, private val steady: Boolean = false) {
    private val sm = context.getSystemService(Context.SENSOR_SERVICE) as SensorManager
    private val rotation: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ROTATION_VECTOR)
    private val magnetic: Sensor? = sm.getDefaultSensor(Sensor.TYPE_MAGNETIC_FIELD)
    private val accel: Sensor? = sm.getDefaultSensor(Sensor.TYPE_ACCELEROMETER)

    /** Any magnetometer at all (the default one, a wake-up or uncalibrated one, or the device says it has a compass). */
    private val anyMagnetometer: Boolean = magnetic != null || runCatching {
        sm.getSensorList(Sensor.TYPE_MAGNETIC_FIELD).isNotEmpty() || sm.getSensorList(Sensor.TYPE_MAGNETIC_FIELD_UNCALIBRATED).isNotEmpty() ||
            context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_SENSOR_COMPASS)
    }.getOrDefault(false)

    val availability: CompassAvailability = availability(anyMagnetometer, rotation != null, ownFusion = magnetic != null && accel != null)

    companion object {
        /**
         * Whether the device can find north. (0.33) It needs a magnetometer: some cheap phones and tablets report a
         * rotation-vector sensor made of the accelerometer and gyroscope alone, whose "north" is wherever the device
         * pointed when it was switched on; until now that counted as a compass, and the Qibla would have been drawn
         * from it. And with a magnetometer but neither a rotation-vector sensor nor an accelerometer there is nothing
         * to level the reading with: no heading ever came, and the screen waited for one for ever.
         * [ownFusion]: the magnetometer and accelerometer this class reads itself where there is no rotation vector.
         */
        fun availability(anyMagnetometer: Boolean, rotationVector: Boolean, ownFusion: Boolean): CompassAvailability =
            if ((anyMagnetometer && rotationVector) || ownFusion) CompassAvailability.Available else CompassAvailability.NoSensor

        /**
         * (0.33, the screens' bug hunt, merged with the rule above) The same from the three sensors there are: a
         * magnetometer alone gives no heading (the Qibla page said "Starting the compass" for ever), and a rotation
         * vector without a magnetometer is not a compass.
         */
        fun availabilityOf(rotationVector: Boolean, magnetometer: Boolean, accelerometer: Boolean): CompassAvailability =
            availability(anyMagnetometer = magnetometer, rotationVector = rotationVector, ownFusion = magnetometer && accelerometer)
    }

    fun readings(at: GeoPoint): Flow<CompassReading> = callbackFlow {
        val geo = GeomagneticField(at.latitude.toFloat(), at.longitude.toFloat(), at.elevationM.toFloat(), System.currentTimeMillis())
        val declination = geo.declination.toDouble()
        val expectedUt = geo.fieldStrength / 1000.0 // nT → µT
        val filter = HeadingFilter()
        val tracker = CompassTracker()
        val r = FloatArray(9)
        val remapped = FloatArray(9)
        val gravity = FloatArray(3)
        val geomag = FloatArray(3)
        var haveGravity = false; var haveGeomag = false
        var magStatus: Int? = null
        var fieldUt: Double? = null
        var headingAccuracy: Double? = null

        // The sensors report on a thread of their own, not the main thread (a reading comes up to 100 times a second);
        // every callback below runs on it, so the state above is only touched there. trySend is thread-safe.
        val thread = HandlerThread("NoorCompass").apply { start() }
        val handler = Handler(thread.looper)

        val displays = context.getSystemService(DisplayManager::class.java)
        fun readRotation(): Int = displays?.getDisplay(Display.DEFAULT_DISPLAY)?.rotation ?: Surface.ROTATION_0
        // The screen's rotation, read when the first reading comes and again whenever the display changes (rather than
        // with every reading): the same value, without asking the system for it a hundred times a second.
        var rotationNow = -1
        fun displayRotation(): Int { if (rotationNow < 0) rotationNow = readRotation(); return rotationNow }
        val displayListener = object : DisplayManager.DisplayListener {
            override fun onDisplayAdded(displayId: Int) {}
            override fun onDisplayRemoved(displayId: Int) {}
            override fun onDisplayChanged(displayId: Int) { if (displayId == Display.DEFAULT_DISPLAY) rotationNow = readRotation() }
        }

        fun emit(timestamp: Long, source: CompassReading.Source) {
            // Keep the heading tied to the top of the screen even if the screen is rotated.
            val (ax, ay) = when (displayRotation()) {
                Surface.ROTATION_90 -> SensorManager.AXIS_Y to SensorManager.AXIS_MINUS_X
                Surface.ROTATION_180 -> SensorManager.AXIS_MINUS_X to SensorManager.AXIS_MINUS_Y
                Surface.ROTATION_270 -> SensorManager.AXIS_MINUS_Y to SensorManager.AXIS_X
                else -> SensorManager.AXIS_X to SensorManager.AXIS_Y
            }
            SensorManager.remapCoordinateSystem(r, ax, ay, remapped)
            val att = CompassMath.attitude(remapped)
            val trueHeading = Qibla.normalize(att.azimuthDeg + declination)
            val smoothed = filter.update(trueHeading, timestamp)
            if (steady) {
                val assessment = tracker.assess(headingAccuracy, magStatus, expectedUt, att.tiltDeg, timestamp)
                trySend(CompassReading(smoothed, declination, headingAccuracy, magStatus, tracker.smoothedField, expectedUt, att.tiltDeg, assessment, source,
                    tracker.shownEstimate(headingAccuracy)))
            } else {
                val assessment = CompassAssessor.assess(headingAccuracy, magStatus, fieldUt, expectedUt, att.tiltDeg)
                trySend(CompassReading(smoothed, declination, headingAccuracy, magStatus, fieldUt, expectedUt, att.tiltDeg, assessment, source))
            }
        }

        val listener = object : SensorEventListener {
            override fun onSensorChanged(e: SensorEvent) {
                when (e.sensor.type) {
                    Sensor.TYPE_ROTATION_VECTOR -> {
                        SensorManager.getRotationMatrixFromVector(r, e.values)
                        // values[4]: estimated heading accuracy in radians, or -1 when unavailable.
                        headingAccuracy = if (e.values.size > 4 && e.values[4] >= 0) Math.toDegrees(e.values[4].toDouble()) else null
                        emit(e.timestamp, CompassReading.Source.ROTATION_VECTOR)
                    }
                    Sensor.TYPE_MAGNETIC_FIELD -> {
                        System.arraycopy(e.values, 0, geomag, 0, 3); haveGeomag = true
                        fieldUt = CompassAssessor.magnitude(e.values)
                        tracker.field(fieldUt!!, e.timestamp)
                        magStatus = e.accuracy
                        if (rotation == null && haveGravity && SensorManager.getRotationMatrix(r, null, gravity, geomag)) {
                            emit(e.timestamp, CompassReading.Source.ACCELEROMETER_MAGNETOMETER)
                        }
                    }
                    Sensor.TYPE_ACCELEROMETER -> {
                        // Low-pass the accelerometer to approximate gravity for the fallback path.
                        if (!haveGravity) System.arraycopy(e.values, 0, gravity, 0, 3)
                        else for (i in 0..2) gravity[i] += 0.15f * (e.values[i] - gravity[i])
                        haveGravity = true
                    }
                }
            }

            override fun onAccuracyChanged(sensor: Sensor, accuracy: Int) {
                if (sensor.type == Sensor.TYPE_MAGNETIC_FIELD) magStatus = accuracy
            }
        }

        displays?.registerDisplayListener(displayListener, handler)
        rotation?.let { sm.registerListener(listener, it, samplingUs, handler) }
        // The field strength decides the accuracy shown: read it as often as the heading, so a change shows at once.
        magnetic?.let { sm.registerListener(listener, it, samplingUs, handler) }
        if (rotation == null) accel?.let { sm.registerListener(listener, it, samplingUs, handler) }
        awaitClose {
            sm.unregisterListener(listener)
            displays?.unregisterDisplayListener(displayListener)
            thread.quitSafely()
        }
    }.conflate()
}
