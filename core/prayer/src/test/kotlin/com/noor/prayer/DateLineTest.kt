package com.noor.prayer

import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.AlertSettings
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.sin
import kotlin.math.tan
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/**
 * (25 December 2026) Near the date line the Sun crosses the meridian at about midnight UTC, and once or twice a year one
 * UTC day holds two solar noons. [PrayerEngine] took the first of them for the local day that owns the second: that day
 * had no Fajr, no sunrise and no Asr, and its Dhuhr, Maghrib and Isha were the day before's (Suva, 20 September 2027).
 */
class DateLineTest {
    private class Spot(val name: String, val point: GeoPoint, zone: String) { val zone: ZoneId = ZoneId.of(zone) }

    private val suva = Spot("Suva", GeoPoint(-18.1416, 178.4415), "Pacific/Fiji")
    private val labasa = Spot("Labasa", GeoPoint(-16.4332, 179.3645), "Pacific/Fiji")
    private val spots = listOf(
        suva, labasa, Spot("Nadi", GeoPoint(-17.8, 177.4167), "Pacific/Fiji"), Spot("Taveuni", GeoPoint(-16.85, -179.97), "Pacific/Fiji"),
        Spot("Funafuti", GeoPoint(-8.5243, 179.1942), "Pacific/Funafuti"), Spot("Alo", GeoPoint(-14.3117, -178.1161), "Pacific/Wallis"),
        Spot("Gisborne", GeoPoint(-38.6533, 178.0042), "Pacific/Auckland"), Spot("Waitangi", GeoPoint(-43.95, -176.56), "Pacific/Chatham"),
        Spot("Anadyr", GeoPoint(64.7337, 177.4968), "Asia/Anadyr"), Spot("Adak", GeoPoint(51.88, -176.658), "America/Adak"),
        Spot("Midway", GeoPoint(28.2072, -177.3735), "Pacific/Midway"),
    )

    private fun day(s: Spot, d: LocalDate, profile: CalculationProfile = Profiles.MWL) = PrayerEngine.compute(d, s.point, s.zone, profile)

    /** The Sun by Meeus (Astronomical Algorithms, chapter 25), not the engine's SPA: altitude and hour angle in degrees. */
    private fun sun(unix: Double, p: GeoPoint): Pair<Double, Double> {
        val jd = unix / 86400.0 + 2440587.5
        val t = (jd + 69.2 / 86400.0 - 2451545.0) / 36525.0
        val m = Math.toRadians(357.52911 + 35999.05029 * t)
        val om = Math.toRadians(125.04 - 1934.136 * t)
        val centre = (1.914602 - 0.004817 * t) * sin(m) + 0.019993 * sin(2 * m) + 0.000289 * sin(3 * m)
        val lambda = Math.toRadians(280.46646 + 36000.76983 * t + 0.0003032 * t * t + centre - 0.00569 - 0.00478 * sin(om))
        val eps = Math.toRadians(23.439291 - 0.0130042 * t + 0.00256 * cos(om))
        val ra = Math.toDegrees(atan2(cos(eps) * sin(lambda), cos(lambda)))
        val dec = asin(sin(eps) * sin(lambda))
        val gast = 280.46061837 + 360.98564736629 * (jd - 2451545.0) - 0.00478 * sin(om) * cos(eps)
        val h = Math.IEEEremainder(gast + p.longitude - ra, 360.0)
        val lat = Math.toRadians(p.latitude)
        return Math.toDegrees(asin(sin(lat) * sin(dec) + cos(lat) * cos(dec) * cos(Math.toRadians(h)))) to h
    }

    private fun checkAgainstTheDaysEitherSide(s: Spot, d: LocalDate) {
        val before = day(s, d.minusDays(1)); val on = day(s, d); val after = day(s, d.plusDays(1))
        for (p in Prayer.entries) {
            val m = assertNotNull(on.minutes[p], "${s.name} $d: no $p")
            val mean = (before.minutes.getValue(p)!! + after.minutes.getValue(p)!!) / 2.0
            assertTrue(abs(m - mean) <= 1.0, "${s.name} $d $p: $m, and $mean between the days either side")
            assertEquals(d, on.instant(p)!!.atZone(s.zone).toLocalDate(), "${s.name} $d $p")
        }
    }

    private fun checkAgainstTheSun(s: Spot, d: LocalDate) {
        val on = day(s, d)
        val midnight = d.atStartOfDay(s.zone).toEpochSecond()
        fun at(p: Prayer) = sun(midnight + on.seconds.getValue(p), s.point)
        val noon = at(Prayer.DHUHR)
        assertTrue(abs(noon.second) < 0.02, "${s.name} $d: hour angle ${noon.second} at Dhuhr")
        val asr = Math.toDegrees(atan(1 / (1 + tan(Math.toRadians(90 - noon.first)))))
        for ((p, altitude) in listOf(Prayer.FAJR to -18.0, Prayer.SHURUQ to -0.8333, Prayer.ASR to asr, Prayer.MAGHRIB to -0.8333, Prayer.ISHA to -17.0))
            assertTrue(abs(at(p).first - altitude) < 0.03, "${s.name} $d $p: the Sun at ${at(p).first}, not $altitude")
    }

    @Test fun suvaOn20September2027() { val d = LocalDate.of(2027, 9, 20); checkAgainstTheDaysEitherSide(suva, d); checkAgainstTheSun(suva, d) }

    @Test fun labasaOn29April2027() { val d = LocalDate.of(2027, 4, 29); checkAgainstTheDaysEitherSide(labasa, d); checkAgainstTheSun(labasa, d) }

    /** Every day of six years, at every inhabited longitude the fault reached: all six times, in order, on their own day. */
    @Test fun everyDayNearTheDateLineIsWhole() {
        val wrong = ArrayList<String>()
        for (s in spots) {
            var d = LocalDate.of(2024, 1, 1)
            while (d.year < 2030) {
                val on = day(s, d)
                val noon = on.instant(Prayer.DHUHR)?.atZone(s.zone)
                if (noon == null || noon.toLocalDate() != d || noon.hour !in 11..14) wrong += "${s.name} $d Dhuhr $noon"
                // (Anadyr, 64.7 N, has nights without an 18 degree twilight; the sunrise is there every day.)
                if (listOf(Prayer.SHURUQ, Prayer.ASR, Prayer.MAGHRIB).any { on.minutes[it] == null }) wrong += "${s.name} $d ${on.minutes}"
                val t = Prayer.entries.mapNotNull { on.minutes[it] }
                if (t != t.sorted()) wrong += "${s.name} $d out of order: ${on.minutes}"
                d = d.plusDays(1)
            }
        }
        assertTrue(wrong.isEmpty(), "${wrong.size}: ${wrong.take(12)}")
    }

    /** The alarms of Suva from noon on 19 to 21 September 2027: each prayer once a day, none left out, none twice. */
    @Test fun theAlarmsOfThoseDays() {
        val config = WatchConfig(
            point = suva.point, zoneId = "Pacific/Fiji", placeEn = "Suva", placeAr = "سوفا", fromGps = false, profileId = Profiles.MWL.id,
            asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en",
            arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
        )
        var now = LocalDate.of(2027, 9, 19).atTime(0, 0).atZone(suva.zone).toInstant()
        val end = LocalDate.of(2027, 9, 22).atTime(0, 0).atZone(suva.zone).toInstant()
        val rung = ArrayList<String>()
        while (true) {
            val next = AlertPlanner.plan(config, AlertSettings(enabled = true), AlertDevice.PHONE, now).first()
            if (!next.at.isBefore(end)) break
            rung += "${next.at.atZone(suva.zone).toLocalDate()} ${next.prayer}"
            now = next.at
        }
        val wanted = (19..21).flatMap { d -> listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA).map { "2027-09-$d $it" } }
        assertEquals(wanted, rung)
    }
}
