package com.noor.app.ui.moon

import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.MoonState
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.roundToInt

/**
 * (0.29) The month the Moon page travels through: [days] days either side of [anchor] (the moment the page opened, kept
 * within half an hour of now), as the scrubber and the drag on the Moon show it. Pure arithmetic on the app's ephemeris
 * ([Moon], tested against JPL's DE421): built once off the main thread, then only read while a finger moves.
 *
 * Positions are in days from the anchor: day n is the same clock time n days later at the place ([dayMoment]), and a
 * moment between two days sits between them in proportion (a day with a clock change is 23 or 25 hours long). What is
 * shown at a position is a [Stop]: the nearest whole day, or one of the four principal phases (new moon, first quarter,
 * full moon, last quarter) at its exact moment when the position is within [PHASE_REACH] of it: the scrubber has a
 * detent there, so "Full Moon" is shown at the moment of the full moon itself, not on the day around it. "Now" keeps
 * [NOW_REACH] of its own, so a phase a few hours away never hides it.
 */
class MoonTimeline private constructor(
    val anchor: Instant,
    val zone: ZoneId,
    val point: GeoPoint,
    val days: Int,
    /** The principal phases in the window, in time order. */
    val phases: List<PhaseMark>,
    /** The new moons (unix seconds) from the last one before the window to the last one in it, in order: for the age. */
    private val newMoons: DoubleArray,
    /** The Moon at each day's moment, day -[days] .. +[days]. */
    private val dayStates: Array<MoonState>,
) {
    /** A principal phase: [kind] is [Moon.NEW], [Moon.FIRST_QUARTER], [Moon.FULL] or [Moon.LAST_QUARTER]. */
    class PhaseMark(val kind: Int, val at: Instant, val position: Double, val state: MoonState)

    /** What is shown at a position: a whole [day] (0 is now), or the principal phase [phase] (its [Moon] kind), at [position]. */
    data class Stop(val day: Int, val phase: Int, val position: Double) {
        val isPhase: Boolean get() = phase >= 0
        val isNow: Boolean get() = !isPhase && day == 0
    }

    /** The moment of day [n] (0 is the anchor): the same clock time at the place, n days on. */
    fun dayMoment(n: Int): Instant = if (n == 0) anchor else anchor.atZone(zone).plusDays(n.toLong()).toInstant()

    /** Where [t] lies, in days from the anchor (fractional between two days). */
    fun positionOf(t: Instant): Double {
        val s = t.epochSecond + t.nano / 1e9
        var n = floor((s - anchor.epochSecond) / 86400.0).toInt()
        while (sec(dayMoment(n)) > s) n--
        while (sec(dayMoment(n + 1)) <= s) n++
        val a = sec(dayMoment(n)); val b = sec(dayMoment(n + 1))
        return n + (s - a) / (b - a)
    }

    /** What is shown at [position] (clamped to the window): a phase's detent, else the nearest day. */
    fun stopAt(position: Double): Stop {
        val p = position.coerceIn(-days.toDouble(), days.toDouble())
        if (abs(p) > NOW_REACH) {
            phases.filter { abs(it.position - p) <= PHASE_REACH }.minByOrNull { abs(it.position - p) }?.let {
                return Stop(it.position.roundToInt(), it.kind, it.position)
            }
        }
        val d = p.roundToInt()
        return Stop(d, -1, d.toDouble())
    }

    /** The stop of the whole day [day] (TalkBack's steps and the "Now" button). */
    fun dayStop(day: Int): Stop { val d = day.coerceIn(-days, days); return Stop(d, -1, d.toDouble()) }

    fun moment(stop: Stop): Instant = phaseOf(stop)?.at ?: dayMoment(stop.day)

    /** The Moon at [stop] (computed when the timeline was built). */
    fun state(stop: Stop): MoonState = phaseOf(stop)?.state ?: dayStates[stop.day.coerceIn(-days, days) + days]

    private fun phaseOf(stop: Stop): PhaseMark? = if (!stop.isPhase) null else phases.firstOrNull { it.kind == stop.phase && it.position == stop.position }

    /** Seconds since the last new moon at or before [t] (the Moon's age); the new moon's own moment is age 0. */
    fun ageSeconds(t: Instant): Double {
        val s = sec(t)
        var last = newMoons[0]
        for (n in newMoons) if (n <= s + 0.5) last = n
        return (s - last).coerceAtLeast(0.0)
    }

    companion object {
        /** How near (in days) a position must be to a principal phase for the phase to be shown: its detent. */
        const val PHASE_REACH = 0.25
        /** "Now" keeps this much of the track (days) whatever phase is near. */
        const val NOW_REACH = 0.2

        private fun sec(t: Instant) = t.epochSecond + t.nano / 1e9

        /** Builds the window (about 40 ms of arithmetic on a phone: off the main thread). */
        fun build(anchor: Instant, zone: ZoneId, point: GeoPoint, days: Int = 15): MoonTimeline {
            fun dm(n: Int) = if (n == 0) anchor else anchor.atZone(zone).plusDays(n.toLong()).toInstant()
            val from = sec(dm(-days)); val to = sec(dm(days))
            val states = Array(2 * days + 1) { Moon.at(dm(it - days), point) }
            val marks = ArrayList<Pair<Int, Double>>()
            for (kind in 0..3) {
                var t = Moon.nextPhase(from - 1.0, kind)
                while (t <= to) { marks += kind to t; t = Moon.nextPhase(t + 3600.0, kind) }
            }
            marks.sortBy { it.second }
            val news = ArrayList<Double>()
            news += Moon.previousPhase(from, Moon.NEW)
            marks.filter { it.first == Moon.NEW }.forEach { if (it.second > news.last() + 3600.0) news += it.second }
            val shell = MoonTimeline(anchor, zone, point, days, emptyList(), news.toDoubleArray(), states)
            val phases = marks.map { (kind, s) ->
                val at = Instant.ofEpochMilli((s * 1000).toLong())
                PhaseMark(kind, at, shell.positionOf(at), Moon.at(at, point))
            }
            return MoonTimeline(anchor, zone, point, days, phases, news.toDoubleArray(), states)
        }
    }
}
