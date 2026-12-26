package com.noor.alerts

import android.app.ForegroundServiceStartNotAllowedException
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.util.Log
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.FireDecision
import com.noor.prayer.alerts.PrayerAlert
import com.noor.prayer.geo.dayIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.time.LocalDate

internal val alertScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

/** A prayer alarm (or a test alarm) fired. */
class AlertReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val firedAt = AlertClock.nowMs()
        // (0.35) Nothing of Minhad's sounds in a process that is only now receiving: an alarm volume left changed is put back.
        runCatching { AlarmVolume.recover(app) }
        // (25 December 2026) The spare alarm under a ring that Android cut short, not a ring of its own: nothing is armed again.
        if (intent.action == RingNet.ACTION) { RingNet.fired(app, intent); return }
        val pending = goAsync()
        // (0.17: the user's alarms are neither a prayer alert nor in its history, like the reminders.)
        val alarm = intent.action == AlertScheduler.ACTION_ALARM || intent.action == AlertScheduler.ACTION_ALARM_DISMISS
        // (0.36: nor is a wake-up, which only re-arms, below.)
        // (0.37: nor an alarm's notice before it rings, or its buttons.)
        val reminder = intent.action == AlertScheduler.ACTION_REMIND || intent.action == AlertScheduler.ACTION_REARM || alarm ||
            UpcomingAlarms.handles(intent.action)
        // (0.36) A reminder being delivered is no longer waiting to be: the re-arming below plans its next.
        if (intent.action == AlertScheduler.ACTION_REMIND) prayerOf(intent)?.let { p -> dateOf(intent)?.let { d ->
            runCatching { AlertStore.claimReminder(app, p, intent.getBooleanExtra(AlertScheduler.EXTRA_AFTER, false), d) } } }
        // (0.22: a prayer alarm being delivered is marked at once, before anything else can run, so a reschedule meanwhile
        // (the app starting, a setting saved) neither arms it again nor counts it as lost.)
        val firing = if (intent.action == AlertScheduler.ACTION_FIRE) prayerOf(intent)?.let { p -> dateOf(intent)?.let { p to it } } else null
        firing?.let { (p, d) -> AlertStore.begin(p, d) }
        // (0.33: so is one of the user's alarms, the same way: [AlertScheduler] keeps one that is due and not delivered.
        // A snoozed or a tried alarm is not one of those armed for the day.)
        val ringing = if (intent.action == AlertScheduler.ACTION_ALARM && !intent.getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) &&
            !intent.hasExtra(AlertScheduler.EXTRA_ALARM_TEXT)) intent.getIntExtra(AlertScheduler.EXTRA_ALARM, 0).takeIf { it != 0 } else null
        // (Marked at once, as the prayer's: a ring delivered a second time, armed again in the moment it was due, is not rung again.)
        val again = ringing != null && runCatching { !AlertStore.claimAlarm(app, ringing, intent.getStringExtra(AlertScheduler.EXTRA_DATE), intent.getLongExtra(AlertScheduler.EXTRA_AT, 0L),
            intent.getStringExtra(AlertScheduler.EXTRA_RULE), intent.getStringExtra(AlertScheduler.EXTRA_PLACE)) }.getOrDefault(false)
        // (0.35 bug hunt) A snooze too, here, before anything else can run: one that is not the snooze kept for its slot
        // (dismissed, replaced, or delivered a second time by a re-arming in this moment) does not ring.
        val staleSnooze = intent.action == AlertScheduler.ACTION_ALARM && intent.getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) &&
            runCatching { !AlertScheduler.claimSnooze(app, if (intent.hasExtra(AlertScheduler.EXTRA_ALARM_TEXT)) 0 else intent.getIntExtra(AlertScheduler.EXTRA_ALARM, 0),
                intent.getLongExtra(AlertScheduler.EXTRA_AT, 0L)) }.getOrDefault(false)
        alertScope.launch {
            try {
                when (intent.action) {
                    AlertScheduler.ACTION_REMIND -> remind(app, intent, firedAt)
                    AlertScheduler.ACTION_ALARM -> if (!again && !staleSnooze) alarm(app, intent, firedAt)
                    AlertScheduler.ACTION_ALARM_DISMISS -> AlertScheduler.cancelSnooze(app, intent.getIntExtra(AlertScheduler.EXTRA_ALARM, 0))
                    // (0.36) A wake-up without exact alarms: the re-arming in `finally` is all it is for.
                    AlertScheduler.ACTION_REARM -> Unit
                    // (0.37) An alarm's notice is due: the re-arming in `finally` posts it ([UpcomingAlarms.apply]), from
                    // the times and alarms as they are now, so a notice of a ring changed meanwhile never shows.
                    UpcomingAlarms.ACTION_UPCOMING -> Unit
                    UpcomingAlarms.ACTION_SKIP -> UpcomingAlarms.skip(app, intent)
                    UpcomingAlarms.ACTION_UNDO -> UpcomingAlarms.undo(app, intent)
                    UpcomingAlarms.ACTION_KEEP -> UpcomingAlarms.keep(app, intent)
                    else -> handle(app, intent, firedAt)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Alert failed", e)
                // A reminder is only a notification; the alert history is for the prayer alerts themselves.
                if (!reminder) runCatching { AlertDispatcher.record(app, intent, firedAt, AlertOutcome.FAILED, detail = "${e.javaClass.simpleName}: ${e.message}") }
            } finally {
                firing?.let { (p, d) -> AlertStore.end(p, d) }
                runCatching { AlertScheduler.reschedule(app) }
                if (!reminder) runCatching { app.alertHost?.onPrayerAlarm(app) }
                pending.finish()
            }
        }
    }

    /** 0.9.9: a reminder before a prayer ("Asr in 15 minutes"), re-checked against the current times and choices. */
    private suspend fun remind(context: Context, intent: Intent, firedAt: Long) {
        val prayer = intent.getStringExtra(AlertScheduler.EXTRA_PRAYER)?.let { n -> Prayer.entries.firstOrNull { it.name == n } } ?: return
        val date = intent.getStringExtra(AlertScheduler.EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
        val host = context.alertHost ?: return
        val config = configAtRing(context).first ?: return
        val alerts = config.alerts ?: return
        // 0.16: or a reminder after it (the iqamah).
        val after = intent.getBooleanExtra(AlertScheduler.EXTRA_AFTER, false)
        val due = (if (after) AlertPlanner.onAfter(config, alerts, host.alertDevice, prayer, date, Instant.ofEpochMilli(firedAt))
        else AlertPlanner.onRemind(config, alerts, host.alertDevice, prayer, date, Instant.ofEpochMilli(firedAt))) ?: return
        // (25 December 2026) Shown, so not again when the prayer's time then moves later ([AlertStore.hasReminded]).
        val lead = (if (after) alerts.alert(prayer).afterMinutes else alerts.beforeOf(prayer)).toLong()
        runCatching { AlertStore.reminded(context, prayer, after, date, due.at.plusSeconds((if (after) lead else -lead) * 60), lead, AlertStore.placeKey(config)) }
        AlertNotifications.postReminder(context, config, due)
    }

    /**
     * 0.17: one of the user's alarms (before or after a prayer), checked again against the current times and choices;
     * or it rings again after Snooze; or it is being tried.
     */
    private suspend fun alarm(context: Context, intent: Intent, firedAt: Long) {
        val id = intent.getIntExtra(AlertScheduler.EXTRA_ALARM, 0)
        val text = intent.getStringExtra(AlertScheduler.EXTRA_ALARM_TEXT)
        val snoozed = intent.getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false)
        // (Claimed, and so forgotten, as it was delivered: onReceive. 0.36: its "Snoozed until …" note goes first of all;
        // until 0.35 this came after the returns below, so a snooze whose times could not be read left its note, ongoing,
        // with nothing to take it away. The slot as onReceive's claim has it: a tried alarm's is 0.)
        if (snoozed) AlertNotifications.cancel(context, AlertNotifications.snoozedId(if (text != null) 0 else id))
        val date = intent.getStringExtra(AlertScheduler.EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
        val host = context.alertHost ?: return
        val config = configAtRing(context).first ?: return
        val alerts = config.alerts ?: AlertSettings()
        val now = Instant.ofEpochMilli(firedAt)
        val tried = text?.let { PrayerAlarm.decode(it) }
        if (snoozed) {
            // (A snooze that comes long after its time, the phone having been off, wakes no one. 0.36: but it says so,
            // as an alarm missed, unless it was turned off, deleted or skipped meanwhile, or is a tried one.)
            val due = intent.getLongExtra(AlertScheduler.EXTRA_AT, firedAt)
            val late = firedAt - due
            if (late > AlarmPlanner.MAX_LATENESS.toMillis()) {
                if (tried == null && late <= AlarmPlanner.MISSED_LIMIT.toMillis()) alerts.alarms.firstOrNull { it.id == id && it.enabled && !it.skips(date) }?.let { a ->
                    AlarmDispatcher.missed(context, config, PlannedAlarm(a, date, config.day(date).instant(a.prayer) ?: Instant.ofEpochMilli(due), Instant.ofEpochMilli(due)), firedAt)
                }
                return
            }
        }
        val planned = when {
            // (0.22: tried today at the place, not on the phone's own date.)
            tried != null && !snoozed -> now.dayIn(config.zone).let { d -> PlannedAlarm(tried, d, config.day(d).instant(tried.prayer) ?: now, now) }
            tried != null -> PlannedAlarm(tried, date, config.day(date).instant(tried.prayer) ?: now, now)
            // (Snoozed: it rings again unless it was turned off or deleted meanwhile, or (0.35) that day's ring skipped.)
            snoozed -> alerts.alarms.firstOrNull { it.id == id && it.enabled && !it.skips(date) }?.let { a -> PlannedAlarm(a, date, config.day(date).instant(a.prayer) ?: now, now) }
            else -> AlarmPlanner.onFire(config, alerts, id, date, now) ?: run {
                // (0.36) More than ten minutes late (the phone off or asleep, an inexact alarm): not rung, but said, with
                // the history, as a prayer's late alarm is. Until 0.35 it vanished without a word.
                val missed = AlarmPlanner.missed(config, alerts, id, date, now)
                if (missed != null) AlarmDispatcher.missed(context, config, missed, firedAt)
                // (25 December 2026) Its prayer moved later in that very moment: it is armed again for its new time.
                else runCatching { AlertStore.unclaimAlarm(context, id) }
                null
            }
        } ?: return
        // (15 December 2026) How many times this ring has been snoozed: Samsung's Repeat ([PrayerAlarm.canSnooze]).
        AlarmDispatcher.ring(context, config, alerts, planned, tried = text.takeIf { tried != null },
            snoozes = if (snoozed) intent.getIntExtra(AlertScheduler.EXTRA_SNOOZE_COUNT, 0) else 0)
    }

    /**
     * (25 December 2026) The times and choices for what is due this moment: the settings; or, where they are not there
     * though Minhad is set up (their file damaged, or away just then), the copy kept with the alarms, with a word on it for
     * the history. Until then the prayer passed in silence. (Settings that are there decide alone: off stays off.)
     */
    private suspend fun configAtRing(context: Context): Pair<WatchConfig?, String?> {
        AlertScheduler.configFor(context)?.let { return it to null }
        val copy = AlertScheduler.lockedConfig(context) ?: return null to null
        return copy to "the settings were not there: from the copy kept with the alarms".also { Log.w(TAG, it) }
    }

    private suspend fun handle(context: Context, intent: Intent, firedAt: Long) {
        val prayer = prayerOf(intent) ?: return
        val date0 = dateOf(intent) ?: return
        val host = context.alertHost
        val (config, remark) = configAtRing(context)
        val alerts = config?.alerts
        if (host == null || config == null || alerts == null) {
            AlertDispatcher.record(context, intent, firedAt, AlertOutcome.NO_SETTINGS); return
        }
        if (intent.action == AlertScheduler.ACTION_TEST) {
            val at = Instant.ofEpochMilli(intent.getLongExtra(AlertScheduler.EXTRA_AT, firedAt))
            // (0.22: the place's date, not the phone's: Jumu'ah, and the voice of the day, are the place's.)
            val date = at.dayIn(config.zone)
            AlertDispatcher.dispatch(context, config, alerts, prayer, date, at, alerts.alert(prayer).copy(enabled = true), test = true, firedAtMs = firedAt, remark = remark)
            return
        }
        // (0.33 bug hunt) One prayer alarm is looked at and marked at a time. Two deliveries of the same alarm at once
        // (Android delivering it just as a re-arming put it back at its own, past, time: both arrive within the same
        // moment) each read "not dealt with yet" before either had marked it, and the Adhan was started twice: it began
        // again a moment after it began, with two entries in the history, the first never closed.
        val decision = deciding.withLock {
            // 0.22: a prayer of a day already dealt with is never called again (the clock put back, an alarm armed twice).
            // (0.33: at the time it has now; one much later at another place is another prayer time, AlertStore.SAME_PRAYER_MS.)
            val place = AlertStore.placeKey(config)
            // (Alerts audit, 16 December 2026) Not a mark made by a clock that ran ahead ([AlertStore.forgetImpossible]).
            AlertStore.forgetImpossible(context, config, firedAt)
            if (AlertStore.isHandled(context, prayer, date0, config.day(date0).instant(prayer), place)) return
            AlertPlanner.onFire(config, alerts, host.alertDevice, prayer, date0, Instant.ofEpochMilli(firedAt)).also { d ->
                when (d) {
                    is FireDecision.Alert -> AlertStore.markHandled(context, d.prayer, d.date, d.at, place)
                    is FireDecision.Late -> AlertStore.markHandled(context, d.prayer, d.date, d.at, place)
                    FireDecision.Skip -> Unit
                }
            }
        }
        when (val d = decision) {
            is FireDecision.Alert -> AlertDispatcher.dispatch(context, config, alerts, d.prayer, d.date, d.at, d.alert, test = false, firedAtMs = firedAt, remark = remark)
            is FireDecision.Late -> {
                AlertNotifications.postLate(context, config, d.prayer, d.date, d.at)
                AlertDispatcher.record(context, intent, firedAt, AlertOutcome.LATE, dueAtMs = d.at.toEpochMilli(), detail = remark)
            }
            // Moved, turned off or moved to the other device since the alarm was armed: nothing is due, nothing to record.
            // (Its alarm is done with: the next reschedule plans afresh, at the new time if it moved later.)
            FireDecision.Skip -> AlertStore.clearArmed(context, prayer, date0)
        }
    }

    private companion object {
        const val TAG = "NoorAlert"
        /** (0.33) One prayer alarm decided at a time ([handle]). */
        val deciding = kotlinx.coroutines.sync.Mutex()
        fun prayerOf(intent: Intent): Prayer? = intent.getStringExtra(AlertScheduler.EXTRA_PRAYER)?.let { n -> Prayer.entries.firstOrNull { it.name == n } }
        fun dateOf(intent: Intent): LocalDate? = intent.getStringExtra(AlertScheduler.EXTRA_DATE)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
    }
}

/** Restart, app update, clock or time-zone change, or exact-alarm permission granted: re-arm everything. */
class SystemEventsReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val pending = goAsync()
        alertScope.launch {
            // (0.32 bug hunt: a failure is caught, as AlertReceiver does: uncaught in this scope it ended the process.)
            try { runCatching { AlertScheduler.reschedule(app) }.onFailure { android.util.Log.e("NoorAlert", "re-arming after a system event failed", it) } }
            finally { pending.finish() }
        }
    }
}

/** Turns one due alert into sound, vibration and notification, respecting the device's state and the user's choices. */
internal object AlertDispatcher {

    /** Why an audible alert cannot sound. */
    enum class Quiet {
        /** Do Not Disturb is on and the user chose to stay quiet then. */
        DND,
        /** The ringer is on silent or vibrate and the user chose to stay quiet then. */
        RINGER_SILENT,
        IN_CALL,
        NO_NOTIFICATIONS,
        /** Do Not Disturb is set to block alarms as well ("total silence", or alarms not allowed). */
        DND_BLOCKS_ALARMS,
    }

    fun quietReason(context: Context, alerts: AlertSettings): Quiet? {
        val nm = context.getSystemService(NotificationManager::class.java)
        val am = context.getSystemService(AudioManager::class.java)
        if (am != null && (am.mode == AudioManager.MODE_IN_CALL || am.mode == AudioManager.MODE_IN_COMMUNICATION)) return Quiet.IN_CALL
        if (!AlertNotifications.canPost(context, AlertNotifications.CHANNEL_ADHAN)) return Quiet.NO_NOTIFICATIONS
        if (alerts.quietWhenSilent) {
            if (nm != null && nm.currentInterruptionFilter > NotificationManager.INTERRUPTION_FILTER_ALL) return Quiet.DND
            if (am != null && am.ringerMode != AudioManager.RINGER_MODE_NORMAL) return Quiet.RINGER_SILENT
        } else if (nm != null && dndBlocksAlarms(nm)) {
            // The Adhan plays like an alarm, so vibrate and silent do not stop it, but a Do Not Disturb that blocks alarms
            // mutes the alarm stream: playing would show a "playing" notification with no sound. Say so instead.
            return Quiet.DND_BLOCKS_ALARMS
        }
        return null
    }

    /**
     * True when Do Not Disturb is on in a mode that does not let alarms through. (25 December 2026: by the rules in force
     * now, Android 11 and later. A schedule or a mode (Bedtime, Sleeping) has rules of its own, and until then the
     * phone's default ones were read: an Adhan was left silent though the mode lets alarms through, or was "played" on
     * a stream Android had muted.)
     */
    fun dndBlocksAlarms(nm: NotificationManager): Boolean = when (nm.currentInterruptionFilter) {
        NotificationManager.INTERRUPTION_FILTER_NONE -> true
        NotificationManager.INTERRUPTION_FILTER_PRIORITY -> Build.VERSION.SDK_INT >= 28 && runCatching {
            val rules = (if (Build.VERSION.SDK_INT >= 30) nm.consolidatedNotificationPolicy else null) ?: nm.notificationPolicy
            rules.priorityCategories and NotificationManager.Policy.PRIORITY_CATEGORY_ALARMS == 0
        }.getOrDefault(false)
        else -> false
    }

    /** A history entry with this device's state now (exact alarms, alarm volume, ringer). */
    fun recordFor(context: Context, prayer: Prayer?, test: Boolean, dueAtMs: Long, firedAtMs: Long, outcome: AlertOutcome,
                  sound: String? = null, detail: String? = null): AlertRecord {
        val am = context.getSystemService(AudioManager::class.java)
        return AlertRecord(
            id = firedAtMs * 16 + (prayer?.ordinal ?: 15),
            prayer = prayer, test = test, dueAtMs = dueAtMs, firedAtMs = firedAtMs, outcome = outcome, sound = sound,
            exactAlarms = AlertScheduler.canScheduleExact(context),
            alarmVolumePercent = Math.round(AlertPlayer.alarmVolume(context) * 100),
            ringerMode = am?.ringerMode ?: -1,
            detail = detail,
        )
    }

    /** Records an alert that ended before a prayer could be chosen (no settings, late, crash) straight from the alarm. */
    fun record(context: Context, intent: Intent, firedAtMs: Long, outcome: AlertOutcome, dueAtMs: Long? = null, detail: String? = null) {
        val prayer = intent.getStringExtra(AlertScheduler.EXTRA_PRAYER)?.let { n -> Prayer.entries.firstOrNull { it.name == n } }
        val due = dueAtMs ?: intent.getLongExtra(AlertScheduler.EXTRA_AT, firedAtMs)
        AlertLog.add(context, recordFor(context, prayer, intent.action == AlertScheduler.ACTION_TEST, due, firedAtMs, outcome, detail = detail))
    }

    fun dispatch(context: Context, config: WatchConfig, alerts: AlertSettings, prayer: Prayer, date: LocalDate, at: Instant,
                 alert: PrayerAlert, test: Boolean, firedAtMs: Long = AlertClock.nowMs(), remark: String? = null) {
        // ([remark]: where the settings came from, for the history's details.)
        fun noted(detail: String?) = listOfNotNull(remark, detail).joinToString("; ").ifEmpty { null }
        AlertNotifications.ensureChannels(context)
        // The prayer has come: its reminder has done its job.
        AlertNotifications.cancelReminder(context, prayer)
        val text = AlertText(context, config)
        val title = text.title(prayer, date)
        // (25 December 2026) A test says so before anything else on its line, so also folded and as it comes down over an app:
        // "Time for Asr" at a time that is not Asr's was taken for the prayer. A real alert's line is as it was.
        val plain = text.body(prayer, at)
        val body = if (test) "${text.string(R.string.noor_alert_test_note)} · $plain" else plain
        val id = AlertNotifications.idFor(prayer)
        val chosen = alert.soundId ?: alert.mode.name
        fun log(outcome: AlertOutcome, detail: String? = null): AlertRecord =
            recordFor(context, prayer, test, at.toEpochMilli(), firedAtMs, outcome, chosen, noted(detail)).also { AlertLog.add(context, it) }
        fun notes(vararg n: String?) = listOfNotNull(*n).joinToString("\n").ifEmpty { null }
        // (0.22: the prayer's notification goes when the next prayer begins, at most 90 minutes; a test's stays 90.)
        val nextAtMs = if (test) 0L else AlertNotifications.nextPrayerAt(config, at)?.toEpochMilli() ?: 0L
        fun stays() = AlertNotifications.prayerNoteStays(nextAtMs)

        // (25 December 2026) What Android does not show (notifications refused, or this category turned off) is not in the
        // history as shown.
        fun shown(channel: String, outcome: AlertOutcome) = if (AlertNotifications.canPost(context, channel)) outcome else AlertOutcome.NO_NOTIFICATIONS
        when (alert.mode) {
            AlertMode.NOTIFICATION -> {
                AlertNotifications.post(context, id, AlertNotifications.CHANNEL_NOTIFY, title, body, at, null, stays())
                log(shown(AlertNotifications.CHANNEL_NOTIFY, AlertOutcome.NOTIFICATION)); return
            }
            AlertMode.SILENT -> {
                AlertNotifications.post(context, id, AlertNotifications.CHANNEL_SILENT, title, body, at, null, stays())
                log(shown(AlertNotifications.CHANNEL_SILENT, AlertOutcome.SILENT)); return
            }
            else -> Unit
        }

        val quiet = quietReason(context, alerts)
        if (quiet != null) {
            if (quiet == Quiet.NO_NOTIFICATIONS) {
                // Nothing can be shown, so nothing may play either: a sound must always have a Stop button.
                log(AlertOutcome.NO_NOTIFICATIONS); return
            }
            val (note, outcome) = when (quiet) {
                Quiet.DND -> R.string.noor_alert_quiet_dnd to AlertOutcome.QUIET_BY_CHOICE
                Quiet.RINGER_SILENT -> R.string.noor_alert_quiet_ringer to AlertOutcome.QUIET_BY_CHOICE
                Quiet.IN_CALL -> R.string.noor_alert_quiet_call to AlertOutcome.IN_CALL
                Quiet.DND_BLOCKS_ALARMS -> R.string.noor_alert_dnd_blocks_alarms to AlertOutcome.DND_BLOCKS_ALARMS
                Quiet.NO_NOTIFICATIONS -> error("handled above")
            }
            val am = context.getSystemService(AudioManager::class.java)
            // Silent ringer still means "vibrate" when the user set the phone to vibrate and wants vibration.
            if (quiet == Quiet.RINGER_SILENT && alert.vibrate && am?.ringerMode == AudioManager.RINGER_MODE_VIBRATE) AdhanService.vibrate(context)
            AlertNotifications.post(context, id, AlertNotifications.CHANNEL_SILENT, title, body, at, text.string(note), stays())
            log(outcome); return
        }

        val custom = CustomSounds(context)
        val library = SoundLibrary.get(context)
        // 0.22: before the first unlock after a restart the user's own recordings (in the app's credential-protected files)
        // cannot be read: the default Adhan of the prayer plays, and the notification and the history say why.
        val locked = alert.mode == AlertMode.CUSTOM && !AlertStore.unlocked(context)
        val lockedNote = if (locked) text.string(R.string.noor_alert_sub_locked) else null
        val resolved = library.resolve(prayer, if (locked) alert.copy(mode = if (prayer == Prayer.SHURUQ) AlertMode.SOUND else AlertMode.ADHAN, soundId = null) else alert,
            custom, alerts.favourites, date)
        val isAdhan = alert.mode == AlertMode.ADHAN || alert.mode == AlertMode.ADHAN_SHORT
        if (resolved == null) {
            // No sound file at all on this device: the backup Adhan (played by Android) is still better than nothing.
            if (isAdhan) {
                AlertNotifications.postBackup(context, id, title, body, at, text.string(R.string.noor_alert_fallback_played), stays())
                log(AlertOutcome.BACKUP_SOUND, "no sound file")
            } else {
                AlertNotifications.post(context, id, AlertNotifications.CHANNEL_NOTIFY, title, body, at, text.string(R.string.noor_alert_failed), stays())
                log(AlertOutcome.FAILED, "no sound file")
            }
            return
        }
        val detail = notes(describe(text, resolved), substitutionNote(text, resolved.substitution), lockedNote)
        // For "Random from favourites", the history names the recording that actually plays.
        val record = log(AlertOutcome.STARTING, if (locked) "before the first unlock: own recording unreadable, the default Adhan played" else null).let { r -> resolved.entry?.id?.takeIf { com.noor.prayer.alerts.SoundIds.isRandom(alert.soundId) }
            ?.let { picked -> r.copy(sound = picked).also { AlertLog.add(context, it) } } ?: r }
        val req = PlayRequest(id, title, body, at.toEpochMilli(), detail, text.string(R.string.noor_alert_stop), resolved.source,
            // (0.26: the prayer's own rise, "Start softly"; 0, the default, is full volume from the first second.)
            alert.volumePercent, alert.gradualSeconds, alert.maxSeconds, alert.vibrate, keepNotification = true,
            logId = record.id, fallback = library.emergencySource(resolved.source),
            fallbackNote = text.string(R.string.noor_alert_fallback_played), failedNote = text.string(R.string.noor_alert_failed),
            nextPrayerAtMs = nextAtMs, screenBody = plain)
        try {
            AdhanService.start(context, req)
        } catch (e: Exception) {
            // Android 12+ refuses to start playback from the background when the alarm was not exact (no permission).
            val blocked = Build.VERSION.SDK_INT >= 31 && e is ForegroundServiceStartNotAllowedException
            val why = noted("${e.javaClass.simpleName}: ${e.message}")
            if (isAdhan) {
                // Android itself plays the short Adhan of the backup channel, which needs no permission to start.
                AlertNotifications.postBackup(context, id, title, body, at, text.string(R.string.noor_alert_backup_played), stays())
                AlertLog.update(context, record.id) { it.copy(outcome = AlertOutcome.BACKUP_SOUND, detail = why) }
            } else {
                AlertNotifications.post(context, id, AlertNotifications.CHANNEL_NOTIFY, title, body, at,
                    if (blocked) text.string(R.string.noor_alert_blocked_background) else text.string(R.string.noor_alert_failed), stays())
                AlertLog.update(context, record.id) { it.copy(outcome = AlertOutcome.FAILED, detail = why) }
            }
        }
    }

    private fun describe(text: AlertText, r: ResolvedSound): String? = when {
        r.customName != null -> r.customName
        r.entry == null -> null
        // (Polish hunt, 16 December 2026) In the user's language: the library names its sounds in English and Arabic only.
        else -> SoundNames.label(text, r.entry, r.short)
    }

    private fun substitutionNote(text: AlertText, s: Substitution?): String? = when (s) {
        null -> null
        Substitution.FULL_NOT_ON_DEVICE -> text.string(R.string.noor_alert_sub_full)
        Substitution.NO_FULL_RECORDING -> text.string(R.string.noor_alert_sub_no_full)
        Substitution.CUSTOM_MISSING -> text.string(R.string.noor_alert_sub_custom)
        Substitution.SOUND_MISSING -> text.string(R.string.noor_alert_sub_sound)
        Substitution.FAJR_ADHAN_OUTSIDE_FAJR -> text.string(R.string.noor_alert_sub_fajr)
    }
}

/** 0.17: turns one of the user's alarms into a ringing alarm (or, for a notification-only alarm, a notification). */
internal object AlarmDispatcher {
    fun ring(context: Context, config: WatchConfig, alerts: AlertSettings, p: PlannedAlarm, tried: String? = null, snoozes: Int = 0) {
        AlertNotifications.ensureChannels(context)
        val text = AlertText(context, config)
        val a = p.alarm
        val title = text.alarmTitle(a, p.date)
        val body = text.alarmBody(a, p.date, p.prayerAt)
        // (0.35 bug hunt: a tried alarm's notes have a slot of their own, 0, as its snooze has: a new alarm being tried
        // carries the last id, 20, and its notes took the place of the saved alarm 20's.)
        val slot = if (tried != null) 0 else a.id
        val id = AlertNotifications.alarmId(slot)
        // (0.37) The ring has come: its notice ("Alarm at 5:30 AM") has done its job.
        if (tried == null) UpcomingAlarms.cancelNotice(context, a.id)
        // (0.22: every note of an alarm before a prayer goes when the prayer begins, not only a notification-only one's.)
        val stays = noteStays(p, tried != null)
        if (a.sound == AlarmSound.NOTIFICATION) { AlertNotifications.postAlarmNote(context, slot, title, body, p.at, stays); return }
        // (0.35 bug hunt) Until when a call puts this ring off rather than ending it: an hour after its own time (a saved
        // alarm's; a tried one is not put off). 0: never.
        val callUntil = if (tried != null) 0L else p.prayerAt.plus(a.offset).toEpochMilli() + AlertScheduler.CALL_SNOOZE_LIMIT_MS

        // An Adhan sounding now is never cut short by an alarm: the alarm comes as a notification with the phone's sound.
        if (AdhanService.nowPlaying.value?.let { it.alarmId == 0 } == true) {
            AlertNotifications.post(context, id, AlertNotifications.CHANNEL_NOTIFY, title, body, p.at, timeoutMs = stays); return
        }
        // The Adhan's rules, as an alarm clock has them: never during a call, never without a notification to stop it,
        // not when Do Not Disturb blocks alarms; but the phone on vibrate or silent does not stop it (the Adhan's
        // "quiet in silent mode" is the Adhan's own choice, not the alarms').
        when (val quiet = AlertDispatcher.quietReason(context, alerts.copy(quietWhenSilent = false))) {
            null -> Unit
            AlertDispatcher.Quiet.NO_NOTIFICATIONS -> {
                // (0.35 bug hunt) Nothing can ring without its Stop. Where only the "Adhan" category (the one an alarm
                // rings under) is turned off, a plain notification says so; with every notification blocked nothing
                // can be shown at all (the Adhan tab says so, in red).
                Log.w("NoorAlert", "Alarm ${a.id} could not ring: notifications are blocked")
                AlertNotifications.post(context, id, AlertNotifications.CHANNEL_NOTIFY, title, body, p.at, text.string(R.string.noor_alarm_failed_channel), stays)
                return
            }
            // (0.35 bug hunt) A call: an alarm is put off for a few minutes, not dropped (until 0.34 one silent note, and no
            // wake-up after a call before Fajr, or with a call app that leaves the phone "in a call"). The Adhan keeps its
            // rule: never during a call.
            AlertDispatcher.Quiet.IN_CALL -> if (AlertClock.nowMs() < callUntil) {
                AlertNotifications.cancel(context, id)
                AlertScheduler.snoozeAlarm(context, slot, a.id, p.date.toString(), AlertScheduler.CALL_SNOOZE_MINUTES, title, null, byCall = true, count = snoozes)
                return
            } else {
                AlertNotifications.post(context, id, AlertNotifications.CHANNEL_SILENT, title, body, p.at, text.string(R.string.noor_alert_quiet_call), stays)
                return
            }
            else -> {
                val am = context.getSystemService(AudioManager::class.java)
                if (quiet == AlertDispatcher.Quiet.RINGER_SILENT && a.vibrate && am?.ringerMode == AudioManager.RINGER_MODE_VIBRATE) AdhanService.vibrate(context)
                val note = when (quiet) {
                    AlertDispatcher.Quiet.DND -> R.string.noor_alert_quiet_dnd
                    AlertDispatcher.Quiet.RINGER_SILENT -> R.string.noor_alert_quiet_ringer
                    AlertDispatcher.Quiet.IN_CALL -> R.string.noor_alert_quiet_call
                    else -> R.string.noor_alert_dnd_blocks_alarms
                }
                AlertNotifications.post(context, id, AlertNotifications.CHANNEL_SILENT, title, body, p.at, text.string(note), stays)
                return
            }
        }

        val phone = phoneAlarmSound(context)
        val own = if (a.sound == AlarmSound.CUSTOM) a.customId?.let { cid -> CustomSounds(context).let { c -> c.get(cid)?.let { c.file(it) } } } else null
        // 0.18: the phone's ringtone, or one of Noor's sounds (a voice or a sound effect), full or short.
        val chosen: SoundSource? = when (a.sound) {
            AlarmSound.CUSTOM -> own?.let { SoundSource.LocalFile(it) }
            AlarmSound.RINGTONE -> runCatching { android.media.RingtoneManager.getActualDefaultRingtoneUri(context, android.media.RingtoneManager.TYPE_RINGTONE) }
                .getOrNull()?.let { SoundSource.System(it.toString()) }
            AlarmSound.LIBRARY -> libraryFile(SoundLibrary.get(context), a, p.date)?.let { SoundSource.Asset(it) }
            else -> null
        }
        val source: SoundSource? = chosen ?: phone
        val fallback: SoundSource? = if (chosen != null) phone else SoundSource.System(android.provider.Settings.System.DEFAULT_NOTIFICATION_URI.toString()).takeIf { it != source }
        if (source == null) {
            AlertNotifications.postAlarmBackup(context, id, title, body, p.at, text.string(R.string.noor_alarm_failed)); return
        }
        val req = PlayRequest(id, title, body, p.at.toEpochMilli(), null, text.string(R.string.noor_alert_stop), source,
            // (0.27: the alarm's own volume; 100 until 0.26.)
            volumePercent = a.volumePercent, gradualSeconds = alerts.gradualSeconds, maxSeconds = RING_SECONDS, vibrate = a.vibrate, keepNotification = false,
            fallback = fallback, failedNote = text.string(R.string.noor_alarm_failed),
            // (15 December 2026) Snooze while Samsung's Repeat lasts: the ring after the last snooze allowed has none, here,
            // on its ringing screen and in its notification alike ([PrayerAlarm.canSnooze], the one place that decides).
            alarmId = a.id, snoozeMinutes = if (a.canSnooze(snoozes)) a.snoozeMinutes else 0, loop = true, alarmDate = p.date.toString(),
            snoozeLabel = if (a.canSnooze(snoozes)) text.snoozeLabel(a.snoozeMinutes) else null,
            alarmText = tried, nextPrayerAtMs = if (a.after || tried != null) 0L else p.prayerAt.toEpochMilli(), callSnoozeUntilMs = callUntil,
            snoozeCount = snoozes, snoozeByItself = a.snoozesByItself(snoozes))
        try {
            AdhanService.start(context, req)
        } catch (e: Exception) {
            Log.e("NoorAlert", "Alarm could not ring", e)
            // (0.35 bug hunt) Android 12+ refuses to start the player from an alarm that was not exact (Minhad not allowed
            // "Alarms & reminders"). Until 0.34 a plain notification ding said "could not play its sound", and a sleeper
            // slept on. Now Android itself rings the phone's alarm sound with the notification, over and over until it
            // is seen (the alarms' backup), and the note says why and what to do.
            val blocked = Build.VERSION.SDK_INT >= 31 && e is ForegroundServiceStartNotAllowedException
            AlertNotifications.postAlarmBackup(context, id, title, body, p.at,
                text.string(if (blocked) R.string.noor_alarm_failed_exact else R.string.noor_alarm_failed))
        }
    }

    /**
     * (0.36) One of the user's alarms ([p], due at [PlannedAlarm.at]) came more than ten minutes late and did not ring:
     * "Missed alarm: Wake up, 4:30 AM" (the alarm's name, or what it is, and its time, in the language and digits chosen
     * in Minhad), quietly, with why, for an hour and a half; and a line in the alert history, as a prayer's late alarm
     * has. Until 0.35 nothing at all was said.
     */
    fun missed(context: Context, config: WatchConfig, p: PlannedAlarm, firedAtMs: Long) {
        AlertNotifications.ensureChannels(context)
        val text = AlertText(context, config)
        val name = text.alarmTitle(p.alarm, p.date)
        AlertNotifications.post(context, AlertNotifications.alarmId(p.alarm.id), AlertNotifications.CHANNEL_SILENT,
            text.string(R.string.noor_alarm_missed, name, text.time(p.at)), text.alarmBody(p.alarm, p.date, p.prayerAt), p.at,
            text.string(R.string.noor_alarm_missed_note), AlertNotifications.PRAYER_NOTE_MS)
        AlertLog.add(context, AlertDispatcher.recordFor(context, p.alarm.prayer, false, p.at.toEpochMilli(), firedAtMs, AlertOutcome.ALARM_MISSED)
            // (Its own id, never a prayer's (those are positive), one per alarm even when several are missed at once.)
            .copy(id = -(firedAtMs * 32 + p.alarm.id), alarm = name))
    }

    /**
     * How long a notification-only alarm stays in the shade (0.21). One before a prayer ("15 minutes before Asr") goes
     * when the prayer begins, as the reminders it replaced did (0.9.9, 0.16; until 0.20 it stayed an hour, still saying
     * the prayer was to come after it had come). One after a prayer, or one being tried, stays an hour.
     */
    internal fun noteStays(p: PlannedAlarm, tried: Boolean, nowMs: Long = AlertClock.nowMs()): Long =
        if (tried || p.alarm.after) AlertNotifications.NOTE_STAYS_MS else (p.prayerAt.toEpochMilli() - nowMs).coerceAtLeast(60_000L)

    /**
     * The file of Minhad's sound an alarm rings with ([AlarmSound.LIBRARY]), whole or short (the Adhan's opening, an
     * alert sound's short version; a sound without one plays whole). 0.27: Random picks one for [date] and the alarm,
     * a voice ([SoundIds.RANDOM]: one of the voices, never a Fajr recording) or an alert sound
     * ([SoundIds.RANDOM_SOUND]). Null when the library has none of it.
     */
    internal fun libraryFile(lib: SoundLibrary, a: PrayerAlarm, date: LocalDate): String? {
        val id = when (a.customId) {
            com.noor.prayer.alerts.SoundIds.RANDOM -> com.noor.prayer.alerts.RandomAdhan.rotation(
                lib.adhans.filter { !it.fajr }.map { it.id }.sorted(), date.toEpochDay() + 1000L * a.id)
            com.noor.prayer.alerts.SoundIds.RANDOM_SOUND -> lib.randomSound(null, date, a.id)
            else -> a.customId
        }
        val e = lib.byId(id) ?: return null
        return if (e.kind == SoundKind.ALT) lib.effectFile(e, a.short)?.first else if (a.short) e.shortFile ?: e.file else e.file ?: e.shortFile
    }

    /** An alarm left ringing stops by itself after ten minutes, as the Clock app's do. */
    const val RING_SECONDS = 600

    /**
     * The phone's alarm sound (or, if it has none, its ringtone), as the Clock app would ring with. (0.35 bug hunt: before
     * the first unlock after a restart, Android's own address of it, which it keeps readable then; the file's own
     * address, in the phone's media, cannot be read until the phone is unlocked, and the alarm fell back to the
     * notification sound.)
     */
    fun phoneAlarmSound(context: Context): SoundSource? = if (!AlertStore.unlocked(context)) SoundSource.System(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI.toString()) else runCatching {
        (android.media.RingtoneManager.getActualDefaultRingtoneUri(context, android.media.RingtoneManager.TYPE_ALARM)
            ?: android.media.RingtoneManager.getActualDefaultRingtoneUri(context, android.media.RingtoneManager.TYPE_RINGTONE))
            ?.let { SoundSource.System(it.toString()) }
    }.getOrNull() ?: SoundSource.System(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI.toString())
}
