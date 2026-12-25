package com.noor.app.data

import com.noor.app.NoorApplication
import com.noor.prayer.*
import com.noor.prayer.authority.Authorities
import com.noor.prayer.geo.*
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.io.File
import java.time.*

/** Throwaway (never committed). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThrowLargestTest {
    @Test fun largest() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val g = app.container.gazetteer.get(); val out = StringBuilder()
        val z = app.container.world.timeZones()
        val cell = HashMap<Pair<Int, Int>, ArrayList<GazPlace>>()
        for (a in g.places) cell.getOrPut(Math.floor(a.point.latitude).toInt() to Math.floor(a.point.longitude).toInt()) { ArrayList() } += a
        var bad = 0; val pairs = HashMap<String, MutableList<Pair<GazPlace, GazPlace>>>(); var phoneRegion = 0; var phoneName = 0
        for (a in g.places) {
            var best = a
            for (la in -1..1) for (lo in -1..1) for (b in cell[Math.floor(a.point.latitude).toInt() + la to Math.floor(a.point.longitude).toInt() + lo].orEmpty())
                if (b.population > best.population && Gazetteer.distanceKm(a.point, b.point) <= 30.0) best = b
            val own = Authorities.forPlace(a.countryCode, a.region); val got = Authorities.forPlace(best.countryCode, best.region)
            if (best.countryCode != a.countryCode && ZoneCountries.of(z.zoneAt(a.point.latitude, a.point.longitude)) == a.countryCode) phoneName++
            if (a.countryCode == "AE" && best.countryCode == "AE" && a.region != best.region) phoneRegion++
            if (own.profile.id != got.profile.id) { bad++; pairs.getOrPut("${a.countryCode}${a.region ?: ""}->${best.countryCode}${best.region ?: ""}") { ArrayList() } += a to best }
        }
        out.appendLine("places of the list whose largest town within 30 km has another authority: $bad of ${g.places.size}")
        out.appendLine("phone without a geocoder: other emirate $phoneRegion, a name of another country $phoneName")
        for ((k, l) in pairs.entries.sortedByDescending { it.value.size }.take(45)) out.appendLine("$k ${l.size}: " + l.sortedByDescending { it.first.population }.take(4).joinToString { "${it.first.name} (${it.first.population}) as ${it.second.name}" })
        for ((p, z0, right, wrong) in listOf(
            listOf<Any>(GeoPoint(1.4627, 103.7640), "Asia/Kuala_Lumpur", "MY" to null, "SG" to null), listOf(GeoPoint(25.3300, 55.4100), "Asia/Dubai", "AE" to "AE-OTHER", "AE" to "AE-DU"),
            listOf(GeoPoint(24.2500, 55.7900), "Asia/Muscat", "OM" to null, "AE" to "AE-OTHER"),
        )) for (d in listOf(LocalDate.of(2026, 12, 26), LocalDate.of(2027, 6, 21))) for ((tag, w) in listOf("own" to right, "largest" to wrong)) {
            @Suppress("UNCHECKED_CAST") val c = w as Pair<String, String?>; val pt = p as GeoPoint
            val place = ResolvedPlace(pt, ZoneId.of(z0 as String), "x", "x", false, c.first, c.second, null); val s = AppSettings(); val pr = Authorities.forPlace(c.first, c.second).profile
            val r = PrayerProvider.resolve(d, place, pr, s, app.container.timetables)
            out.appendLine("$tag ${c.first} ${c.second} ${pr.id} $d " + Prayer.entries.joinToString(" ") { q -> r.day.minutes[q]?.let { "%02d:%02d".format(java.util.Locale.ROOT, it / 60, it % 60) } ?: "-" })
        }
        File("build/screenshots").mkdirs(); File("build/screenshots/throw_largest.txt.png").writeText(out.toString())
    }
}
