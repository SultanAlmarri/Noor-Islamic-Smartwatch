package com.noor.app.ui.today

import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.MoonState
import com.noor.prayer.sky.DayCurve
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin

/**
 * (0.27) Where a point of the sky is drawn on the home screen, on the Sun's own terms: the map that puts the Moon where
 * it really stands relative to the Sun's path and the horizon. The owner, 28 November 2026: "in the low, medium, and high
 * settings, I want the moon to be astronomically accurate, even in its position in the sky and its face and its phase and
 * everything".
 *
 * The home screen's Sun is drawn on a fixed shape ([SimpleArch]): its ends where it really rises and sets (azimuth on a
 * fixed scale, [SimpleArch.HALF_SPAN] degrees to half the width), its top at the arch's top at noon, evenly in time in
 * between. So the screen is not a picture of the sky through a lens; it is a map whose scales the arch sets. This class is
 * that map, made so that:
 *
 * - **the Sun is exactly on it**: a point of the sky where the Sun is at some moment of the day is drawn exactly where the
 *   Sun is drawn at that moment (so the Moon over the Sun in an eclipse is drawn over the drawn Sun);
 * - **across, azimuth**: inside the azimuths the Sun crosses that day, the time warp of the arch (the azimuth the Sun has
 *   at a moment goes where the Sun is drawn at that moment); outside them, the arch's own fixed scale on from its ends,
 *   ever slower towards the side, so that the disc never leaves the picture (26 December 2026: with the Sun's constant curve
 *   London's winter Moon went out by the side up to 111 minutes before it set, still 20° up); facing the noon Sun, never
 *   mirrored, as the Sun is. High up, and behind the person, a bearing is taken on round the front ([seen]);
 * - **up, altitude** of the upper limb with refraction (the Sun's own "apparent" height, [SkyGeometry.apparent]): 0 on the
 *   horizon that is seen there ([SimpleArch.rimAt]); up to the noon Sun's height, the arch's own scale ([SimpleArch.kArch],
 *   px per degree); above it (heights the Sun does not reach that day) the same scale while it fits, else evenly squeezed
 *   so that the zenith is at [topY]; and along the Sun's day, bent by the difference between the arch's shape and the Sun's
 *   real height at that x, as much at the Sun's height as there, less above and below it, none on the horizon or at the
 *   zenith. Monotone both ways: what is higher in the sky is higher on the screen, what is left is left.
 *
 * Distances are not kept (no flat picture can keep them along a stylised arch); the order of things, the horizon and the
 * Sun are.
 */
internal class MoonMap(private val scene: SkyScene, private val arch: SimpleArch, private val w: Float, private val horizonY: Float, arcTopY: Float) {
    private val kA = 0.5 * w / SimpleArch.HALF_SPAN
    /** The zenith's height on the screen (px): under the status bar and the place, behind the upper text at most. */
    val topY: Float = 0.30f * arcTopY
    /** The noon Sun's apparent height (deg), and the scale up to it and above it (px per degree). */
    private val aN: Double
    private val k: Double
    private val kUp: Double
    init {
        val noon = SkyGeometry.apparent(scene.path.maxElevation)
        val ka = arch.kArch.toDouble()
        if (arch.arch && ka.isFinite() && ka > 0 && noon in 0.5..90.0) {
            aN = noon; k = ka
            val room = max(horizonY - topY - k * aN, 1.0)
            kUp = min(k, room / max(90.0 - aN, 1e-3))
        } else {
            aN = 90.0; k = (horizonY - topY) / 90.0; kUp = k
        }
    }

    /** Height over the horizon (px) for an apparent height [a] (deg), before the bend of the Sun's day. */
    fun lift(a: Double): Double {
        val c = a.coerceIn(0.0, 90.0)
        return if (c <= aN) k * c else k * aN + kUp * (c - aN)
    }

    // The Sun's day, sampled: its azimuth from the noon Sun's, where it is drawn, its apparent height, the bend there.
    private val n = 241
    private val sA = DoubleArray(n); private val sX = DoubleArray(n); private val sAlt = DoubleArray(n); private val sBend = DoubleArray(n)
    private val day: Boolean
    private val travel = arch.travel
    init {
        val p = scene.panorama
        val t0 = max(arch.rise, 0.0); val t1 = min(arch.set, 1.0)
        day = arch.arch && t1 - t0 > 1e-3
        if (day) for (j in 0 until n) {
            val t = t0 + (t1 - t0) * j / (n - 1)
            val a = max(0.0, SkyGeometry.apparent(scene.elevationAt(t)))
            sA[j] = seen(p.acrossAt(t), a)
            sX[j] = arch.x(t).toDouble()
            sAlt[j] = a
            val base = horizonY - arch.rimAt(sX[j].toFloat())
            val g = lift(a)
            sBend[j] = max((base - arch.y(t)) - g, -0.45 * g)
        }
        // Across, the map must run one way. The arch moves the Sun evenly in time while its azimuth can stall (summer
        // mornings) or even turn back for hours (the tropics' summer, when the noon Sun is beyond the zenith: at Makkah in
        // June it moves further north-east until mid-morning). There no map that keeps the order of bearings can follow
        // the drawn Sun: the stretch where its bearing turns back is found (the closest one-way run to the Sun's bearings,
        // by pooling adjacent violators) and crossed evenly from the bearing before it to the bearing after it; and the
        // map never runs steeper than [STEEP] times the day's mean px per degree. Everywhere else it is exact
        // (MoonPlacementTest).
        if (day) {
            val mean = abs((sX[n - 1] - sX[0]) / (sA[n - 1] - sA[0]).let { if (abs(it) < 1e-6) 1e-6 else it })
            val steep = max(STEEP * mean, 2 * kA)
            val u = DoubleArray(n) { travel * sA[it] }
            // Pool adjacent violators: blocks of equal value, each the mean of its samples, rising block to block.
            val bStart = IntArray(n); val bEnd = IntArray(n); val bSum = DoubleArray(n); var nb = 0
            for (j in 0 until n) {
                bStart[nb] = j; bEnd[nb] = j; bSum[nb] = u[j]; nb++
                while (nb > 1 && bSum[nb - 2] / (bEnd[nb - 2] - bStart[nb - 2] + 1) >= bSum[nb - 1] / (bEnd[nb - 1] - bStart[nb - 1] + 1)) {
                    bEnd[nb - 2] = bEnd[nb - 1]; bSum[nb - 2] += bSum[nb - 1]; nb--
                }
            }
            for (b in 0 until nb) {
                val i0 = bStart[b]; val i1 = bEnd[b]
                if (i1 == i0) continue
                val m = bSum[b] / (i1 - i0 + 1)
                val span = abs(sX[i1] - sX[i0]) / steep
                val from = if (i0 > 0) u[i0 - 1] else m - span / 2
                val to = if (i1 < n - 1) u[i1 + 1] else m + span / 2
                for (j in i0..i1) u[j] = from + (to - from) * (j - i0 + 1).toDouble() / (i1 - i0 + 2)
            }
            for (j in 0 until n) sA[j] = travel * u[j]
            for (j in 1 until n) {
                val least = travel * sA[j - 1] + abs(sX[j] - sX[j - 1]) / steep
                if (travel * sA[j] < least) sA[j] = travel * least
            }
        }
    }
    /** The middle of the Sun's day across (deg): a bearing is taken within half a turn of it. */
    private val centre = if (day) (sA[0] + sA[n - 1]) / 2 else 0.0

    /**
     * (26 December 2026) The bearing [across] of a point at the apparent height [a] (deg) as the picture takes it. A bearing says
     * little near the point straight overhead: Dubai's Moon passing a degree north of it went out of the picture by its left
     * side and came in again by its right, within minutes. So high up (from 50°, wholly from 85°) every point is drawn in to
     * the middle, and a point behind the person (from the horizon to 60° up, more and more) is taken forward: such a Moon goes
     * over from side to side through the middle, over hours. On the horizon nothing changes. The Sun's own bearings are taken so
     * too, so the Sun stays exactly on the map and the Moon exactly over it in an eclipse.
     */
    private fun seen(across: Double, a: Double): Double {
        if (a <= 0.0) return across
        val h = min(a, 90.0) * PI / 180; val b = across * PI / 180
        val right = cos(h) * sin(b); var front = cos(h) * cos(b)
        front += ease(-0.25, 0.25, -front) * ease(0.0, 60.0, a) * (0.6 - front) + ease(50.0, 85.0, a)
        var turn = atan2(right, front) * 180 / PI - across
        while (turn > 180) turn -= 360.0
        while (turn <= -180) turn += 360.0
        return across + turn
    }
    private fun ease(from: Double, to: Double, v: Double): Double = ((v - from) / (to - from)).coerceIn(0.0, 1.0).let { it * it * (3 - 2 * it) }

    /** (26 December 2026) Beside the Sun's day, from [edge] on by [along] px: at the arch's scale first, then ever slower, never nearer the side than [SIDE]. */
    private fun beside(edge: Double, along: Double): Float {
        val room = max(if (along > 0) (1 - SIDE) * w - edge else edge - SIDE * w, 0.005 * w)
        val go = room * (1 - exp(-abs(along) / room))
        return (if (along > 0) edge + go else edge - go).toFloat()
    }

    /** The bearing within half a turn of the middle of the Sun's day. */
    private fun near(across: Double): Double {
        var a = across
        while (a > centre + 180) a -= 360.0
        while (a <= centre - 180) a += 360.0
        return a
    }

    /** (26 December 2026) 1 in front of the person .. 0 straight behind, where the way goes on at the picture's other side (far north only). */
    fun inFront(across: Double, height: Double): Double = 1 - ease(165.0, 178.0, abs(near(seen(across, height)) - centre))

    /** Screen x (px) of a point at azimuth [across] from the noon Sun's (deg, positive to the right) and the apparent height [height] (deg). */
    fun x(across: Double, height: Double = 0.0): Float {
        val a = near(seen(across, height))
        if (!day) return (0.5 - DayCurve.CROSSING).let { half -> if (abs(kA * a) <= half * w) (w / 2 + kA * a).toFloat() else
            beside(w / 2 + (if (a > 0) half else -half) * w, kA * a - (if (a > 0) half else -half) * w) }
        val u = travel * a
        val u0 = travel * sA[0]; val u1 = travel * sA[n - 1]
        if (u <= u0) return beside(sX[0], kA * (a - sA[0]))
        if (u >= u1) return beside(sX[n - 1], kA * (a - sA[n - 1]))
        var lo = 0; var hi = n - 1
        while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (travel * sA[m] <= u) lo = m else hi = m }
        val f = (u - travel * sA[lo]) / (travel * (sA[hi] - sA[lo]))
        return (sX[lo] + (sX[hi] - sX[lo]) * f).toFloat()
    }

    private companion object {
        /** (26 December 2026: 8, not 12: a Moon crossing the bearings where the tropics' summer Sun turns back ran at 13 dp a minute.) */
        const val STEEP = 8.0
        /** The Moon's centre is never nearer to the picture's side than this share of the width (its radius is 0.0168 at most). */
        const val SIDE = 0.035
    }

    /** Screen y (px) of a point at screen x [x] with apparent height [a] (deg). */
    fun y(x: Float, a: Double): Float {
        val base = horizonY - arch.rimAt(x)
        if (a <= 0.0) return (base - k * a).toFloat()
        var g = lift(a)
        if (day) {
            val v = travel * x.toDouble()
            val v0 = travel * sX[0]; val v1 = travel * sX[n - 1]
            if (v > v0 && v < v1) {
                var lo = 0; var hi = n - 1
                while (hi - lo > 1) { val m = (lo + hi) ushr 1; if (travel * sX[m] <= v) lo = m else hi = m }
                val f = (v - travel * sX[lo]) / (travel * (sX[hi] - sX[lo]))
                val bend = sBend[lo] + (sBend[hi] - sBend[lo]) * f
                val at = sAlt[lo] + (sAlt[hi] - sAlt[lo]) * f
                if (at > 0.01) {
                    val b = if (a <= at) (a / at) * (a / at) else ((90.0 - a) / max(90.0 - at, 1e-3)).coerceIn(0.0, 1.0)
                    g += bend * b
                }
            }
        }
        return (base - g).toFloat()
    }
}

/**
 * (0.27) The Moon of one moment as the home sky draws it, at every level: where (from [Moon], placed by [MoonMap]), how
 * visible, its phase and the tilt of its lit side ([light]), the turn of its face ([face]) and its size.
 */
internal class MoonLook(
    /** Where its centre is drawn (px). */
    val x: Float, val y: Float,
    /** 0 hidden (under the horizon, or behind the person) .. 1. Paler by day, dimmer low down. */
    val visibility: Float,
    /** Sunlight's direction in the Moon's own frame (x right, y down on the screen, z towards the person): its phase and tilt. */
    val light: FloatArray,
    /**
     * The Moon's face: three rows that take a point of the disc (x right, y down, z towards the person, unit sphere) to
     * selenographic axes (x to longitude 0 on its equator, y to 90° E, z to its north pole); see [MoonDisc].
     */
    val face: Array<FloatArray>,
    /** Its true apparent size against the mean (about 0.93 at apogee .. 1.08 at perigee, seen from here). */
    val sizeScale: Float,
    /** How low it is (0 high .. 1 on the horizon): the air reddens and dims it there. */
    val low: Float,
    val state: MoonState,
    /** (0.29) Its drawn radius (px): High's size on this view ([SkyMoon.radiusPx]) times [sizeScale]. */
    val radius: Float = 0f,
) {
    val illumination: Float get() = state.illuminated.toFloat()

    companion object {
        /** The last Moon the home sky was composed with, and its view (w, h, horizon, arch top; px): for the design renders. */
        @Volatile var drawnForTests: MoonLook? = null
        /** (0.27 review) Tests only: how much of the Moon the clouds in front of it hid, when last drawn over them. */
        @Volatile var coverForTests = 0f
        /** (0.27 review) Tests only: the Moon is not drawn (to measure what it adds to a picture). */
        var hiddenForTests: Boolean
            get() = hiddenState.value
            set(v) { hiddenState.value = v }
        /** (Read while drawing, so a change draws again.) */
        private val hiddenState = androidx.compose.runtime.mutableStateOf(false)
        /**
         * (0.27 review) The Moon the home sky shows now (null: none, or not up): the header reads it to give its text a
         * deeper shade where the Moon stands behind it, and the sky to keep a tap on that text from opening the Moon page.
         */
        val shown = androidx.compose.runtime.mutableStateOf<MoonLook?>(null)
        @Volatile var viewForTests: FloatArray = FloatArray(4)

        /** The Moon's mean apparent radius from the Earth's centre (deg). */
        const val MEAN_SD = 0.2590

        /** The Moon at [display] (fraction of the scene's day), drawn on [g] ([night]: 0 day .. 1 night). */
        fun at(scene: SkyScene, g: SkyGeometry, display: Double, night: Float): MoonLook {
            val t = scene.instantAt(display)
            val s = Moon.at(t.epochSecond + t.nano / 1e9, scene.latitude, scene.longitude)
            return of(s, g, night)
        }

        fun of(s: MoonState, g: SkyGeometry, night: Float): MoonLook {
            val facing = if (g.facingNorth) 0.0 else 180.0
            var across = (s.azimuth - facing) % 360.0
            if (across > 180) across -= 360.0
            if (across <= -180) across += 360.0
            if (g.facingNorth) across = -across   // (the picture is the mirror image there: SunPanorama)
            val map = g.moonMap
            // The upper limb's apparent height: the Sun's path measures the Sun so too (0 at sunrise and sunset).
            val a = s.apparentAltitude + s.semidiameter
            val x = map.x(across, a)
            val y = map.y(x, a)
            val w = g.width
            val front = map.inFront(across, a).toFloat()
            val up = a > 0.0
            val low = (1.0 - ((a - 0.0) / 8.0).coerceIn(0.0, 1.0)).toFloat()
            // Paler by day, when the sky round it is nearly as bright as it is. (0.27 review: whole from the end of civil
            // twilight, about 6° under, where the sky has grown far darker than the Moon; until then it came to full
            // strength only in full night, and the full Moon rising 12° up over London at 16:40 in December, the Sun 7°
            // down, was drawn at two thirds and lost in the twilight sky at the medium graphics.)
            val dark = (night / 0.35f).coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
            val vis = if (up) front * ((0.35f + 0.65f * dark) * (1f - 0.45f * low * low)) else 0f
            val size = (s.semidiameter / MEAN_SD).toFloat()
            return MoonLook(x, y, vis, lightOf(s, g.facingNorth), faceOf(s, g.facingNorth), size, low, s, SkyMoon.radiusPx(w) * size)
        }

        /**
         * Sunlight on the Moon in the disc's frame (x right, y down, z towards the person): from the true phase angle and
         * bright limb. [mirrored]: in a picture that is the mirror image of the sky ([SunPanorama]), its lit side still
         * towards the Sun there.
         */
        fun lightOf(s: MoonState, mirrored: Boolean = false): FloatArray {
            val th = s.brightLimb * PI / 180; val i = s.phaseAngle * PI / 180
            return floatArrayOf((if (mirrored) sin(th) * sin(i) else -sin(th) * sin(i)).toFloat(), (-cos(th) * sin(i)).toFloat(), cos(i).toFloat())
        }

        /** The rows taking the disc's frame to the Moon's own axes: its axis turned as seen ([MoonState.axis]), the libration. */
        // ([mirrored]: the face itself is never mirrored: it is turned as from the other half of the Earth, its north up where it was
        // down, so that the side of it that is lit is the side the Sun lights.)
        fun faceOf(s: MoonState, mirrored: Boolean = false): Array<FloatArray> {
            val ta = s.axis * PI / 180; val l = s.librationLon * PI / 180; val b = s.librationLat * PI / 180
            // Disc point n -> (towards the person, selenographic east on the disc, north on the disc).
            val p = arrayOf(doubleArrayOf(0.0, 0.0, 1.0), doubleArrayOf(cos(ta), -sin(ta), 0.0), doubleArrayOf(-sin(ta), -cos(ta), 0.0))
            // Tilt by the libration in latitude, then turn by the libration in longitude.
            val ry = arrayOf(doubleArrayOf(cos(b), 0.0, -sin(b)), doubleArrayOf(0.0, 1.0, 0.0), doubleArrayOf(sin(b), 0.0, cos(b)))
            val rz = arrayOf(doubleArrayOf(cos(l), -sin(l), 0.0), doubleArrayOf(sin(l), cos(l), 0.0), doubleArrayOf(0.0, 0.0, 1.0))
            val m = mul(rz, mul(ry, p))
            return Array(3) { r -> FloatArray(3) { c -> (if (mirrored && (c == 0) != (r == 2)) -m[r][c] else m[r][c]).toFloat() } }
        }

        private fun mul(a: Array<DoubleArray>, b: Array<DoubleArray>) = Array(3) { r -> DoubleArray(3) { c -> a[r][0] * b[0][c] + a[r][1] * b[1][c] + a[r][2] * b[2][c] } }

        /** The angle on the screen (deg, from up, counter-clockwise) that a direction (dx right, dy down) makes: for tests. */
        fun screenAngle(dx: Double, dy: Double): Double { val a = Math.toDegrees(kotlin.math.atan2(-dx, -dy)); return (a % 360 + 360) % 360 }
    }
}
