package com.noor.prayer.alerts

import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import java.time.Duration
import java.time.Instant
import java.time.LocalDate

/** 0.22: a prayer alarm as armed: the prayer's [date] and its time [at]. */
data class Armed(val date: LocalDate, val at: Instant)

/** One alert to schedule: the next occurrence of [prayer] on this device. */
data class PlannedAlert(val prayer: Prayer, val date: LocalDate, val at: Instant, val alert: PrayerAlert)

/**
 * A reminder before [prayer] (due at [at]), to show at [remindAt]; or, with [after] (0.16), a reminder after it began
 * (the iqamah).
 */
data class PlannedReminder(val prayer: Prayer, val date: LocalDate, val at: Instant, val remindAt: Instant, val after: Boolean = false)

/**
 * A reminder that is due now: [minutesLeft] until [prayer] begins at [at]; or, with [after], [minutesLeft] is the
 * minutes since it began.
 */
data class DueReminder(val prayer: Prayer, val date: LocalDate, val at: Instant, val minutesLeft: Int, val after: Boolean = false)

/** What to do when a scheduled alarm fires. */
sealed interface FireDecision {
    /** On time: alert as configured. */
    data class Alert(val prayer: Prayer, val date: LocalDate, val at: Instant, val alert: PrayerAlert) : FireDecision
    /** The alarm was badly delayed (device off, deep sleep): tell the user quietly instead of calling the Adhan late. */
    data class Late(val prayer: Prayer, val date: LocalDate, val at: Instant, val lateBy: Duration) : FireDecision
    /** The time no longer matches (location, authority or offsets changed) or alerts were turned off: do nothing. */
    data object Skip : FireDecision
}

/**
 * Pure planning logic shared by phone and watch: which alarms to set, and whether a firing alarm is still valid.
 * Times always come from [WatchConfig], the same source the screens, tile and complication use.
 */
object AlertPlanner {
    /** How many days ahead alarms are looked for: a week and a day, for prayers that alert on some days only. */
    const val DAYS_AHEAD = 8

    /**
     * 0.16: the next reminder after every prayer that alerts on [device] and has one ([PrayerAlert.afterMinutes], the
     * iqamah), strictly after [now], soonest first. One that would come after the next prayer has begun is left out.
     */
    fun afterReminders(config: WatchConfig, alerts: AlertSettings, device: AlertDevice, now: Instant): List<PlannedReminder> {
        if (!alerts.enabled || !alerts.device.includes(device)) return emptyList()
        // (0.33) No prayer has such a reminder (the usual case): nothing to look for, so the days are not worked out.
        val with = Prayer.entries.filter { alerts.alertsOn(it, device) && alerts.alert(it).afterMinutes > 0 }
        if (with.isEmpty()) return emptyList()
        val events = config.events(now.minus(Duration.ofHours(1)), DAYS_AHEAD)
        return with.mapNotNull { p ->
            val lag = Duration.ofMinutes(alerts.alert(p).afterMinutes.toLong())
            events.withIndex().firstOrNull { (_, e) -> e.prayer == p && alerts.alert(p).on(e.date.dayOfWeek) && e.at.plus(lag).isAfter(now) }?.let { (i, e) ->
                val remindAt = e.at.plus(lag)
                val next = events.getOrNull(i + 1)?.at
                if (next != null && !remindAt.isBefore(next)) null else PlannedReminder(p, e.date, e.at, remindAt, after = true)
            }
        }.sortedBy { it.remindAt }
    }

    /** Re-checks a firing after-reminder: null when it no longer applies, otherwise the minutes since the prayer began. */
    fun onAfter(config: WatchConfig, alerts: AlertSettings, device: AlertDevice, prayer: Prayer, date: LocalDate, now: Instant): DueReminder? {
        val lag = alerts.alert(prayer).afterMinutes
        if (lag <= 0 || !alerts.alertsOn(prayer, device, date)) return null
        val at = config.day(date).instant(prayer) ?: return null
        val since = Duration.between(at, now)
        // Not before its time (the times moved later), and not long after it (more than half an hour late: no use).
        if (since < Duration.ofMinutes(lag.toLong()).minus(TOLERANCE) || since > Duration.ofMinutes(lag.toLong() + 30L)) return null
        return DueReminder(prayer, date, at, ((since.seconds + 30) / 60).toInt(), after = true)
    }

    /** Alerts more than this late are reported quietly rather than played. */
    val MAX_LATENESS: Duration = Duration.ofMinutes(10)
    /** A firing alarm whose prayer time moved by more than this is stale. */
    val TOLERANCE: Duration = Duration.ofSeconds(90)

    /** An alarm more than this late is not even reported: it is skipped. */
    val LATE_LIMIT: Duration = Duration.ofHours(3)

    /**
     * The next occurrence of every prayer that alerts on [device], strictly after [now], soonest first.
     *
     * 0.22: [handled] says which prayers of which day have already been dealt with (alerted, or reported late): those are
     * never planned again, so a clock moved back, or an alarm that came a little early, cannot call the same Adhan twice.
     * [pending] is what is armed and not yet delivered, by prayer: one whose time has come (within [LATE_LIMIT]) and is
     * not handled stays planned as it is (armed again at its own time, so Android delivers it at once and the firing
     * rules decide: on time, late note, or nothing), instead of being silently replaced by the next day's.
     */
    fun plan(config: WatchConfig, alerts: AlertSettings, device: AlertDevice, now: Instant,
             handled: (Prayer, LocalDate) -> Boolean = { _, _ -> false }, pending: Map<Prayer, Armed> = emptyMap()): List<PlannedAlert> {
        if (!alerts.enabled || !alerts.device.includes(device)) return emptyList()
        // (A week and a day ahead: a prayer on one day of the week only still finds its next day.)
        val upcoming = config.events(now, DAYS_AHEAD).filter { it.at.isAfter(now) }
        return Prayer.entries.filter { alerts.alertsOn(it, device) }.mapNotNull { p ->
            pending[p]?.takeIf { a -> !a.at.isAfter(now) && Duration.between(a.at, now) <= LATE_LIMIT && !handled(p, a.date) && alerts.alertsOn(p, device, a.date) }
                ?.let { a -> return@mapNotNull PlannedAlert(p, a.date, a.at, alerts.alert(p)) }
            upcoming.firstOrNull { it.prayer == p && alerts.alert(p).on(it.date.dayOfWeek) && !handled(p, it.date) }?.let { PlannedAlert(p, it.date, it.at, alerts.alert(p)) }
        }.sortedBy { it.at }
    }

    /**
     * 0.9.9: the next reminder before every prayer that alerts on [device], strictly after [now], soonest first. A
     * reminder that would come before the previous prayer has begun (short gaps at high latitudes) is left out, so a
     * reminder never interrupts the prayer before it.
     */
    fun reminders(config: WatchConfig, alerts: AlertSettings, device: AlertDevice, now: Instant): List<PlannedReminder> {
        if (!alerts.enabled || !alerts.device.includes(device)) return emptyList()
        // (0.16: each prayer has its own lead, and its own days.)
        // (0.33) No prayer has a reminder (the usual case): nothing to look for, so the days are not worked out.
        val with = Prayer.entries.filter { alerts.alertsOn(it, device) && alerts.beforeOf(it) > 0 }
        if (with.isEmpty()) return emptyList()
        val events = config.events(now, DAYS_AHEAD)
        return with.mapNotNull { p ->
            val lead = Duration.ofMinutes(alerts.beforeOf(p).toLong())
            events.withIndex().firstOrNull { (_, e) -> e.prayer == p && alerts.alert(p).on(e.date.dayOfWeek) && e.at.minus(lead).isAfter(now) }?.let { (i, e) ->
                val remindAt = e.at.minus(lead)
                val previous = events.getOrNull(i - 1)?.at
                if (previous != null && remindAt.isBefore(previous)) null else PlannedReminder(p, e.date, e.at, remindAt)
            }
        }.sortedBy { it.remindAt }
    }

    /**
     * Re-checks a firing reminder: null when it no longer applies (turned off, times moved later, or it is so late the
     * prayer itself is about to be called), otherwise the minutes actually left, which the notification states.
     */
    fun onRemind(config: WatchConfig, alerts: AlertSettings, device: AlertDevice, prayer: Prayer, date: LocalDate, now: Instant): DueReminder? {
        val lead = alerts.beforeOf(prayer)
        if (lead <= 0 || !alerts.alertsOn(prayer, device, date)) return null
        val at = config.day(date).instant(prayer) ?: return null
        val remindAt = at.minus(Duration.ofMinutes(lead.toLong()))
        if (now.isBefore(remindAt.minus(TOLERANCE))) return null
        val left = Duration.between(now, at)
        if (left < Duration.ofMinutes(1)) return null
        return DueReminder(prayer, date, at, ((left.seconds + 30) / 60).toInt())
    }

    /**
     * (0.36) [planned] (each reminder's next, strictly after [now]), but a reminder armed whose time has come and which
     * Android has not delivered yet ([armed]) keeps that one: armed again at its own time it is delivered at once and
     * [onRemind] / [onAfter] decide, as when it is delivered late. Until 0.35 anything that re-armed in that moment (a
     * prayer's own alarm, the settings, the watch's settings arriving, a restart) put the next day's in its place: the
     * reminder never came. The prayers' alarms ([plan]'s pending) and the user's alarms (the scheduler's keepDue) have
     * been kept this way since 0.22 and 0.33. Kept only while it still applies: on, the same reminder at the same time
     * (within [TOLERANCE]), and not yet too late for it to be shown.
     */
    fun keepDueReminders(config: WatchConfig, alerts: AlertSettings, device: AlertDevice, now: Instant,
                         planned: List<PlannedReminder>, armed: List<PlannedReminder>): List<PlannedReminder> {
        val due = armed.filter { r ->
            !r.remindAt.isAfter(now) && run {
                val again = if (r.after) onAfter(config, alerts, device, r.prayer, r.date, now) else onRemind(config, alerts, device, r.prayer, r.date, now)
                // (Still due, and the same: the prayer's time as it was armed.)
                again != null && Duration.between(again.at, r.at).abs() <= TOLERANCE
            }
        }
        if (due.isEmpty()) return planned
        val keys = due.map { it.prayer to it.after }.toSet()
        return (planned.filterNot { (it.prayer to it.after) in keys } + due).sortedBy { it.remindAt }
    }

    // ---- (0.36) without the exact-alarm permission: wake-ups that keep the last wait short ----

    /**
     * Android's window for an inexact alarm ([inexactLatest]): it may deliver it up to this share of the wait from the
     * moment it was set, ...
     */
    private const val INEXACT_SHARE = 0.75
    /** ... at most this much late (AOSP `AlarmManagerService.maxTriggerTime`, Android 12 on). */
    val INEXACT_CAP: Duration = Duration.ofHours(1)
    /** A wait this short or shorter needs no wake-up before it: its window is at most 9 minutes, under [MAX_LATENESS]. */
    val WAKE_FINAL_GAP: Duration = Duration.ofMinutes(12)
    /** A wake-up aims to have come, at the latest, this long before the alert it is for. */
    val WAKE_AIM: Duration = Duration.ofMinutes(1)
    /** Never a wake-up sooner than this after now (each one re-arms; this bounds how many). */
    val WAKE_MIN_STEP: Duration = Duration.ofMinutes(1)

    /** The latest Android may deliver an inexact alarm set at [now] for [at] ([INEXACT_SHARE] of the wait, [INEXACT_CAP]). */
    fun inexactLatest(now: Instant, at: Instant): Instant {
        val wait = Duration.between(now, at).coerceAtLeast(Duration.ZERO)
        return at.plus(minOf(Duration.ofMillis((wait.toMillis() * INEXACT_SHARE).toLong()), INEXACT_CAP))
    }

    /**
     * (0.36) Without the exact-alarm permission (Android 14's default for a new install), Android may deliver an alarm
     * up to three quarters of its wait late, at most an hour ([inexactLatest]): an Adhan armed at noon for Asr could
     * come 50 minutes late, more than [MAX_LATENESS], and become a quiet "late" note; one of the user's alarms became
     * nothing at all. Android works the window out from when the alarm is *set*, so an alarm set again shortly before its
     * time has a short window. This is when to wake up and set every alarm again: the soonest of [targets] (the alerts
     * and the user's alarms, as armed) whose wait is longer than [WAKE_FINAL_GAP] gets a wake-up early enough that even
     * delivered as late as Android may, it comes before that alert ([WAKE_AIM]). Each wake-up re-arms everything (the
     * same alarms at the same times, so it never calls anything twice) and asks for the next, so the waits shrink until
     * the last is at most [WAKE_FINAL_GAP]: a window of at most 9 minutes. Null: nothing needs one.
     */
    fun wakeAt(now: Instant, targets: Collection<Instant>): Instant? {
        val target = targets.filter { Duration.between(now, it) > WAKE_FINAL_GAP }.minOrNull() ?: return null
        // The latest the wake-up may be delivered; then its lead L from now, the largest with L + min(0.75 L, cap) <= room.
        val room = Duration.between(now, target.minus(WAKE_AIM)).toMillis()
        val cap = INEXACT_CAP.toMillis()
        val capFrom = (cap / INEXACT_SHARE).toLong()                // from this lead on, the window is the cap
        val lead = if (room - cap >= capFrom) room - cap else (room / (1 + INEXACT_SHARE)).toLong()
        return now.plusMillis(maxOf(lead, WAKE_MIN_STEP.toMillis()))
    }

    /** Re-checks a firing alarm against the current settings and times. */
    fun onFire(config: WatchConfig, alerts: AlertSettings, device: AlertDevice, prayer: Prayer, date: LocalDate, now: Instant): FireDecision {
        if (!alerts.alertsOn(prayer, device, date)) return FireDecision.Skip
        val at = config.day(date).instant(prayer) ?: return FireDecision.Skip
        val delta = Duration.between(at, now)
        return when {
            delta < TOLERANCE.negated() -> FireDecision.Skip           // fired far too early: the time has moved later
            delta > MAX_LATENESS -> if (delta > LATE_LIMIT) FireDecision.Skip else FireDecision.Late(prayer, date, at, delta)
            else -> FireDecision.Alert(prayer, date, at, alerts.alert(prayer))
        }
    }
}
