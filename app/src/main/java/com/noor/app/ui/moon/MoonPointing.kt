package com.noor.app.ui.moon

import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import com.noor.prayer.qibla.Qibla
import java.time.Instant
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * (0.29) "Find the Moon": where the Moon is from where the phone points. Pure arithmetic, tested (MoonPointingTest).
 * Bearings are true (the compass's heading is already corrected by the magnetic declination of the place: CompassSensor).
 */
object MoonPointing {
    /** Within this many degrees the phone counts as pointing at the Moon (a phone's compass is good to a few degrees). */
    const val AHEAD_DEG = 6.0

    /**
     * Where the Moon stands on the dial, from the direction the top of the phone points ([heading], degrees from true
     * north) to the Moon's [azimuth]: (-180, 180], positive clockwise (to the right). The dial draws it there.
     */
    fun relative(azimuth: Double, heading: Double): Double = Qibla.turn(heading, azimuth)

    fun ahead(relative: Double): Boolean = abs(relative) <= AHEAD_DEG

    /** The nearest of the eight compass points to [azimuth]: 0 north, 1 northeast, ... 7 northwest. */
    fun compassPoint(azimuth: Double): Int = ((azimuth / 45.0).roundToInt() % 8 + 8) % 8
}

/**
 * (0.29) The Moon's next rise and set after a moment, and where it rises: what "Find the Moon" says while it is below the
 * horizon (or when it sets while it is up). From the tested ephemeris (moonrise and moonset as the almanacs define them:
 * the upper limb on the horizon with 34′ of refraction).
 */
class MoonSkyEvents(val nextRise: Instant?, val riseAzimuth: Double?, val nextSet: Instant?) {
    companion object {
        /** Within [hours] of [now] (two days: there is always a rise and a set in that time, except near the poles). */
        fun of(now: Instant, point: GeoPoint, hours: Int = 48): MoonSkyEvents {
            val s = now.epochSecond + now.nano / 1e9
            val ev = Moon.risesAndSets(s, s + hours * 3600.0, point.latitude, point.longitude, point.elevationM)
            fun inst(x: Double) = Instant.ofEpochMilli((x * 1000).toLong())
            val rise = ev.firstOrNull { it.second }?.let { inst(it.first) }
            val set = ev.firstOrNull { !it.second }?.let { inst(it.first) }
            return MoonSkyEvents(rise, rise?.let { Moon.at(it, point).azimuth }, set)
        }
    }
}
