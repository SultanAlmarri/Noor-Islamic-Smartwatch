package com.noor.prayer

import com.noor.prayer.astro.Moon
import com.noor.prayer.astro.MoonOrbit
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * (0.36) The weather's Moon page: perigee and apogee found on Minhad's own distance ([MoonOrbit]), the phases on dates
 * every almanac publishes, and the Moon's highest point in a day.
 */
class MoonOrbitTest {
    private fun unix(iso: String) = Instant.parse(iso).epochSecond.toDouble()

    /**
     * Meeus, Astronomical Algorithms (2nd ed.), example 50.a: the apogee of October 1988, 1988 October 7 at 20h30m TD
     * (about 20h29m UT), parallax 3240.679" (405 968 km between the centres).
     */
    @Test fun theApogeeOfMeeusExample() {
        val a = MoonOrbit.next(unix("1988-09-25T00:00:00Z"), perigee = false)
        val expected = unix("1988-10-07T20:29:04Z")
        println("apogee 1988: ${a.instant}, ${"%.0f".format(java.util.Locale.ROOT, a.distanceKm)} km, ${"%.0f".format(java.util.Locale.ROOT, (a.unixSeconds - expected) / 60)} min from Meeus")
        assertTrue(abs(a.unixSeconds - expected) < 90 * 60.0, "${a.instant}")
        assertEquals(405_968.0, a.distanceKm, 150.0)
    }

    /** Every perigee and apogee of 2026: within the range the Moon's orbit allows, alternating, an anomalistic month apart. */
    @Test fun theApsidesOf2026() {
        var t = unix("2026-01-01T00:00:00Z")
        val perigees = mutableListOf<MoonOrbit.Apsis>(); val apogees = mutableListOf<MoonOrbit.Apsis>()
        while (true) { val p = MoonOrbit.next(t, true); if (p.unixSeconds > unix("2027-01-01T00:00:00Z")) break; perigees += p; t = p.unixSeconds + 3600 }
        t = unix("2026-01-01T00:00:00Z")
        while (true) { val p = MoonOrbit.next(t, false); if (p.unixSeconds > unix("2027-01-01T00:00:00Z")) break; apogees += p; t = p.unixSeconds + 3600 }
        assertTrue(perigees.size in 13..14 && apogees.size in 13..14, "${perigees.size} perigees, ${apogees.size} apogees")
        perigees.forEach { assertTrue(it.distanceKm in 356_300.0..370_500.0, "perigee ${it.instant} ${it.distanceKm}") }
        apogees.forEach { assertTrue(it.distanceKm in 404_000.0..406_800.0, "apogee ${it.instant} ${it.distanceKm}") }
        (perigees.zipWithNext() + apogees.zipWithNext()).forEach { (a, b) ->
            val days = (b.unixSeconds - a.unixSeconds) / 86400
            assertTrue(days in 23.0..31.0, "${a.instant} to ${b.instant}: $days days")
        }
        // A perigee is the nearest point: the distance a day either side is larger.
        perigees.forEach { p -> assertTrue(MoonOrbit.distanceKm(p.unixSeconds - 86400) > p.distanceKm && MoonOrbit.distanceKm(p.unixSeconds + 86400) > p.distanceKm) }
        // previous() finds the one before.
        val p = perigees[5]
        assertEquals(p.unixSeconds, MoonOrbit.previous(p.unixSeconds + 3 * 86400.0, true).unixSeconds, 10.0)
    }

    /**
     * The phases on the eclipses of 2026, dates every almanac publishes: a new moon at each solar eclipse (annular, 17
     * February, greatest about 12:12 UT; total, 12 August, about 17:46 UT), a full moon at each lunar eclipse (total, 3
     * March, about 11:33 UT; partial, 28 August, about 04:13 UT). The phase falls within minutes of the eclipse's middle.
     */
    @Test fun thePhasesFallOnThe2026Eclipses() {
        fun check(phase: Int, eclipse: String) {
            val t = Moon.nextPhase(unix(eclipse) - 5 * 86400.0, phase)
            assertTrue(abs(t - unix(eclipse)) < 2 * 3600.0, "phase $phase at ${Instant.ofEpochSecond(t.toLong())}, eclipse $eclipse")
        }
        check(Moon.NEW, "2026-02-17T12:12:00Z"); check(Moon.NEW, "2026-08-12T17:46:00Z")
        check(Moon.FULL, "2026-03-03T11:33:00Z"); check(Moon.FULL, "2026-08-28T04:13:00Z")
    }

    /** The Moon's highest moment in a day: higher than every moment around it, and at the meridian (due south from Dubai). */
    @Test fun theHighestPointOfTheDay() {
        val dubai = GeoPoint(25.2048, 55.2708); val zone = ZoneId.of("Asia/Dubai")
        for (d in 0 until 30 step 3) {
            val date = LocalDate.of(2026, 12, 1).plusDays(d.toLong())
            val (t, alt) = MoonOrbit.highest(date, zone, dubai)
            assertTrue(t.atZone(zone).toLocalDate() == date || t.atZone(zone).toLocalDate() == date.plusDays(1))
            for (k in listOf(-3600L, -600L, 600L, 3600L)) {
                val tt = t.epochSecond + k
                if (Instant.ofEpochSecond(tt).atZone(zone).toLocalDate() != date) continue
                assertTrue(Moon.at(Instant.ofEpochSecond(tt), dubai).altitude <= alt + 1e-6, "$date $k")
            }
            val s = Moon.at(t, dubai)
            // A peak inside the day is on the meridian: due south from 25° N, or due north when the Moon stands north of
            // the zenith (2025-26 is a major lunar standstill: its declination reaches about +28.5°, and on 22 December
            // 2026 it culminates north of Dubai). Not exactly on it: the Moon's declination changes by up to about 6° a
            // day, so its highest moment falls a few minutes off the transit (1.1° of azimuth on 1 December 2026).
            val start = date.atStartOfDay(zone).toEpochSecond(); val end = date.plusDays(1).atStartOfDay(zone).toEpochSecond()
            if (t.epochSecond - start > 1800 && end - t.epochSecond > 1800) {
                val offMeridian = minOf(abs(s.azimuth - 180.0), s.azimuth, 360.0 - s.azimuth)
                assertTrue(offMeridian < 3.0, "$date: azimuth ${s.azimuth}")
            }
        }
    }

    /**
     * Every perigee and apogee of 2026 as timeanddate.com publishes them (opened 9 December 2026,
     * https://www.timeanddate.com/astronomy/moon/distance.html; times in Dubai, distances "approximate"): the same
     * dates, within hours, and the same distances, within a few tens of kilometres.
     */
    @Test fun theApsidesAgreeWithTimeanddate() {
        val zone = ZoneId.of("Asia/Dubai")
        fun dubai(s: String) = java.time.LocalDateTime.parse(s).atZone(zone).toEpochSecond().toDouble()
        val perigees = listOf("2026-01-02T01:44" to 360_348, "2026-01-30T01:45" to 365_871, "2026-02-25T03:14" to 370_135,
            "2026-03-22T15:38" to 366_857, "2026-04-19T10:55" to 361_630, "2026-05-17T17:44" to 358_075, "2026-06-15T03:19" to 357_197,
            "2026-07-13T11:57" to 359_112, "2026-08-10T15:16" to 363_284, "2026-09-07T00:42" to 368_259, "2026-10-02T00:51" to 369_334,
            "2026-10-28T22:05" to 364_407, "2026-11-26T01:00" to 359_347, "2026-12-24T12:31" to 356_650)
        val apogees = listOf("2026-01-14T00:46" to 405_438, "2026-02-10T20:51" to 404_576, "2026-03-10T17:43" to 404_385,
            "2026-04-07T12:31" to 404_970, "2026-05-05T02:30" to 405_839, "2026-06-01T08:32" to 406_366, "2026-06-28T11:10" to 406_265,
            "2026-07-25T20:45" to 405_548, "2026-08-22T12:20" to 404_642, "2026-09-19T07:00" to 404_221, "2026-10-17T02:55" to 404_643,
            "2026-11-13T21:50" to 405_619, "2026-12-11T10:45" to 406_419)
        var worstH = 0.0; var worstKm = 0.0
        for ((rows, perigee) in listOf(perigees to true, apogees to false)) for ((at, km) in rows) {
            val t = dubai(at)
            val a = MoonOrbit.next(t - 5 * 86400.0, perigee)
            val h = abs(a.unixSeconds - t) / 3600; val dk = abs(a.distanceKm - km)
            worstH = maxOf(worstH, h); worstKm = maxOf(worstKm, dk)
            // (A perigee's minimum is shallow: a few kilometres either side spans hours, so its time is the looser.)
            assertTrue(h < (if (perigee) 4.0 else 3.0), "${if (perigee) "perigee" else "apogee"} $at: ours ${a.instant}, ${"%.1f".format(java.util.Locale.ROOT, h)} h apart")
            assertEquals(km.toDouble(), a.distanceKm, 60.0, "${if (perigee) "perigee" else "apogee"} $at")
        }
        println("timeanddate 2026: worst ${"%.2f".format(java.util.Locale.ROOT, worstH)} h, ${"%.0f".format(java.util.Locale.ROOT, worstKm)} km")
    }

    /**
     * (Bug hunt, 9 Dec 2026) A perigee or apogee a few minutes to an hour and a half ahead is the next one, not next
     * month's; one just passed is not.
     */
    @Test fun anApsisCloseAheadIsTheNext() {
        val start = Instant.parse("2026-01-01T00:00:00Z").epochSecond.toDouble()
        for (perigee in listOf(true, false)) {
            var from = start
            repeat(12) {
                val apsis = MoonOrbit.next(from, perigee)
                for (aheadMin in listOf(1.0, 10.0, 40.0, 80.0, 89.0, 100.0, 170.0)) {
                    val got = MoonOrbit.next(apsis.unixSeconds - aheadMin * 60, perigee)
                    assertEquals(apsis.unixSeconds, got.unixSeconds, 120.0, "${if (perigee) "perigee" else "apogee"} ${apsis.instant}, $aheadMin min ahead: ${got.instant}")
                }
                // just passed: the following one, about a month later
                val after = MoonOrbit.next(apsis.unixSeconds + 600, perigee)
                assertTrue(after.unixSeconds - apsis.unixSeconds > 20 * 86400.0, "after ${apsis.instant}: ${after.instant}")
                from = apsis.unixSeconds + 3600
            }
        }
    }
}
