package com.noor.prayer

import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test

/** THROWAWAY (never committed): Singapore's published times against the calculated ones round the year's end. */
class ZzSingaporeTest {
    @Test fun yearEnd() {
        val order = listOf(Prayer.FAJR, Prayer.SHURUQ, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
        val rows = javaClass.classLoader.getResource("muis_singapore_2024_2026.csv")!!.readText().lines().filter { it.isNotBlank() && it[0].isDigit() }.map { it.split(',') }
            .associate { c -> LocalDate.parse(c[0]) to c.drop(1).take(6).map { t -> t.trim().split(':').let { it[0].toInt() * 60 + it[1].toInt() } } }
        fun calc(d: LocalDate) = PrayerEngine.compute(d, GeoPoint(1.3521, 103.8198), ZoneId.of("Asia/Singapore"), Profiles.SINGAPORE).let { x -> order.map { x.minutes[it]!! } }
        fun t(l: List<Int>) = l.joinToString(" ") { "%02d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) }
        val b = StringBuilder()
        for (i in -8L..6L) { val d = LocalDate.of(2027, 1, 1).plusDays(i); b.append("$d published ${rows[d]?.let(::t) ?: "-"} calculated ${t(calc(d))}\n") }
        for (y in listOf(2025, 2026)) for (d in listOf(LocalDate.of(y, 1, 1))) b.append("$d published ${t(rows.getValue(d))} calculated ${t(calc(d))}\n")
        for (name in listOf("all", "January")) {
            val by = Array(6) { java.util.TreeMap<Int, Int>() }
            for ((d, pub) in rows) if (name == "all" || d.monthValue == 1) { val c = calc(d); for (i in 0..5) by[i].merge(c[i] - pub[i], 1, Int::plus) }
            for (i in 0..5) b.append("$name ${order[i]} calculated minus published, minutes=days: ${by[i]}\n")
        }
        File(File("build/reports/zz").apply { mkdirs() }, "singapore.txt").writeText(b.toString())
    }
}
