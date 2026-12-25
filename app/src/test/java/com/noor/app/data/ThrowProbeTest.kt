package com.noor.app.data

import com.noor.app.NoorApplication
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File

/** Throwaway (never committed). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThrowProbeTest {
    @Test fun probe() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val g = app.container.gazetteer.get(); val z = app.container.world.timeZones(); val out = StringBuilder()
        fun line(p: GeoPoint, tag: String) {
            val s = g.nearest(p, 30.0, true); val b = g.nearest(p, 30.0, false)
            out.appendLine("$tag %.4f %.4f | near ${s?.name} ${s?.countryCode} ${s?.region} %.1f km | largest ${b?.name} ${b?.region} | zone ${ZoneCountries.of(z.zoneAt(p.latitude, p.longitude))}".format(java.util.Locale.ROOT, p.latitude, p.longitude, s?.let { Gazetteer.distanceKm(it.point, p) } ?: -1.0))
        }
        for (la in 0..8) for (lo in 0..8) line(GeoPoint(25.27 + la * 0.01, 55.33 + lo * 0.01), "dxb-shj")
        for (la in 0..10) line(GeoPoint(1.4400 + la * 0.0025, 103.7665), "sg-jb")
        for (lo in 0..10) line(GeoPoint(24.24, 55.73 + lo * 0.01), "ain-bur")
        // Every place of the list within 3 km of a place of another country or of Dubai's border: how many there are.
        var twins = 0; val pairs = HashMap<String, Int>()
        val all = g.places
        val byLat = all.sortedBy { it.point.latitude }
        for (i in byLat.indices) { var j = i + 1
            while (j < byLat.size && byLat[j].point.latitude - byLat[i].point.latitude < 0.028) { val a = byLat[i]; val b = byLat[j]
                if ((a.countryCode != b.countryCode || (a.region != b.region)) && Gazetteer.distanceKm(a.point, b.point) <= 3.0) { twins++; pairs.merge(listOf(a.countryCode + (a.region ?: ""), b.countryCode + (b.region ?: "")).sorted().joinToString("-"), 1, Int::plus) }
                j++ } }
        out.appendLine("pairs of places within 3 km over a border: $twins"); out.appendLine(pairs.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${it.value}" })
        // Where the zone map and the list say different countries at a place of the list itself.
        val odd = HashMap<String, Int>(); for (a in all) { val c = ZoneCountries.of(z.zoneAt(a.point.latitude, a.point.longitude)); if (c != a.countryCode) odd.merge("list ${a.countryCode} map $c", 1, Int::plus) }
        out.appendLine("differ at the place itself: ${odd.values.sum()} of ${all.size}: " + odd.entries.sortedByDescending { it.value }.take(40).joinToString { "${it.key} ${it.value}" })
        File("build/screenshots").mkdirs(); File("build/screenshots/throw_probe.txt.png").writeText(out.toString())
    }
}
