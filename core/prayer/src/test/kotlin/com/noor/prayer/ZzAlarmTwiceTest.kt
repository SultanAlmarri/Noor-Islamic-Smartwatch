package com.noor.prayer

import com.noor.prayer.alerts.*
import java.io.File
import java.time.*
import kotlin.test.Test

/** THROWAWAY (never committed): the place moves a little to the west a few seconds after an alarm or a reminder has rung. */
class ZzAlarmTwiceTest {
    @Test fun twice() {
        val a = PrayerAlarm(1, Prayer.FAJR, 10, after = false)
        val alerts = AlertSettings().withAlarm(a).copy(enabled = true)
        val b = StringBuilder(); var days = 0; var again = 0
        fun config(lon: Double) = WatchConfig(point = GeoPoint(51.5074, lon, 11.0), zoneId = "Europe/London", placeEn = "London", placeAr = null, fromGps = true,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en",
            arabicDigits = false, use24h = false, updatedAtEpochMs = 0L, alerts = alerts)
        val before = config(-0.05); val after = config(-0.15) // 7 km west
        var d = LocalDate.of(2027, 1, 1)
        while (d.year == 2027) {
            val rang = AlarmPlanner.plan(before, alerts, d.atStartOfDay(before.zone).toInstant()).firstOrNull { it.date == d }
            if (rang != null) {
                days++
                val next = AlarmPlanner.plan(after, alerts, rang.at.plusSeconds(20)).first()
                if (next.date == d) { again++; if (again <= 3) b.append("$d rang ${rang.at}, then planned again for the same day at ${next.at}\n") }
            }
            d = d.plusDays(1)
        }
        b.append("days $days, planned a second time $again\n")
        File(File("build/reports/zz").apply { mkdirs() }, "twice.txt").writeText(b.toString())
    }

    /** How often a new position moves a printed time, by distance and direction, every day of 2027. */
    @Test fun moved() {
        val five = listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        val b = StringBuilder("place|method|km|direction|times|earlier|later|largest|earlier by prayer|later by prayer\n")
        val places = listOf(
            Triple("Dubai, its own method", GeoPoint(25.2048, 55.2708), "Asia/Dubai" to Profiles.DUBAI_IACAD),
            Triple("Dubai, MWL", GeoPoint(25.2048, 55.2708), "Asia/Dubai" to Profiles.MWL),
            Triple("55 N (Newcastle), its own method", GeoPoint(55.0, -1.6), "Europe/London" to com.noor.prayer.authority.Authorities.forPlace("GB", null).profile),
            Triple("55 N (Newcastle), MWL", GeoPoint(55.0, -1.6), "Europe/London" to Profiles.MWL))
        for ((name, p, how) in places) for (km in listOf(1.0, 5.0, 20.0)) {
            var allN = 0; var allE = 0; var allL = 0
            for ((dir, dy, dx) in listOf(Triple("north", 1, 0), Triple("east", 0, 1), Triple("south", -1, 0), Triple("west", 0, -1))) {
                val q = GeoPoint(p.latitude + dy * km / 111.195, p.longitude + dx * km / (111.195 * Math.cos(Math.toRadians(p.latitude))))
                val early = IntArray(5); val late = IntArray(5); var n = 0; var largest = 0
                var d = LocalDate.of(2027, 1, 1)
                while (d.year == 2027) {
                    val x = PrayerEngine.compute(d, p, ZoneId.of(how.first), how.second).minutes; val y = PrayerEngine.compute(d, q, ZoneId.of(how.first), how.second).minutes
                    for ((k, r) in five.withIndex()) { val m = (y[r] ?: continue) - (x[r] ?: continue); n++; if (m < 0) early[k]++; if (m > 0) late[k]++; largest = maxOf(largest, Math.abs(m)) }
                    d = d.plusDays(1)
                }
                allN += n; allE += early.sum(); allL += late.sum()
                b.append("$name|${how.second.id}|$km|$dir|$n|${early.sum()}|${late.sum()}|$largest|${early.toList()}|${late.toList()}\n")
            }
            b.append("$name|${how.second.id}|$km|ALL|$allN|$allE|$allL|${"%.1f%% earlier, %.1f%% later".format(java.util.Locale.ROOT, 100.0 * allE / allN, 100.0 * allL / allN)}\n")
        }
        File(File("build/reports/zz").apply { mkdirs() }, "moved.txt").writeText(b.toString())
    }
}
