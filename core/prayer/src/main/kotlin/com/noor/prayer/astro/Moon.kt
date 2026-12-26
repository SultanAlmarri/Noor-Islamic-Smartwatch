package com.noor.prayer.astro

import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.startIn
import java.time.Instant
import java.time.ZoneId
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tan

/**
 * The Moon as it is seen from one place at one moment (0.27): where it stands, how much of it is lit, which way its
 * lit side and its face are turned, how far it is. Everything the home sky and the Moon page draw or show comes from here.
 *
 * Angles on the sky are measured as the person sees them, looking at the Moon: from the direction to the zenith ("up"),
 * counter-clockwise (towards the left), in degrees 0..360. So a [brightLimb] of 0 is a Moon lit from above, 90 lit on
 * its left, 180 from below (the young crescent lying on its back near the equator), 270 on its right.
 */
class MoonState(
    val unixSeconds: Double,
    /** Topocentric altitude of the centre, without refraction (deg). */
    val altitude: Double,
    /** The same with the standard refraction (10 °C, 1010 mbar): where it is seen (deg). */
    val apparentAltitude: Double,
    /** From north towards east (deg, 0..360). */
    val azimuth: Double,
    /** From the observer to the Moon's centre (km). */
    val distanceKm: Double,
    /** Its apparent radius as seen from here (deg). */
    val semidiameter: Double,
    /** The lit fraction of its disc, 0 (new) .. 1 (full). */
    val illuminated: Double,
    /** The angle Sun–Moon–observer (deg): 180 new, 0 full. */
    val phaseAngle: Double,
    /** The Moon's apparent geocentric ecliptic longitude minus the Sun's (deg, 0..360): 0 new, 90 first quarter, 180 full, 270 last quarter. */
    val elongation: Double,
    /** The direction from its centre to the middle of the bright limb (towards the Sun), from the zenith (see the class). */
    val brightLimb: Double,
    /** The Moon's north pole (IAU) as seen on its disc, from the zenith (see the class). */
    val axis: Double,
    /** The point of the Moon's surface at the centre of the disc as seen from here (selenographic, deg): the libration. */
    val librationLon: Double,
    val librationLat: Double,
    /** The same angles from the celestial north (the usual position angles, χ and P) and the parallactic angle q (deg). */
    val brightLimbNorth: Double,
    val axisNorth: Double,
    val parallactic: Double,
) {
    val waxing: Boolean get() = elongation < 180.0
    /** Above the horizon as it is seen: its upper limb over the true horizon, with refraction. */
    val up: Boolean get() = apparentAltitude + semidiameter > 0.0
}

/**
 * The Moon's place (0.27): Meeus, Astronomical Algorithms (2nd ed.), chapter 47 (the ELP-2000/82 series in its 60 + 60
 * largest terms: about 10" in longitude, 4" in latitude), the topocentric place from the observer's own position on the
 * ellipsoid, refraction (Saemundsson, Meeus 16.4), the phase from the true Sun–Moon–observer angle (chapter 48), the
 * bright limb, the parallactic angle (chapter 14), the Moon's axis and its face (chapter 53: the optical and the physical
 * libration), all seen from the observer. The Sun is SPA's (the prayer engine's: [SolarPosition]), its nutation and
 * obliquity too.
 *
 * Tested against JPL's DE421 ephemeris and lunar orientation, through Skyfield (tools/moon/moon_reference.py; MoonTest).
 */
object Moon {
    private const val DEG = PI / 180.0
    private const val AU_KM = 149_597_870.7
    private const val EARTH_KM = 6378.14
    const val RADIUS_KM = 1737.4
    /** The Moon's equator's inclination to the ecliptic (Meeus 53). */
    private const val INC = 1.54242
    /** The mean synodic month (days): only for first guesses; every moment is found on the ephemeris itself. */
    const val SYNODIC_DAYS = 29.530588853

    fun at(t: Instant, point: GeoPoint): MoonState =
        at(t.epochSecond + t.nano / 1e9, point.latitude, point.longitude, point.elevationM)

    fun at(unixSeconds: Double, lat: Double, lon: Double, elevationM: Double = 0.0): MoonState {
        val year = yearOf(unixSeconds)
        val dT = SolarPosition.deltaT(year)
        val sun = SolarPosition.geocentric(unixSeconds, dT)
        val g = geocentric(sun.jd + dT / 86400.0, sun)
        val eps = sun.eps * DEG
        val lam = g.lambda * DEG; val bet = g.beta * DEG
        // The Moon from the Earth's centre, true equator and equinox of date (km).
        val mGeo = doubleArrayOf(
            g.distanceKm * cos(bet) * cos(lam),
            g.distanceKm * (cos(bet) * sin(lam) * cos(eps) - sin(bet) * sin(eps)),
            g.distanceKm * (cos(bet) * sin(lam) * sin(eps) + sin(bet) * cos(eps)),
        )
        val sR = sun.radius * AU_KM
        val sGeo = doubleArrayOf(sR * cos(sun.delta * DEG) * cos(sun.alpha * DEG), sR * cos(sun.delta * DEG) * sin(sun.alpha * DEG), sR * sin(sun.delta * DEG))
        // The observer (SPA's figure of the Earth), from the Earth's centre, the same frame.
        val theta = (sun.nu + lon) * DEG
        val phi = lat * DEG
        val u = atan(0.99664719 * tan(phi))
        val rc = cos(u) + elevationM / 6378140.0 * cos(phi)
        val rs = 0.99664719 * sin(u) + elevationM / 6378140.0 * sin(phi)
        val obs = doubleArrayOf(EARTH_KM * rc * cos(theta), EARTH_KM * rc * sin(theta), EARTH_KM * rs)
        val m = sub(mGeo, obs); val s = sub(sGeo, obs)
        val dist = norm(m)
        // In the place's own frame: east, north, up.
        fun enu(v: DoubleArray): DoubleArray {
            val c = v[0] * cos(theta) + v[1] * sin(theta)
            return doubleArrayOf(-(v[0] * sin(theta) - v[1] * cos(theta)), v[2] * cos(phi) - c * sin(phi), v[2] * sin(phi) + c * cos(phi))
        }
        val mL = enu(m); val sL = enu(s)
        val alt = asin((mL[2] / dist).coerceIn(-1.0, 1.0)) / DEG
        val az = mod(atan2(mL[0], mL[1]) / DEG, 360.0)
        val sd = asin(RADIUS_KM / dist) / DEG
        // The phase: the angle at the Moon between the Sun and the observer.
        val toSun = sub(s, m)
        val i = acos((-dot(toSun, m) / (norm(toSun) * dist)).coerceIn(-1.0, 1.0)) / DEG
        val k = (1 + cos(i * DEG)) / 2
        val elong = mod(g.lambda - sun.lambda, 360.0)
        // The bright limb and the axis, on the sky as seen.
        val zenith = doubleArrayOf(0.0, 0.0, 1.0)
        val limb = skyAngle(mL, sL, zenith)
        val body = bodyFrame(g, sun, mGeo)
        val axis = skyAngle(mL, enu(body[2]), zenith)
        val toObs = doubleArrayOf(-m[0], -m[1], -m[2])
        val libLon = atan2(dot(toObs, body[1]), dot(toObs, body[0])) / DEG
        val libLat = asin((dot(toObs, body[2]) / dist).coerceIn(-1.0, 1.0)) / DEG
        // The classical forms (Meeus 48.5 and 14.1), from the topocentric right ascensions and declinations: the same
        // angles from the celestial north, and the parallactic angle.
        val ra = atan2(m[1], m[0]); val de = asin(m[2] / dist)
        val sra = atan2(s[1], s[0]); val sde = asin(s[2] / norm(s))
        val chi = mod(atan2(cos(sde) * sin(sra - ra), sin(sde) * cos(de) - cos(sde) * sin(de) * cos(sra - ra)) / DEG, 360.0)
        val h = theta - ra
        val q = atan2(sin(h), tan(phi) * cos(de) - sin(de) * cos(h)) / DEG
        val north = skyAngle(mL, enu(doubleArrayOf(0.0, 0.0, 1.0)), zenith)
        return MoonState(
            unixSeconds, alt, alt + refraction(alt), az, dist, sd, k, i, elong, limb, axis, libLon, libLat,
            chi, mod(axis - north, 360.0), q,
        )
    }

    /** Standard refraction (deg) for a true altitude [alt] (deg): Saemundsson's formula (Meeus 16.4), 10 °C and 1010 mbar. */
    fun refraction(alt: Double): Double {
        if (alt < -1.9) return 0.0
        val r = 1.02 / tan((alt + 10.3 / (alt + 5.11)) * DEG) / 60.0
        return if (r > 0) r else 0.0
    }

    /** Geocentric apparent ecliptic place of date: longitude and latitude (deg) and distance (km). */
    class Geo(val lambda: Double, val beta: Double, val distanceKm: Double, val t: Double, val d: Double, val mp: Double, val f: Double, val m: Double, val omega: Double)

    /** The Moon at Julian Ephemeris Day [jde], with the nutation of [sun] (Meeus 47). */
    fun geocentric(jde: Double, sun: SolarPosition.Geo): Geo {
        val t = (jde - 2451545.0) / 36525.0
        val lp = 218.3164477 + (481267.88123421 + (-0.0015786 + (1.0 / 538841.0 - t / 65194000.0) * t) * t) * t
        val d = 297.8501921 + (445267.1114034 + (-0.0018819 + (1.0 / 545868.0 - t / 113065000.0) * t) * t) * t
        val ms = 357.5291092 + (35999.0502909 + (-0.0001536 + t / 24490000.0) * t) * t
        val mp = 134.9633964 + (477198.8675055 + (0.0087414 + (1.0 / 69699.0 - t / 14712000.0) * t) * t) * t
        val f = 93.2720950 + (483202.0175233 + (-0.0036539 + (-1.0 / 3526000.0 + t / 863310000.0) * t) * t) * t
        val a1 = 119.75 + 131.849 * t; val a2 = 53.09 + 479264.290 * t; val a3 = 313.45 + 481266.484 * t
        val e = 1.0 + (-0.002516 - 0.0000074 * t) * t
        val dr = mod(d, 360.0) * DEG; val mr = mod(ms, 360.0) * DEG; val mpr = mod(mp, 360.0) * DEG; val fr = mod(f, 360.0) * DEG
        var sl = 0.0; var sr = 0.0; var sb = 0.0
        for (i in MoonTables.LR_L.indices) {
            val arg = MoonTables.LR_D[i] * dr + MoonTables.LR_M[i] * mr + MoonTables.LR_MP[i] * mpr + MoonTables.LR_F[i] * fr
            val ef = when (abs(MoonTables.LR_M[i])) { 1 -> e; 2 -> e * e; else -> 1.0 }
            sl += MoonTables.LR_L[i] * ef * sin(arg)
            sr += MoonTables.LR_R[i] * ef * cos(arg)
        }
        for (i in MoonTables.B_B.indices) {
            val arg = MoonTables.B_D[i] * dr + MoonTables.B_M[i] * mr + MoonTables.B_MP[i] * mpr + MoonTables.B_F[i] * fr
            val ef = when (abs(MoonTables.B_M[i])) { 1 -> e; 2 -> e * e; else -> 1.0 }
            sb += MoonTables.B_B[i] * ef * sin(arg)
        }
        val lpr = mod(lp, 360.0) * DEG
        sl += 3958.0 * sin(a1 * DEG) + 1962.0 * sin(lpr - fr) + 318.0 * sin(a2 * DEG)
        sb += -2235.0 * sin(lpr) + 382.0 * sin(a3 * DEG) + 175.0 * sin(a1 * DEG - fr) + 175.0 * sin(a1 * DEG + fr) +
            127.0 * sin(lpr - mpr) - 115.0 * sin(lpr + mpr)
        val omega = 125.0445479 + (-1934.1362891 + (0.0020754 + (1.0 / 476441.0 - t / 60616000.0) * t) * t) * t
        return Geo(mod(lp + sl / 1e6 + sun.dPsi, 360.0), sb / 1e6, 385000.56 + sr / 1000.0, t, d, mp, f, ms, omega)
    }

    /**
     * The Moon's own axes (selenographic x towards longitude 0 on its equator, y towards 90° E, z its north pole) in the
     * true equatorial frame of date, from Meeus 53: the pole at the inclination I + ρ to the ecliptic, its node at
     * Ω + Δψ + σ / sin I (Cassini's laws with Eckhardt's physical libration), the prime meridian turned so that the Earth's
     * centre is seen from the Moon at the total libration (l' + l'', b' + b''). The libration seen from the observer
     * then follows from the observer's own direction.
     */
    private fun bodyFrame(g: Geo, sun: SolarPosition.Geo, mGeo: DoubleArray): Array<DoubleArray> {
        val inc = INC * DEG
        val mpr = mod(g.mp, 360.0) * DEG; val fr = mod(g.f, 360.0) * DEG; val dr = mod(g.d, 360.0) * DEG; val mr = mod(g.m, 360.0) * DEG
        val om = mod(g.omega, 360.0) * DEG
        val e = 1.0 + (-0.002516 - 0.0000074 * g.t) * g.t
        val k1 = (119.75 + 131.849 * g.t) * DEG; val k2 = (72.56 + 20.186 * g.t) * DEG
        val w = (g.lambda - sun.dPsi) * DEG - om
        val b = g.beta * DEG
        val a = atan2(sin(w) * cos(b) * cos(inc) - sin(b) * sin(inc), cos(w) * cos(b))
        val lOpt = a / DEG - g.f
        val bOpt = asin(-sin(w) * cos(b) * sin(inc) - sin(b) * cos(inc))
        val rho = -0.02752 * cos(mpr) - 0.02245 * sin(fr) + 0.00684 * cos(mpr - 2 * fr) - 0.00293 * cos(2 * fr) -
            0.00085 * cos(2 * (fr - dr)) - 0.00054 * cos(mpr - 2 * dr) - 0.0002 * sin(mpr + fr) - 0.0002 * cos(mpr + 2 * fr) -
            0.0002 * cos(mpr - fr) + 0.00014 * cos(mpr + 2 * (fr - dr))
        val sigma = -0.02816 * sin(mpr) + 0.02244 * cos(fr) - 0.00682 * sin(mpr - 2 * fr) - 0.00279 * sin(2 * fr) -
            0.00083 * sin(2 * (fr - dr)) + 0.00069 * sin(mpr - 2 * dr) + 0.0004 * cos(mpr + fr) - 0.00025 * sin(2 * mpr) -
            0.00023 * sin(mpr + 2 * fr) + 0.0002 * cos(mpr - fr) + 0.00019 * sin(mpr - fr) + 0.00013 * sin(mpr + 2 * (fr - dr)) -
            0.0001 * cos(mpr - 3 * fr)
        val tau = 0.0252 * e * sin(mr) + 0.00473 * sin(2 * (mpr - fr)) - 0.00467 * sin(mpr) + 0.00396 * sin(k1) +
            0.00276 * sin(2 * (mpr - dr)) + 0.00196 * sin(om) - 0.00183 * cos(mpr - fr) + 0.00115 * sin(mpr - 2 * dr) -
            0.00096 * sin(mpr - dr) + 0.00046 * sin(2 * (fr - dr)) - 0.00039 * sin(mpr - fr) - 0.00032 * sin(mpr - mr - dr) +
            0.00027 * sin(2 * (mpr - dr) - mr) + 0.00023 * sin(k2) - 0.00014 * sin(2 * dr) + 0.00014 * cos(2 * (mpr - fr)) -
            0.00012 * sin(mpr - 2 * fr) - 0.00012 * sin(2 * mpr) + 0.00011 * sin(2 * (mpr - mr - dr))
        val lTot = lOpt + (-tau + (rho * cos(a) + sigma * sin(a)) * tan(bOpt))
        // The pole: ascending node of the Moon's equator on the ecliptic of date at V, inclination I + ρ (Meeus 53's X, Y).
        val v = om + sun.dPsi * DEG + sigma * DEG / sin(inc)
        val ir = inc + rho * DEG
        val eps = sun.eps * DEG
        val pole = doubleArrayOf(
            -sin(ir) * sin(v),
            sin(ir) * cos(v) * cos(eps) - cos(ir) * sin(eps),
            sin(ir) * cos(v) * sin(eps) + cos(ir) * cos(eps),
        )
        // The prime meridian: the Earth's centre, seen from the Moon, at longitude lTot.
        val n = norm(mGeo)
        val earth = doubleArrayOf(-mGeo[0] / n, -mGeo[1] / n, -mGeo[2] / n)
        val pe = dot(earth, pole)
        val ep = unit(doubleArrayOf(earth[0] - pe * pole[0], earth[1] - pe * pole[1], earth[2] - pe * pole[2]))
        val zx = cross(pole, ep)
        val cl = cos(lTot * DEG); val sl = sin(lTot * DEG)
        val x = DoubleArray(3) { cl * ep[it] - sl * zx[it] }
        val y = cross(pole, x)
        return arrayOf(x, y, pole)
    }

    /** The angle of direction [v] on the sky at [m], from the direction to [up] there, counter-clockwise as seen (deg). */
    private fun skyAngle(m: DoubleArray, v: DoubleArray, up: DoubleArray): Double {
        val mu = unit(m)
        val zu = dot(up, mu)
        val zp = unit(doubleArrayOf(up[0] - zu * mu[0], up[1] - zu * mu[1], up[2] - zu * mu[2]))
        val right = cross(mu, zp)
        val vu = dot(v, mu)
        val vp = doubleArrayOf(v[0] - vu * mu[0], v[1] - vu * mu[1], v[2] - vu * mu[2])
        return mod(atan2(-dot(vp, right), dot(vp, zp)) / DEG, 360.0)
    }

    // ---- Moments ----------------------------------------------------------------------------------------------------

    /** The Moon's apparent geocentric ecliptic longitude minus the Sun's at [unixSeconds] (deg, 0..360). */
    fun elongation(unixSeconds: Double): Double {
        val dT = SolarPosition.deltaT(yearOf(unixSeconds))
        val sun = SolarPosition.geocentric(unixSeconds, dT)
        return mod(geocentric(sun.jd + dT / 86400.0, sun).lambda - sun.lambda, 360.0)
    }

    /** The principal phases: 0 new moon, 1 first quarter, 2 full moon, 3 last quarter. */
    const val NEW = 0; const val FIRST_QUARTER = 1; const val FULL = 2; const val LAST_QUARTER = 3

    /** The first moment after [unixSeconds] when the Moon is at phase [phase] (unix seconds, to about a second of the ephemeris). */
    fun nextPhase(unixSeconds: Double, phase: Int): Double {
        val target = 90.0 * phase
        var t = unixSeconds + mod(target - elongation(unixSeconds), 360.0) / 360.0 * SYNODIC_DAYS * 86400.0
        t = refinePhase(t, target)
        // The guess runs at the mean rate; the true Moon can be ahead of or behind it by up to about 14 hours.
        if (t <= unixSeconds) t = refinePhase(t + SYNODIC_DAYS * 86400.0, target)
        val earlier = refinePhase(t - SYNODIC_DAYS * 86400.0, target)
        return if (earlier > unixSeconds) earlier else t
    }

    /** The last moment at or before [unixSeconds] when the Moon was at phase [phase]. */
    fun previousPhase(unixSeconds: Double, phase: Int): Double {
        val n = nextPhase(unixSeconds - SYNODIC_DAYS * 86400.0 - 2 * 86400.0, phase)
        val m = nextPhase(n + 3600.0, phase)
        return if (m <= unixSeconds) m else n
    }

    private fun refinePhase(t0: Double, target: Double): Double {
        var t = t0
        repeat(8) {
            val diff = wrap180(elongation(t) - target)
            val rate = wrap180(elongation(t + 600.0) - elongation(t - 600.0)) / 1200.0
            val step = -diff / rate
            t += step
            if (abs(step) < 0.5) return t
        }
        return t
    }

    /**
     * Moonrises and moonsets between [from] and [to] (unix seconds) at a place: the moments its upper limb stands on the
     * true horizon with the standard 34' of refraction (the almanacs' definition), to about a second of the ephemeris.
     * Each as (unix seconds, true for a rise).
     */
    fun risesAndSets(from: Double, to: Double, lat: Double, lon: Double, elevationM: Double = 0.0): List<Pair<Double, Boolean>> {
        fun f(t: Double): Double { val s = at(t, lat, lon, elevationM); return s.altitude + 34.0 / 60.0 + s.semidiameter }
        val out = ArrayList<Pair<Double, Boolean>>()
        val step = 300.0
        var a = from; var fa = f(a)
        while (a < to) {
            val b = minOf(a + step, to); val fb = f(b)
            if ((fa < 0) != (fb < 0)) {
                var lo = a; var hi = b; var flo = fa
                repeat(40) {
                    if (hi - lo < 0.2) return@repeat
                    val mid = (lo + hi) / 2; val fm = f(mid)
                    if ((fm < 0) == (flo < 0)) { lo = mid; flo = fm } else hi = mid
                }
                out += (lo + hi) / 2 to (fb > fa)
            }
            a = b; fa = fb
        }
        return out
    }

    /** The moonrise and moonset of a local day ([date] at [zone]): the first of each that day, null where there is none. */
    fun riseSet(date: java.time.LocalDate, zone: ZoneId, point: GeoPoint): Pair<Instant?, Instant?> {
        val a = date.startIn(zone).epochSecond.toDouble()
        val b = date.plusDays(1).startIn(zone).epochSecond.toDouble()
        val ev = risesAndSets(a, b, point.latitude, point.longitude, point.elevationM)
        fun inst(s: Double) = Instant.ofEpochMilli((s * 1000).toLong())
        return ev.firstOrNull { it.second }?.let { inst(it.first) } to ev.firstOrNull { !it.second }?.let { inst(it.first) }
    }

    /**
     * The name of the phase at elongation [elongation] (deg): 0 new, 1 waxing crescent, 2 first quarter, 3 waxing gibbous,
     * 4 full, 5 waning gibbous, 6 last quarter, 7 waning crescent. A principal phase is named within half a day of its
     * exact moment (6.1° of elongation, at the Moon's mean rate), the others in between.
     */
    fun phaseIndex(elongation: Double): Int {
        val e = mod(elongation, 360.0)
        val half = 360.0 / SYNODIC_DAYS / 2
        for (k in 0..3) if (abs(wrap180(e - 90.0 * k)) <= half) return 2 * k
        return when { e < 90 -> 1; e < 180 -> 3; e < 270 -> 5; else -> 7 }
    }

    // ---- Small vector helpers -----------------------------------------------------------------------------------------

    private fun yearOf(unixSeconds: Double): Int = 1970 + floor(unixSeconds / 31_556_952.0).toInt()
    private fun mod(x: Double, m: Double): Double { val r = x % m; return if (r < 0) r + m else r }
    private fun wrap180(x: Double): Double { val r = mod(x + 180.0, 360.0); return r - 180.0 }
    private fun sub(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[0] - b[0], a[1] - b[1], a[2] - b[2])
    private fun dot(a: DoubleArray, b: DoubleArray) = a[0] * b[0] + a[1] * b[1] + a[2] * b[2]
    private fun norm(a: DoubleArray) = sqrt(dot(a, a))
    private fun unit(a: DoubleArray): DoubleArray { val n = norm(a); return doubleArrayOf(a[0] / n, a[1] / n, a[2] / n) }
    private fun cross(a: DoubleArray, b: DoubleArray) = doubleArrayOf(a[1] * b[2] - a[2] * b[1], a[2] * b[0] - a[0] * b[2], a[0] * b[1] - a[1] * b[0])
}
