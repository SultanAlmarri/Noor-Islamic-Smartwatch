package com.noor.prayer.astro

import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.dayIn
import java.time.Instant
import java.time.ZoneId

/**
 * (0.27) The figures of the Moon page for a place and a moment, all from [Moon] (tested against JPL's DE421: MoonTest):
 * the Moon now, how long since the last new moon, today's moonrise and moonset (the local day of [zone]), and the next
 * new and full moons.
 */
class MoonReport(
    val now: MoonState,
    /** Seconds since the last new moon. */
    val ageSeconds: Double,
    /** The phase's name, [Moon.phaseIndex]. */
    val phase: Int,
    val rise: Instant?,
    val set: Instant?,
    val nextNew: Instant,
    val nextFull: Instant,
) {
    companion object {
        fun of(at: Instant, point: GeoPoint, zone: ZoneId): MoonReport {
            val s = at.epochSecond + at.nano / 1e9
            val m = Moon.at(s, point.latitude, point.longitude, point.elevationM)
            val lastNew = Moon.previousPhase(s, Moon.NEW)
            val (rise, set) = Moon.riseSet(at.dayIn(zone), zone, point)
            fun inst(x: Double) = Instant.ofEpochMilli((x * 1000).toLong())
            return MoonReport(m, s - lastNew, Moon.phaseIndex(m.elongation), rise, set, inst(Moon.nextPhase(s, Moon.NEW)), inst(Moon.nextPhase(s, Moon.FULL)))
        }
    }
}
