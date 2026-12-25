package com.noor.prayer

import com.noor.prayer.geo.KnownZones
import java.time.Instant
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/**
 * (25 December 2026) A watch whose zone data is older than a zone's name (Wear OS 4 came without "Europe/Kyiv" and "America/
 * Ciudad_Juarez", all until now without "America/Coyhaique"). Sent by a phone, the zone was the offset of that moment, an hour
 * out from its next clock change on; chosen on the watch itself, the place was shown on the watch's own clock.
 */
class OldWatchZoneTest {
    /** [place]'s zone [zone] is [here] on the older watch. */
    private class Place(val zone: String, val here: String, val name: String, val cc: String, val point: GeoPoint)
    private val places = listOf(
        Place("Europe/Kyiv", "Europe/Kiev", "Kyiv", "UA", GeoPoint(50.4501, 30.5234)),
        Place("America/Ciudad_Juarez", "America/Denver", "Ciudad Juarez", "MX", GeoPoint(31.7202, -106.4608)),
        Place("America/Coyhaique", "America/Punta_Arenas", "Coyhaique", "CL", GeoPoint(-45.5752, -72.0662)),
        Place("Asia/Qostanay", "Asia/Oral", "Qostanay", "KZ", GeoPoint(53.2144, 63.6246)),
        Place("Pacific/Kanton", "Pacific/Enderbury", "Kanton", "KI", GeoPoint(-2.8108, -171.6756)),
    )
    private val before = TimeZone.getDefault()
    private val known: (String) -> Boolean = { runCatching { ZoneId.of(it) }.isSuccess }
    init { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai")); KnownZones.knows = { id -> places.none { it.zone == id } && known(id) } }
    @AfterTest fun back() { TimeZone.setDefault(before); KnownZones.knows = known }

    private fun atThePlace(p: Place, updated: Instant) = WatchConfig(
        point = p.point, zoneId = p.zone, placeEn = p.name, placeAr = null, fromGps = false, profileId = Profiles.MWL.id, asrSchool = null,
        highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = true,
        updatedAtEpochMs = updated.toEpochMilli(), countryCode = p.cc,
    )

    /** Every prayer of every day from 1 March 2027 to 29 February 2028, both changes of the clocks among them: the same moment, shown as the same hour. */
    private fun assertTheSame(what: String, truth: WatchConfig, watch: WatchConfig) {
        var d = LocalDate.of(2027, 3, 1)
        while (d < LocalDate.of(2028, 3, 1)) {
            for (p in Prayer.entries) {
                assertEquals(truth.day(d).instant(p), watch.day(d).instant(p), "$what, $d $p")
                assertEquals(truth.day(d).instant(p)?.atZone(truth.zone)?.toLocalTime(), watch.day(d).instant(p)?.atZone(watch.zone)?.toLocalTime(), "$what, $d $p, as shown")
            }
            d = d.plusDays(1)
        }
        val noon = Instant.parse("2027-03-14T12:00:00Z")
        assertEquals(truth.events(noon, 3), watch.events(noon, 3), what)
        assertEquals(truth.state(noon).next.at, watch.state(noon).next.at, what)
    }

    @Test fun sentByThePhone() {
        for (p in places) for (sent in listOf("2027-01-15T10:00:00Z", "2027-03-28T00:30:00Z", "2027-03-28T01:30:00Z", "2027-07-15T10:00:00Z")) {
            val truth = atThePlace(p, Instant.parse(sent))
            val watch = WatchConfig.decode(truth.encode())!!
            assertEquals(p.here, watch.zoneId, "${p.name}, sent $sent")
            assertTheSame("${p.name}, sent $sent", truth, watch)
            // (As the alarms keep it, in a file of their own.)
            assertEquals(watch.zoneId, WatchConfig.decode(watch.encode())!!.zoneId)
        }
    }

    @Test fun chosenOnTheWatch() {
        val now = Instant.parse("2027-01-15T10:00:00Z")
        for (p in places) {
            val setup = LocalSetup(place = SetupPlace(p.point, p.zone, p.name, null, p.cc, null, fromGps = false), use24h = true)
            // Chosen a moment ago; and read back from the watch's file.
            for (s in listOf(setup, LocalSetup.decode(setup.encode())!!, LocalSetup.decode(LocalSetup.decode(setup.encode())!!.encode())!!)) {
                val watch = s.toConfig(now.toEpochMilli(), ZoneId.systemDefault(), true) { null }!!
                assertEquals(p.here, watch.zoneId, p.name)
                assertTheSame(p.name, watch.copy(zoneId = p.zone), watch)
                assertEquals(p.here, WatchConfig.decode(watch.encode())!!.zoneId, p.name)
            }
        }
    }

    /** Any other choice made on the watch since had written the watch's own zone beside Kyiv. */
    @Test fun chosenOnTheWatchBefore() {
        fun zone(saved: String, cc: String) = LocalSetup.decode("v=1\nlat=50.4501\nlon=30.5234\nzone=$saved\nnameEn=X\ncc=$cc\ngps=false\n")!!
            .toConfig(0L, ZoneId.systemDefault(), true) { null }!!.zoneId
        assertEquals("Europe/Kiev", zone("Asia/Dubai", "UA"))
        assertEquals("Europe/Simferopol", zone("Europe/Simferopol", "UA"))
        assertEquals("Asia/Dubai", zone("Asia/Dubai", "AE"))
        KnownZones.knows = known
        assertEquals("Europe/Kyiv", zone("Europe/Kiev", "UA"), "the watch updated since")
    }

    /** A place the watch found itself has the watch's own zone; none stands in for one it does not know (WatchState.placeLeft compares the two). */
    @Test fun foundByTheWatchItself() {
        for (p in places) {
            val s = LocalSetup.decode("v=1\nlat=${p.point.latitude}\nlon=${p.point.longitude}\nzone=${p.zone}\nnameEn=${p.name}\ncc=${p.cc}\ngps=true\n")!!
            assertEquals("Asia/Dubai", s.place!!.zoneId, p.name)
            assertEquals("Asia/Dubai", s.toConfig(0L, ZoneId.systemDefault(), true) { null }!!.zoneId, p.name)
        }
        assertEquals("Europe/Kiev", LocalSetup.decode("v=1\nlat=50.4501\nlon=30.5234\nzone=Europe/Kiev\nnameEn=Kyiv\ncc=UA\ngps=true\n")!!.place!!.zoneId)
    }

    /** Should Ukraine give up summer time, a phone that knows it says so with its offset: right, where an older watch's Kiev is an hour out. */
    @Test fun aLawNewerThanTheWatch() {
        val july = atThePlace(places[0], Instant.parse("2027-07-15T10:00:00Z")).encode()
        assertTrue("zoneOffset=+03:00" in july)
        assertEquals("+02:00", WatchConfig.decode(july.replace("zoneOffset=+03:00", "zoneOffset=+02:00"))!!.zoneId)
        assertEquals("Europe/Kiev", WatchConfig.decode(july.lines().filterNot { it.startsWith("zoneOffset=") }.joinToString("\n"))!!.zoneId, "from a phone older than the offset")
    }

    @Test fun aNewNameIsNoOtherZone() {
        assertTrue(KnownZones.same("Europe/Kyiv", "Europe/Kiev")); assertTrue(KnownZones.same("Europe/Kiev", "Europe/Kyiv"))
        assertTrue(KnownZones.same("Pacific/Kanton", "Pacific/Enderbury")); assertTrue(KnownZones.same("Asia/Dubai", "Asia/Dubai"))
        assertFalse(KnownZones.same("America/Denver", "America/Ciudad_Juarez"), "another city, 850 km away")
        assertFalse(KnownZones.same("Asia/Dubai", "Asia/Muscat"))
    }

    @Test fun whatTheWatchKnowsIsAsItWas() {
        KnownZones.knows = known
        for (p in places) assertEquals(p.zone, WatchConfig.decode(atThePlace(p, Instant.parse("2027-01-15T10:00:00Z")).encode())!!.zoneId)
        assertEquals("+05:30", WatchConfig.knownZone("Asia/Nowhere_New", "+05:30"))
        assertEquals("Asia/Dubai", WatchConfig.knownZone("Asia/Nowhere_New"))
        assertEquals(LocalTime.of(4, 0), Instant.EPOCH.atZone(ZoneId.of(WatchConfig.knownZone(null))).toLocalTime())
    }
}
