package com.noor.app.data

import android.app.Application
import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.KnownZones
import com.noor.shared.geo.GazetteerStore
import java.time.Instant
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (25 December 2026) On a phone whose zone data is older than the name "Europe/Kyiv", Kyiv chosen in Dubai showed its
 * times on Dubai's clock. A zone the phone lacks is replaced by the same one's old name, or by one with the same clock.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class OldPhoneZoneTest {
    private val newer = setOf("Europe/Kyiv", "America/Ciudad_Juarez", "America/Coyhaique", "Asia/Qostanay", "Pacific/Kanton")
    private val before = java.util.TimeZone.getDefault()
    init { java.util.TimeZone.setDefault(java.util.TimeZone.getTimeZone("Asia/Dubai")); KnownZones.knows = { it !in newer && runCatching { ZoneId.of(it) }.isSuccess } }
    @After fun back() { java.util.TimeZone.setDefault(before); KnownZones.knows = { runCatching { ZoneId.of(it) }.isSuccess } }

    @Test fun aPlaceChosenThere() = runBlocking {
        val app = RuntimeEnvironment.getApplication()
        val world = WorldStore(app, GazetteerStore(app))
        assertEquals("Kyiv", "Europe/Kiev", world.zoneAt(GeoPoint(50.4501, 30.5234)))
        assertEquals("Ciudad Juarez", "America/Denver", world.zoneAt(GeoPoint(31.7202, -106.4608)))
        assertEquals("Coyhaique", "America/Punta_Arenas", world.zoneAt(GeoPoint(-45.5752, -72.0662)))
        assertEquals("Qostanay", "Asia/Oral", world.zoneAt(GeoPoint(53.2144, 63.6246)))
        assertEquals("Kanton", "Pacific/Enderbury", world.zoneAt(GeoPoint(-2.8108, -171.6756)))
    }

    /** With today's zone data (this machine's): the stand-in's clock is the zone's own, every half hour to the end of 2031. */
    @Test fun theStandInsKeepTheSameClock() {
        for ((zone, standIn) in KnownZones.STAND_INS) {
            val a = ZoneId.of(zone).rules; val b = ZoneId.of(standIn).rules
            var t = Instant.parse("2025-04-01T00:00:00Z")
            while (t < Instant.parse("2032-01-01T00:00:00Z")) { assertEquals("$zone at $t", a.getOffset(t), b.getOffset(t)); t = t.plusSeconds(1_800) }
        }
    }

    private fun saved(zone: String, cc: String) = PrayerProvider.place(AppSettings(locationMode = LocationMode.MANUAL,
        manualPlace = KnownLocation(GeoPoint(50.4501, 30.5234), zone, "Kyiv", cc, null, 0L)))!!.zone.id

    @Test fun aPlaceSavedBefore() {
        assertEquals("saved with the phone's own zone", "Europe/Kiev", saved("Asia/Dubai", "UA"))
        assertEquals("saved by a newer phone", "Europe/Kiev", saved("Europe/Kyiv", "UA"))
        assertEquals("Crimea's own", "Europe/Simferopol", saved("Europe/Simferopol", "UA"))
        assertEquals("another country's place is as it was saved", "Asia/Dubai", saved("Asia/Dubai", "AE"))
        KnownZones.knows = { runCatching { ZoneId.of(it) }.isSuccess }
        assertEquals("on a phone that knows it", "Europe/Kyiv", saved("Europe/Kyiv", "UA"))
        assertEquals("the phone updated since", "Europe/Kyiv", saved("Asia/Dubai", "UA"))
    }
}
