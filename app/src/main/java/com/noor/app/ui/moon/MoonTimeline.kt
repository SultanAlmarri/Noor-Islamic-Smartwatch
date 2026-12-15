package com.noor.app.ui.moon

import com.noor.prayer.GeoPoint
import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.MoonState
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.floor
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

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

    /**
     * (December 2026) The stops the Moon passes through as a finger travels, in order of position: every day and every
     * principal phase that can be shown ([stopAt]: not a phase within [NOW_REACH] of now, not a day inside a phase's
     * detent), each with its Moon as [KEY] floats ([keyOf]). Neighbours are a fifth of a day apart or more.
     */
    private val keyPos: DoubleArray
    private val keyLook: FloatArray
    private val keyIsNow: BooleanArray
    init {
        // (A day a phase's detent covers is never shown: [stopAt] gives the phase there.)
        val marks = (-days..days).filter { stopAt(it.toDouble()).let { s -> !s.isPhase } }.map { Triple(it.toDouble(), dayStates[it + days], it == 0) } +
            phases.filter { abs(it.position) > NOW_REACH }.map { Triple(it.position, it.state, false) }
        val sorted = marks.sortedBy { it.first }
        keyPos = DoubleArray(sorted.size) { sorted[it].first }
        keyIsNow = BooleanArray(sorted.size) { sorted[it].third }
        keyLook = FloatArray(sorted.size * KEY).also { o -> sorted.forEachIndexed { k, m -> keyOf(m.second, o, k * KEY) } }
    }

    /** Where the celestial north stands on the disc (deg from the zenith, as [northOf]) at the anchor: [lookAt]'s default turn. */
    val anchorNorth: Float = northOf(dayStates[days]).toFloat()

    /**
     * (December 2026) What the Moon is drawn from at [position] while a finger travels (any position, not only the
     * stops), into [out] ([LOOK] floats, as [looks] writes them). The page shows the month a day at a time, each day at the
     * same clock time (and the principal phases at their moments): between two neighbouring stops the Moon goes from the
     * one to the other evenly, its lit side, its tilt and its face turning the shorter way, so that it changes smoothly
     * under the finger and is each stop's own Moon exactly on it. It is an in-between picture, not the Moon of an
     * in-between hour (that turns with the sky through the day: the Moon would spin under the finger). [now] (a [KEY]
     * look, [keyOf]) stands for day 0 when given: the page at rest on now shows the Moon of now, not of the moment the
     * month was built. No allocation. Only for drawing the moving Moon: what the page says is always a stop's own.
     *
     * (11 December 2026, the owner: "it keeps dancing around when I'm scrolling ... flipping up and down and left and
     * right") Every stop is held in the sky's turn of one moment, [north] (where the celestial north stands on the disc,
     * deg from the zenith: [northOf] of the Moon the page shows at rest on now, else the anchor's), not in its own: the
     * keys are the Moon against the celestial north ([keyOf]), turned by [north] here. So what changes under the finger
     * is the Moon's own change (its phase, the position angle of its lit side and of its axis, its libration), which is
     * slow and continuous, and never the sky's daily turn, which differs from one stop to the next by tens of degrees, up
     * to half a turn when the Moon passes near the zenith (the stops are days at a fixed clock time, at which the Moon
     * stands each day some 12° further from the meridian, and the phases at their own hours). On now it is exactly the
     * Moon as seen.
     */
    fun lookAt(position: Double, out: FloatArray, now: FloatArray? = null, north: Float = anchorNorth) {
        val p = position.coerceIn(keyPos.first(), keyPos.last())
        var i = 0
        while (i < keyPos.size - 2 && keyPos[i + 1] <= p) i++
        val span = keyPos[i + 1] - keyPos[i]
        val t = if (span > 0.0) ((p - keyPos[i]) / span).toFloat().coerceIn(0f, 1f) else 0f
        val a = if (now != null && keyIsNow[i]) now else keyLook
        val ao = if (a === now) 0 else i * KEY
        val b = if (now != null && keyIsNow[i + 1]) now else keyLook
        val bo = if (b === now) 0 else (i + 1) * KEY
        // The sunlight's direction: between the two, made a unit again (through a full or a new Moon it passes the middle
        // of the disc, as the lit side swings round, instead of turning the long way).
        var lx = a[ao] + (b[bo] - a[ao]) * t; var ly = a[ao + 1] + (b[bo + 1] - a[ao + 1]) * t; var lz = a[ao + 2] + (b[bo + 2] - a[ao + 2]) * t
        val l = sqrt(lx * lx + ly * ly + lz * lz)
        if (l > 1e-6f) { lx /= l; ly /= l; lz /= l }
        // Turned from the celestial north to the sky of [north] (a turn of the disc's plane: a limb angle th becomes
        // th + north; x = -sin th, y = -cos th).
        val nr = Math.toRadians(north.toDouble()); val cn = cos(nr).toFloat(); val sn = sin(nr).toFloat()
        out[0] = lx * cn + ly * sn; out[1] = ly * cn - lx * sn; out[2] = lz
        // The face: its axis the shorter way round, the libration in between.
        val axis = a[ao + 3] + turn(a[ao + 3], b[bo + 3]) * t + north
        faceInto(axis, a[ao + 4] + (b[bo + 4] - a[ao + 4]) * t, a[ao + 5] + (b[bo + 5] - a[ao + 5]) * t, out, 3)
        out[12] = a[ao + 6] + (b[bo + 6] - a[ao + 6]) * t
    }

    companion object {
        /** How near (in days) a position must be to a principal phase for the phase to be shown: its detent. */
        const val PHASE_REACH = 0.25
        /** "Now" keeps this much of the track (days) whatever phase is near. */
        const val NOW_REACH = 0.2
        /** Floats in a look: the sunlight's direction in the disc's frame (3), the rows of the face (9), the lit share (1). */
        const val LOOK = 13
        /** Floats in a stop's Moon for [lookAt]: the sunlight's direction (3), the axis, the libration in longitude and latitude (deg), the lit share. */
        const val KEY = 7

        /**
         * Writes [s] as a stop's Moon ([KEY] floats) into [out] at [at]: against the celestial north (its light and axis
         * as if the celestial north were up: [turned] to 0), so that [lookAt] can hold every stop in one sky's turn.
         */
        fun keyOf(s: MoonState, out: FloatArray, at: Int = 0) {
            val n = turned(s, 0.0)
            val l = com.noor.app.ui.today.MoonLook.lightOf(n)
            out[at] = l[0]; out[at + 1] = l[1]; out[at + 2] = l[2]
            out[at + 3] = n.axis.toFloat(); out[at + 4] = s.librationLon.toFloat(); out[at + 5] = s.librationLat.toFloat()
            out[at + 6] = s.illuminated.toFloat()
        }

        /**
         * (11 December 2026) Where the celestial north stands on [s]'s disc as it is seen: deg from the zenith,
         * counter-clockwise, as [MoonState.axis] is measured (0..360). The sky's turn at that moment and place (it follows
         * the parallactic angle); [MoonState.axisNorth] is the axis's angle from it.
         */
        fun northOf(s: MoonState): Double = mod360(s.axis - s.axisNorth)

        /**
         * [s] as it would look in a sky turned so that the celestial north stands at [north] (deg from the zenith,
         * [northOf]): its bright limb and axis turned together by the difference, everything else (phase, libration,
         * place, distance) its own. With [north] = [northOf] of [s] itself, [s] exactly.
         */
        fun turned(s: MoonState, north: Double): MoonState {
            val d = north - northOf(s)
            if (d == 0.0) return s
            return MoonState(
                s.unixSeconds, s.altitude, s.apparentAltitude, s.azimuth, s.distanceKm, s.semidiameter, s.illuminated, s.phaseAngle,
                s.elongation, mod360(s.brightLimb + d), mod360(s.axis + d), s.librationLon, s.librationLat, s.brightLimbNorth, s.axisNorth, s.parallactic,
            )
        }

        private fun mod360(x: Double): Double = ((x % 360.0) + 360.0) % 360.0

        /** From [a] to [b] (deg) the shorter way round. */
        private fun turn(a: Float, b: Float): Float = ((b - a) % 360f + 540f) % 360f - 180f

        /**
         * [com.noor.app.ui.today.MoonLook.faceOf] for an axis and a libration (deg), its three rows into [out] from [at]:
         * the same rotations (the disc to its axis, tilted by the libration in latitude, turned by that in longitude),
         * without making arrays.
         */
        fun faceInto(axisDeg: Float, lonDeg: Float, latDeg: Float, out: FloatArray, at: Int) {
            val ta = Math.toRadians(axisDeg.toDouble()); val lo = Math.toRadians(lonDeg.toDouble()); val la = Math.toRadians(latDeg.toDouble())
            val st = sin(ta); val ct = cos(ta); val sb = sin(la); val cb = cos(la); val sl = sin(lo); val cl = cos(lo)
            // ry · p: the disc's frame tilted by the libration in latitude.
            val q00 = sb * st; val q01 = sb * ct; val q02 = cb
            val q10 = ct; val q11 = -st; val q12 = 0.0
            val q20 = -cb * st; val q21 = -cb * ct; val q22 = sb
            // rz · (ry · p): turned by the libration in longitude.
            out[at] = (cl * q00 - sl * q10).toFloat(); out[at + 1] = (cl * q01 - sl * q11).toFloat(); out[at + 2] = (cl * q02 - sl * q12).toFloat()
            out[at + 3] = (sl * q00 + cl * q10).toFloat(); out[at + 4] = (sl * q01 + cl * q11).toFloat(); out[at + 5] = (sl * q02 + cl * q12).toFloat()
            out[at + 6] = q20.toFloat(); out[at + 7] = q21.toFloat(); out[at + 8] = q22.toFloat()
        }

        /** Writes [s]'s look into [out] at [at]: what the GPU Moon is drawn from ([MoonShader]), as [MoonPictures] draws it. */
        fun looks(s: MoonState, out: FloatArray, at: Int = 0) {
            val l = com.noor.app.ui.today.MoonLook.lightOf(s); val f = com.noor.app.ui.today.MoonLook.faceOf(s)
            out[at] = l[0]; out[at + 1] = l[1]; out[at + 2] = l[2]
            for (r in 0..2) for (c in 0..2) out[at + 3 + 3 * r + c] = f[r][c]
            out[at + 12] = s.illuminated.toFloat()
        }

        private fun sec(t: Instant) = t.epochSecond + t.nano / 1e9

        /**
         * (11 December 2026, review: ±15 days was short) The pages' window: a lunation and a day either side, so every
         * phase of the month before and after is in reach.
         */
        const val PAGE_DAYS = 30

        /** Builds the window (about 40 ms of arithmetic on a phone for ±15 days: off the main thread). */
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
