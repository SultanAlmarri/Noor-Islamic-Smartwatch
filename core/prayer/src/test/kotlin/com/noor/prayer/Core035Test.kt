package com.noor.prayer

import com.noor.prayer.authority.Timetable
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** 0.35 bug hunt (D): the watch's and the engine's findings stay fixed. */
class Core035Test {

    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = true,
        updatedAtEpochMs = 1_793_000_000_000L, countryCode = "AE",
    )
    private val table = Timetable.parse("iacad_dubai", "2026-11-04,05:09,06:25,12:05,15:14,17:40,18:55\n2026-11-05,05:10,06:25,12:05,15:14,17:39,18:55")
    private val day = LocalDate.of(2026, 11, 5)
    private val published = intArrayOf(5 * 60 + 10, 6 * 60 + 25, 12 * 60 + 5, 15 * 60 + 14, 17 * 60 + 39, 18 * 60 + 55)

    /**
     * A chosen Hanafi Asr on a day an official table covers: Asr is the engine's Hanafi Asr for that day (with the user's
     * minutes on it), the other five stay the table's. Until 0.34 the table's Standard Asr was kept, about an hour early.
     */
    @Test fun aHanafiAsrIsTheEnginesOnATableDay() {
        val hanafi = dubai.copy(official = table, asrSchool = AsrSchool.HANAFI)
        val engine = PrayerEngine.compute(day, dubai.point, ZoneId.of("Asia/Dubai"), Profiles.DUBAI_IACAD, UserAdjustments(AsrSchool.HANAFI))
        val d = hanafi.day(day)
        assertEquals(engine.minutes[Prayer.ASR], d.minutes[Prayer.ASR])
        assertTrue(d.minutes[Prayer.ASR]!! - published[3] > 40, "${d.minutes}")
        for (p in Prayer.entries - Prayer.ASR) assertEquals(published[p.ordinal], d.minutes[p], "$p")
        // The same through the wire, as the watch receives it.
        assertEquals(d.minutes, WatchConfig.decode(hanafi.encode())!!.day(day).minutes)
        // With the user's own minutes: on the engine's Asr as on every other time.
        val plus = hanafi.copy(offsets = mapOf(Prayer.ASR to 3, Prayer.FAJR to -2)).day(day)
        assertEquals(engine.minutes[Prayer.ASR]!! + 3, plus.minutes[Prayer.ASR])
        assertEquals(published[0] - 2, plus.minutes[Prayer.FAJR])
        // Standard (chosen, or the method's own) keeps the table's Asr: the table follows that school.
        for (school in listOf(null, AsrSchool.STANDARD)) {
            val std = dubai.copy(official = table, asrSchool = school).day(day)
            assertEquals(published.toList(), Prayer.entries.map { std.minutes[it] }, "$school")
        }
        assertTrue(Timetable.asrCalculated(Profiles.DUBAI_IACAD, UserAdjustments(AsrSchool.HANAFI)))
        assertFalse(Timetable.asrCalculated(Profiles.DUBAI_IACAD, UserAdjustments(AsrSchool.STANDARD)))
        assertFalse(Timetable.asrCalculated(Profiles.DUBAI_IACAD, UserAdjustments(null)))
        // A day outside the table is the engine's, Hanafi Asr included, as before.
        val outside = LocalDate.of(2026, 12, 20)
        assertEquals(PrayerEngine.compute(outside, dubai.point, ZoneId.of("Asia/Dubai"), Profiles.DUBAI_IACAD, UserAdjustments(AsrSchool.HANAFI)).minutes,
            hanafi.day(outside).minutes)
    }

    /** The weeks the phone sends carry the user's Asr for watches from before 0.35; a watch from 0.35 finds the same. */
    @Test fun theWeeksSentCarryTheChosenAsr() {
        val hanafiAsr = PrayerEngine.compute(day, dubai.point, ZoneId.of("Asia/Dubai"), Profiles.DUBAI_IACAD, UserAdjustments(AsrSchool.HANAFI)).minutes[Prayer.ASR]!!
        val sent = table.withAsr { d -> if (d == day) hanafiAsr else null }
        assertEquals(hanafiAsr, sent.minutes(day)!![3])
        assertEquals(published[3], sent.minutes(LocalDate.of(2026, 11, 4))!![3] - 0)
        // An Asr outside Dhuhr..Maghrib is never written into a table (it would not even be read back).
        assertEquals(published[3], table.withAsr { 20 * 60 }.minutes(day)!![3])
        val back = WatchConfig.decode(dubai.copy(official = sent, asrSchool = AsrSchool.HANAFI).encode())!!
        assertEquals(hanafiAsr, back.day(day).minutes[Prayer.ASR])
        assertEquals(2, back.official!!.size)
    }

    /** A zone the watch does not know: the offset sent with it, else the watch's own zone; never UTC. */
    @Test fun anUnknownZoneIsNotUtc() {
        assertEquals("Asia/Dubai", WatchConfig.knownZone("Asia/Dubai", "+05:00"))
        assertEquals("+05:30", WatchConfig.knownZone("Asia/Nowhere_New", "+05:30"))
        assertEquals(ZoneId.systemDefault().id, WatchConfig.knownZone("Asia/Nowhere_New", null))
        assertEquals(ZoneId.systemDefault().id, WatchConfig.knownZone(null, "garbage"))
        val encoded = dubai.encode()
        assertTrue("zoneOffset=+04:00" in encoded, encoded)
        val unknown = WatchConfig.decode(encoded.replace("zone=Asia/Dubai", "zone=Asia/Nowhere_New"))!!
        assertEquals("+04:00", unknown.zoneId)
        // The same moments as with the zone's name (Dubai has no clock changes).
        assertEquals(dubai.day(day).instant(Prayer.MAGHRIB), unknown.day(day).instant(Prayer.MAGHRIB))
        // An older phone sends no offset: the watch's own zone.
        val older = WatchConfig.decode(encoded.replace("zone=Asia/Dubai", "zone=Asia/Nowhere_New").lines().filterNot { it.startsWith("zoneOffset=") }.joinToString("\n"))!!
        assertEquals(ZoneId.systemDefault().id, older.zoneId)
        // The watch's own setup likewise.
        val setup = LocalSetup.decode("v=1\nlat=25.2\nlon=55.3\nzone=Asia/Nowhere_New\nnameEn=X\n")!!
        assertEquals(ZoneId.systemDefault().id, setup.place!!.zoneId)
    }

    /**
     * The Studio face's Hijri date is the place's, as on the watch's home screen, tile and Hijri complication: the watch
     * in Dubai, London chosen, 01:00 in Dubai (21:00 the evening before in London). Until 0.34 it was the watch's date.
     */
    @Test fun theFacesHijriDateIsThePlaces() {
        val london = dubai.copy(point = GeoPoint(51.5074, -0.1278), zoneId = "Europe/London", placeEn = "London", countryCode = "GB",
            profileId = Profiles.MWL.id)
        val dxb = ZoneId.of("Asia/Dubai")
        val now = java.time.ZonedDateTime.of(2026, 11, 6, 1, 0, 0, 0, dxb).toInstant()
        val face = com.noor.prayer.face.FaceData.build(com.noor.prayer.face.FaceTemplates.DEFAULT, london, now, dxb)
        val londonDay = LocalDate.of(2026, 11, 5)
        val other = com.noor.prayer.face.FaceData.build(com.noor.prayer.face.FaceTemplates.DEFAULT, london, now.plusSeconds(4 * 3600), dxb)
        // Four hours later it is the 6th in London too, and the Hijri date moved on a day.
        assertTrue(face.hijri != other.hijri, "${face.hijri} ${other.hijri}")
        assertEquals(com.noor.prayer.face.FaceData.build(com.noor.prayer.face.FaceTemplates.DEFAULT, london,
            londonDay.atTime(12, 0).atZone(ZoneId.of("Europe/London")).toInstant(), dxb).hijri, face.hijri)
    }
}
