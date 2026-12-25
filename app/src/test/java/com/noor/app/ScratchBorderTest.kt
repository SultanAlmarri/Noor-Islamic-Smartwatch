package com.noor.app

import android.location.Address
import com.noor.app.data.AppSettings
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.WorldStore
import com.noor.app.ui.feedback.FeedbackMail
import com.noor.app.ui.location.PlaceText
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.Flags
import com.noor.prayer.text.Langs
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.Locale

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class ScratchBorderTest {
    private class Town(val at: GeoPoint, val city: String, val cityAr: String, val admin: String, val cc: String)

    @Test fun say() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.location
        var online = true; var truth: Town? = null
        repo.geocoderForTest = { _, l -> truth?.takeIf { online }?.let { t -> Address(l).apply { locality = if (l.language == "ar") t.cityAr else t.city; adminArea = t.admin; countryCode = t.cc
            countryName = Locale("", t.cc).getDisplayCountry(l) } } }
        val towns = listOf(
            Town(GeoPoint(24.2300, 55.7500), "Al Ain", "العين", "Abu Dhabi", "AE") to Town(GeoPoint(24.2500, 55.7900), "Al Buraimi", "البريمي", "Al Buraimi", "OM"),
            Town(GeoPoint(29.5267, 35.0078), "Aqaba", "العقبة", "Aqaba", "JO") to Town(GeoPoint(29.5577, 34.9519), "Eilat", "إيلات", "South District", "IL"),
            Town(GeoPoint(48.5734, 7.7521), "Strasbourg", "ستراسبورغ", "Grand Est", "FR") to Town(GeoPoint(48.5730, 7.8150), "Kehl", "كيل", "Baden-Württemberg", "DE"),
            Town(GeoPoint(1.4382, 103.7890), "Singapore", "سنغافورة", "Singapore", "SG") to Town(GeoPoint(1.4927, 103.7414), "Johor Bahru", "جوهر باهرو", "Johor", "MY"),
        )
        fun line(what: String, k: KnownLocation) {
            val s = AppSettings(locationMode = LocationMode.AUTO, lastLocation = k); val p = PrayerProvider.place(s)!!
            val auto = PrayerProvider.authority(s, p)
            println("BORDER $what | home ${Flags.emoji(p.countryCode)?.let { Flags.displayCountry(p.countryCode) }} ${PlaceText.of(p, Langs.EN)} (${PlaceText.contextOf(p, Langs.EN)}) / ${PlaceText.of(p, Langs.AR)} (${PlaceText.contextOf(p, Langs.AR)})" +
                " | shared ${p.nameToShare(Langs.EN) ?: p.countryCode?.let { WorldStore.countryName(it, Langs.EN) }} / ${p.nameToShare(Langs.AR) ?: p.countryCode?.let { WorldStore.countryName(it, Langs.AR) }}" +
                " | feedback ${FeedbackMail.details(s, "en").first { it.first == "Times for" }.second} | ${auto?.nameEn} ${PrayerProvider.profile(s, p).id} region ${k.regionCode}")
        }
        for ((a, b) in towns) for ((from, to) in listOf(a to b, b to a)) for (precise in listOf(true, false)) {
            val e = if (precise) "exact" else "approx"
            online = true; truth = from
            val here = repo.describe(from.at, precise, null)
            line("${from.city} $e online", here)
            online = false
            line("${from.city} $e never online", repo.describe(from.at, precise, null))
            // No connection any more: the same spot, 40 m, 200 m and 900 m further on, on the same side (away from the border).
            var k = here
            for (m in listOf(0.0, 40.0, 200.0, 900.0)) {
                val f = m / 111_000.0; val away = if (from.at.latitude <= to.at.latitude) -f else f
                k = repo.describe(GeoPoint(from.at.latitude + away, from.at.longitude), precise, k)
                line("${from.city} $e lost connection, ${m.toInt()} m", k)
            }
            line("${from.city} -> ${to.city} $e no connection", repo.describe(to.at, precise, k))
            online = true; truth = to
            line("${from.city} -> ${to.city} $e online", repo.describe(to.at, precise, k))
        }
    }
}
