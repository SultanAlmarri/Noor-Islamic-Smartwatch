package com.noor.alerts

import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * (0.33 bug hunt) A year of days walked through the real scheduler and receiver on a simulated phone ([SimPhone]), at six
 * places: every prayer that is on rings exactly once, at its minute, on every day it has a time, and nothing else rings;
 * so do the user's alarms (one before Fajr every day, one after Isha on Fridays, one a whole day before Dhuhr, which
 * falls in the very minute of the day before's Dhuhr on many days). 1 January 2027 to 3 January 2028: every month's
 * end, the year's, Ramadan 1448 and both Eids, each place's daylight-saving days, Tromsø's polar night and midnight
 * Sun (days without some of the times), Singapore's near-constant day.
 *
 * Each alarm is delivered on its time, as an alarm-clock alarm is; the alarms are re-armed after each, as the app does.
 * Not a device: Android's own delivery (Doze, a phone switched off) is in [AlarmAdversityTest].
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlarmYearWalkTest {
    @After fun reset() = SimPhone.reset()

    private val places = listOf(
        SimPhone.DUBAI,
        SimPhone.config(21.4225, 39.8262, "Asia/Riyadh", Profiles.UMM_AL_QURA.id, "Makkah"),
        SimPhone.LONDON,
        SimPhone.config(69.6492, 18.9553, "Europe/Oslo", Profiles.MWL.id, "Tromsø"),
        SimPhone.config(1.3521, 103.8198, "Asia/Singapore", Profiles.SINGAPORE.id, "Singapore"),
        SimPhone.config(40.7128, -74.0060, "America/New_York", Profiles.ISNA.id, "New York"),
    )

    @Test fun everyPrayerAndAlarmRingsOnceAtItsMinuteAllYear() {
        val report = StringBuilder()
        val problems = ArrayList<String>()
        for (place in places) {
            // The five prayers and sunrise, every day; and three alarms of the user's.
            val alarms = listOf(
                PrayerAlarm(1, Prayer.FAJR, 30, after = false),
                PrayerAlarm(2, Prayer.ISHA, 10, after = true, days = 1 shl (DayOfWeek.FRIDAY.value - 1), sound = AlarmSound.RINGTONE),
                PrayerAlarm(3, Prayer.DHUHR, PrayerAlarm.MAX_MINUTES, after = false, snoozeMinutes = 0),
            )
            // (Sunrise with a sound: by default it is off, and a notification.)
            val on = AlertSettings(enabled = true).let { it.with(Prayer.SHURUQ, it.alert(Prayer.SHURUQ).copy(enabled = true, mode = AlertMode.SOUND)) }.copy(alarms = alarms)
            val zone = ZoneId.of(place.zoneId)
            val first = LocalDate.of(2027, 1, 1); val last = LocalDate.of(2028, 1, 3)
            // As the phone hands the alarms their times: the days that have all six as a table (the weeks worked out
            // once), the days without one of them (far north) worked out as they are asked for.
            val whole = generateSequence(first.minusDays(4)) { it.plusDays(1) }.takeWhile { !it.isAfter(last.plusDays(12)) }
                .mapNotNull { d -> place.day(d).minutes.let { m -> Prayer.entries.map { m[it] } }.takeIf { all -> all.none { it == null } }?.let { d to it.map { m -> m!! }.toIntArray() } }.toMap()
            val config = place.copy(official = com.noor.prayer.authority.Timetable("calc", whole), alerts = on)
            val start = first.atStartOfDay(zone).toInstant().toEpochMilli()
            val end = last.atStartOfDay(zone).toInstant().toEpochMilli()
            val phone = SimPhone(start)
            phone.app.config = config
            val t0 = System.nanoTime()
            phone.arm()
            phone.run(end)

            // What should have rung: each prayer of each day that has a time, and each alarm of each day it is on.
            val days = generateSequence(first.minusDays(3)) { it.plusDays(1) }.takeWhile { !it.isAfter(last.plusDays(3)) }.toList()
            val fresh = place.copy(alerts = on)   // (worked out apart from the phone's own copy)
            val wantPrayers = days.flatMap { d -> Prayer.entries.mapNotNull { p -> fresh.day(d).instant(p)?.toEpochMilli()?.let { p.name to it } } }.filter { it.second in (start + 1)..end }
            val wantAlarms = days.flatMap { d -> alarms.filter { it.on(d.dayOfWeek) }.mapNotNull { a -> fresh.day(d).instant(a.prayer)?.plus(a.offset)?.toEpochMilli()?.let { "alarm ${a.id}" to it } } }
                .filter { it.second in (start + 1)..end }
            val gotPrayers = phone.rang.filter { it.alarmId == 0 }.map { it.prayer!!.name to it.request.atMs }
            val gotAlarms = phone.rang.filter { it.alarmId != 0 }.map { "alarm ${it.alarmId}" to it.request.atMs }
            fun diff(what: String, want: List<Pair<String, Long>>, got: List<Pair<String, Long>>) {
                val w = want.groupingBy { it }.eachCount(); val g = got.groupingBy { it }.eachCount()
                for ((k, n) in w) if ((g[k] ?: 0) < n) problems += "${place.placeEn}: $what ${k.first} of ${Instant.ofEpochMilli(k.second).atZone(zone)} did not ring"
                for ((k, n) in g) if (n > (w[k] ?: 0)) problems += "${place.placeEn}: $what ${k.first} of ${Instant.ofEpochMilli(k.second).atZone(zone)} rang ${n - (w[k] ?: 0)} time(s) too many"
            }
            diff("prayer", wantPrayers, gotPrayers)
            diff("the user's", wantAlarms, gotAlarms)
            // Each on its own minute: sent to the player at the very time it was due.
            for (r in phone.rang) if (r.nowMs != r.request.atMs) problems += "${place.placeEn}: $r, not on its time"
            // Nothing was reported late or lost on the way, and every alarm delivered rang something.
            val late = AlertLog.all(phone.app).count { it.outcome == AlertOutcome.LATE || it.outcome == AlertOutcome.FAILED || it.outcome == AlertOutcome.NO_SETTINGS }
            if (late > 0) problems += "${place.placeEn}: $late alerts late or failed in the history"
            val missing = Prayer.entries.associateWith { p -> days.count { d -> d in first..last.minusDays(1) && fresh.day(d).instant(p) == null } }.filterValues { it > 0 }
            report.append("${place.placeEn}: ${gotPrayers.size} prayer alerts of ${wantPrayers.size}, ${gotAlarms.size} alarms of ${wantAlarms.size}, ${phone.delivered} alarms delivered; " +
                "days without a time: ${if (missing.isEmpty()) "none" else missing.toString()}; ${(System.nanoTime() - t0) / 1_000_000} ms\n")
            // (A year: some two thousand prayers, and the alarms.)
            if (wantPrayers.size < 1500) problems += "${place.placeEn}: only ${wantPrayers.size} prayers in the year"
            // (0.37: but an alarm's notice before it rings, which rings nothing: each of the user's rings had one, posted
            // exactly half an hour before it.)
            if (phone.delivered - phone.noticesDelivered != phone.rang.size) problems += "${place.placeEn}: ${phone.delivered} alarms delivered " +
                "(${phone.noticesDelivered} notices), ${phone.rang.size} rang"
            val notices = phone.notes.filter { it.channel == AlertNotifications.CHANNEL_UPCOMING }.map { it.id to it.nowMs }.sortedWith(compareBy({ it.second }, { it.first }))
            val wantNotices = phone.rang.filter { it.alarmId != 0 }.map { AlertNotifications.upcomingId(it.alarmId) to it.nowMs - 30 * 60_000L }.sortedWith(compareBy({ it.second }, { it.first }))
            if (notices != wantNotices) problems += "${place.placeEn}: ${notices.size} notices of ${wantNotices.size}; first differing: " +
                (notices zip wantNotices).firstOrNull { it.first != it.second }?.let { (g, w) -> "${Instant.ofEpochMilli(g.second)} for ${Instant.ofEpochMilli(w.second)}" }
        }
        println(report)
        java.io.File("build").mkdirs(); java.io.File("build/alarm_year_walk.txt").writeText(report.toString() + "\n" + problems.joinToString("\n"))
        assertTrue("every prayer and alarm once, at its minute (${problems.size}):\n" + problems.take(40).joinToString("\n"), problems.isEmpty())
    }
}
