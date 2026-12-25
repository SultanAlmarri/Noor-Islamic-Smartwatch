package com.noor.prayer

import com.noor.prayer.geo.KnownZones
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.TimeZone
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * (25 December 2026) A watch whose zone data has no "Europe/Kyiv" yet (Android 13's, Wear OS 4). With a phone: the
 * phone's offset of that moment stood in for the zone, an hour out from the next clock change on. Set up on its own:
 * Kyiv was shown on the watch's own clock.
 */
class OldWatchZoneTest {
    private val before = TimeZone.getDefault()
    init { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai")); KnownZones.knows = { it != "Europe/Kyiv" && runCatching { ZoneId.of(it) }.isSuccess } }
    @AfterTest fun back() { TimeZone.setDefault(before); KnownZones.knows = { runCatching { ZoneId.of(it) }.isSuccess } }

    private val kyiv = WatchConfig(
        point = GeoPoint(50.4501, 30.5234), zoneId = "Europe/Kyiv", placeEn = "Kyiv", placeAr = null, fromGps = false, profileId = Profiles.MWL.id,
        asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = true,
        updatedAtEpochMs = LocalDate.of(2027, 1, 15).atStartOfDay(ZoneId.of("Europe/Kyiv")).toInstant().toEpochMilli(),
    )
    private fun wall(c: WatchConfig, d: LocalDate, p: Prayer): LocalTime = c.day(d).instant(p)!!.atZone(c.zone).toLocalTime()

    @Test fun thePhonesKyiv() {
        val onWatch = WatchConfig.decode(kyiv.encode())!!
        for (d in listOf(LocalDate.of(2027, 1, 15), LocalDate.of(2027, 7, 15))) for (p in Prayer.entries) {
            assertEquals(wall(kyiv, d, p), wall(onWatch, d, p), "$d $p")
            assertEquals(kyiv.day(d).instant(p), onWatch.day(d).instant(p), "$d $p")
        }
    }

    @Test fun kyivChosenOnTheWatch() {
        val setup = LocalSetup.decode("v=1\nlat=50.4501\nlon=30.5234\nzone=Europe/Kyiv\nnameEn=Kyiv\ncc=UA\n")!!
        assertEquals("Europe/Kiev", setup.place!!.zoneId)
    }

    /** Chosen a moment ago, before it is read back from the watch's file. */
    @Test fun atOnce() {
        val place = SetupPlace(GeoPoint(50.4501, 30.5234), "Europe/Kyiv", "Kyiv", null, "UA", null, fromGps = false)
        val c = LocalSetup(place = place).toConfig(0L, ZoneId.of("Asia/Dubai"), true) { null }!!
        assertEquals("Europe/Kiev", c.zoneId)
    }

    @Test fun aZoneWithoutAStandInIsAsBefore() {
        assertEquals("+05:30", WatchConfig.knownZone("Asia/Nowhere_New", "+05:30"))
        assertEquals("Asia/Dubai", WatchConfig.knownZone("Asia/Nowhere_New"))
    }
}
