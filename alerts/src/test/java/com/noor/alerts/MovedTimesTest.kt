package com.noor.alerts

import android.content.Intent
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * (25 December 2026) The times move while a ring is near: Minhad opened in the last minute before Maghrib brings a new
 * position, and Maghrib is a minute earlier or later than it was armed for. A prayer, an alarm or a reminder that had not
 * come yet and whose new time has just passed comes at once (it was planned for the next day, and that day's was
 * silent); one that has come does not come again (an alarm "10 minutes before Fajr" rang a second time when Fajr moved a
 * minute later). What the person changes themselves still counts as a new alarm.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class MovedTimesTest {
    @After fun reset() = SimPhone.reset()

    private val day0: LocalDate = LocalDate.of(2027, 3, 1)
    private val dates = (-5L..30L).map { day0.plusDays(it) }
    // Fajr 05:30, sunrise 06:40, Dhuhr 12:10, Asr 15:30, Maghrib 18:20, Isha 19:40.
    private val times = intArrayOf(330, 400, 730, 930, 1100, 1180)
    private val on = AlertSettings(enabled = true)
    private val tenBefore = PrayerAlarm(1, Prayer.FAJR, 10, after = false, snoozeMinutes = 10)
    private fun dubai(alerts: AlertSettings, minutes: IntArray = times): WatchConfig = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { minutes }, alerts = alerts)
    private fun moved(p: Prayer, by: Int, from: IntArray = times) = from.copyOf().also { it[p.ordinal] += by }
    private fun at(day: Int, h: Int, m: Int, s: Int = 0) = SimPhone.at(day0.plusDays(day.toLong()), h, m, "Asia/Dubai") + s * 1000L
    private fun hms(ms: Long) = Instant.ofEpochMilli(ms).atZone(java.time.ZoneId.of("Asia/Dubai")).let { "${java.time.temporal.ChronoUnit.DAYS.between(day0, it.toLocalDate())}/${it.toLocalTime()}" }
    private val wrong = ArrayList<String>()
    private fun same(what: String, expected: List<Long>, got: List<Long>) { if (expected != got) wrong += "$what: ${got.map(::hms)}, not ${expected.map(::hms)}" }
    private fun none() = assertEquals("", wrong.joinToString("\n"))

    /** A phone at [from] with [config], armed; the clock then runs to [change], where the config becomes [then] and all is armed again, as the app does; then to [until]. */
    private fun phone(from: Long, config: WatchConfig, change: Long, then: WatchConfig, until: Long): SimPhone {
        val phone = SimPhone(from)
        phone.app.config = config; phone.arm(); phone.run(change)
        phone.app.config = then; phone.arm(); phone.run(until)
        return phone
    }

    @Test fun aPrayerThatHasNotRungYetRingsAtOnceWhenItsNewTimeHasJustPassed() {
        for (m in listOf(1, 2, 10)) {
            val p = phone(at(0, 17, 0), dubai(on), at(0, 18, 19, 30), dubai(on, moved(Prayer.MAGHRIB, -m)), at(0, 19, 0))
            same("Maghrib $m min earlier, 30 s before it rings", listOf(at(0, 18, 19, 30)), p.adhans.map { it.nowMs })
            same("(its time as told)", listOf(at(0, 18, 20) - m * 60_000L), p.adhans.map { it.request.atMs })
            p.run(at(1, 18, 30))
            same("(and the next day's)", listOf(at(1, 18, 20) - m * 60_000L), p.adhans.filter { it.prayer == Prayer.MAGHRIB && it.nowMs > at(1, 0, 0) }.map { it.nowMs })
        }
        // More than ten minutes ago: too late for an Adhan, as ever.
        val far = phone(at(0, 17, 0), dubai(on), at(0, 18, 19, 30), dubai(on, moved(Prayer.MAGHRIB, -11)), at(0, 19, 0))
        same("Maghrib 11 min earlier", emptyList(), far.adhans.map { it.nowMs })
        // Isha after midnight, 00:05 on the next day: still that day's Isha.
        val late = moved(Prayer.ISHA, 1445 - 1180)
        for (m in listOf(1, 2, 10)) {
            val p = phone(at(0, 23, 0), dubai(on, late), at(1, 0, 4, 30), dubai(on, moved(Prayer.ISHA, -m, late)), at(1, 1, 0))
            same("Isha after midnight, $m min earlier", listOf(at(1, 0, 4, 30)), p.adhans.map { it.nowMs })
        }
        none()
    }

    /** More than ten minutes past by its new time: silent, and the history says why, once. */
    @Test fun whatIsTooLateToRingIsInTheHistory() {
        val c = on.copy(alarms = listOf(tenBefore))
        fun told(p: SimPhone) = AlertLog.all(p.app).filter { it.outcome.name == "TIME_MOVED" }.map { it.prayer to it.dueAtMs }
        val p = phone(at(0, 17, 0), dubai(c), at(0, 18, 19, 30), dubai(c, moved(Prayer.MAGHRIB, -11)), at(0, 19, 0))
        p.arm(); p.arm()
        assertEquals(listOf(Prayer.MAGHRIB to at(0, 18, 9)), told(p))
        val a = phone(at(0, 4, 0), dubai(c), at(0, 5, 19, 30), dubai(c, moved(Prayer.FAJR, -11)), at(0, 5, 19, 40))
        assertEquals("(the alarm; Fajr itself, 5:19, is on time)", listOf(Prayer.FAJR to at(0, 5, 9)), told(a))
        // Moved while hours away, or a minute: nothing to say.
        assertEquals(emptyList<Any>(), told(phone(at(0, 14, 0), dubai(c), at(0, 15, 0), dubai(c, moved(Prayer.MAGHRIB, -11)), at(0, 19, 0))))
        assertEquals(emptyList<Any>(), told(phone(at(0, 17, 0), dubai(c), at(0, 18, 19, 30), dubai(c, moved(Prayer.MAGHRIB, -1)), at(0, 19, 0))))
    }

    @Test fun aPrayerThatRangOnTheWatchDoesNotRingWhenThePhoneIsChosen() {
        val p = phone(at(0, 18, 0), dubai(on.copy(device = com.noor.prayer.alerts.AlertDevice.WATCH)), at(0, 18, 21), dubai(on, moved(Prayer.MAGHRIB, -1)), at(0, 19, 0))
        same("the phone chosen a minute after the watch rang", emptyList(), p.adhans.map { it.nowMs })
        none()
    }

    @Test fun aPrayerTurnedOnAfterItsTimeDoesNotRing() {
        val off = on.with(Prayer.MAGHRIB, on.alert(Prayer.MAGHRIB).copy(enabled = false))
        val p = phone(at(0, 18, 0), dubai(off), at(0, 18, 22), dubai(on), at(0, 19, 0))
        same("Maghrib turned on two minutes after it", emptyList(), p.adhans.map { it.nowMs })
        none()
    }

    @Test fun aPrayerMovedStillRingsOnceAtItsNewTimeAndNeverTwice() {
        for (m in listOf(1, 2, 10)) {
            fun one(what: String, change: Long, by: Int, expected: Long) =
                same("Maghrib $what", listOf(expected), phone(at(0, 17, 0), dubai(on), change, dubai(on, moved(Prayer.MAGHRIB, by)), at(0, 19, 0)).adhans.map { it.nowMs })
            one("$m min earlier, still to come", at(0, 18, 0), -m, at(0, 18, 20) - m * 60_000L)
            one("$m min later, 30 s before", at(0, 18, 19, 30), m, at(0, 18, 20) + m * 60_000L)
            one("$m min later, 30 s after it rang", at(0, 18, 20, 30), m, at(0, 18, 20))
            one("$m min earlier, 30 s after it rang", at(0, 18, 20, 30), -m, at(0, 18, 20))
        }
        none()
    }

    @Test fun anAlarmThatHasRungDoesNotRingAgainWhenItsPrayerMoves() {
        val c = on.copy(alarms = listOf(tenBefore))
        for (m in listOf(1, 2, 10)) for (by in listOf(m, -m)) {
            val p = phone(at(0, 4, 0), dubai(c), at(0, 5, 20, 30), dubai(c, moved(Prayer.FAJR, by)), at(1, 6, 0))
            same("rung at 5:20, then Fajr moves by $by min", listOf(at(0, 5, 20), at(1, 5, 20) + by * 60_000L), p.rang.filter { it.alarmId == 1 }.map { it.nowMs })
        }
        // With its snooze waiting: the snooze alone comes.
        val s = SimPhone(at(0, 4, 0))
        s.app.config = dubai(c); s.arm(); s.run(at(0, 5, 20))
        AlertScheduler.snooze(s.app, s.rang.single { it.alarmId == 1 }.request); s.settle()
        s.nowMs = at(0, 5, 21); s.app.config = dubai(c, moved(Prayer.FAJR, 2)); s.arm(); s.run(at(0, 6, 0))
        same("snoozed until 5:30, then Fajr moves by 2 min", listOf(at(0, 5, 20), at(0, 5, 30)), s.rang.filter { it.alarmId == 1 }.map { it.nowMs })
        // The clock put back by hand, five minutes, and Fajr a minute later.
        val b = SimPhone(at(0, 4, 0))
        b.app.config = dubai(c); b.arm(); b.run(at(0, 5, 21))
        b.nowMs = at(0, 5, 16); b.system(Intent.ACTION_TIME_CHANGED); b.app.config = dubai(c, moved(Prayer.FAJR, 1)); b.arm(); b.run(at(0, 6, 0))
        same("the clock put back five minutes", listOf(at(0, 5, 20)), b.rang.filter { it.alarmId == 1 }.map { it.nowMs })
        // The next city, 130 km on, where Fajr is four minutes later; and London, where the same date's comes hours later (as the prayers).
        val near = dubai(c, moved(Prayer.FAJR, 4)).let { it.copy(point = it.point.copy(latitude = 24.45, longitude = 54.38)) }
        same("the next city", listOf(at(0, 5, 20)), phone(at(0, 4, 0), dubai(c), at(0, 5, 21), near, at(0, 7, 0)).rang.filter { it.alarmId == 1 }.map { it.nowMs })
        val london = SimPhone.LONDON.copy(official = SimPhone.table(dates) { times }, alerts = c)
        same("London the same day", listOf(at(0, 5, 20), at(0, 9, 20)), phone(at(0, 4, 0), dubai(c), at(0, 5, 21), london, at(0, 11, 0)).rang.filter { it.alarmId == 1 }.map { it.nowMs })
        none()
    }

    /** As [phone], Minhad being updated at [update] from a version that kept neither what an alarm was set to nor the reminders it showed. */
    private fun updated(from: Long, config: WatchConfig, update: Long, change: Long, then: WatchConfig, until: Long): SimPhone {
        val phone = SimPhone(from)
        phone.app.config = config; phone.arm(); phone.run(update)
        val kept = phone.app.createDeviceProtectedStorageContext().getSharedPreferences("noor_alert_state", android.content.Context.MODE_PRIVATE)
        val e = kept.edit()
        for ((k, v) in kept.all) when {
            k.startsWith("am.") || k.startsWith("ar.") -> e.putString(k, (v as String).split('|').take(2).joinToString("|"))
            k.startsWith("rr.") -> e.remove(k)
        }
        e.commit()
        phone.arm(); phone.run(change)
        phone.app.config = then; phone.arm(); phone.run(until)
        return phone
    }

    /**
     * (Seen on the emulator, 25 December 2026) The day Minhad is updated, with what the version before it left: nothing the
     * person sets is silent for it. An alarm that rang, set to a later time that day, did not ring until the next.
     */
    @Test fun onTheDayOfTheUpdateNothingIsLost() {
        val c = on.copy(alarms = listOf(tenBefore)); fun with(a: PrayerAlarm) = on.copy(alarms = listOf(a))
        fun rings(p: SimPhone) = p.rang.filter { it.alarmId == 1 }.map { it.nowMs }
        fun adhans(p: SimPhone) = p.adhans.filter { it.prayer == Prayer.MAGHRIB }.map { it.nowMs }
        fun notes(p: SimPhone) = p.notes.filter { it.channel == AlertNotifications.CHANNEL_REMIND }.map { it.nowMs }
        val beforeMaghrib = dubai(with(PrayerAlarm(1, Prayer.MAGHRIB, 10, after = false)))
        // An alarm that rang at 5:20.
        fun rung(then: WatchConfig) = rings(updated(at(0, 4, 0), dubai(c), at(0, 5, 21), at(0, 5, 21, 30), then, at(1, 4, 0)))
        same("rung, nothing changed", listOf(at(0, 5, 20)), rung(dubai(c)))
        same("rung, then set to 10 minutes before Maghrib", listOf(at(0, 5, 20), at(0, 18, 10)), rung(beforeMaghrib))
        same("rung, then set to 5 minutes before Fajr", listOf(at(0, 5, 20), at(0, 5, 25)), rung(dubai(with(tenBefore.copy(minutes = 5)))))
        // (What it was set to is not known: rather once more, this one day, than an alarm of the person's not at all.)
        same("rung, then Fajr 2 min later", listOf(at(0, 5, 20), at(0, 5, 22)), rung(dubai(c, moved(Prayer.FAJR, 2))))
        // An alarm armed, not rung.
        fun armed(change: Long, then: WatchConfig) = rings(updated(at(0, 4, 0), dubai(c), at(0, 5, 0), change, then, at(1, 4, 0)))
        same("armed, then set to 10 minutes before Maghrib", listOf(at(0, 18, 10)), armed(at(0, 5, 1), beforeMaghrib))
        same("armed, then Fajr 1 min earlier 30 s before it", listOf(at(0, 5, 19, 30)), armed(at(0, 5, 19, 30), dubai(c, moved(Prayer.FAJR, -1))))
        // A prayer called.
        fun called(then: WatchConfig) = adhans(updated(at(0, 17, 0), dubai(on), at(0, 18, 21), at(0, 18, 21, 30), then, at(0, 23, 0)))
        same("called, then Maghrib 2 min later", listOf(at(0, 18, 20)), called(dubai(on, moved(Prayer.MAGHRIB, 2))))
        same("called, then set to vibrate or not", listOf(at(0, 18, 20)), called(dubai(on.with(Prayer.MAGHRIB, on.alert(Prayer.MAGHRIB).let { it.copy(vibrate = !it.vibrate) }))))
        // A reminder shown (nothing was kept of it: again, this one day), and one armed.
        fun remind(before: Int, by: Int = 0) = dubai(on.withEach(listOf(Prayer.MAGHRIB)) { _, a -> a.copy(beforeMinutes = before) }, moved(Prayer.MAGHRIB, by))
        fun reminded(update: Long, change: Long, then: WatchConfig, until: Long) = notes(updated(at(0, 17, 0), remind(15), update, change, then, until))
        same("reminded, then 5 minutes before", listOf(at(0, 18, 5), at(0, 18, 15)), reminded(at(0, 18, 5, 20), at(0, 18, 5, 40), remind(5), at(0, 18, 19)))
        same("reminded, then Maghrib 2 min later", listOf(at(0, 18, 5), at(0, 18, 7)), reminded(at(0, 18, 5, 20), at(0, 18, 5, 40), remind(15, 2), at(0, 18, 19)))
        same("to remind, then Maghrib 1 min earlier", listOf(at(0, 18, 4, 30)), reminded(at(0, 18, 4), at(0, 18, 4, 30), remind(15, -1), at(0, 18, 18)))
        none()
    }

    @Test fun anAlarmThatHasNotRungYetRingsAtOnceWhenItsNewTimeHasJustPassed() {
        val c = on.copy(alarms = listOf(tenBefore))
        for (m in listOf(1, 2, 10)) {
            fun one(what: String, by: Int, expected: Long) = same("5:20, 30 s before, Fajr $what", listOf(expected),
                phone(at(0, 4, 0), dubai(c), at(0, 5, 19, 30), dubai(c, moved(Prayer.FAJR, by)), at(0, 6, 0)).rang.filter { it.alarmId == 1 }.map { it.nowMs })
            one("$m min earlier", -m, at(0, 5, 19, 30))
            one("$m min later", m, at(0, 5, 20) + m * 60_000L)
        }
        // Delivered at 5:20 in the moment between the new times and the arming that follows them: at the new time, once.
        val p = SimPhone(at(0, 4, 0))
        p.app.config = dubai(c); p.arm(); p.run(at(0, 5, 19, 59))
        p.app.config = dubai(c, moved(Prayer.FAJR, 5)); p.run(at(0, 6, 0))
        same("delivered before the new times were armed", listOf(at(0, 5, 25)), p.rang.filter { it.alarmId == 1 }.map { it.nowMs })
        none()
    }

    @Test fun whatThePersonChangesIsANewAlarm() {
        val c = on.copy(alarms = listOf(tenBefore)); fun with(a: PrayerAlarm) = on.copy(alarms = listOf(a))
        fun rings(p: SimPhone) = p.rang.filter { it.alarmId == 1 }.map { it.nowMs }
        same("rung at 5:20, then set to 5 minutes before", listOf(at(0, 5, 20), at(0, 5, 25)),
            rings(phone(at(0, 4, 0), dubai(c), at(0, 5, 21), dubai(with(tenBefore.copy(minutes = 5))), at(0, 6, 0))))
        same("a minute before it rings set to 15 minutes before: that time has passed", emptyList(),
            rings(phone(at(0, 4, 0), dubai(c), at(0, 5, 19), dubai(with(tenBefore.copy(minutes = 15))), at(0, 6, 0))))
        // Off and on again after it rang, Fajr two minutes later by then.
        val p = phone(at(0, 4, 0), dubai(c), at(0, 5, 21), dubai(with(tenBefore.copy(enabled = false))), at(0, 5, 21, 10))
        p.app.config = dubai(c, moved(Prayer.FAJR, 2)); p.arm(); p.run(at(0, 6, 0))
        same("off and on again", listOf(at(0, 5, 20), at(0, 5, 22)), rings(p))
        none()
    }

    @Test fun aReminderComesOnceAndIsNotLost() {
        val c = on.withEach(listOf(Prayer.MAGHRIB)) { _, a -> a.copy(beforeMinutes = 15, afterMinutes = 20) }
        fun shown(change: Long, by: Int, from: Long, until: Long) = phone(from, dubai(c), change, dubai(c, moved(Prayer.MAGHRIB, by)), until)
            .notes.filter { it.channel == AlertNotifications.CHANNEL_REMIND }.map { it.nowMs }
        for (m in listOf(1, 2, 10)) {
            same("before: shown at 18:05, then $m min later", listOf(at(0, 18, 5)), shown(at(0, 18, 5, 30), m, at(0, 17, 0), at(0, 18, 19)))
            same("before: 30 s before it, $m min earlier", listOf(at(0, 18, 4, 30)), shown(at(0, 18, 4, 30), -m, at(0, 17, 0), at(0, 18, 9)))
            same("after: shown at 18:40, then $m min later", listOf(at(0, 18, 40)), shown(at(0, 18, 40, 30), m, at(0, 18, 21), at(0, 19, 30)))
            same("after: 30 s before it, $m min earlier", listOf(at(0, 18, 39, 30)), shown(at(0, 18, 39, 30), -m, at(0, 18, 21), at(0, 19, 30)))
        }
        none()
    }
}
