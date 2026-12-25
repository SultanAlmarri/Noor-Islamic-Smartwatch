package com.noor.app.data

import android.location.Address
import com.noor.app.NoorApplication
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.authority.Authorities
import com.noor.prayer.geo.Gazetteer
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.util.Locale

/**
 * (Bug hunt, 25 December 2026) The automatic place over a border. A position close to the last one (300 m with the exact
 * location, 3 km with the approximate one) kept the last one's name, country and emirate without a question, and the next
 * was measured from there: from Woodlands to Johor Bahru, 1.9 km, the app went on with Singapore's times (Fajr ten minutes
 * before Malaysia's), and between Dubai and Sharjah with the other emirate's (Maghrib two minutes early in Dubai).
 * Now the place is looked up again where the offline data puts the new position in another country or emirate; the
 * look-up decides, not the nearest name, and nothing is asked where the offline data sees no border.
 * One test method (DataStore allows one instance per process). The geocoder is a stand-in; no phone, no real GPS.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class BorderPlaceTest {
    private class Town(val at: GeoPoint, val city: String, val admin: String, val cc: String)

    private var online = true
    private var asked = 0
    private var truth: (GeoPoint) -> Town = { error("no town") }

    private fun LocationRepository.standIn() {
        geocoderForTest = { p, l ->
            asked++
            truth(p).takeIf { online }?.let { t -> Address(l).apply { locality = t.city; adminArea = t.admin; countryCode = t.cc; countryName = Locale("", t.cc).getDisplayCountry(Locale.ENGLISH) } }
        }
    }

    @Test fun aBorderIsNotCrossedUnseen() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.location; val settings = app.container.settings
        repo.standIn()
        fun authority(k: KnownLocation) = AppSettings(locationMode = LocationMode.AUTO, lastLocation = k).let { s -> PrayerProvider.profile(s, PrayerProvider.place(s)!!).id }
        fun minutes(k: KnownLocation, p: Prayer, d: LocalDate): Int {
            val s = AppSettings(locationMode = LocationMode.AUTO, lastLocation = k); val place = PrayerProvider.place(s)!!
            return PrayerProvider.resolve(d, place, PrayerProvider.profile(s, place), s, app.container.timetables).day.minutes[p]!!
        }
        val day = LocalDate.of(2026, 12, 26)

        val woodlands = Town(GeoPoint(1.4467, 103.7690), "Singapore", "Singapore", "SG")
        val johor = Town(GeoPoint(1.4627, 103.7640), "Johor Bahru", "Johor", "MY")
        val dubai = Town(GeoPoint(25.2700, 55.3300), "Dubai", "Dubai", "AE")
        val sharjah = Town(GeoPoint(25.3463, 55.4209), "Sharjah", "Sharjah", "AE")
        val alAin = Town(GeoPoint(24.2300, 55.7500), "Al Ain", "Abu Dhabi", "AE")
        val buraimi = Town(GeoPoint(24.2500, 55.7900), "Al Buraimi", "Al Buraimi", "OM")

        // 1. From one side to the other and back, in steps the old name was kept for: the approximate and the exact location.
        for ((a, b) in listOf(woodlands to johor, dubai to sharjah, sharjah to dubai, alAin to buraimi, buraimi to alAin)) for (precise in listOf(false, true)) {
            truth = { p -> if (Gazetteer.distanceKm(p, a.at) <= Gazetteer.distanceKm(p, b.at)) a else b }
            var k = repo.describe(a.at, precise, null)
            assertEquals(a.cc, k.countryCode)
            val steps = Math.ceil(Gazetteer.distanceKm(a.at, b.at) / if (precise) 0.28 else 2.8).toInt()
            for (i in 1..steps) {
                val f = i.toDouble() / steps
                k = repo.describe(GeoPoint(a.at.latitude + f * (b.at.latitude - a.at.latitude), a.at.longitude + f * (b.at.longitude - a.at.longitude)), precise, k)
            }
            val anew = repo.describe(b.at, precise, null)
            val said = "${a.city} to ${b.city} in $steps steps, exact=$precise"
            assertEquals(said, b.cc, k.countryCode)
            assertEquals(said, anew.regionCode, k.regionCode)
            assertEquals(said, b.city, k.placeName)
            assertEquals("$said: whose times", authority(anew), authority(k))
            for (p in Prayer.entries) assertEquals("$said: $p", minutes(anew, p, day), minutes(k, p, day))
        }

        // 2. Inside one country and emirate nothing is asked, as before: 2 km through Dubai, 250 m, and Singapore's middle.
        for ((from, to, precise) in listOf(
            Triple(GeoPoint(25.2048, 55.2708), GeoPoint(25.2200, 55.2800), false), Triple(GeoPoint(25.2048, 55.2708), GeoPoint(25.2065, 55.2720), true),
            Triple(GeoPoint(1.3000, 103.8500), GeoPoint(1.3150, 103.8550), false),
        )) {
            truth = { if (from.latitude > 10) dubai else woodlands }
            val k = repo.describe(from, precise, null)
            asked = 0
            val then = repo.describe(to, precise, k)
            assertEquals("no question where there is no border", 0, asked)
            assertEquals(k.placeName, then.placeName); assertEquals(to, then.point)
        }

        // 3. Someone who lives beside a border, nearer to a place of the other side than to one of their own: the look-up
        // says each time where they are, and the place on show stays as it is, name and all. Without network too.
        val home = GeoPoint(25.2960, 55.3740); val gate = GeoPoint(25.3010, 55.3760)
        val list = app.container.gazetteer.get()
        assertEquals("the nearest place in the list is Sharjah's", Authorities.DUBAI_REGION.replace("DU", "OTHER"), list.nearest(gate, 30.0, specific = true)?.region)
        truth = { dubai }
        var k = repo.describe(home, false, null)
        assertEquals(Authorities.DUBAI_REGION, k.regionCode)
        for (net in listOf(true, false)) for (p in listOf(gate, home, gate)) {
            online = net
            val next = repo.describe(p, false, k)
            assertEquals("Dubai, online=$net", k.placeName, next.placeName)
            assertEquals(Authorities.DUBAI_REGION, next.regionCode)
            k = next
        }

        // 4. No network over there (no roaming): the list and the zone map both say Malaysia, and that is enough.
        online = true; truth = { woodlands }
        val singapore = repo.describe(woodlands.at, false, null)
        online = false
        val over = repo.describe(johor.at, false, singapore)
        assertEquals("MY", over.countryCode); assertEquals("jakim", authority(over))

        // 5. The alarms follow: the app's own follower of the settings arms them at the new side's times.
        online = true; truth = { p -> if (Gazetteer.distanceKm(p, woodlands.at) <= Gazetteer.distanceKm(p, johor.at)) woodlands else johor }
        settings.setOnboardingDone(); settings.updateAlerts { it.copy(enabled = true) }
        settings.saveLocation(singapore)
        val before = com.noor.alerts.AlertScheduler.reschedule(app).next
        assertNotNull(before)
        settings.saveLocation(repo.describe(johor.at, false, settings.current().lastLocation))
        val config = DailyConfig.get(settings.current(), app.container.timetables)!!
        fun follows() = com.noor.alerts.AlertScheduler.lastStatus?.next?.let { it.at != before!!.at && config.day(it.date).instant(it.prayer) == it.at } == true
        val until = System.currentTimeMillis() + 20_000
        while (!follows() && System.currentTimeMillis() < until) { shadowOf(android.os.Looper.getMainLooper()).idle(); delay(100) }
        assertTrue("armed for Johor Bahru: ${com.noor.alerts.AlertScheduler.lastStatus?.next}, before: $before", follows())
    }
}
