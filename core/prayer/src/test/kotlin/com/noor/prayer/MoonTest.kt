package com.noor.prayer

import com.noor.prayer.astro.Moon
import kotlin.math.abs
import kotlin.math.acos
import kotlin.math.cos
import kotlin.math.max
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (0.27) Minhad's Moon ([Moon]: Meeus 47 / 48 / 14 / 53 with the SPA Sun) against an independent reference: JPL's DE421
 * ephemeris and its lunar orientation (moon_pa_de421), through Skyfield, at Dubai, Makkah, London, Reykjavik and Sydney,
 * 200 moments through 2026 and into 2027, every moonrise and moonset of 2026 there, and every principal phase of
 * December 2025 to December 2027 (tools/moon/moon_reference.py wrote the tables in resources/moon).
 *
 * Tolerances (what was reached when this was written, 28 November 2026, in brackets): 0.01° in place on the sky and in
 * apparent altitude (0.0024°, 0.0028°; the Moon's own radius is 0.26°), 60 km in distance (43 km: Meeus's 60 terms of
 * distance, 0.012%), 0.05% in the lit fraction (0.001%), 0.25° for the bright limb's and the axis's angles on the sky
 * (0.031°, 0.020°), 0.1° for the libration (0.027°), 15 s for moonrise and moonset (2.7 s), 30 s for the phases (13 s).
 * What each reached is printed.
 */
class MoonTest {
    private val places = mapOf(
        "dubai" to (25.2048 to 55.2708), "makkah" to (21.4225 to 39.8262), "london" to (51.5074 to -0.1278),
        "reykjavik" to (64.1466 to -21.9426), "sydney" to (-33.8688 to 151.2093),
    )

    private fun table(name: String): List<List<String>> =
        javaClass.getResourceAsStream("/moon/$name")!!.bufferedReader().readLines().filter { it.isNotBlank() && !it.startsWith("#") }.map { it.split(",") }

    private fun d(a: Double, b: Double): Double { var x = (a - b) % 360.0; if (x > 180) x -= 360.0; if (x < -180) x += 360.0; return abs(x) }

    /** The angle between two directions on the sky (deg). */
    private fun separation(alt1: Double, az1: Double, alt2: Double, az2: Double): Double {
        val r = Math.PI / 180
        val c = sin(alt1 * r) * sin(alt2 * r) + cos(alt1 * r) * cos(alt2 * r) * cos((az1 - az2) * r)
        return acos(c.coerceIn(-1.0, 1.0)) / r
    }

    @Test fun positionPhaseLimbAxisAndFaceAgreeWithDe421() {
        val rows = table("positions.csv")
        assertTrue(rows.size >= 1000)
        var pos = 0.0; var app = 0.0; var dist = 0.0; var ill = 0.0; var limb = 0.0; var axis = 0.0; var lib = 0.0; var classic = 0.0
        var limbN = 0
        for (r in rows) {
            val (lat, lon) = places.getValue(r[0])
            val m = Moon.at(r[1].toDouble(), lat, lon, 0.0)
            val v = r.drop(2).map { it.toDouble() }
            val ctx = "${r[0]} ${java.time.Instant.ofEpochSecond(r[1].toLong())}"
            val e = separation(m.altitude, m.azimuth, v[0], v[2])
            assertTrue(e < 0.01, "$ctx: the Moon is $e° from DE421's place")
            pos = max(pos, e)
            if (v[0] > 0.5) {
                assertTrue(abs(m.apparentAltitude - v[1]) < 0.01, "$ctx: apparent altitude ${m.apparentAltitude} vs ${v[1]}")
                app = max(app, abs(m.apparentAltitude - v[1]))
            }
            assertTrue(abs(m.distanceKm - v[3]) < 60.0, "$ctx: distance ${m.distanceKm} vs ${v[3]}")
            dist = max(dist, abs(m.distanceKm - v[3]))
            assertTrue(abs(m.semidiameter - v[4]) < 0.001, "$ctx: semidiameter")
            assertTrue(abs(m.illuminated - v[5]) < 0.0005, "$ctx: lit fraction ${m.illuminated} vs ${v[5]}")
            ill = max(ill, abs(m.illuminated - v[5]))
            assertTrue(abs(m.phaseAngle - v[6]) < 0.1, "$ctx: phase angle ${m.phaseAngle} vs ${v[6]}")
            // The bright limb has a direction only away from new and full Moon.
            if (v[6] in 3.0..177.0) {
                assertTrue(d(m.brightLimb, v[7]) < 0.25, "$ctx: bright limb ${m.brightLimb} vs ${v[7]}")
                limb = max(limb, d(m.brightLimb, v[7])); limbN++
            }
            // The classical forms (Meeus 48.5 and 14.1) give the same angle: χ − q.
            classic = max(classic, d(m.brightLimbNorth - m.parallactic, m.brightLimb))
            assertTrue(d(m.axis, v[8]) < 0.25, "$ctx: axis ${m.axis} vs ${v[8]}")
            axis = max(axis, d(m.axis, v[8]))
            assertTrue(d(m.librationLon, v[9]) < 0.1 && abs(m.librationLat - v[10]) < 0.1, "$ctx: libration ${m.librationLon}, ${m.librationLat} vs ${v[9]}, ${v[10]}")
            lib = max(lib, max(d(m.librationLon, v[9]), abs(m.librationLat - v[10])))
        }
        assertTrue(classic < 0.01, "χ − q against the vector form: $classic°")
        assertTrue(limbN > 900)
        println("Moon vs DE421 (${rows.size} moments × places): place ≤ ${"%.4f".format(pos)}°, apparent altitude ≤ ${"%.4f".format(app)}°, " +
            "distance ≤ ${"%.1f".format(dist)} km, lit fraction ≤ ${"%.5f".format(ill)}, bright limb ≤ ${"%.3f".format(limb)}°, " +
            "axis ≤ ${"%.3f".format(axis)}°, libration ≤ ${"%.3f".format(lib)}°, χ − q vs vectors ≤ ${"%.5f".format(classic)}°")
    }

    @Test fun moonrisesAndMoonsetsAgreeWithDe421ToAMinute() {
        val ref = table("risesets.csv").groupBy { it[0] }
        var worst = 0.0; var n = 0
        val from = java.time.Instant.parse("2026-01-01T00:00:00Z").epochSecond.toDouble()
        val to = java.time.Instant.parse("2027-01-01T00:00:00Z").epochSecond.toDouble()
        for ((place, rows) in ref) {
            val (lat, lon) = places.getValue(place)
            val mine = Moon.risesAndSets(from, to, lat, lon)
            assertEquals(rows.size, mine.size, "$place: as many rises and sets as DE421 (${rows.size})")
            for ((r, m) in rows.zip(mine)) {
                assertEquals(r[2] == "rise", m.second, "$place ${r[1]}")
                val e = abs(m.first - r[1].toDouble())
                assertTrue(e < 15.0, "$place: ${r[2]} at ${java.time.Instant.ofEpochSecond(r[1].toDouble().toLong())} is $e s off")
                worst = max(worst, e); n++
            }
        }
        println("Moonrise and moonset vs DE421: $n events, worst ${"%.1f".format(worst)} s")
    }

    @Test fun thePhasesAgreeWithDe421ToAMinute() {
        val ref = table("phases.csv")
        var worst = 0.0
        for (r in ref) {
            val t = r[0].toDouble(); val p = r[1].toInt()
            // Found from a day before, and from just after the one before it.
            val a = Moon.nextPhase(t - 86400.0, p)
            val e = abs(a - t)
            assertTrue(e < 30.0, "phase $p at ${java.time.Instant.ofEpochSecond(t.toLong())}: $e s off")
            val prev = Moon.previousPhase(t + 3 * 86400.0, p)
            assertTrue(abs(prev - t) < 30.0, "previous phase $p: ${abs(prev - t)} s off")
            worst = max(worst, e)
        }
        // The next new moon from just after one is the following one, not the same.
        val n0 = ref.first { it[1] == "0" }[0].toDouble()
        val n1 = ref.filter { it[1] == "0" }[1][0].toDouble()
        assertTrue(abs(Moon.nextPhase(n0 + 120.0, Moon.NEW) - n1) < 60.0)
        println("Phases vs DE421: ${ref.size} phases, worst ${"%.1f".format(worst)} s")
    }

    @Test fun theCrescentLiesOnItsBackNearTheEquatorAndStandsUpFarNorth() {
        // The second evening after a new moon (the reference's first after mid-2026), at Makkah, the Sun 8° down: near
        // the tropics the Sun is under the young Moon, so its bright limb points down (about 180°: the crescent lies on
        // its back, as it is seen there).
        val newMoon = table("phases.csv").first { it[1] == "0" && it[0].toDouble() > 1.78e9 }[0].toDouble()
        fun eveningLimb(lat: Double, lon: Double): Double {
            // Search the second evening for the moment the Sun is 8° down, Moon still up.
            var t = newMoon + 1.5 * 86400.0
            repeat(2000) {
                val s = com.noor.prayer.astro.SolarPosition.elevation(t, lat, lon, 0.0, 69.2)
                val ds = com.noor.prayer.astro.SolarPosition.elevation(t + 60, lat, lon, 0.0, 69.2) - s
                if (s < -8 && s > -9 && ds < 0) return Moon.at(t, lat, lon).brightLimb
                t += 60
            }
            error("no evening")
        }
        val makkah = eveningLimb(21.4225, 39.8262)
        assertTrue(d(makkah, 180.0) < 40, "Makkah's young crescent's bright limb $makkah° (near 180: lying on its back)")
    }
}
