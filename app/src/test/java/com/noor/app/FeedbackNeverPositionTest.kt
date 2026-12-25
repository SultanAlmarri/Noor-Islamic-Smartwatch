package com.noor.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.noor.app.data.AppSettings
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.ui.feedback.FeedbackMail
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.Coordinates
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith

/**
 * (25 December 2026) Send feedback says on its page that the details never hold the exact position. A place without a name
 * (coordinates typed in, a point on the map or a fix far from any town, without a connection) is called by its
 * coordinates in the app, and they went into the e-mail: "Times for: 24.123, 54.457".
 */
@RunWith(AndroidJUnit4::class)
class FeedbackNeverPositionTest {
    private val desert = GeoPoint(23.1234, 54.4567)
    private fun at(name: String?, country: String? = "AE") = KnownLocation(desert, "Asia/Dubai", name, country, null, 0L)
    private fun timesFor(s: AppSettings) = FeedbackMail.details(s, "en").firstOrNull { it.first == "Times for" }?.second
    private fun byHand(l: KnownLocation) = AppSettings(locationMode = LocationMode.MANUAL, manualPlace = l)
    private fun found(l: KnownLocation) = AppSettings(locationMode = LocationMode.AUTO, lastLocation = l)

    @Test fun aPlaceWithoutANameIsNamedByItsCountryOnly() {
        val said = listOf(
            "by hand, no name" to timesFor(byHand(at(null))),
            "by hand, called by its coordinates" to timesFor(byHand(at(Coordinates.format(desert)))),
            "typed as coordinates" to timesFor(byHand(at("23.1234, 54.4567"))),
            "found, no name" to timesFor(found(at(null))),
        )
        assertEquals(said.map { it.first to "a place without a name, AE" }, said)
        assertEquals("a place without a name", timesFor(byHand(at(null, country = null))))
        // No detail at all holds a number of the position.
        for (s in listOf(byHand(at(null)), byHand(at(Coordinates.format(desert))), found(at(null))))
            assertEquals(emptyList<String>(), FeedbackMail.details(s, "en").map { it.second }.filter { "23.1" in it || "54.4" in it || "54.5" in it })
        // A place with a name goes as before, one with a number in it too.
        assertEquals("Al Karama, AE", timesFor(byHand(at("Al Karama"))))
        assertEquals("6th of October City, EG", timesFor(found(at("6th of October City", "EG"))))
        assertEquals("15 Khordad, IR", timesFor(byHand(at("15 Khordad", "IR"))))
    }

    /** In none of the languages: a place without a name has none to share, one with a name keeps it. */
    @Test fun noLanguageSharesAPosition() {
        for (l in com.noor.prayer.text.Langs.shipped) {
            for (s in listOf(byHand(at(null)), byHand(at(Coordinates.format(desert))), found(at(null))))
                assertEquals(l.tag, null, com.noor.app.data.PrayerProvider.place(s)!!.nameToShare(l))
            assertEquals(l.tag, "Al Karama", com.noor.app.data.PrayerProvider.place(byHand(at("Al Karama")))!!.nameToShare(l))
        }
    }

    /** The app's one rule for countries ([com.noor.prayer.geo.Flags.displayCountry]) holds on this page and in its e-mail too. */
    @Test fun theCountryIsTheOneTheAppShows() {
        assertEquals("Haifa, PS", timesFor(byHand(at("Haifa", "IL"))))
        assertEquals("a place without a name, PS", timesFor(found(at(null, "IL"))))
    }
}
