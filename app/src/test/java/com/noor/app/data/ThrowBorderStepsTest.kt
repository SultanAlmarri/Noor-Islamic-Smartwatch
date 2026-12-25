package com.noor.app.data

import android.location.Address
import androidx.test.core.app.ApplicationProvider
import com.noor.app.NoorApplication
import com.noor.shared.geo.GazetteerStore
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** Throwaway (never committed). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ThrowBorderStepsTest {
    @Test fun steps() = runBlocking {
        val app = ApplicationProvider.getApplicationContext<NoorApplication>()
        val out = StringBuilder()
        val repo = LocationRepository(app, SettingsRepository(app), GazetteerStore(app), WorldStore(app))
        fun a(l: Locale, city: String, admin: String, cc: String) = Address(l).apply { locality = city; adminArea = admin; countryCode = cc; countryName = cc }
        fun show(tag: String, k: KnownLocation) {
            val s = AppSettings(onboardingDone = true, locationMode = LocationMode.AUTO, lastLocation = k)
            val p = PrayerProvider.place(s)!!; val pr = PrayerProvider.profile(s, p)
            for (d in listOf(LocalDate.of(2026, 12, 26), LocalDate.of(2027, 6, 21))) {
                val r = PrayerProvider.resolve(d, p, pr, s, app.container.timetables)
                out.appendLine("$tag | ${k.placeName}, ${k.countryCode}, ${k.regionCode} | ${pr.id} published=${r.official} | $d " + Prayer.entries.joinToString(" ") { q -> r.day.minutes[q]?.let { "%02d:%02d".format(Locale.ROOT, it / 60, it % 60) } ?: "-" })
            }
        }
        // 1. Woodlands (Singapore) to Johor Bahru, 1.9 km, the approximate location.
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Singapore"))
        val wood = GeoPoint(1.4467, 103.7690); val jb = GeoPoint(1.4627, 103.7640)
        repo.geocoderForTest = { p, l -> if (p.latitude < 1.4525) a(l, "Singapore", "Singapore", "SG") else a(l, "Johor Bahru", "Johor", "MY") }
        val home = repo.describe(wood, precise = false, previous = null)
        show("Woodlands", home)
        show("Johor Bahru after Woodlands", repo.describe(jb, precise = false, previous = home))
        show("Johor Bahru anew", repo.describe(jb, precise = false, previous = null))
        // 2. Dubai to Sharjah, the exact location, 250 m at a time; and 2.5 km at a time with the approximate one.
        java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Dubai"))
        repo.geocoderForTest = { p, l -> if (p.latitude < 25.300) a(l, "Dubai", "Dubai", "AE") else a(l, "Sharjah", "Sharjah", "AE") }
        for ((precise, step) in listOf(true to 0.00224, false to 0.0224)) {
            var k = repo.describe(GeoPoint(25.2900, 55.3700), precise, null)
            var lat = 25.2900; var n = 0
            while (lat < 25.40) { lat += step; n++; k = repo.describe(GeoPoint(lat, 55.3700), precise, k) }
            show("Sharjah after $n steps from Dubai, exact=$precise", k)
            show("Sharjah anew, exact=$precise", repo.describe(GeoPoint(lat, 55.3700), precise, null))
        }
        File("build/screenshots").mkdirs()
        File("build/screenshots/throw_steps.txt.png").writeText(out.toString())
    }
}
