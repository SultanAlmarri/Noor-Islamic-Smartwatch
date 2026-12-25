package com.noor.app.data

import com.noor.prayer.*
import com.noor.prayer.authority.Authorities
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import org.junit.Test

/** THROWAWAY (never committed): the table for the owner. */
class ZzZoneTableTest {
    @Test fun table() {
        val b = StringBuilder()
        for ((name, cc, p, z) in listOf(listOf("Kyiv", "UA", GeoPoint(50.4501, 30.5234), "Europe/Kiev"), listOf("Lviv", "UA", GeoPoint(49.8397, 24.0297), "Europe/Kiev"), listOf("Ciudad Juarez", "MX", GeoPoint(31.7202, -106.4608), "America/Denver")))
            for (d in listOf(LocalDate.of(2026, 12, 26), LocalDate.of(2027, 6, 21))) for (zone in listOf("Asia/Dubai", z as String)) {
                val x = PrayerEngine.compute(d, p as GeoPoint, ZoneId.of(zone), Authorities.forPlace(cc as String, null).profile)
                b.append("$name $d on $zone (${x.profileId}): " + Prayer.entries.joinToString(" ") { q -> x.minutes[q]?.let { m -> Math.floorMod(m, 1440).let { "%02d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) } } ?: "-" } + "\n")
            }
        File(File("build/reports/zz").apply { mkdirs() }, "zones.txt").writeText(b.toString()); println(b)
    }
}
