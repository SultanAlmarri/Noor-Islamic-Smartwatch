package com.noor.prayer

import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * (0.36 alerts review) The planning side of three of its findings: an alarm too late to ring is said to be missed
 * ([AlarmPlanner.missed]), not dropped; without exact alarms, wake-ups keep the last wait short ([AlertPlanner.wakeAt]);
 * a reminder due and not yet delivered keeps its time ([AlertPlanner.keepDueReminders]).
 */
class AlertsReview036Test {
    private val dubai = WatchConfig(
        point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
        profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
    )
    private fun at(y: Int, mo: Int, d: Int, h: Int, mi: Int) = ZonedDateTime.of(y, mo, d, h, mi, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
    private val minute: Duration = Duration.ofMinutes(1)

    @Test fun anAlarmTooLateToRingIsMissedNotDropped() {
        val s = AlertSettings().withAlarm(PrayerAlarm(0, Prayer.FAJR, 30, after = false, label = "Wake up"))
        val p = AlarmPlanner.next(dubai, s.alarms[0], at(2026, 12, 9, 0, 30))!!
        fun fire(t: Instant, x: AlertSettings = s) = AlarmPlanner.onFire(dubai, x, p.alarm.id, p.date, t)
        fun missed(t: Instant, x: AlertSettings = s) = AlarmPlanner.missed(dubai, x, p.alarm.id, p.date, t)
        // Up to ten minutes late it rings, and is not missed; past that it is missed (and does not ring), to three hours.
        for (late in listOf(0L, 5L, 10L)) { assertNotNull(fire(p.at.plus(minute.multipliedBy(late)))); assertNull(missed(p.at.plus(minute.multipliedBy(late)))) }
        for (late in listOf(11L, 60L, 180L)) {
            assertNull(fire(p.at.plus(minute.multipliedBy(late))))
            val m = assertNotNull(missed(p.at.plus(minute.multipliedBy(late))), "$late minutes late is missed")
            assertEquals(p.at, m.at); assertEquals(p.date, m.date); assertEquals("Wake up", m.alarm.label)
        }
        assertNull(missed(p.at.plus(minute.multipliedBy(181))), "older than three hours: nothing, as a prayer's")
        // Turned off, deleted or skipped meanwhile: not missed either (it was not to ring).
        assertNull(missed(p.at.plus(minute.multipliedBy(30)), s.withAlarm(s.alarms[0].copy(enabled = false))))
        assertNull(missed(p.at.plus(minute.multipliedBy(30)), s.withoutAlarm(p.alarm.id)))
        assertNull(missed(p.at.plus(minute.multipliedBy(30)), s.withAlarm(s.alarms[0].copy(skipDate = p.date))))
        assertEquals(AlertPlanner.LATE_LIMIT, AlarmPlanner.MISSED_LIMIT)
    }

    /**
     * Without exact alarms Android may deliver an alarm up to 3/4 of its wait late, an hour at most, counted from when it
     * was set. Whatever the wait, and however Android delivers each wake-up inside its window (as soon as it may, as late
     * as it may, or anywhere between), every wake-up comes before the alert it is for, there are a handful at most, and
     * the last wait is short enough that the alert itself is at most 9 minutes late: under the 10 that still call the
     * Adhan.
     */
    @Test fun wakeUpsKeepTheLastWaitShort() {
        val t0 = at(2026, 12, 9, 12, 0)
        assertEquals(t0.plus(Duration.ofMinutes(17)).plusSeconds(30), AlertPlanner.inexactLatest(t0, t0.plus(Duration.ofMinutes(10))))
        assertEquals(t0.plus(Duration.ofHours(5)), AlertPlanner.inexactLatest(t0, t0.plus(Duration.ofHours(4))), "an hour at most")
        val random = java.util.Random(36)
        for (waitMin in (13..24 * 60 step 7) + listOf(13, 15, 30, 61, 80, 139, 140, 141, 600)) {
            for (mode in 0..2) {
                val target = t0.plus(Duration.ofMinutes(waitMin.toLong()))
                var now = t0
                var wakes = 0
                while (true) {
                    val w = AlertPlanner.wakeAt(now, listOf(target)) ?: break
                    wakes++
                    assertTrue(w.isAfter(now) && w.isBefore(target), "a wake-up between now and the alert ($waitMin min, $mode)")
                    val latest = AlertPlanner.inexactLatest(now, w)
                    assertTrue(!latest.isAfter(target.minus(AlertPlanner.WAKE_AIM)), "delivered as late as Android may, it still comes first ($waitMin min, $mode)")
                    now = when (mode) {
                        0 -> w
                        1 -> latest
                        else -> w.plusMillis((Duration.between(w, latest).toMillis() * random.nextDouble()).toLong())
                    }
                    assertTrue(wakes <= 8, "a handful of wake-ups at most ($waitMin min, $mode: $wakes)")
                }
                // The alert's own alarm, set again at [now]: its window.
                val gap = Duration.between(now, target)
                assertTrue(gap <= AlertPlanner.WAKE_FINAL_GAP, "the last wait is short ($waitMin min, $mode: $gap)")
                val lateBy = Duration.between(target, AlertPlanner.inexactLatest(now, target))
                assertTrue(lateBy <= Duration.ofMinutes(9) && lateBy < AlertPlanner.MAX_LATENESS, "at most 9 minutes late ($waitMin min, $mode: $lateBy)")
            }
        }
        // Nothing needs one: an alert 12 minutes away or nearer, past ones, none at all.
        assertNull(AlertPlanner.wakeAt(t0, listOf(t0.plus(Duration.ofMinutes(12)))))
        assertNull(AlertPlanner.wakeAt(t0, listOf(t0.minus(Duration.ofMinutes(5)))))
        assertNull(AlertPlanner.wakeAt(t0, emptyList()))
        // Several: the soonest that needs one decides (a later one gets its own after).
        val near = t0.plus(Duration.ofMinutes(40)); val far = t0.plus(Duration.ofHours(5))
        assertEquals(AlertPlanner.wakeAt(t0, listOf(near)), AlertPlanner.wakeAt(t0, listOf(far, near, t0.plus(Duration.ofMinutes(5)))))
    }

    @Test fun aReminderDueAndNotYetDeliveredKeepsItsTime() {
        val s = AlertSettings(enabled = true).withBefore(Prayer.ASR, 15)
        val from = at(2026, 12, 9, 12, 30)
        val planned = AlertPlanner.reminders(dubai, s, AlertDevice.PHONE, from)
        val asr = planned.single { it.prayer == Prayer.ASR }
        // A moment after it was due, not yet delivered: the plan alone would put tomorrow's in its place.
        val now = asr.remindAt.plus(Duration.ofMinutes(2))
        val fresh = AlertPlanner.reminders(dubai, s, AlertDevice.PHONE, now)
        assertTrue(fresh.single { it.prayer == Prayer.ASR }.date.isAfter(asr.date))
        val kept = AlertPlanner.keepDueReminders(dubai, s, AlertDevice.PHONE, now, fresh, planned)
        assertEquals(asr, kept.single { it.prayer == Prayer.ASR })
        // Not kept once it no longer applies: the prayer about to begin, the reminder turned off, or the times moved.
        val late = asr.at.minusSeconds(30)
        assertTrue(AlertPlanner.keepDueReminders(dubai, s, AlertDevice.PHONE, late, AlertPlanner.reminders(dubai, s, AlertDevice.PHONE, late), planned)
            .single { it.prayer == Prayer.ASR }.date.isAfter(asr.date))
        val off = s.withBefore(Prayer.ASR, 0)
        assertTrue(AlertPlanner.keepDueReminders(dubai, off, AlertDevice.PHONE, now, AlertPlanner.reminders(dubai, off, AlertDevice.PHONE, now), planned).none { it.prayer == Prayer.ASR })
        // (Asr moved five minutes later: its reminder is planned afresh, at its new time, today.)
        val moved = dubai.copy(offsets = mapOf(Prayer.ASR to 5))
        val movedPlan = AlertPlanner.reminders(moved, s, AlertDevice.PHONE, now)
        assertEquals(movedPlan.single { it.prayer == Prayer.ASR }, AlertPlanner.keepDueReminders(moved, s, AlertDevice.PHONE, now, movedPlan, planned).single { it.prayer == Prayer.ASR })
        assertEquals(asr.remindAt.plus(Duration.ofMinutes(5)), movedPlan.single { it.prayer == Prayer.ASR }.remindAt)
        // Not yet due: the plan as it is.
        assertEquals(planned, AlertPlanner.keepDueReminders(dubai, s, AlertDevice.PHONE, from, planned, planned))
        // An iqamah reminder (after the prayer) the same way.
        val iq = AlertSettings(enabled = true).let { it.with(Prayer.DHUHR, it.alert(Prayer.DHUHR).copy(afterMinutes = 20)) }
        val after = AlertPlanner.afterReminders(dubai, iq, AlertDevice.PHONE, from).single { it.prayer == Prayer.DHUHR }
        val then = after.remindAt.plus(Duration.ofMinutes(3))
        assertEquals(after, AlertPlanner.keepDueReminders(dubai, iq, AlertDevice.PHONE, then, AlertPlanner.afterReminders(dubai, iq, AlertDevice.PHONE, then), listOf(after))
            .single { it.prayer == Prayer.DHUHR })
    }
}
