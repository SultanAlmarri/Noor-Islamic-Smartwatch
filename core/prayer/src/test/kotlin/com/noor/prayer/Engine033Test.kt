package com.noor.prayer

import com.noor.prayer.astro.SunPath
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

/** 0.33: the engine's cache gives exactly what the engine works out, and the bugs the 0.33 bug hunt found stay fixed. */
class Engine033Test {

    private val places = listOf(
        GeoPoint(25.2048, 55.2708, 5.0) to "Asia/Dubai", GeoPoint(21.4225, 39.8262) to "Asia/Riyadh",
        GeoPoint(51.5074, -0.1278) to "Europe/London", GeoPoint(-33.87, 151.21) to "Australia/Sydney",
        GeoPoint(27.7, 85.3) to "Asia/Kathmandu", GeoPoint(1.87, -157.4) to "Pacific/Kiritimati",
        GeoPoint(-21.1, -175.2) to "Pacific/Tongatapu", GeoPoint(-9.0, -139.5) to "Pacific/Marquesas",
        GeoPoint(64.1, -21.9) to "Atlantic/Reykjavik", GeoPoint(69.65, 18.96) to "Europe/Oslo",
        GeoPoint(40.71, -74.0) to "America/New_York", GeoPoint(-77.8, 166.7) to "Antarctica/McMurdo",
    )

    /** Every day the cache hands out equals the day worked out afresh, for every method, rule, place and season. */
    @Test fun cachedDaysAreTheDaysTheEngineWorksOut() {
        var compared = 0
        for ((point, zid) in places) for (profile in Profiles.ALL) for (rule in HighLatitudeRule.entries) for (k in 0 until 6) {
            val date = LocalDate.of(2026, 1, 3).plusDays(k * 61L + profile.id.length)
            val zone = ZoneId.of(zid)
            val user = UserAdjustments(highLatitudeRule = rule, minuteOffsets = if (k % 2 == 0) emptyMap() else mapOf(Prayer.ASR to 2))
            val ramadan = k == 3
            val fresh = PrayerEngine.computeUncached(date, point, zone, profile, user, ramadan)
            val first = PrayerEngine.compute(date, point, zone, profile, user, ramadan)
            val again = PrayerEngine.compute(date, point, zone, profile, user, ramadan)
            assertEquals(fresh, first, "$zid ${profile.id} $rule $date")
            assertEquals(fresh.seconds.mapValues { it.value.toRawBits() }, first.seconds.mapValues { it.value.toRawBits() })
            assertEquals(fresh, again)
            compared++
        }
        // A key that differs in anything gives that thing's day, not a neighbour's.
        val d = LocalDate.of(2026, 3, 1); val dxb = GeoPoint(25.2048, 55.2708); val z = ZoneId.of("Asia/Dubai")
        val a = PrayerEngine.compute(d, dxb, z, Profiles.UMM_AL_QURA, isRamadan = false)
        val b = PrayerEngine.compute(d, dxb, z, Profiles.UMM_AL_QURA, isRamadan = true)
        assertEquals(30, b.minutes[Prayer.ISHA]!! - a.minutes[Prayer.ISHA]!!)
        val c = PrayerEngine.compute(d, dxb, z, Profiles.UMM_AL_QURA, UserAdjustments(asrSchool = AsrSchool.HANAFI))
        assertTrue(c.minutes[Prayer.ASR]!! > a.minutes[Prayer.ASR]!!)
        assertTrue(compared > 7000)
    }

    /** Many threads at once (the widgets, the notification, the alert planner) get the same days as one thread alone. */
    @Test fun theCacheIsSafeAcrossThreads() {
        val pool = Executors.newFixedThreadPool(8)
        val jobs = (0 until 400).map { i ->
            pool.submit<Pair<PrayerDay, PrayerDay>> {
                val (point, zid) = places[i % places.size]
                val date = LocalDate.of(2027, 1, 1).plusDays((i * 7 % 90).toLong())
                val p = Profiles.ALL[i % Profiles.ALL.size]
                PrayerEngine.compute(date, point, ZoneId.of(zid), p) to PrayerEngine.computeUncached(date, point, ZoneId.of(zid), p, UserAdjustments(), false)
            }
        }
        jobs.forEach { val (cached, fresh) = it.get(); assertEquals(fresh, cached) }
        pool.shutdown(); pool.awaitTermination(10, TimeUnit.SECONDS)
    }

    @Test fun cachedSunPathsAreTheSunPathsMadeAfresh() {
        for ((point, zid) in places) for (k in 0 until 4) {
            val date = LocalDate.of(2026, 3, 29).plusDays(k * 97L)   // (29 March: Europe's clocks go forward)
            val zone = ZoneId.of(zid)
            val fresh = SunPath.make(date, point, zone, 6)
            val cached = SunPath.of(date, point, zone)
            assertSame(cached, SunPath.of(date, point, zone))
            assertEquals(fresh.start, cached.start); assertEquals(fresh.end, cached.end)
            assertEquals(fresh.samples.map { it.first.toRawBits() to it.second.toRawBits() }, cached.samples.map { it.first.toRawBits() to it.second.toRawBits() })
            assertEquals(fresh.track.elevations.toList(), cached.track.elevations.toList())
            assertEquals(fresh.track.azimuths.toList(), cached.track.azimuths.toList())
        }
    }

    /**
     * Asr never comes before Dhuhr. Until 0.32, in Tromsø on 19 January 2026 with Dubai's method (Dhuhr +2 minutes, Asr
     * +0) Asr was 11:57 and Dhuhr 11:58: with the Sun a degree above the horizon at noon, one more shadow length comes
     * within a minute of noon.
     */
    @Test fun asrIsNeverBeforeDhuhr() {
        val tromso = GeoPoint(69.65, 18.96); val oslo = ZoneId.of("Europe/Oslo")
        val day = PrayerEngine.compute(LocalDate.of(2026, 1, 19), GeoPoint(69.6, 18.9), oslo, Profiles.DUBAI_IACAD)
        assertEquals(11 * 60 + 58, day.minutes[Prayer.DHUHR])
        assertEquals(11 * 60 + 58, day.minutes[Prayer.ASR], "${day.minutes}")
        val arctic = listOf(tromso to oslo, GeoPoint(71.29, -156.79) to ZoneId.of("America/Anchorage"),
            GeoPoint(-77.85, 166.67) to ZoneId.of("Antarctica/McMurdo"), GeoPoint(67.85, 20.23) to ZoneId.of("Europe/Stockholm"))
        for ((p, z) in arctic) for (profile in Profiles.ALL) for (k in 0 until 365 step 2) {
            val d = PrayerEngine.compute(LocalDate.of(2026, 1, 1).plusDays(k.toLong()), p, z, profile)
            val asr = d.minutes[Prayer.ASR] ?: continue
            val dhuhr = d.minutes[Prayer.DHUHR]!!
            assertTrue(asr >= dhuhr, "${profile.id} ${d.date} at $p: Asr $asr before Dhuhr $dhuhr")
        }
        // (Where the Sun is high, nothing changes: Dubai's own Asr comes hours after Dhuhr.)
        val dxb = PrayerEngine.compute(LocalDate.of(2026, 1, 19), GeoPoint(25.2048, 55.2708), ZoneId.of("Asia/Dubai"), Profiles.DUBAI_IACAD)
        assertTrue(dxb.minutes[Prayer.ASR]!! - dxb.minutes[Prayer.DHUHR]!! > 150)
    }

    /**
     * With a Maghrib by angle (Tehran 4.5°, Jafari 4°) and a high-latitude rule: Maghrib is given where the Sun never goes
     * that far down (until 0.32 it was missing while Fajr and Isha were given), and Isha never comes before Maghrib (until
     * 0.32 the rule's bound could put it there).
     */
    @Test fun maghribByAngleAtHighLatitudes() {
        val trondheim = GeoPoint(63.43, 10.39); val oslo = ZoneId.of("Europe/Oslo")
        val june = PrayerEngine.compute(LocalDate.of(2027, 6, 18), trondheim, oslo, Profiles.TEHRAN)
        // (0.32: no Maghrib, with sunset at 23:37 and Isha at 00:25. Now 23:52: sunset and 4.5/60 of the night, as
        // praytimes.org's code for the method has it.)
        assertEquals(23 * 60 + 52, june.minutes[Prayer.MAGHRIB], "Maghrib in Trondheim in June")
        assertTrue(june.minutes[Prayer.MAGHRIB]!! > june.minutes[Prayer.ASR]!!)
        val north = listOf(trondheim to oslo, GeoPoint(60.17, 24.94) to ZoneId.of("Europe/Helsinki"), GeoPoint(64.15, -21.94) to ZoneId.of("Atlantic/Reykjavik"),
            GeoPoint(69.65, 18.96) to oslo, GeoPoint(-77.85, 166.67) to ZoneId.of("Antarctica/McMurdo"), GeoPoint(57.0, -2.1) to ZoneId.of("Europe/London"))
        for ((p, z) in north) for (profile in listOf(Profiles.TEHRAN, Profiles.JAFARI)) for (rule in HighLatitudeRule.entries) for (k in 0 until 365 step 3) {
            val d = PrayerEngine.compute(LocalDate.of(2027, 1, 1).plusDays(k.toLong()), p, z, profile, UserAdjustments(highLatitudeRule = rule))
            val m = d.minutes
            val maghrib = m[Prayer.MAGHRIB] ?: continue
            val isha = m[Prayer.ISHA] ?: continue
            assertTrue(isha >= maghrib, "${profile.id} $rule ${d.date} at $p: Isha $isha before Maghrib $maghrib")
        }
    }

    /** Where the 0.33 fixes cannot apply, the times are those of 0.32 (locked from 0.32's engine). */
    @Test fun ordinaryLatitudesAreUnchanged() {
        val tehran = PrayerEngine.compute(LocalDate.of(2026, 6, 21), GeoPoint(35.6892, 51.389), ZoneId.of("Asia/Tehran"), Profiles.TEHRAN)
        val london = PrayerEngine.compute(LocalDate.of(2026, 6, 21), GeoPoint(51.5074, -0.1278), ZoneId.of("Europe/London"), Profiles.JAFARI)
        assertEquals(TEHRAN_0_32, Prayer.entries.map { tehran.minutes[it] })
        assertEquals(LONDON_JAFARI_0_32, Prayer.entries.map { london.minutes[it] })
    }

    /** A damaged offset in the watch's settings no longer shifts every later prayer's offset onto its neighbour. */
    @Test fun watchOffsetsKeepTheirPlaces() {
        val text = "lat=25.2\nlon=55.27\nzone=Asia/Dubai\nprofile=dubai_iacad\noffsets=1,x,3,0,0,-2\n"
        val c = WatchConfig.decode(text)!!
        assertEquals(mapOf(Prayer.FAJR to 1, Prayer.DHUHR to 3, Prayer.ISHA to -2), c.offsets)
        // Odd offsets from UTC (+5:45, +13, -9:30) and the date line: the day's six events fall on its own date.
        for ((p, z) in listOf(GeoPoint(27.7, 85.3) to "Asia/Kathmandu", GeoPoint(-21.1, -175.2) to "Pacific/Tongatapu",
            GeoPoint(-9.0, -139.5) to "Pacific/Marquesas", GeoPoint(1.87, -157.4) to "Pacific/Kiritimati", GeoPoint(-14.3, -170.7) to "Pacific/Pago_Pago")) {
            val zone = ZoneId.of(z)
            val d = PrayerEngine.compute(LocalDate.of(2026, 12, 31), p, zone, Profiles.MWL)
            for (e in Prayer.entries) assertEquals(d.date, d.instant(e)!!.atZone(zone).toLocalDate(), "$z $e")
        }
        assertEquals(ZoneOffset.ofHoursMinutes(5, 45), ZoneId.of("Asia/Kathmandu").rules.getOffset(java.time.Instant.EPOCH.plusSeconds(1_800_000_000)))
    }

    private companion object {
        val TEHRAN_0_32: List<Int?> = listOf(182, 289, 726, 955, 1185, 1244)
        val LONDON_JAFARI_0_32: List<Int?> = listOf(165, 283, 782, 1045, 1310, 1385)
    }
}
