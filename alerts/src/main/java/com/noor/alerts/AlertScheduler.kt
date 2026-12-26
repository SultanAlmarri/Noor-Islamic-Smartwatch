package com.noor.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.PlannedAlert
import com.noor.prayer.alerts.PlannedReminder
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate

/** What is armed right now, for the Adhan screen ("Next: Asr at 3:24 PM, exact"). */
data class ScheduleStatus(val next: PlannedAlert?, val count: Int, val exact: Boolean, val updatedAtMs: Long)

/**
 * Arms one alarm per prayer (its next occurrence) with AlarmManager. Re-run whenever anything that affects the times or
 * the choices changes, after every alarm, after a restart and after clock or time-zone changes; it is idempotent.
 */
object AlertScheduler {
    private const val REQUEST_BASE = 7100
    const val ACTION_FIRE = "com.noor.alerts.FIRE"
    const val ACTION_TEST = "com.noor.alerts.TEST"
    /** 0.9.9: a reminder before a prayer. */
    const val ACTION_REMIND = "com.noor.alerts.REMIND"
    /** Reminder alarms use request codes REQUEST_BASE + 20 + prayer (the test alarm uses + 50). */
    private const val REMINDER_OFFSET = 20
    /** 0.16: reminders after a prayer (the iqamah) use REQUEST_BASE + 30 + prayer, with the same action. */
    private const val AFTER_OFFSET = 30
    const val EXTRA_AFTER = "after"
    /** 0.17: the user's alarms before and after prayers: REQUEST_BASE + 100 + id; snoozed, + 200 + id; tried, + 60. */
    const val ACTION_ALARM = "com.noor.alerts.ALARM"
    /** 0.17: "Dismiss" on a snoozed alarm's note. */
    const val ACTION_ALARM_DISMISS = "com.noor.alerts.ALARM_DISMISS"
    private const val ALARM_OFFSET = 100
    private const val SNOOZE_OFFSET = 200
    const val EXTRA_ALARM = "alarm"
    const val EXTRA_SNOOZE = "snooze"
    /** An alarm being tried: the alarm itself (it rings whether or not it is saved). */
    const val EXTRA_ALARM_TEXT = "alarmText"
    const val EXTRA_PRAYER = "prayer"
    const val EXTRA_DATE = "date"
    const val EXTRA_AT = "at"
    /** (0.36) A wake-up without exact alarms: everything is armed again ([applyWake]); request code REQUEST_BASE + 80. */
    const val ACTION_REARM = "com.noor.alerts.REARM"
    private const val WAKE_OFFSET = 80

    @Volatile var lastStatus: ScheduleStatus? = null
        private set

    /** (26 December 2026) When each prayer's alert is that Android is armed with, as it was noted down; nothing is worked out. */
    fun armedPrayers(context: Context): Map<Prayer, java.time.Instant> = AlertStore.armed(context).mapValues { it.value.at }

    fun canScheduleExact(context: Context): Boolean {
        if (Build.VERSION.SDK_INT < 31) return true
        return context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
    }

    /**
     * The times and choices the alarms follow: the app's own; before the phone's first unlock after a restart (Direct
     * Boot, 0.22), when the app's settings cannot be read, the copy kept with the alarms the last time they were armed.
     */
    internal suspend fun configFor(context: Context): WatchConfig? {
        if (!AlertStore.unlocked(context)) return AlertStore.snapshot(context)
        return runCatching { context.alertHost?.alertConfig() }.getOrElse { AlertStore.snapshot(context) }
    }

    /**
     * (0.36) The copy of the times and choices kept with the alarms in device-protected storage (Direct Boot): what the
     * phone's ringing screen reads before the first unlock after a restart, when the app's own settings cannot be read.
     */
    fun lockedConfig(context: Context): WatchConfig? = runCatching { AlertStore.snapshot(context) }.getOrNull()

    /**
     * (0.32 bug hunt) One re-arming at a time. They run from the settings, the Adhan tab, the alarms and system events,
     * and two at once could finish in the wrong order: one that had read the settings before a change, finishing last,
     * armed what the change had replaced (turning the alerts on just as the Adhan tab re-armed could leave none armed).
     */
    private val rescheduling = kotlinx.coroutines.sync.Mutex()

    suspend fun reschedule(context: Context): ScheduleStatus {
        rescheduling.withLock { rescheduleNow(context) }?.let { return it }
        // (The lock is free meanwhile, and the alarms stand as they stood.)
        beforeAskingAgain()
        return rescheduling.withLock { rearm(context, configFor(context)) }
    }

    /**
     * (25 December 2026) How long after settings that were not there, though Minhad was set up when the alarms were last
     * armed (their copy is kept with them, [AlertStore.snapshot]), they are asked for again. Only when they are not there
     * then either has somebody taken the place away, and the alarms go. Until then one look decided: made while the
     * settings were being written it found none, and every alarm was gone until the app next started.
     */
    private const val ASK_AGAIN_MS = 300L

    /** The wait itself; a test ends it by its own hand, however slow its machine. */
    @Volatile internal var beforeAskingAgain: suspend () -> Unit = { kotlinx.coroutines.delay(ASK_AGAIN_MS) }

    /**
     * (0.37) [block] with no re-arming running meanwhile; [block] re-arms with [rescheduleNow] (the lock is not
     * re-entrant). An alarm's notice's Skip today and Undo write the skip, the notice and its state, and re-arm, in one
     * piece: a re-arming that had read the settings before the skip, finishing after it, would otherwise put back the
     * notice the skip replaced.
     */
    internal suspend fun <T> exclusive(block: suspend () -> T): T = rescheduling.withLock { block() }

    /** Null: the settings were not there, though they had been ([ASK_AGAIN_MS]); nothing is changed then. */
    internal suspend fun rescheduleNow(context: Context): ScheduleStatus? {
        val config = configFor(context)
        return if (config == null && lockedConfig(context) != null) null else rearm(context, config)
    }

    private suspend fun rearm(context: Context, config: WatchConfig?): ScheduleStatus {
        val host = context.alertHost
        val unlocked = AlertStore.unlocked(context)
        // (Kept for Direct Boot: what the alarms need, outside the app's credential-protected files.)
        if (unlocked && host != null) runCatching { AlertStore.saveSnapshot(context, config) }
        val now = AlertClock.now()
        // (Alerts audit, 16 December 2026) A prayer marked as dealt with by a clock that ran ahead is forgotten first.
        runCatching { AlertStore.forgetImpossible(context, config, now.toEpochMilli()) }
        val alerts = config?.alerts
        // (25 December 2026) A prayer or an alarm turned off while it sounds is not brought back should Android end Minhad.
        RingNet.settingsChanged(context, config)
        // (0.22: a prayer of a day already dealt with is never planned again; one armed and due but not yet delivered is
        // kept, not replaced by the next day's.)
        val place = AlertStore.placeKey(config)
        val plan = if (host != null && alerts != null) AlertPlanner.plan(config, alerts, host.alertDevice, now,
            AlertStore.handled(context, config), AlertStore.pending(context).mapValues { (p, a) -> justPassed(config, p, a, now) }) else emptyList()
        // (0.36: a reminder due and not yet delivered keeps its time, as the prayers' and the alarms' do.)
        val reminders = if (host != null && alerts != null) AlertPlanner.keepDueReminders(config, alerts, host.alertDevice, now,
            (AlertPlanner.reminders(config, alerts, host.alertDevice, now) + AlertPlanner.afterReminders(config, alerts, host.alertDevice, now))
                .mapNotNull { notShownYet(context, config, alerts, host.alertDevice, it, place) },
            runCatching { AlertStore.armedReminders(context) }.getOrDefault(emptyList()).map { justPassed(config, it, now) }) else emptyList()
        // (0.17: the alarms ring on the phone only, whichever device the Adhan is on, and whether or not it is on.)
        val alarms = if (host?.ringsAlarms == true && config != null && alerts != null) keepDue(context, config, alerts,
            AlarmPlanner.plan(config, alerts, now).mapNotNull { notRungYet(context, config, it, place) }, now) else emptyList()
        if (host != null && alerts != null) runCatching { tellMoved(context, config, alerts, host, now, place) }
        applyAlarms(context, alarms, place)
        runCatching { AlertStore.setArmedAlarms(context, alarms, alerts?.alarms?.filter { it.enabled }?.map { it.id }?.toSet()) }
        if (host?.ringsAlarms == true) runCatching { rearmSnoozes(context) }
        // (0.37) Each alarm's notice, 30 minutes before its ring ("Alarm at 5:30 AM", Skip today), from the same rings.
        val notices = runCatching { UpcomingAlarms.apply(context, if (host?.ringsAlarms == true) config else null, alarms, now) }
            .onFailure { android.util.Log.e("NoorAlert", "alarm notices failed", it) }.getOrDefault(emptyList())
        // (0.36) Without exact alarms, a wake-up that sets them all again shortly before the next is due ([applyWake]).
        applyWake(context, if (canScheduleExact(context)) null else AlertPlanner.wakeAt(now, plan.map { it.at } + alarms.map { it.at } + reminders.map { it.remindAt } + notices))
        // (16 December 2026) What will ring, for the phone to draw its ringing screen's scene ahead of it (AlertHost.onRingsArmed).
        if (host != null) runCatching {
            val snoozed = if (host.ringsAlarms) synchronized(snoozeNotes) { snoozes(context).all.keys.mapNotNull { k -> kept(snoozes(context).getString(k, null))?.at } } else emptyList()
            host.onRingsArmed(context, plan.map { RingAhead(it.at.toEpochMilli(), it.prayer, false) } + alarms.map { RingAhead(it.at.toEpochMilli(), null, true) } +
                snoozed.map { RingAhead(it, null, true) })
        }
        return apply(context, config, plan, reminders).also { runCatching { AlertStore.setArmedReminders(context, reminders) } }
    }

    /**
     * (0.36) Without the exact-alarm permission ("Alarms & reminders", off by default for a new install on Android 14
     * and later) Android may deliver an alarm up to three quarters of its wait late, at most an hour, the window counted
     * from when the alarm was set: an Adhan armed at noon for Asr could come 50 minutes late and be only a quiet "late"
     * note. One inexact wake-up ([ACTION_REARM], at [AlertPlanner.wakeAt]) re-arms everything a while before the next
     * alert, which sets that alert's alarm again with a short wait and so a short window; each wake-up asks for the next,
     * until the last wait is at most 12 minutes (a window of 9, under the 10 minutes an alert may be late). It only
     * re-arms: the same alarms at the same times, by the same rules, so nothing is called twice. With exact alarms
     * there is none. (The Adhan tab, the alarms' page, the welcome and the history still ask for the permission.)
     */
    private fun applyWake(context: Context, at: Instant?) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        if (at == null) {
            wakePending(context, PendingIntent.FLAG_NO_CREATE)?.let { pi -> am.cancel(pi); pi.cancel() }
            return
        }
        val pi = wakePending(context, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        runCatching { am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi) }
    }

    private fun wakePending(context: Context, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(context, REQUEST_BASE + WAKE_OFFSET, Intent(context, AlertReceiver::class.java).setAction(ACTION_REARM),
            flag or PendingIntent.FLAG_IMMUTABLE)

    /**
     * (0.33 bug hunt) [planned] (each alarm's next ring strictly after [now]), but an alarm armed whose time has come and
     * which Android has not delivered yet keeps that ring: armed again at its own time, it is delivered at once and the
     * firing rule decides (it rings up to ten minutes late). Until 0.32 anything that re-armed the alarms in that moment
     * (the app opened, a setting saved, a prayer's own alarm, a restart of the phone a few minutes after the alarm's
     * time; a moment that lasts minutes where Android may only set inexact alarms) put the next day's ring in its place,
     * and the alarm never rang that day. The prayers' own alarms have been kept this way since 0.22 ([AlertPlanner.plan]).
     */
    private fun keepDue(context: Context, config: WatchConfig, alerts: com.noor.prayer.alerts.AlertSettings, planned: List<PlannedAlarm>, now: Instant): List<PlannedAlarm> {
        val armed = runCatching { AlertStore.armedAlarms(context) }.getOrDefault(emptyMap())
        if (armed.isEmpty()) return planned
        val rules = runCatching { AlertStore.armedRules(context) }.getOrDefault(emptyMap())
        val place = AlertStore.placeKey(config)
        val due = alerts.alarms.filter { it.enabled }.mapNotNull { a ->
            val was = armed[a.id] ?: return@mapNotNull null
            // (25 December 2026) Its prayer has moved earlier, and with it this ring, to a moment just past: it rings now, as a
            // prayer does ([justPassed]). Only where the person changed nothing: a time they set that has passed is tomorrow's.
            if (rules[a.id] == AlertStore.ruleOf(a) && a.on(was.date.dayOfWeek) && !a.skips(was.date)) config.day(was.date).instant(a.prayer)?.let { p ->
                val ring = PlannedAlarm(a, was.date, p, p.plus(a.offset))
                if (ring.at.isBefore(was.at) && passed(ring.at, now) && !AlertStore.hasRung(context, ring, place)) return@mapNotNull ring
            }
            // (0.36: kept up to [AlarmPlanner.MISSED_LIMIT], not ten minutes: delivered more than ten minutes late it does
            // not ring, but it says it was missed; until 0.35 one past ten minutes was replaced by tomorrow's without a word.)
            if (was.at.isAfter(now) || java.time.Duration.between(was.at, now) > AlarmPlanner.MISSED_LIMIT) return@mapNotNull null
            // (Still the same alarm at the same time: one changed since, or whose prayer moved, is planned afresh.)
            val prayerAt = config.day(was.date).instant(a.prayer) ?: return@mapNotNull null
            // (0.35: nor one whose ring of that day was skipped meanwhile.)
            if (!a.on(was.date.dayOfWeek) || a.skips(was.date) || java.time.Duration.between(prayerAt.plus(a.offset), was.at).abs() > AlertPlanner.TOLERANCE) return@mapNotNull null
            PlannedAlarm(a, was.date, prayerAt, was.at)
        }
        if (due.isEmpty()) return planned
        val ids = due.map { it.alarm.id }.toSet()
        return (planned.filterNot { it.alarm.id in ids } + due).sortedBy { it.at }
    }

    // ---- (25 December 2026) the times move while a ring is near ----

    /**
     * What was armed of [p] ([a]), at the time [config] gives it now where that has just passed: Minhad opened in the last
     * minute before Maghrib brought a new position, Maghrib was a minute earlier, already past, and the next day's was
     * armed in its place: that day's Adhan never rang. Kept as due, at its own new time, it is delivered at once and rings,
     * late by no more than an alarm delivered late may be. (One that has rung is dealt with, and never planned again.)
     */
    private fun justPassed(config: WatchConfig, p: Prayer, a: com.noor.prayer.alerts.Armed, now: Instant): com.noor.prayer.alerts.Armed {
        val at = config.day(a.date).instant(p) ?: return a
        return if (at.isBefore(a.at) && passed(at, now)) a.copy(at = at) else a
    }

    /** As [justPassed], for a reminder armed ([r]); [AlertPlanner.keepDueReminders] decides whether it is still of use. */
    private fun justPassed(config: WatchConfig, r: PlannedReminder, now: Instant): PlannedReminder {
        val at = config.day(r.date).instant(r.prayer) ?: return r
        val remindAt = at.plus(java.time.Duration.between(r.at, r.remindAt))
        return if (remindAt.isBefore(r.remindAt) && !remindAt.isAfter(now)) r.copy(at = at, remindAt = remindAt) else r
    }

    private fun passed(at: Instant, now: Instant) = !at.isAfter(now) && java.time.Duration.between(at, now) <= AlertPlanner.MAX_LATENESS

    /** [ring], or, where that one has rung before its prayer moved ([AlertStore.hasRung]), the alarm's next after it. */
    private fun notRungYet(context: Context, config: WatchConfig, ring: PlannedAlarm, place: String?): PlannedAlarm? {
        var r: PlannedAlarm? = ring
        while (r != null && AlertStore.hasRung(context, r, place)) r = AlarmPlanner.next(config, r.alarm, r.at)
        return r
    }

    /** [rings] (each alarm's next, by its id) as they are armed: one that has rung before its prayer moved is followed by the next. For the alarms' list. */
    fun toCome(context: Context, config: WatchConfig, rings: Map<Int, PlannedAlarm>): Map<Int, PlannedAlarm> {
        val place = AlertStore.placeKey(config)
        return rings.values.mapNotNull { notRungYet(context, config, it, place) }.associateBy { it.alarm.id }
    }

    /**
     * What was still to come and by its new time went by more than the ten minutes a ring may be late (another method, a
     * place further east): it does not sound, and the history says why.
     */
    private suspend fun tellMoved(context: Context, config: WatchConfig, alerts: com.noor.prayer.alerts.AlertSettings, host: AlertHost, now: Instant, place: String?) {
        fun gone(at: Instant, was: Instant) = was.isAfter(now) && java.time.Duration.between(at, now).let { it > AlertPlanner.MAX_LATENESS && it <= AlertPlanner.LATE_LIMIT }
        for ((p, a) in AlertStore.pending(context)) {
            val at = config.day(a.date).instant(p) ?: continue
            if (!gone(at, a.at) || !alerts.alertsOn(p, host.alertDevice, a.date) || AlertStore.isHandled(context, p, a.date, at, place)) continue
            AlertLog.add(context, AlertDispatcher.recordFor(context, p, false, at.toEpochMilli(), now.toEpochMilli(), AlertOutcome.TIME_MOVED, detail = "was due ${a.at}"))
        }
        if (!host.ringsAlarms) return
        val rules = AlertStore.armedRules(context); val armed = AlertStore.armedAlarms(context)
        for (a in alerts.alarms) {
            val was = armed[a.id]?.takeIf { a.enabled && rules[a.id] == AlertStore.ruleOf(a) && a.on(it.date.dayOfWeek) && !a.skips(it.date) } ?: continue
            val prayerAt = config.day(was.date).instant(a.prayer) ?: continue
            val ring = PlannedAlarm(a, was.date, prayerAt, prayerAt.plus(a.offset))
            if (!gone(ring.at, was.at) || AlertStore.hasRung(context, ring, place)) continue
            AlertLog.add(context, AlertDispatcher.recordFor(context, a.prayer, false, ring.at.toEpochMilli(), now.toEpochMilli(), AlertOutcome.TIME_MOVED, detail = "was due ${was.at}")
                .copy(id = -(now.toEpochMilli() * 32 + a.id), alarm = AlertText(context, config).alarmTitle(a, was.date)))
        }
    }

    /** As [notRungYet], for a reminder. */
    private fun notShownYet(context: Context, config: WatchConfig, alerts: com.noor.prayer.alerts.AlertSettings, device: com.noor.prayer.alerts.AlertDevice,
                            reminder: PlannedReminder, place: String?): PlannedReminder? {
        if (!AlertStore.hasReminded(context, reminder, place)) return reminder
        val then = if (reminder.after) AlertPlanner.afterReminders(config, alerts, device, reminder.remindAt) else AlertPlanner.reminders(config, alerts, device, reminder.remindAt)
        return then.firstOrNull { it.prayer == reminder.prayer && it.date != reminder.date }
    }

    /**
     * 0.17: one alarm-clock alarm for each of the user's alarms that is on (its next ring), as the Clock app sets them:
     * exact even in deep sleep, and shown by Android as the next alarm.
     */
    private fun applyAlarms(context: Context, alarms: List<PlannedAlarm>, place: String?) {
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = canScheduleExact(context)
        val byId = alarms.associateBy { it.alarm.id }
        for (id in 1..PrayerAlarm.MAX) {
            val p = byId[id]
            if (p == null) {
                alarmPending(context, id, null, PendingIntent.FLAG_NO_CREATE)?.let { pi -> am?.cancel(pi); pi.cancel() }
                continue
            }
            val pi = alarmPending(context, id, p, PendingIntent.FLAG_UPDATE_CURRENT, place) ?: continue
            arm(context, am, p.at.toEpochMilli(), pi, exact)
        }
    }

    private fun alarmPending(context: Context, id: Int, p: PlannedAlarm?, flag: Int, place: String? = null): PendingIntent? {
        val intent = Intent(context, AlertReceiver::class.java).setAction(ACTION_ALARM).putExtra(EXTRA_ALARM, id)
        if (p != null) intent.putExtra(EXTRA_DATE, p.date.toString()).putExtra(EXTRA_AT, p.at.toEpochMilli())
            .putExtra(EXTRA_RULE, AlertStore.ruleOf(p.alarm)).putExtra(EXTRA_PLACE, place)
        return PendingIntent.getBroadcast(context, REQUEST_BASE + ALARM_OFFSET + id, intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    /** [slot]: the alarm's id, or 0 for a tried alarm (its snooze never replaces a real one's). */
    private fun snoozePending(context: Context, slot: Int, flag: Int, extras: (Intent) -> Unit = {}): PendingIntent? {
        val intent = Intent(context, AlertReceiver::class.java).setAction(ACTION_ALARM).putExtra(EXTRA_SNOOZE, true)
        extras(intent)
        return PendingIntent.getBroadcast(context, REQUEST_BASE + SNOOZE_OFFSET + slot, intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    /** Which snooze [req] makes: the alarm's id, or 0 for a tried alarm (its snooze never replaces a real one's). */
    internal fun snoozeSlot(req: PlayRequest): Int = if (req.alarmText != null) 0 else req.alarmId

    /** 0.33: a snooze's note is posted, and a snooze cancelled, one at a time (see [snooze]). */
    private val snoozeNotes = Any()

    /**
     * 0.17: the alarm that was ringing ([req]) rings again in its snooze minutes; a note says until when. (15 December
     * 2026: one more snooze of that ring, counted for Samsung's Repeat: [PlayRequest.snoozeCount] + 1.)
     */
    internal fun snooze(context: Context, req: PlayRequest) =
        snoozeAlarm(context, snoozeSlot(req), req.alarmId, req.alarmDate ?: LocalDate.now().toString(), req.snoozeMinutes, req.title, req.alarmText,
            count = req.snoozeCount + 1)

    /**
     * (0.35 bug hunt) How long an alarm that a call interrupted, or that came during a call, is put off by: it rings
     * again when the call has most likely ended (until 0.34 it was dropped for good: one silent note, no wake-up).
     */
    const val CALL_SNOOZE_MINUTES = 5
    /** (0.35) A ring put off by calls again and again (a call app that leaves the phone "in a call") stops after this. */
    internal const val CALL_SNOOZE_LIMIT_MS = 60 * 60_000L
    /** (15 December 2026) How many times the ring a snooze brings has been snoozed (Samsung's Repeat counts them). */
    const val EXTRA_SNOOZE_COUNT = "snoozeCount"
    /** (25 December 2026) What the person set of the alarm's time, and the place it was armed for ([AlertStore.claimAlarm]). */
    internal const val EXTRA_RULE = "rule"
    internal const val EXTRA_PLACE = "place"

    /** (15 December 2026) A snooze kept: "alarmId|date|at|alarmText|count" (the count since 15 December; 0 before). */
    private class Kept(val alarmId: Int, val date: String, val at: Long, val alarmText: String?, val count: Int)

    private fun kept(raw: String?): Kept? {
        // (An alarm's text never holds "|": its name is percent-encoded and a sound's id is letters, digits and dots.)
        val f = raw?.split('|', limit = 5) ?: return null
        return Kept(f.getOrNull(0)?.toIntOrNull() ?: return null, f.getOrNull(1) ?: return null, f.getOrNull(2)?.toLongOrNull() ?: return null,
            f.getOrNull(3)?.ifEmpty { null }, f.getOrNull(4)?.toIntOrNull() ?: 0)
    }

    /**
     * 0.17: the alarm [alarmId] (its prayer date [date]; [alarmText]: a tried alarm) rings again in [minutes]; a note
     * says until when ([byCall]: 0.35, put off because of a call, and the note says so). [count]: the snoozes of that
     * ring so far, this one included (a call's put-off passes on the count it had).
     */
    internal fun snoozeAlarm(context: Context, slot: Int, alarmId: Int, date: String, minutes: Int, title: String, alarmText: String?, byCall: Boolean = false,
                             count: Int = 0) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val at = AlertClock.nowMs() + minutes * 60_000L
        // (0.18: kept, so a restart of the phone during the snooze arms it again; 0.35: kept before it is armed, so the
        // ring that comes finds it and claims it ([claimSnooze]).)
        synchronized(snoozeNotes) {
            snoozes(context).edit().putString(slot.toString(), listOf(alarmId, date, at, alarmText ?: "", count).joinToString("|")).apply()
            armSnooze(context, am, slot, alarmId, date, at, alarmText, count)
            publishSnoozed(context)
        }
        runCatching { context.alertHost?.onRingsArmed(context, listOf(RingAhead(at, null, true)), more = true) }
        alertScope.launch {
            // (0.32 bug hunt: through configFor, as every other path, so a snooze before the first unlock after a
            // restart also gets its "Snoozed until … / Dismiss" note; the app's own settings cannot be read then.)
            val config = runCatching { configFor(context) }.getOrNull() ?: return@launch
            val text = AlertText(context, config)
            // (0.33: the ringing screen can now cancel a snooze a moment after making it, perhaps before this note is
            // posted: a snooze cancelled meanwhile leaves no "Snoozed until … / Dismiss" note behind, which nothing would
            // ever take away.)
            synchronized(snoozeNotes) {
                if (kept(snoozes(context).getString(slot.toString(), null))?.at != at) return@launch
                AlertNotifications.postSnoozed(context, slot, title, text.string(if (byCall) R.string.noor_alarm_call_snoozed else R.string.noor_alarm_snoozed,
                    text.time(Instant.ofEpochMilli(at))), Instant.ofEpochMilli(at), text.string(R.string.noor_alarm_dismiss))
            }
        }
    }

    private fun armSnooze(context: Context, am: AlarmManager, slot: Int, alarmId: Int, date: String, at: Long, alarmText: String?, count: Int) {
        val pi = snoozePending(context, slot, PendingIntent.FLAG_UPDATE_CURRENT) { i ->
            i.putExtra(EXTRA_ALARM, alarmId).putExtra(EXTRA_DATE, date).putExtra(EXTRA_AT, at).putExtra(EXTRA_SNOOZE_COUNT, count)
            if (alarmText != null) i.putExtra(EXTRA_ALARM_TEXT, alarmText)
        } ?: return
        // (The same kind of alarm as the alarm's own ring: an alarm-clock alarm where exact alarms are allowed.)
        arm(context, am, at, pi, canScheduleExact(context))
    }

    /** (24 December 2026) When each snooze kept rings (ms), for [HeldBroadcast]. */
    internal fun snoozedAtMs(context: Context): List<Long> = synchronized(snoozeNotes) { snoozes(context).all.values.mapNotNull { kept(it as? String)?.at } }

    /** 0.22: in device-protected storage (a snooze before the first unlock after a restart), moved there once from the app's own. */
    private fun snoozes(context: Context): android.content.SharedPreferences {
        val de = AlertStore.deviceContext(context)
        if (de !== context.applicationContext && AlertStore.unlocked(context) && !movedSnoozes) {
            movedSnoozes = true
            runCatching { de.moveSharedPreferencesFrom(context.applicationContext, "noor_snoozes") }
        }
        return de.getSharedPreferences("noor_snoozes", Context.MODE_PRIVATE)
    }
    @Volatile private var movedSnoozes = false

    /**
     * (15 December 2026) The saved alarms snoozed now, by id: when each rings again (ms). For the alarms' list, which shows
     * "Snoozed" on the card with Dismiss, as the snoozed notification has. (Not a tried alarm's.)
     */
    fun snoozed(context: Context): kotlinx.coroutines.flow.StateFlow<Map<Int, Long>> {
        if (!snoozedLoaded) synchronized(snoozeNotes) { if (!snoozedLoaded) { publishSnoozed(context); snoozedLoaded = true } }
        return snoozedNow
    }
    private val snoozedNow = kotlinx.coroutines.flow.MutableStateFlow<Map<Int, Long>>(emptyMap())
    @Volatile private var snoozedLoaded = false

    /** (Under [snoozeNotes]) [snoozed] as the kept snoozes say now. */
    private fun publishSnoozed(context: Context) {
        snoozedNow.value = runCatching {
            snoozes(context).all.mapNotNull { (k, v) -> val slot = k.toIntOrNull()?.takeIf { it in 1..PrayerAlarm.MAX } ?: return@mapNotNull null
                kept(v as? String)?.let { slot to it.at } }.toMap()
        }.getOrDefault(emptyMap())
    }

    /** 0.18: a snooze has rung (or was cancelled): forget it. */
    internal fun snoozeDone(context: Context, slot: Int) {
        snoozes(context).edit().remove(slot.toString()).apply()
        synchronized(snoozeNotes) { publishSnoozed(context) }
    }

    /**
     * (0.35 bug hunt) A snooze being delivered ([slot], due [at]) is claimed at once, as the alarms' own rings are
     * ([AlertStore.claimAlarm]): true, and it is forgotten, when it is the snooze kept for that slot; false when it is
     * not (cancelled by its note's Dismiss or by the ringing screen, replaced by a newer one, or already claimed): then
     * it does not ring. Until 0.34 it was forgotten only once the ring had begun, a moment later: a re-arming in that
     * moment ([rearmSnoozes]) armed it again, Android delivered it at once, and the alarm began a second time.
     */
    internal fun claimSnooze(context: Context, slot: Int, at: Long): Boolean = synchronized(snoozeNotes) {
        if (kept(snoozes(context).getString(slot.toString(), null))?.at != at) return false
        snoozeDone(context, slot)
        true
    }

    /**
     * 0.18: the snoozes still to come, armed again (after a restart, alarms set before it are gone). (0.35 bug hunt: one
     * at a time with a snooze made, claimed or cancelled, each entry read again under the lock: an entry claimed or
     * cancelled meanwhile is not armed again.) (15 December 2026: with their count, so a restart does not give a ring
     * its repeats back.)
     */
    private fun rearmSnoozes(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java) ?: return
        val now = AlertClock.nowMs()
        synchronized(snoozeNotes) {
            val store = snoozes(context)
            for (key in store.all.keys) {
                val slot = key.toIntOrNull() ?: continue
                val k = kept(store.getString(key, null)) ?: continue
                // (0.36: armed again up to [AlarmPlanner.MISSED_LIMIT] late, not ten minutes: delivered, it says it was
                // missed rather than vanishing; older than that it is forgotten, as before.)
                if (k.at + AlarmPlanner.MISSED_LIMIT.toMillis() < now) { snoozeDone(context, slot); continue }
                armSnooze(context, am, slot, k.alarmId, k.date, k.at, k.alarmText, k.count)
            }
            publishSnoozed(context)
        }
    }

    /**
     * (26 December 2026) What the ringing screen will say for the user's alarm that rings at [atMs], as [AlarmDispatcher] writes it, to
     * lay that screen out ahead. Where no saved one does (one being tried, or snoozed) the next that is on stands for it, else
     * one as they are usually set: its words take about the same room. Null: no such prayer in the coming week.
     */
    fun alarmAhead(context: Context, config: com.noor.prayer.WatchConfig, atMs: Long): AdhanService.Playing? {
        val from = Instant.ofEpochMilli(atMs - 1_000L)
        val p = config.alerts?.let { AlarmPlanner.plan(config, it, from).firstOrNull() }
            ?: AlarmPlanner.next(config, PrayerAlarm(1, Prayer.FAJR, 30, after = false), from) ?: return null
        val text = AlertText(context, config)
        return AdhanService.Playing(text.alarmTitle(p.alarm, p.date), text.alarmBody(p.alarm, p.date, p.prayerAt), atMs, p.alarm.id,
            if (p.alarm.canSnooze(0)) text.snoozeLabel(p.alarm.snoozeMinutes) else null, loop = true)
    }

    /** 0.17: a snoozed alarm will not ring again (its note's Dismiss, or the alarm changed, turned off or deleted); 0: a tried one. */
    fun cancelSnooze(context: Context, id: Int) {
        synchronized(snoozeNotes) {
            snoozeDone(context, id)
            snoozePending(context, id, PendingIntent.FLAG_NO_CREATE)?.let { pi -> context.getSystemService(AlarmManager::class.java)?.cancel(pi); pi.cancel() }
            AlertNotifications.cancel(context, AlertNotifications.snoozedId(id))
        }
    }

    /**
     * 0.17: [alarm] rings in [seconds] exactly as it will (its sound, vibration and Snooze), saved or not: the same
     * kind of alarm, the same receiver and the same ringing screen.
     */
    fun tryAlarm(context: Context, alarm: PrayerAlarm, seconds: Int = 5): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        val at = AlertClock.nowMs() + seconds * 1000L
        val a = if (alarm.id in 1..PrayerAlarm.MAX) alarm else alarm.copy(id = PrayerAlarm.MAX)
        val intent = Intent(context, AlertReceiver::class.java).setAction(ACTION_ALARM).putExtra(EXTRA_ALARM, a.id)
            .putExtra(EXTRA_DATE, LocalDate.now().toString()).putExtra(EXTRA_AT, at).putExtra(EXTRA_ALARM_TEXT, a.normalized().encode())
        val pi = PendingIntent.getBroadcast(context, REQUEST_BASE + 60, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        val ok = runCatching { arm(context, am, at, pi, canScheduleExact(context)) }.isSuccess
        // (26 December 2026: told to the app as every ring is, for its scene's picture, as a test of the Adhan.)
        if (ok) runCatching { context.alertHost?.onRingsArmed(context, listOf(RingAhead(at, null, true)), more = true) }
        return ok
    }

    internal fun apply(context: Context, config: WatchConfig?, plan: List<PlannedAlert>, reminders: List<PlannedReminder> = emptyList()): ScheduleStatus {
        applyReminders(context, reminders)
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = canScheduleExact(context)
        val byPrayer = plan.associateBy { it.prayer }
        for (p in Prayer.entries) {
            val planned = byPrayer[p]
            if (planned == null) {
                pending(context, p, null, PendingIntent.FLAG_NO_CREATE)?.let { pi -> am?.cancel(pi); pi.cancel() }
                continue
            }
            val pi = pending(context, p, planned, PendingIntent.FLAG_UPDATE_CURRENT) ?: continue
            arm(context, am, planned.at.toEpochMilli(), pi, exact)
        }
        runCatching { AlertStore.setArmed(context, plan) }
        if (config != null) AlertNotifications.ensureChannels(context)
        return ScheduleStatus(plan.minByOrNull { it.at }, plan.size, exact, AlertClock.nowMs()).also { lastStatus = it }
    }

    /**
     * 0.9.7: prayer alarms are alarm-clock alarms (AlarmManager.setAlarmClock), as an alarm clock's are: delivered at
     * the exact minute even in deep sleep, never deferred by battery management, and the app may show its Adhan screen
     * and play while the phone is locked. Android 17 silences sound from apps in the background unless they are visible
     * or properly in the foreground; plain exact alarms were enough before it, not after (the Adhan stopped within a
     * second or two at real prayer times while the in-app test, started with the app open, played in full).
     * Side effect: Android shows its alarm icon and "next alarm" for the next prayer. Without the exact-alarm
     * permission, an inexact alarm is used and the backup Adhan takes over (see the dispatcher).
     */
    private fun arm(context: Context, am: AlarmManager?, at: Long, pi: PendingIntent, exact: Boolean) {
        runCatching {
            when {
                exact && context.alertHost?.alarmClockAlarms == true -> am?.setAlarmClock(AlarmManager.AlarmClockInfo(at, AlertNotifications.contentIntent(context)), pi)
                exact -> am?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
                else -> am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }
        }.onFailure {
            // The exact-alarm permission was revoked between the check and the call.
            runCatching { am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) }
        }
    }

    /**
     * 0.9.9: one reminder alarm per prayer (its next reminder). Plain exact alarms, not alarm-clock ones: a reminder
     * only posts a notification (Android plays its sound), and Android's "next alarm" should stay the Adhan itself.
     */
    private fun applyReminders(context: Context, reminders: List<PlannedReminder>) {
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = canScheduleExact(context)
        // (0.16: before and after each prayer, each its own alarm.)
        for (after in listOf(false, true)) for (p in Prayer.entries) {
            val r = reminders.firstOrNull { it.prayer == p && it.after == after }
            if (r == null) {
                reminderPending(context, p, null, PendingIntent.FLAG_NO_CREATE, after)?.let { pi -> am?.cancel(pi); pi.cancel() }
                continue
            }
            val pi = reminderPending(context, p, r, PendingIntent.FLAG_UPDATE_CURRENT, after) ?: continue
            val at = r.remindAt.toEpochMilli()
            runCatching {
                if (exact) am?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) else am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
            }.onFailure { runCatching { am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi) } }
        }
    }

    private fun reminderPending(context: Context, p: Prayer, r: PlannedReminder?, flag: Int, after: Boolean = false): PendingIntent? {
        val intent = Intent(context, AlertReceiver::class.java).setAction(ACTION_REMIND).putExtra(EXTRA_PRAYER, p.name).putExtra(EXTRA_AFTER, after)
        if (r != null) intent.putExtra(EXTRA_DATE, r.date.toString()).putExtra(EXTRA_AT, r.at.toEpochMilli())
        return PendingIntent.getBroadcast(context, REQUEST_BASE + (if (after) AFTER_OFFSET else REMINDER_OFFSET) + p.ordinal, intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun pending(context: Context, p: Prayer, planned: PlannedAlert?, flag: Int): PendingIntent? {
        val intent = Intent(context, AlertReceiver::class.java).setAction(ACTION_FIRE).putExtra(EXTRA_PRAYER, p.name)
        if (planned != null) intent.putExtra(EXTRA_DATE, planned.date.toString()).putExtra(EXTRA_AT, planned.at.toEpochMilli())
        return PendingIntent.getBroadcast(context, REQUEST_BASE + p.ordinal, intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    /**
     * Sends a real test alert through the whole path (alarm → receiver → player → notification) in [seconds],
     * using the current settings of [prayer]. This is what to use to check the Adhan on a real device.
     */
    fun scheduleTest(context: Context, prayer: Prayer, seconds: Int = 10): Boolean {
        val am = context.getSystemService(AlarmManager::class.java) ?: return false
        val at = AlertClock.nowMs() + seconds * 1000L
        val intent = Intent(context, AlertReceiver::class.java).setAction(ACTION_TEST).putExtra(EXTRA_PRAYER, prayer.name)
            .putExtra(EXTRA_DATE, LocalDate.now().toString()).putExtra(EXTRA_AT, at)
        val pi = PendingIntent.getBroadcast(context, REQUEST_BASE + 50, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE)
        // The same kind of alarm as a real prayer, so the test goes the same way. (21 December 2026: told to the app as a
        // real prayer's ring is, so its scene's picture is drawn ahead of it too when it is minutes away: test rings had
        // none, and the release videos made from them showed the screen as no real ring does.)
        val ok = runCatching { arm(context, am, at, pi, canScheduleExact(context)) }.isSuccess
        // (24 December 2026) Kept, so no broadcast of ours is held open when it is due ([HeldBroadcast]).
        if (ok) runCatching { AlertStore.setTestAt(context, at) }
        if (ok) runCatching { context.alertHost?.onRingsArmed(context, listOf(RingAhead(at, prayer, false)), more = true) }
        return ok
    }
}
