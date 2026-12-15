package com.noor.app

import android.content.res.Configuration
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.adhan.ringsAgain
import com.noor.app.util.Formatter
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZonedDateTime
import java.util.Locale

/**
 * (0.37, review of the alarm's notice) A skipped alarm's card says when it rings again as an alarm clock says it:
 * "today" or "tomorrow" by name, the weekday only two days or more ahead. On the emulator a daily alarm skipped on
 * Monday 14 December said "Rings again Tuesday 5:17 AM" (in Arabic): right day, wrong word. And the ring it names is the
 * next one after the skipped one: a skip takes away one ring, never more.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AlarmRingsAgainTest {
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = null, fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
    )

    private fun res(lang: String) = RuntimeEnvironment.getApplication()
        .createConfigurationContext(Configuration().apply { setLocale(Locale.forLanguageTag(lang)) }).resources

    private val en = Formatter(false, Numerals.WESTERN, TimeFormat.H12)
    private val ar = Formatter(true, Numerals.ARABIC_INDIC, TimeFormat.H12)

    private fun said(next: java.time.Instant, now: java.time.Instant, lang: String, f: Formatter): String {
        val r = res(lang)
        return ringsAgain(next, now, dubai.zone, f) { id, arg -> r.getString(id, arg) }
    }

    /** At 4:46 on Monday 14 December 2026, as on the emulator. */
    private val monday = ZonedDateTime.of(2026, 12, 14, 4, 46, 0, 0, dubai.zone).toInstant()

    @Test fun aDailyAlarmSkippedTodayRingsAgainTomorrowAndSaysTomorrow() {
        assertEquals(DayOfWeek.MONDAY, monday.atZone(dubai.zone).dayOfWeek)
        val daily = PrayerAlarm(2, Prayer.FAJR, 17, after = false, label = "Wake up")
        val today = LocalDate.of(2026, 12, 14)
        val settings = AlertSettings().withAlarm(daily).withSkip(2, today, today)
        val c = dubai.copy(alerts = settings)
        val skipped = settings.alarms.single()
        assertTrue(skipped.skips(today))
        val next = AlarmPlanner.nextOfEach(c, settings.alarms, monday).getValue(2)
        // The next ring is tomorrow's (Tuesday 15 December), not one later: only today's was taken away.
        assertEquals(LocalDate.of(2026, 12, 15), next.date)
        assertEquals(LocalDate.of(2026, 12, 15), next.at.atZone(dubai.zone).toLocalDate())
        val en = said(next.at, monday, "en", en)
        val ar = said(next.at, monday, "ar", ar)
        assertTrue(en, en.startsWith("Rings again tomorrow "))
        assertTrue(ar, ar.startsWith("يرنّ مجددًا غدًا "))
        assertFalse(en, en.contains("Tue"))
        assertFalse(ar, ar.contains("الثلاثاء"))
        // The time, as the card writes it everywhere else (Arabic: its own digits and "ص").
        assertTrue(en, en.endsWith(this.en.timeAt(next.at, dubai.zone).replace(' ', ' ')))
        assertTrue(ar, ar.endsWith(this.ar.timeAt(next.at, dubai.zone).replace(' ', ' ')))
        assertTrue(ar, ar.any { it in '٠'..'٩' } && ar.endsWith("ص"))
        assertFalse("no Latin letters in Arabic: $ar", ar.any { it in 'A'..'Z' || it in 'a'..'z' })
    }

    @Test fun twoDaysOrMoreAheadTheWeekdayTodayByName() {
        // A one-day-a-week alarm (Mondays) skipped today rings again in a week: then the weekday.
        val mondays = PrayerAlarm(3, Prayer.FAJR, 17, after = false, days = 1 shl (DayOfWeek.MONDAY.value - 1))
        val today = LocalDate.of(2026, 12, 14)
        val settings = AlertSettings().withAlarm(mondays).withSkip(3, today, today)
        val next = AlarmPlanner.nextOfEach(dubai.copy(alerts = settings), settings.alarms, monday).getValue(3)
        assertEquals(LocalDate.of(2026, 12, 21), next.date)
        val week = said(next.at, monday, "en", en)
        assertTrue(week, week.startsWith("Rings again Mon"))
        assertTrue(said(next.at, monday, "ar", ar), said(next.at, monday, "ar", ar).startsWith("يرنّ مجددًا الاثنين"))
        // Two days ahead: the weekday too (Wednesday).
        val wed = ZonedDateTime.of(2026, 12, 16, 5, 17, 0, 0, dubai.zone).toInstant()
        assertTrue(said(wed, monday, "en", en).startsWith("Rings again Wed"))
        // Later the same day: "today" (an alarm after a prayer, skipped the day before, rings again tonight).
        val tonight = ZonedDateTime.of(2026, 12, 14, 19, 30, 0, 0, dubai.zone).toInstant()
        assertTrue(said(tonight, monday, "en", en).startsWith("Rings again today "))
        assertTrue(said(tonight, monday, "ar", ar).startsWith("يرنّ مجددًا اليوم "))
        // Just after midnight the day after: still "tomorrow" by the calendar, not "today" by 24 hours.
        val lateNight = ZonedDateTime.of(2026, 12, 14, 23, 50, 0, 0, dubai.zone).toInstant()
        val earlyNext = ZonedDateTime.of(2026, 12, 15, 0, 10, 0, 0, dubai.zone).toInstant()
        assertTrue(said(earlyNext, lateNight, "en", en).startsWith("Rings again tomorrow "))
    }

    /** Every language has the two new lines, each with the time in it. */
    @Test fun everyLanguageSaysTodayAndTomorrow() {
        for (lang in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            val r = res(lang)
            val today = r.getString(R.string.alarm_rings_again_today, "<t>")
            val tomorrow = r.getString(R.string.alarm_rings_again_tomorrow, "<t>")
            assertTrue("$lang: $today", today.contains("<t>"))
            assertTrue("$lang: $tomorrow", tomorrow.contains("<t>"))
            assertTrue("$lang: today and tomorrow differ", today != tomorrow)
            if (lang != "en") assertTrue("$lang is translated", tomorrow != res("en").getString(R.string.alarm_rings_again_tomorrow, "<t>"))
        }
    }
}
