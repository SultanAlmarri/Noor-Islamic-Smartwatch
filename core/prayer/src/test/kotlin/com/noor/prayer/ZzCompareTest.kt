package com.noor.prayer

import com.noor.prayer.authority.Authorities
import com.noor.prayer.geo.Gazetteer
import com.noor.prayer.geo.WorldPlaces
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.Test

/** THROWAWAY, 25 December 2026: the engine before the change (package old) and after it, side by side. Not to be committed. */
class ZzCompareTest {
    private val out = File("build/reports/zz").apply { mkdirs() }
    private class S(val name: String, val cc: String?, val region: String?, val point: GeoPoint, val zone: String)

    private fun spots(): List<S> {
        val w = java.util.zip.GZIPInputStream(File("../../shared/src/main/assets/gazetteer.bin").inputStream()).bufferedReader()
            .useLines { WorldPlaces.of(Gazetteer.parse(it.toList().asSequence()).places) }
        val all = (0 until w.size).map { w.place(it) }
        val picked = LinkedHashMap<Int, WorldPlaces.Place>()
        all.groupBy { it.zoneId }.values.forEach { g -> g.maxBy { it.population }.let { picked[it.row] = it } }
        all.groupBy { it.countryCode }.values.forEach { g -> g.maxBy { it.population }.let { picked[it.row] = it }; g.maxBy { abs(it.point.latitude) }.let { picked[it.row] = it } }
        all.sortedByDescending { abs(it.point.latitude) }.take(25).forEach { picked[it.row] = it }
        val r = java.util.Random(42); repeat(60) { all[r.nextInt(all.size)].let { p -> picked[p.row] = p } }
        return picked.values.map { S(it.name, it.countryCode, it.region, it.point, it.zoneId) }
    }

    private val line = listOf(
        S("Suva", "FJ", null, GeoPoint(-18.1416, 178.4415), "Pacific/Fiji"), S("Nadi", "FJ", null, GeoPoint(-17.8, 177.4167), "Pacific/Fiji"),
        S("Labasa", "FJ", null, GeoPoint(-16.4332, 179.3645), "Pacific/Fiji"), S("Lautoka", "FJ", null, GeoPoint(-17.6169, 177.4505), "Pacific/Fiji"),
        S("Taveuni", "FJ", null, GeoPoint(-16.85, -179.97), "Pacific/Fiji"), S("Funafuti", "TV", null, GeoPoint(-8.5243, 179.1942), "Pacific/Funafuti"),
        S("Gisborne", "NZ", null, GeoPoint(-38.6533, 178.0042), "Pacific/Auckland"), S("Waitangi", "NZ", null, GeoPoint(-43.95, -176.56), "Pacific/Chatham"),
        S("Anadyr", "RU", null, GeoPoint(64.7337, 177.4968), "Asia/Anadyr"), S("Adak", "US", null, GeoPoint(51.88, -176.658), "America/Adak"))

    @Test fun compare() {
        val jobs = ArrayList<Triple<S, CalculationProfile, HighLatitudeRule>>()
        spots().forEach { jobs += Triple(it, Authorities.forPlace(it.cc, it.region).profile, HighLatitudeRule.ANGLE_BASED) }
        val own = jobs.size
        line.forEach { s -> Profiles.ALL.forEach { p -> HighLatitudeRule.entries.forEach { r -> jobs += Triple(s, p, r) } } }
        val from = LocalDate.of(2024, 1, 1); val days = 2192
        val same = java.util.concurrent.atomic.AtomicLong(); val differ = java.util.concurrent.atomic.AtomicLong()
        val w = File(out, "diff.txt").bufferedWriter(); val c = File(out, "clock.txt").bufferedWriter()
        java.util.stream.IntStream.range(0, jobs.size).parallel().forEach { k ->
            val (s, p, r) = jobs[k]; val zone = ZoneId.of(s.zone); val b = StringBuilder(); val cl = StringBuilder()
            fun after(d: LocalDate) = PrayerEngine.compute(d, s.point, zone, p, UserAdjustments(highLatitudeRule = r), HijriDate.of(d).isRamadan)
            fun list(m: Map<Prayer, Int?>) = Prayer.entries.joinToString(" ") { m[it]?.toString() ?: "-" }
            for (i in 0 until days) {
                val d = from.plusDays(i.toLong())
                val x = after(d)
                val o = com.noor.prayer.old.PrayerEngine.compute(d, s.point, zone, p, UserAdjustments(highLatitudeRule = r), HijriDate.of(d).isRamadan)
                if (x.minutes == o.minutes && x.seconds == o.seconds && Prayer.entries.all { x.instant(it) == o.instant(it) }) same.incrementAndGet() else {
                    differ.incrementAndGet()
                    val y = after(d.minusDays(1)); val z = after(d.plusDays(1))
                    val off = Prayer.entries.maxOf { q -> val m = x.minutes[q]; val u = y.minutes[q]; val v = z.minutes[q]; if (m == null || u == null || v == null) 9999.0 else abs(m - (u + v) / 2.0) }
                    b.append("$k|${s.name}|${p.id}|$r|$d|${list(o.minutes)}|${list(x.minutes)}|$off\n")
                }
                for (q in Prayer.entries) {
                    val wall = x.instant(q)?.atZone(zone)?.toLocalTime()?.let { it.hour * 60 + it.minute }
                    if (wall != x.clock[q]?.let { Math.floorMod(it, 1440) }) cl.append("WRONG $k|${s.name}|$d|$q|${x.minutes[q]}|${x.clock[q]}|$wall\n")
                    if (x.clock[q] != x.minutes[q]) cl.append("$k|${s.name}|${s.zone}|${s.point.latitude}|$d|$q|${x.minutes[q]}|${x.clock[q]}|change that day ${zone.rules.getOffset(d.atTime(12, 0)) != zone.rules.getOffset(d.minusDays(1).atTime(12, 0))}\n")
                }
            }
            synchronized(w) { w.write(b.toString()); c.write(cl.toString()) }
        }
        w.close(); c.close()
        File(out, "info.txt").writeText("own places $own, date-line jobs ${jobs.size - own}, days $days, the same $same, that differ $differ\n")
    }
}
