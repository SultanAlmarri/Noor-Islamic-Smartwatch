package com.noor.app

import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.WearSync
import com.noor.prayer.AsrSchool
import com.noor.prayer.HijriDate
import com.noor.prayer.Prayer
import com.noor.prayer.PrayerEngine
import com.noor.prayer.UserAdjustments
import com.noor.prayer.WatchConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * 0.35 bug hunt (D1): a chosen Hanafi Asr on the days an official table covers (Dubai, IACAD's published days). Until
 * 0.34 the table's Standard Asr was kept, about an hour early, on the phone and on the watch alike. Now Asr is the
 * engine's Hanafi Asr for the day, the other times stay published, the screens say Asr is calculated, and the watch
 * works out the same.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class HanafiTableDayTest {
    @Test fun aHanafiAsrOnTableDaysOnPhoneAndWatch() {
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        val published = tables.get("iacad_dubai")!!
        val date = published.last!!.minusDays(3)
        val std = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val place = PrayerProvider.place(std)!!
        val profile = PrayerProvider.profile(std, place)
        val table = published.minutes(date)!!

        val s0 = PrayerProvider.resolve(date, place, profile, std, tables)
        assertTrue(s0.official); assertFalse(s0.asrCalculated)
        assertEquals(table.toList(), Prayer.entries.map { s0.day.minutes[it] })
        val chosenStd = PrayerProvider.resolve(date, place, profile, std.copy(asrSchool = AsrSchool.STANDARD), tables)
        assertEquals(table[3], chosenStd.day.minutes[Prayer.ASR]); assertFalse(chosenStd.asrCalculated)

        val hanafi = std.copy(asrSchool = AsrSchool.HANAFI, offsets = mapOf(Prayer.ASR to 1))
        val h = PrayerProvider.resolve(date, place, profile, hanafi, tables)
        val engine = PrayerEngine.compute(date, place.point, place.zone, profile, UserAdjustments(AsrSchool.HANAFI, hanafi.highLatitudeRule, hanafi.offsets),
            isRamadan = HijriDate.of(date, hanafi.hijriAdjust).isRamadan)
        assertTrue(h.official); assertTrue(h.asrCalculated)
        assertEquals(engine.minutes[Prayer.ASR], h.day.minutes[Prayer.ASR])
        assertTrue(h.day.minutes[Prayer.ASR]!! - table[3] > 40)
        for (p in Prayer.entries - Prayer.ASR) assertEquals("$p", table[p.ordinal], h.day.minutes[p])

        // The watch: what the phone sends, read back as the watch reads it, gives the same day.
        val now = date.atTime(9, 0).atZone(place.zone).toInstant().toEpochMilli()
        val sent = WearSync.configFor(hanafi, now, tables) { date }!!
        val watch = WatchConfig.decode(sent.encode())!!
        assertEquals(h.day.minutes, watch.day(date).minutes)
        // The weeks themselves carry the Hanafi Asr (without the minute offsets), for a watch app from before 0.35.
        assertEquals(engine.minutes[Prayer.ASR]!! - 1, sent.official!!.minutes(date)!![3])
    }
}
