package com.noor.alerts

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.SharedPreferences
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.geo.dayIn
import java.time.Instant
import java.time.LocalDate

/**
 * (0.37) An alarm's notice before it rings. The owner, 11 December 2026: "Whenever a user has an active alarm scheduled,
 * the app must automatically send a notification exactly 30 minutes before the alarm is scheduled to ring. And it would
 * give the user the option to skip the alarm for today or not." 15 December 2026, the owner: "the notification that asks
 * you if you want to dismiss the upcoming alarm. Implement it the same way that Samsung does": Samsung Clock's
 * "Upcoming alarm" notification, with Dismiss (reports/snooze-1215/SAMSUNG.md: Galaxy users on One UI 7 see it 30
 * minutes before). Samsung's Galaxy S22 User Guide (Clock, Alarm settings, p. 76): "Tap Upcoming alarm notification to
 * choose the number of minutes before an upcoming alarm": since then the lead time is the user's, for every alarm, 5, 10,
 * 15 or 30 minutes, 30 by default ([AlertSettings.alarmNoticeMinutes][com.noor.prayer.alerts.AlertSettings.alarmNoticeMinutes],
 * on the Alarms tab's ⋮ > Settings).
 *
 * - **Which rings.** The next ring of every alarm that is on, as [AlertScheduler] arms it (the same plan: a ring skipped is
 *   passed over, a ring due and not yet delivered is kept), on the device that rings the alarms (the phone). Never for a
 *   prayer's Adhan, a snooze, an alarm being tried, or an alarm whose "sound" is a notification (it does not ring).
 * - **When.** The lead time chosen ([AlarmPlanner.leadOf]; 30 minutes unless changed) before the ring, by a plain exact alarm (not an alarm-clock one, so
 *   Android's "next alarm" stays the alarm itself; inexact without "Alarms & reminders", then brought forward by the
 *   scheduler's wake-ups, as the reminders are). Worked out again at every re-arming (a restart, an app update, a clock or
 *   time-zone change, a prayer time moved, an alarm edited, turned on or off, deleted or skipped), so it follows the ring.
 *   A ring less than the lead time and more than [AlarmPlanner.HEADS_UP_LAST] away (an alarm made or turned on late, the
 *   clock moved on, the notice's own alarm delivered late, the lead time made longer) gets its notice at once; closer than
 *   that, none. A notice posted earlier than a lead time made shorter since goes, and comes again at its new time.
 * - **The notice** ([CHANNEL_UPCOMING][AlertNotifications.CHANNEL_UPCOMING], "Upcoming alarms", as Samsung's category is
 *   named: default importance, no sound, no vibration; never on the Adhan's or the alarms' channels, never full-screen):
 *   "Upcoming alarm", under it the time and the alarm's name ("5:30 AM · Wake up · 30 minutes before Fajr"), in the
 *   language, digits and clock chosen in Minhad; one button, Dismiss; a tap opens the alarms' list. It goes by itself
 *   at the ring's time, and when the ring it names is no longer the alarm's next (rung, edited, turned off, deleted,
 *   skipped in the list, moved).
 * - **Dismiss** skips that one ring ([PrayerAlarm.skipDate], as the list's Skip: a repeating alarm rings again on its
 *   next day by itself, and an alarm stays on), cancels a snooze of the alarm, re-arms (the ring's alarm goes, the next
 *   ring's is armed with its own notice), and the notice goes. The alarm's card in the list says "Skipped today", with
 *   Undo. Swiping the notice away changes nothing, and it does not come back for that ring. (0.37's "Skipped" notice
 *   with Undo, and its Keep, are no longer posted; their buttons on a notice posted before still work.)
 * - **History.** Every skip, from the notice or the list, is a line in the alert history ([AlertOutcome.ALARM_SKIPPED]);
 *   a skip lifted before its ring while the alarm is still on (Undo, or the alarm changed) becomes
 *   [AlertOutcome.ALARM_SKIP_UNDONE] ([reconcileSkips]).
 *
 * What is remembered (device-protected storage, so it holds before the first unlock): per alarm, the ring whose notice
 * was posted (or skipped), and the ring whose skip is in the history.
 */
object UpcomingAlarms {
    const val ACTION_UPCOMING = "com.noor.alerts.UPCOMING"
    const val ACTION_SKIP = "com.noor.alerts.UPCOMING_SKIP"
    const val ACTION_KEEP = "com.noor.alerts.UPCOMING_KEEP"
    const val ACTION_UNDO = "com.noor.alerts.UPCOMING_UNDO"

    /** Request codes: the notice's alarm 7500 + id (AlertScheduler's 7100 + 400); its buttons 7530, 7560, 7590 + id. */
    private const val REQUEST_ALARM = 7500
    private const val REQUEST_SKIP = 7530
    private const val REQUEST_KEEP = 7560
    private const val REQUEST_UNDO = 7590

    fun handles(action: String?): Boolean = action == ACTION_UPCOMING || action == ACTION_SKIP || action == ACTION_KEEP || action == ACTION_UNDO

    // ---- what is remembered ----

    private fun prefs(context: Context): SharedPreferences =
        AlertStore.deviceContext(context).getSharedPreferences("noor_upcoming", Context.MODE_PRIVATE)

    /**
     * The notice posted (and perhaps put away since) for the alarm's ring of [date] at [atMs]: [skipped] says which; [boot]
     * the phone's start it was posted in ([bootCount]): a restart takes every notification away, so one posted before it
     * is posted again, as it was (one swiped away before the restart too: which it was cannot be told).
     */
    internal data class Shown(val date: LocalDate, val atMs: Long, val skipped: Boolean, val boot: Int = -1)

    private val lock = Any()

    internal fun shown(context: Context, id: Int): Shown? = prefs(context).getString("n.$id", null)?.split('|')?.let { f ->
        runCatching { Shown(LocalDate.parse(f[0]), f[1].toLong(), f.getOrNull(2) == "S", f.getOrNull(3)?.toIntOrNull() ?: -1) }.getOrNull()
    }

    /** [Shown.boot] of a notice put away with Keep: not posted again, a restart or not. */
    private const val KEPT = -2

    private fun setShown(context: Context, id: Int, s: Shown?, boot: Int = bootCount(context)) {
        val e = prefs(context).edit()
        if (s == null) e.remove("n.$id") else e.putString("n.$id", "${s.date}|${s.atMs}|${if (s.skipped) "S" else "P"}|$boot")
        e.apply()
    }

    /** Which start of the phone this is (Android's count of its starts), or -1 where it cannot be read. */
    internal fun bootCount(context: Context): Int =
        runCatching { android.provider.Settings.Global.getInt(context.contentResolver, android.provider.Settings.Global.BOOT_COUNT, -1) }.getOrDefault(-1)

    @androidx.annotation.VisibleForTesting
    internal fun clearForTests(context: Context) { prefs(context).edit().clear().commit() }

    // ---- planning (every re-arming) ----

    /**
     * Every alarm's notice set as its next ring ([rings], as armed) asks, at [now]; [config] null (no alarms rung on this
     * device, or no times): none. Returns the times notices are armed for (for the scheduler's wake-ups without exact
     * alarms).
     */
    internal fun apply(context: Context, config: WatchConfig?, rings: List<PlannedAlarm>, now: Instant): List<Instant> {
        val alerts = config?.alerts
        if (config != null && alerts != null) runCatching { reconcileSkips(context, config, alerts, now) }
            .onFailure { Log.e(TAG, "skip history failed", it) }
        val am = context.getSystemService(AlarmManager::class.java)
        val exact = AlertScheduler.canScheduleExact(context)
        // (Not for an alarm that is itself only a notification ("Notification" as its sound): it does not ring, and a
        // notice half an hour before a notice is noise. Its skip is still in the history.)
        val byId = if (config == null) emptyMap() else rings.filter { it.alarm.sound != com.noor.prayer.alerts.AlarmSound.NOTIFICATION }.associateBy { it.alarm.id }
        val armed = ArrayList<Instant>()
        // (15 December 2026) The lead time the user chose for every alarm (Samsung's "Upcoming alarm notification").
        val lead = AlarmPlanner.leadOf(alerts)
        synchronized(lock) {
            for (id in 1..PrayerAlarm.MAX) {
                val ring = byId[id]
                val alarm = alerts?.alarms?.firstOrNull { it.id == id && it.enabled }
                var shown = shown(context, id)
                if (shown != null) {
                    // (A "Skipped" notice stays while that ring is skipped and to come; a notice stays while its ring is the
                    // alarm's next. Anything else is about a ring that will not be, or not then: it goes.)
                    val stays = if (shown.skipped) alarm != null && alarm.skips(shown.date) && shown.atMs > now.toEpochMilli()
                        else ring != null && ring.date == shown.date && ring.at.toEpochMilli() == shown.atMs
                    // (15 December 2026: a notice posted earlier than the lead time chosen since, 30 minutes before a ring
                    // when it is now 5, goes, and comes again at its new time. A shorter time to go than a longer lead,
                    // 5 to 30, needs nothing: the notice is posted now below, as for an alarm made late.)
                    val early = stays && !shown.skipped && shown.boot != KEPT && ring != null && AlarmPlanner.headsUp(ring, now, lead) is AlarmPlanner.HeadsUp.At
                    if (!stays || early) { cancelNotice(context, id); setShown(context, id, null); shown = null }
                    // (The phone restarted since it was posted: it is gone from the shade; it comes back as it was.)
                    else if (shown.boot != KEPT && shown.boot != bootCount(context) && config != null) {
                        val r = if (shown.skipped) alarm?.let { AlarmPlanner.ringOf(config, alerts!!, id, shown.date) } else ring
                        // (A ring dismissed has nothing in the shade since 15 December 2026, nor after a restart.)
                        if (r != null && r.at.isAfter(now) && !shown.skipped) postNotice(context, config, r)
                        setShown(context, id, shown)
                    }
                }
                if (ring == null || (shown != null && shown.date == ring.date && shown.atMs == ring.at.toEpochMilli())) {
                    cancelAlarm(context, am, id); continue
                }
                when (val h = AlarmPlanner.headsUp(ring, now, lead)) {
                    AlarmPlanner.HeadsUp.None -> cancelAlarm(context, am, id)
                    AlarmPlanner.HeadsUp.Now -> {
                        cancelAlarm(context, am, id)
                        postNotice(context, config!!, ring)
                        setShown(context, id, Shown(ring.date, ring.at.toEpochMilli(), skipped = false))
                        if (!exact) Log.i(TAG, "alarm $id: notice posted without exact alarms (${ring.at}, now $now)")
                    }
                    is AlarmPlanner.HeadsUp.At -> {
                        arm(context, am, id, ring, h.at, exact)
                        armed += h.at
                    }
                }
            }
        }
        return armed
    }

    private fun alarmPending(context: Context, id: Int, ring: PlannedAlarm?, flag: Int): PendingIntent? {
        val intent = Intent(context, AlertReceiver::class.java).setAction(ACTION_UPCOMING).putExtra(AlertScheduler.EXTRA_ALARM, id)
        if (ring != null) intent.putExtra(AlertScheduler.EXTRA_DATE, ring.date.toString()).putExtra(AlertScheduler.EXTRA_AT, ring.at.toEpochMilli())
        return PendingIntent.getBroadcast(context, REQUEST_ALARM + id, intent, flag or PendingIntent.FLAG_IMMUTABLE)
    }

    private fun cancelAlarm(context: Context, am: AlarmManager?, id: Int) {
        alarmPending(context, id, null, PendingIntent.FLAG_NO_CREATE)?.let { pi -> runCatching { am?.cancel(pi) }; pi.cancel() }
    }

    /** A plain exact alarm (as the reminders'), not an alarm-clock one: Android's "next alarm" stays the alarm itself. */
    private fun arm(context: Context, am: AlarmManager?, id: Int, ring: PlannedAlarm, at: Instant, exact: Boolean) {
        val pi = alarmPending(context, id, ring, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
        runCatching {
            if (exact) am?.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
            else am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi)
        }.onFailure { runCatching { am?.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.toEpochMilli(), pi) } }
    }

    // ---- the notices ----

    internal fun noticeId(id: Int) = AlertNotifications.upcomingId(id)

    fun cancelNotice(context: Context, id: Int) { AlertNotifications.cancel(context, noticeId(id)) }

    private fun action(context: Context, action: String, request: Int, ring: PlannedAlarm): PendingIntent =
        PendingIntent.getBroadcast(context, request + ring.alarm.id,
            Intent(context, AlertReceiver::class.java).setAction(action).putExtra(AlertScheduler.EXTRA_ALARM, ring.alarm.id)
                .putExtra(AlertScheduler.EXTRA_DATE, ring.date.toString()).putExtra(AlertScheduler.EXTRA_AT, ring.at.toEpochMilli()),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** The alarm's name under the line: its label, and what it is ("Wake up · 30 minutes before Fajr"). */
    private fun name(text: AlertText, ring: PlannedAlarm): String =
        listOfNotNull(ring.alarm.label.trim().ifBlank { null }, text.alarmRelation(ring.alarm, ring.date)).joinToString(" · ")

    private fun builder(context: Context, title: String, body: String, ring: PlannedAlarm): NotificationCompat.Builder {
        val open = (context.alertHost?.alarmsIntent(context))?.let { i ->
            // (The flags and the number: see [AlertNotifications.contentIntent].)
            PendingIntent.getActivity(context, 305,
                i.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        } ?: AlertNotifications.contentIntent(context)
        return NotificationCompat.Builder(context, AlertNotifications.CHANNEL_UPCOMING)
            .setSmallIcon(context.alertHost?.notificationIcon ?: android.R.drawable.ic_lock_idle_alarm)
            .setColor(AlertNotifications.GOLD)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setContentIntent(open)
            // (It goes when the ring it names comes: then the alarm says the rest.)
            .setTimeoutAfter((ring.at.toEpochMilli() - AlertClock.nowMs()).coerceAtLeast(60_000L))
            // (The phone rings the alarms; the watch does not, so it never shows this either: as every alert of Minhad's.)
            .setLocalOnly(true)
    }

    /** "Upcoming alarm" · "5:30 AM · Wake up · 30 minutes before Fajr", with Dismiss (Samsung's); [refused]: [notice]. */
    internal fun postNotice(context: Context, config: WatchConfig, ring: PlannedAlarm, refused: Boolean = false) {
        AlertNotifications.ensureChannelsIfMissing(context)
        if (!AlertNotifications.canPost(context, AlertNotifications.CHANNEL_UPCOMING)) return
        runCatching { NotificationManagerCompat.from(context).notify(noticeId(ring.alarm.id), notice(context, config, ring, refused)) }
    }

    /** The notice itself ([postNotice]). [refused]: Dismiss was pressed and could not be saved; it says so first, the alarm will ring. */
    internal fun notice(context: Context, config: WatchConfig, ring: PlannedAlarm, refused: Boolean = false): android.app.Notification {
        val text = AlertText(context, config)
        val dismiss = NotificationCompat.Action.Builder(0, text.string(R.string.noor_alarm_dismiss), action(context, ACTION_SKIP, REQUEST_SKIP, ring))
            // (Unlocked first: the skip is written where the app keeps its alarms, which cannot be read before the
            // first unlock after a restart; and no one should dismiss an alarm from a locked phone in a pocket.)
            .setAuthenticationRequired(true).build()
        val body = body(text, ring)
        val said = if (refused) text.string(R.string.noor_upcoming_not_saved) else body
        return builder(context, text.string(R.string.noor_upcoming_alarm), said, ring)
            .setStyle(NotificationCompat.BigTextStyle().bigText(if (refused) said + "\n" + body else body))
            .addAction(dismiss)
            .build()
    }

    /** "5:30 AM · Wake up · 30 minutes before Fajr": when it rings, and its name. */
    private fun body(text: AlertText, ring: PlannedAlarm): String = text.time(ring.at) + " · " + name(text, ring)

    /** (0.37, no longer posted since 15 December 2026) "Skipped" · "Your 5:30 AM alarm won't ring today", with Undo. */
    internal fun postSkipped(context: Context, config: WatchConfig, ring: PlannedAlarm) {
        AlertNotifications.ensureChannelsIfMissing(context)
        if (!AlertNotifications.canPost(context, AlertNotifications.CHANNEL_UPCOMING)) return
        val text = AlertText(context, config)
        val body = com.noor.prayer.text.SpanishHour.set(text.string(R.string.noor_upcoming_skipped, text.time(ring.at)))
        val n = builder(context, text.string(R.string.noor_upcoming_skipped_title), body, ring)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body + "\n" + name(text, ring)))
            .addAction(0, text.string(R.string.noor_upcoming_undo), action(context, ACTION_UNDO, REQUEST_UNDO, ring))
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(noticeId(ring.alarm.id), n) }
    }

    // ---- the buttons ----

    private class Asked(val id: Int, val date: LocalDate, val atMs: Long)

    private fun asked(intent: Intent): Asked? {
        val id = intent.getIntExtra(AlertScheduler.EXTRA_ALARM, 0).takeIf { it in 1..PrayerAlarm.MAX } ?: return null
        val date = intent.getStringExtra(AlertScheduler.EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        return Asked(id, date, intent.getLongExtra(AlertScheduler.EXTRA_AT, 0L))
    }

    /** Keep: the notice goes; the alarm rings as set, and the notice does not come back for this ring. */
    internal fun keep(context: Context, intent: Intent) {
        val a = asked(intent) ?: return
        cancelNotice(context, a.id)
        synchronized(lock) { shown(context, a.id)?.takeIf { it.date == a.date && !it.skipped }?.let { setShown(context, a.id, it, KEPT) } }
    }

    /**
     * Dismiss (until 15 December 2026, Skip today): the ring the notice names ([Asked.date]) is skipped, if it is still to
     * come and the alarm still rings that day (it may have been turned off, deleted or rung meanwhile: then the notice
     * only goes). Only that ring: the alarm stays on, and its next day rings.
     *
     * (25 December 2026) The notice goes only once the skip is written; else it says that the alarm will ring. Until 0.37
     * it went without a word when the settings were not there for a moment, and the alarm rang: now the ring is looked up
     * in the copy kept with the alarms, by which it would ring too.
     */
    internal suspend fun skip(context: Context, intent: Intent) {
        val a = asked(intent) ?: return
        val host = context.alertHost ?: return
        if (!host.ringsAlarms) return
        AlertScheduler.exclusive {
            val config = AlertScheduler.configFor(context) ?: AlertScheduler.lockedConfig(context)
            val alerts = config?.alerts
            val now = AlertClock.now()
            val ring = if (config != null && alerts != null) AlarmPlanner.ringOf(config, alerts, a.id, a.date) else null
            if (config == null || ring == null || !ring.at.isAfter(now)) {
                cancelNotice(context, a.id)
                return@exclusive
            }
            if (!ring.alarm.skips(a.date)) {
                // (Said before it is written, so the history line written by the re-arming says where the skip came from.)
                prefs(context).edit().putString("v.${a.id}", a.date.toString()).apply()
                val ok = runCatching { host.setAlarmSkip(a.id, a.date, null, now.dayIn(config.zone)) }
                    .onFailure { Log.e(TAG, "skip of alarm ${a.id} could not be written", it) }.getOrDefault(false)
                if (!ok) {
                    prefs(context).edit().remove("v.${a.id}").apply(); Log.w(TAG, "alarm ${a.id}: skip not written")
                    postNotice(context, config, ring, refused = true)
                    return@exclusive
                }
                AlertScheduler.cancelSnooze(context, a.id)
            }
            // (Samsung's Dismiss: the notice goes; what was skipped is on the alarm's card, with Undo.)
            synchronized(lock) {
                setShown(context, a.id, Shown(a.date, ring.at.toEpochMilli(), skipped = true))
                cancelNotice(context, a.id)
            }
            AlertScheduler.rescheduleNow(context)
        }
    }

    /**
     * Undo (on "Skipped"): the skip is lifted while the ring is still to come, and the notice with Skip today comes back
     * (the re-arming posts it: the ring is again the alarm's next, less than 30 minutes away). Too late, it only goes.
     */
    internal suspend fun undo(context: Context, intent: Intent) {
        val a = asked(intent) ?: return
        val host = context.alertHost ?: return
        if (!host.ringsAlarms) return
        AlertScheduler.exclusive {
            val config = AlertScheduler.configFor(context)
            val alerts = config?.alerts
            val now = AlertClock.now()
            val ring = if (config != null && alerts != null) AlarmPlanner.ringOf(config, alerts, a.id, a.date) else null
            if (config == null || ring == null || !ring.at.isAfter(now)) {
                cancelNotice(context, a.id)
                synchronized(lock) { if (shown(context, a.id)?.date == a.date) setShown(context, a.id, null) }
                return@exclusive
            }
            if (ring.alarm.skips(a.date)) {
                val ok = runCatching { host.setAlarmSkip(a.id, null, a.date, now.dayIn(config.zone)) }
                    .onFailure { Log.e(TAG, "undo of alarm ${a.id} could not be written", it) }.getOrDefault(false)
                if (!ok) { Log.w(TAG, "alarm ${a.id}: undo not written"); return@exclusive }
            }
            synchronized(lock) { setShown(context, a.id, null); cancelNotice(context, a.id) }
            AlertScheduler.rescheduleNow(context)
        }
    }

    // ---- the history ----

    /**
     * Each skip of an alarm's ring still to come is a line in the alert history, written once, whichever way it was set
     * (the notice, the list); a skip lifted before its ring while the alarm is still on (Undo, or the alarm edited)
     * becomes "skip undone", so the history never says a ring was skipped that then rang. One turned off or deleted while
     * skipped keeps its line (its ring did not sound), with why. Run at every re-arming, which every change of the alarms
     * brings.
     */
    private fun reconcileSkips(context: Context, config: WatchConfig, alerts: com.noor.prayer.alerts.AlertSettings, now: Instant) {
        val p = prefs(context)
        val nowMs = now.toEpochMilli()
        for (id in 1..PrayerAlarm.MAX) {
            val logged = p.getString("s.$id", null)?.split('|')?.let { f ->
                runCatching { Triple(LocalDate.parse(f[0]), f[1].toLong(), f[2].toLong()) }.getOrNull()
            }
            val alarm = alerts.alarms.firstOrNull { it.id == id }
            val skipped = alarm?.skipDate?.takeIf { alarm.enabled }
            if (logged != null && logged.first != skipped) {
                val (_, atMs, recordId) = logged
                if (atMs > nowMs) {
                    val why = when {
                        alarm == null -> "the alarm was deleted before its ring"
                        !alarm.enabled -> "the alarm was turned off before its ring"
                        else -> null
                    }
                    AlertLog.update(context, recordId) { r ->
                        if (why == null) r.copy(outcome = AlertOutcome.ALARM_SKIP_UNDONE, detail = listOfNotNull(r.detail, "skip lifted at ${Instant.ofEpochMilli(nowMs)} (Undo, or the alarm changed)").joinToString("; "))
                        else r.copy(detail = listOfNotNull(r.detail, why).joinToString("; "))
                    }
                }
                p.edit().remove("s.$id").apply()
            }
            if (skipped == null || alarm == null || (logged != null && logged.first == skipped)) continue
            val prayerAt = config.day(skipped).instant(alarm.prayer) ?: continue
            val ringAt = prayerAt.plus(alarm.offset)
            // (A skip of a ring already gone by says nothing new: never written.)
            if (!ringAt.isAfter(now)) continue
            val viaNotice = p.getString("v.$id", null) == skipped.toString()
            val text = AlertText(context, config)
            val record = AlertDispatcher.recordFor(context, alarm.prayer, false, ringAt.toEpochMilli(), nowMs, AlertOutcome.ALARM_SKIPPED,
                detail = if (viaNotice) "dismissed from its upcoming-alarm notification" else "skipped in the alarms list")
                .copy(id = -(nowMs * 32 + id), alarm = text.alarmTitle(alarm, skipped))
            AlertLog.add(context, record)
            p.edit().putString("s.$id", "$skipped|${ringAt.toEpochMilli()}|${record.id}").remove("v.$id").apply()
        }
    }

    private const val TAG = "NoorAlert"
}
