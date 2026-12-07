package com.noor.prayer

import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.dua.DuaTime
import com.noor.prayer.dua.DuaTimes
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** (0.27) The times of du'a are where their definitions put them, from the engine's own prayer times. */
class DuaTimesTest {
    private val zone = ZoneId.of("Asia/Dubai")
    private val dubai = GeoPoint(25.2048, 55.2708)
    private fun day(d: LocalDate) = PrayerEngine.compute(d, dubai, zone, Profiles.DUBAI_IACAD, isRamadan = HijriDate.of(d).isRamadan)

    @Test fun theNightIsMaghribToFajrInThirdsAndHalves() {
        val d = LocalDate.of(2026, 11, 28)
        val n = DuaTimes.night(day(d), day(d.plusDays(1)))!!
        val len = Duration.between(n.maghrib, n.fajr)
        assertEquals(day(d).instant(Prayer.MAGHRIB), n.maghrib)
        assertEquals(day(d.plusDays(1)).instant(Prayer.FAJR), n.fajr)
        assertEquals(len.dividedBy(2), Duration.between(n.maghrib, n.midnight))
        assertEquals(len.dividedBy(3), Duration.between(n.lastThird, n.fajr))
        // The prayer of Dawud: sleep the first half, stand a third, sleep the last sixth.
        assertEquals(n.midnight, n.dawudStart)
        assertEquals(len.dividedBy(6), Duration.between(n.dawudEnd, n.fajr))
        val standing = Duration.between(n.dawudStart, n.dawudEnd)
        assertTrue((standing - len.dividedBy(3)).abs().seconds <= 1, "standing $standing of $len")
        // A Dubai winter night is about 12¾ hours: its last third begins a little after 1 a.m.
        val lt = n.lastThird.atZone(zone)
        assertTrue(lt.hour in 0..2, "last third at $lt")
    }

    /**
     * (0.35) The prayer of Dawud, both reckonings (docs/DUA_TIMES.md 3.4): from Maghrib the marks stay the night's half
     * and five sixths and the sleep begins after Isha; from Isha, the night from Isha to Fajr is the one divided.
     */
    @Test fun theDawudPlanCountsFromMaghribOrFromIsha() {
        val d = LocalDate.of(2026, 12, 7)
        val n = DuaTimes.night(day(d), day(d.plusDays(1)))!!
        val isha = day(d).instant(Prayer.ISHA)!!
        assertEquals(isha, n.isha)
        val m = n.dawud(com.noor.prayer.dua.DawudCount.MAGHRIB)
        assertEquals(isha, m.sleepFrom)
        assertEquals(n.midnight, m.standFrom); assertEquals(n.dawudEnd, m.standTo); assertEquals(n.fajr, m.fajr)
        val i = n.dawud(com.noor.prayer.dua.DawudCount.ISHA)
        val len = Duration.between(isha, n.fajr)
        assertEquals(com.noor.prayer.dua.DawudCount.ISHA, i.count)
        assertEquals(isha, i.sleepFrom)
        assertEquals(isha.plus(len.dividedBy(2)), i.standFrom)
        assertEquals(n.fajr.minus(len.dividedBy(6)), i.standTo)
        // Counted from Isha, the standing begins later and is shorter: Isha comes after Maghrib.
        assertTrue(i.standFrom.isAfter(m.standFrom) && i.standTo.isAfter(m.standTo))
        assertTrue(Duration.between(i.standFrom, i.standTo) < Duration.between(m.standFrom, m.standTo))
        // Without an Isha (a high-latitude summer night), both are the Maghrib reckoning, its sleep from Maghrib.
        val none = n.copy(isha = null)
        assertEquals(none.dawud(com.noor.prayer.dua.DawudCount.ISHA), none.dawud(com.noor.prayer.dua.DawudCount.MAGHRIB))
        assertEquals(n.maghrib, none.dawud(com.noor.prayer.dua.DawudCount.MAGHRIB).sleepFrom)
    }

    @Test fun lastThirdIsActiveBeforeFajrAndNotAfter() {
        val d = LocalDate.of(2026, 11, 28)
        val n = DuaTimes.night(day(d), day(d.plusDays(1)))!!
        val inside = n.lastThird.plusSeconds(60)
        val a = DuaTimes.active(inside, zone, 0, ::day)
        assertTrue(a.any { it.kind == DuaTime.LAST_THIRD && it.end == n.fajr })
        assertTrue(DuaTimes.active(n.fajr.plusSeconds(60), zone, 0, ::day).none { it.kind == DuaTime.LAST_THIRD })
    }

    @Test fun fridayFromAsrToMaghribOnlyOnFriday() {
        val fri = LocalDate.of(2026, 11, 27) // a Friday
        val asr = day(fri).instant(Prayer.ASR)!!
        val w = DuaTimes.windows(asr.minusSeconds(3600), zone, 0, ::day).first { it.kind == DuaTime.FRIDAY_AFTER_ASR }
        assertEquals(asr, w.start); assertEquals(day(fri).instant(Prayer.MAGHRIB), w.end)
        val thu = LocalDate.of(2026, 11, 26)
        assertTrue(DuaTimes.windows(day(thu).instant(Prayer.DHUHR)!!, zone, 0, ::day).none { it.kind == DuaTime.FRIDAY_AFTER_ASR && it.start.atZone(zone).toLocalDate() == thu })
    }

    @Test fun arafahAndTheLastTenNightsFollowTheHijriCalendar() {
        val arafah = IslamicCalendar.gregorian(1448, 12, 9)!!
        val w = DuaTimes.windows(day(arafah).instant(Prayer.DHUHR)!!, zone, 0, ::day)
        assertTrue(w.any { it.kind == DuaTime.ARAFAH && it.start == day(arafah).instant(Prayer.FAJR) })
        // The night of the 21st of Ramadan begins at Maghrib on the 20th.
        val r20 = IslamicCalendar.gregorian(1448, 9, 20)!!
        val night = DuaTimes.windows(day(r20).instant(Prayer.MAGHRIB)!!.plusSeconds(60), zone, 0, ::day).first { it.kind == DuaTime.LAST_TEN_NIGHT }
        assertEquals(21, night.night)
        assertEquals(day(r20).instant(Prayer.MAGHRIB), night.start)
        // Not before the last ten.
        val r10 = IslamicCalendar.gregorian(1448, 9, 10)!!
        assertTrue(DuaTimes.windows(day(r10).instant(Prayer.MAGHRIB)!!.plusSeconds(60), zone, 0, ::day).none { it.kind == DuaTime.LAST_TEN_NIGHT && it.contains(day(r10).instant(Prayer.MAGHRIB)!!.plusSeconds(60)) })
    }

    @Test fun theLastTenRunToTheMonthsLastNightAndNoFurther() {
        // 1448's Ramadan (Umm al-Qura): every night from the 21st to the month's last is one of the last ten.
        val len = HijriMonth(1448, 9).length
        for (n in 21..len) {
            val eve = IslamicCalendar.gregorian(1448, 9, n - 1)!!
            val at = day(eve).instant(Prayer.MAGHRIB)!!.plusSeconds(60)
            val w = DuaTimes.active(at, zone, 0, ::day).single { it.kind == DuaTime.LAST_TEN_NIGHT }
            assertEquals(n, w.night)
        }
        // The night after the month's last day is the night of Eid: not one of them.
        val last = IslamicCalendar.gregorian(1448, 9, len)!!
        assertTrue(DuaTimes.active(day(last).instant(Prayer.MAGHRIB)!!.plusSeconds(60), zone, 0, ::day).none { it.kind == DuaTime.LAST_TEN_NIGHT })
    }

    @Test fun nextFindsTheComingWindowOfEachKind() {
        val now = java.time.ZonedDateTime.of(2026, 11, 28, 15, 0, 0, 0, zone).toInstant() // a Saturday in Jumada al-Akhirah 1448
        val fri = DuaTimes.next(DuaTime.FRIDAY_AFTER_ASR, now, zone, 0, ::day)!!
        assertEquals(day(LocalDate.of(2026, 12, 4)).instant(Prayer.ASR), fri.start)
        val arafahDay = IslamicCalendar.gregorian(1448, 12, 9)!!
        assertEquals(day(arafahDay).instant(Prayer.FAJR), DuaTimes.next(DuaTime.ARAFAH, now, zone, 0, ::day)!!.start)
        assertEquals(day(IslamicCalendar.gregorian(1448, 9, 1)!!).instant(Prayer.FAJR), DuaTimes.next(DuaTime.FASTING, now, zone, 0, ::day)!!.start)
        val ten = DuaTimes.next(DuaTime.LAST_TEN_NIGHT, now, zone, 0, ::day)!!
        assertEquals(21, ten.night)
        assertEquals(day(IslamicCalendar.gregorian(1448, 9, 20)!!).instant(Prayer.MAGHRIB), ten.start)
        val third = DuaTimes.next(DuaTime.LAST_THIRD, now, zone, 0, ::day)!!
        assertEquals(DuaTimes.night(day(LocalDate.of(2026, 11, 28)), day(LocalDate.of(2026, 11, 29)))!!.lastThird, third.start)
        // Under way: the window itself. After Arafah has passed: next year's.
        val inside = day(LocalDate.of(2026, 12, 4)).instant(Prayer.ASR)!!.plusSeconds(600)
        assertTrue(DuaTimes.next(DuaTime.FRIDAY_AFTER_ASR, inside, zone, 0, ::day)!!.contains(inside))
        val after = day(arafahDay).instant(Prayer.MAGHRIB)!!.plusSeconds(60)
        assertEquals(day(IslamicCalendar.gregorian(1449, 12, 9)!!).instant(Prayer.FAJR), DuaTimes.next(DuaTime.ARAFAH, after, zone, 0, ::day)!!.start)
        // The user's Hijri adjustment moves the day with it.
        val adjusted = IslamicCalendar.gregorian(1448, 12, 9, 1)!!
        assertEquals(day(adjusted).instant(Prayer.FAJR), DuaTimes.next(DuaTime.ARAFAH, now, zone, 1, ::day)!!.start)
    }

    @Test fun tonightIsTheNightUnderWayOrTheComingOne() {
        val d = LocalDate.of(2026, 11, 28)
        val evening = DuaTimes.night(day(d), day(d.plusDays(1)))!!
        val before = DuaTimes.night(day(d.minusDays(1)), day(d))!!
        // In the small hours: last night is still under way.
        assertEquals(before, DuaTimes.tonight(before.lastThird.plusSeconds(60), zone, ::day))
        // After Fajr, all day and through the evening: the coming night.
        assertEquals(evening, DuaTimes.tonight(before.fajr.plusSeconds(60), zone, ::day))
        assertEquals(evening, DuaTimes.tonight(evening.midnight, zone, ::day))
    }
}
