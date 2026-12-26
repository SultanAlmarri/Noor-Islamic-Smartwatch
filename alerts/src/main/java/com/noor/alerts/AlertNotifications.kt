package com.noor.alerts

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.RingtoneManager
import android.net.Uri
import android.os.BatteryManager
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import java.time.Instant
import java.time.LocalDate

/**
 * Notification channels and the notifications Noor posts. Each channel matches one kind of alert, so the user can
 * adjust them individually in system settings, and Noor never changes a channel's sound behind the user's back.
 */
object AlertNotifications {
    /** Shown while the Adhan or a sound plays (the sound itself comes from the player, not the channel). */
    const val CHANNEL_ADHAN = "noor_adhan"
    /** "Notification only": the system notification sound and vibration; follows Do Not Disturb. */
    const val CHANNEL_NOTIFY = "noor_prayer"
    /** "Silent": on the lock screen and in the shade, no sound, no vibration. */
    const val CHANNEL_SILENT = "noor_prayer_silent"
    /**
     * Backup Adhan: a short Adhan is the channel's own sound, played by Android itself on the alarm stream. Used only
     * when Android refuses to let Noor start its player (no exact-alarm permission), so the prayer is still heard.
     */
    const val CHANNEL_BACKUP = "noor_adhan_backup_2"
    /**
     * (0.32 bug hunt) The first backup channel, from 0.9.0 to 0.31. Its sound was saved as the resource's *number*
     * ("android.resource://…/2131755011"), and Android keeps a channel's sound as first saved: every raw file added since
     * renumbered the resources, so on a phone that has had Minhad a while that number names another file (a text file,
     * a shader) and the backup Adhan could not be played. Deleted; the new channel names the file.
     */
    internal const val CHANNEL_BACKUP_OLD = "noor_adhan_backup"
    /**
     * (0.35 bug hunt) The alarms' backup: the phone's own alarm sound is the channel's sound, played by Android itself on
     * the alarm stream, over and over until the notification is seen. Used only when Minhad cannot start its player for
     * one of the user's alarms (Android refuses it without "Alarms & reminders"), so a sleeper is still woken. Never the
     * backup Adhan: an Adhan before or after its time would mislead.
     */
    const val CHANNEL_ALARM_BACKUP = "noor_alarm_backup"
    /** 0.9.9: reminders before a prayer. The system notification sound; follows Do Not Disturb like any notification. */
    const val CHANNEL_REMIND = "noor_reminder"
    private const val ID_REMIND_BASE = 4300
    /**
     * (0.37) "Upcoming alarms": an alarm's notice 30 minutes before it rings, with Dismiss (until 15 December 2026
     * Skip today and Keep) ([UpcomingAlarms]). Default
     * importance, no sound, no vibration: in the shade and the status bar, never a heads-up or a full screen, so it is
     * never taken for the alarm itself.
     */
    const val CHANNEL_UPCOMING = "noor_upcoming"
    /**
     * (Wear alerts audit, 16 December 2026) The watch's playing notification when the prayer is set to vibrate: no sound
     * (the player plays the Adhan), and the player's own vibration pattern played by Android with the notification, once
     * ([AlertHost.buzzingNotice]). Made only for a host that asks for it. A new channel beside [CHANNEL_ADHAN], which
     * stays (with whatever the user set on it) for prayers set not to vibrate; made the first time at no higher an
     * importance than the user left [CHANNEL_ADHAN] at, so a category the user had turned off or down is not undone.
     */
    const val CHANNEL_ADHAN_BUZZ = "noor_adhan_buzz"
    /** The player's single vibration (one 2.4-second pattern), also [CHANNEL_ADHAN_BUZZ]'s. */
    internal val BUZZ_PATTERN = longArrayOf(0, 500, 250, 500, 250, 900)

    const val ID_PLAYING = 4100
    /**
     * (Alerts audit, 16 December 2026) The playing notification's other id: an alert taking the place of one still
     * sounding is posted anew under the other of the two ([AdhanService]), since Android 16 decides on the full-screen
     * screen only when a notification is posted, not when it is updated.
     */
    const val ID_PLAYING_2 = 4101
    /** Noor's gold, readable on light and dark notification shades. */
    internal const val GOLD = 0xFFB4883A.toInt()
    private const val ID_PRAYER_BASE = 4200

    /**
     * (ANR, 11 December 2026) [ensureChannels] only if one of Noor's categories is missing: one call to Android instead of
     * some ten. For the player service's onCreate, which Android times; the apps make them (and rename them to the
     * app's language) at their start and when the language changes.
     */
    internal fun ensureChannelsIfMissing(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        val have = runCatching { nm.notificationChannels.mapTo(HashSet()) { it.id } }.getOrNull()
        if (have != null && have.containsAll(allChannels(context))) return
        ensureChannels(context)
    }

    private fun allChannels(context: Context) = listOf(CHANNEL_ADHAN, CHANNEL_NOTIFY, CHANNEL_SILENT, CHANNEL_BACKUP, CHANNEL_ALARM_BACKUP, CHANNEL_REMIND, CHANNEL_UPCOMING) +
        (if (context.alertHost?.buzzingNotice == true) listOf(CHANNEL_ADHAN_BUZZ) else emptyList())

    fun ensureChannels(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java) ?: return
        // Category names follow the language chosen in the app (renaming a channel is allowed; its sound is not touched).
        val t = context.alertHost?.alertLanguage?.let { com.noor.prayer.text.Langs.shippedTag(it) }?.let { lang ->  // (0.34: any shipped language)
            context.applicationContext.createConfigurationContext(
                android.content.res.Configuration(context.resources.configuration).also { it.setLocale(java.util.Locale(lang)) })
        } ?: context.applicationContext
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ADHAN, t.getString(R.string.noor_channel_adhan), NotificationManager.IMPORTANCE_HIGH).apply {
            description = t.getString(R.string.noor_channel_adhan_desc)
            setSound(null, null); enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(false)
        })
        if (context.alertHost?.buzzingNotice == true) {
            val first = nm.getNotificationChannel(CHANNEL_ADHAN_BUZZ) == null
            // The user's own choice on the quiet one (turned off, or down so it never pops up) carries over, once.
            val userLevel = nm.getNotificationChannel(CHANNEL_ADHAN)?.importance ?: NotificationManager.IMPORTANCE_HIGH
            val level = if (first) minOf(NotificationManager.IMPORTANCE_HIGH, userLevel) else NotificationManager.IMPORTANCE_HIGH
            nm.createNotificationChannel(NotificationChannel(CHANNEL_ADHAN_BUZZ,
                t.getString(R.string.noor_channel_adhan_buzz), level).apply {
                description = t.getString(R.string.noor_channel_adhan_desc)
                // No sound, but the alarm's usage: the vibration is an alarm's (Do Not Disturb lets it through as it lets
                // alarms through, as it did the player's own vibration).
                setSound(null, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                enableVibration(true); vibrationPattern = BUZZ_PATTERN
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                setBypassDnd(false)
            })
        }
        nm.createNotificationChannel(NotificationChannel(CHANNEL_NOTIFY, t.getString(R.string.noor_channel_notify), NotificationManager.IMPORTANCE_HIGH).apply {
            description = t.getString(R.string.noor_channel_notify_desc)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_SILENT, t.getString(R.string.noor_channel_silent), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = t.getString(R.string.noor_channel_silent_desc)
            setSound(null, null); enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        runCatching { if (nm.getNotificationChannel(CHANNEL_BACKUP_OLD) != null) nm.deleteNotificationChannel(CHANNEL_BACKUP_OLD) }
        nm.createNotificationChannel(NotificationChannel(CHANNEL_BACKUP, t.getString(R.string.noor_channel_backup), NotificationManager.IMPORTANCE_HIGH).apply {
            description = t.getString(R.string.noor_channel_backup_desc)
            setSound(backupSound(t), AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ALARM_BACKUP, t.getString(R.string.noor_channel_alarm_backup), NotificationManager.IMPORTANCE_HIGH).apply {
            description = t.getString(R.string.noor_channel_alarm_backup_desc)
            setSound(android.provider.Settings.System.DEFAULT_ALARM_ALERT_URI, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_REMIND, t.getString(R.string.noor_channel_remind), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = t.getString(R.string.noor_channel_remind_desc)
            setSound(RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION),
                AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_NOTIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
            enableVibration(true)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
        nm.createNotificationChannel(NotificationChannel(CHANNEL_UPCOMING, t.getString(R.string.noor_channel_upcoming), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = t.getString(R.string.noor_channel_upcoming_desc)
            setSound(null, null); enableVibration(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        })
    }

    internal fun reminderId(p: Prayer) = ID_REMIND_BASE + p.ordinal

    /** 0.9.9: "Asr in 15 minutes", with the prayer's time and the place; it disappears by itself when the prayer begins. */
    fun postReminder(context: Context, config: WatchConfig, due: com.noor.prayer.alerts.DueReminder) {
        ensureChannels(context)
        if (!canPost(context, CHANNEL_REMIND)) return
        val text = AlertText(context, config)
        // (A reminder before goes when the prayer begins; one after it, in a quarter of an hour.)
        val untilPrayer = if (due.after) 15 * 60_000L else (due.at.toEpochMilli() - AlertClock.nowMs()).coerceAtLeast(60_000L)
        val title = if (due.after) text.afterTitle(due.prayer, due.date, due.minutesLeft) else text.reminderTitle(due.prayer, due.date, due.minutesLeft)
        val n = base(context, CHANNEL_REMIND, title, text.body(due.prayer, due.at), due.at, alarm = false)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setTimeoutAfter(untilPrayer)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(reminderId(due.prayer) + if (due.after) 10 else 0, n) }
    }

    internal fun cancelReminder(context: Context, p: Prayer) {
        runCatching { NotificationManagerCompat.from(context).cancel(reminderId(p)) }
    }

    /**
     * The short Adhan bundled as a resource, so that Android's notification system can play it itself. By its name
     * (".../raw/noor_backup_adhan"), never its number, which changes from one build to the next ([CHANNEL_BACKUP_OLD]).
     */
    fun backupSound(context: Context): Uri = Uri.parse("android.resource://${context.packageName}/raw/noor_backup_adhan")

    /**
     * (Wear alerts audit) True when the playing notification can do the vibrating itself ([CHANNEL_ADHAN_BUZZ]): the host
     * asks for it, notifications are allowed, and the user has left that category on, able to pop up, and vibrating.
     * Otherwise the quiet channel is used and the player vibrates, as before.
     */
    internal fun canBuzz(context: Context): Boolean {
        if (context.alertHost?.buzzingNotice != true) return false
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val ch = context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(CHANNEL_ADHAN_BUZZ) ?: return false
        return ch.importance >= NotificationManager.IMPORTANCE_HIGH && ch.shouldVibrate()
    }

    /**
     * (Wear alerts audit) Whether Android can be counted on to vibrate for the playing notification now. Not in Wear's
     * theater mode ([theaterMode]): on the Wear OS 6 emulator no heads-up comes then and nothing vibrates. Nor, to be safe, in Do Not Disturb (any filter but "all": the watch's Bedtime mode too): there,
     * with alarms allowed, Wear's system UI did vibrate for it, but a filter that holds alarms back would not. Then the
     * player vibrates, as an alarm, so a prayer set to vibrate never goes without; when both come at once Android keeps
     * the alarm's and leaves the notification's out ("ignored_for_higher_importance"), so the watch vibrates once.
     * (25 December 2026) Nor on its charger: there Wear's system UI, on the Wear OS 6 emulator, neither vibrated for it nor
     * brought it up, for three prayers one after another; off the charger the next two had both.
     */
    internal fun noticeVibrates(context: Context): Boolean {
        if (onCharger(context)) return false
        val filter = context.getSystemService(NotificationManager::class.java)?.currentInterruptionFilter ?: NotificationManager.INTERRUPTION_FILTER_UNKNOWN
        if (filter != NotificationManager.INTERRUPTION_FILTER_ALL && filter != NotificationManager.INTERRUPTION_FILTER_UNKNOWN) return false
        return !theaterMode(context)
    }

    /** Whether the device is plugged in or lies on its charger, full or not (the last battery broadcast, which Android keeps). */
    private fun onCharger(context: Context): Boolean = runCatching {
        (context.applicationContext.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED))?.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) ?: 0) != 0
    }.getOrDefault(false)

    /**
     * (Wear alerts audit) Whether the watch is in theater mode. On the Wear OS 6 emulator Android then mutes Noor's sound
     * (its "play audio" app op: the player runs and nothing is heard) and its vibration; a phone has no theater mode.
     */
    internal fun theaterMode(context: Context): Boolean =
        runCatching { android.provider.Settings.Global.getInt(context.contentResolver, "theater_mode_on", 0) }.getOrDefault(0) != 0

    /** True when Noor may show notifications on [channel] (app-level permission and the channel itself). */
    fun canPost(context: Context, channel: String): Boolean {
        if (!NotificationManagerCompat.from(context).areNotificationsEnabled()) return false
        val ch = context.getSystemService(NotificationManager::class.java)?.getNotificationChannel(channel) ?: return true
        return ch.importance != NotificationManager.IMPORTANCE_NONE
    }

    /**
     * What a touch on a notice opens: the home screen that is there, and what stands on it closed. (Until 26 December 2026
     * a second one was put on top of a page left open there, and Back then showed that old page.) The ringing screen has a
     * task of its own: this never closes it. Numbered anew, 300: Android keeps an old one's flags through an update.
     */
    internal fun contentIntent(context: Context): PendingIntent? {
        val intent = context.alertHost?.launchIntent(context) ?: context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        return PendingIntent.getActivity(context, 300,
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /**
     * (26 December 2026) A prayer's notice opens the home screen itself, not the page left open in the app. (Its number is
     * not [contentIntent]'s: the two differ only in the page they ask for, and with one number Android takes them for one.)
     */
    private fun todayTouch(context: Context): PendingIntent? {
        val intent = context.alertHost?.todayIntent(context) ?: return contentIntent(context)
        return PendingIntent.getActivity(context, 306,
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** On the ringing screen's intent: a touch on the sounding notice opened it, not Android by itself; and whether an alarm's. */
    const val EXTRA_TOUCHED = "com.noor.alerts.TOUCHED"
    const val EXTRA_ALARM = "com.noor.alerts.ALARM"

    /**
     * (26 December 2026) What a touch on a sounding notice opens: its ringing screen, with the large Stop, as Android's own clock does and
     * the watch since 16 December. It opened the app, which has no Stop, and after "Hide and keep playing" nothing led back to the screen.
     * (Its number is not the full screen's: Android opens that one by itself, and it may wait out of sight for its scene.)
     */
    private fun ringTouch(context: Context, alarm: Boolean): PendingIntent? {
        val intent = context.alertHost?.adhanScreen(context) ?: return null
        return PendingIntent.getActivity(context, 307, intent.putExtra(EXTRA_TOUCHED, true).putExtra(EXTRA_ALARM, alarm).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /** [alarm]: one of the user's alarms, whose notice opens the app as it was left; a prayer's opens the home screen. */
    private fun base(context: Context, channel: String, title: String, body: String, at: Instant, alarm: Boolean): NotificationCompat.Builder =
        NotificationCompat.Builder(context, channel)
            .setSmallIcon(context.alertHost?.notificationIcon ?: android.R.drawable.ic_lock_idle_alarm)
            .setColor(GOLD)
            .setContentTitle(title)
            .setContentText(body)
            .setWhen(at.toEpochMilli()).setShowWhen(true)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setContentIntent(if (alarm) contentIntent(context) else todayTouch(context))
            // The phone and the watch alert independently (the user chooses which); never mirror one to the other.
            .setLocalOnly(true)

    /** The ongoing notification while a sound plays, with Stop. */
    internal fun playing(context: Context, title: String, body: String, at: Instant, detail: String?, stopLabel: String, snoozeLabel: String? = null,
                         alertAgain: Boolean = false, id: Int = ID_PLAYING, buzz: Boolean = false, test: Boolean = false,
                         alarm: Boolean = snoozeLabel != null): Notification {
        val stop = PendingIntent.getService(context, 1, Intent(context, AdhanService::class.java).setAction(AdhanService.ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return base(context, if (buzz) CHANNEL_ADHAN_BUZZ else CHANNEL_ADHAN, title, body, at, alarm)
            .apply { ringTouch(context, alarm)?.let { setContentIntent(it) } }
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setOngoing(true)
            // Not setSilent(): that makes it a "silent" group child, which Android never lets interrupt, so the
            // full-screen Adhan would never open. The channel itself has no sound or vibration (the player plays the
            // Adhan), and updates do not alert again. (0.35 bug hunt: except [alertAgain], when another alert takes the place
            // of the one sounding: until 0.34 its screen and heads-up never came if the one before had been put away.)
            .setOnlyAlertOnce(!alertAgain)
            // Alerts audit, 16 December 2026: colorized, so Android 16's notification force grouping never takes it. It
            // put it into Minhad's automatic group whenever two of Minhad's notifications were in the shade (the morning's
            // "Fajr" note and this one), and marks what it groups that way silent, so SystemUI dropped the full-screen
            // Adhan ("FSI suppressed: suppressive setSilent notification"): Dhuhr sounded but its screen, and so Volume
            // down's Stop, never came. A colorized foreground-service notification is never force-grouped.
            .setColorized(true)
            // Night hunt, 25 December 2026: Android 7 to 15 group by themselves too, from an app's fourth notification on,
            // whatever has neither a group nor a sort key: the Adhan that sounded was one line in Minhad's folded group, its
            // Stop two touches away. (Android 16 does it otherwise, and leaves a colorized one alone: see above.)
            .apply { if (android.os.Build.VERSION.SDK_INT < 36) setSortKey("ringing") }
            .apply { if (detail != null) setStyle(NotificationCompat.BigTextStyle().bigText("$body\n$detail")) }
            .apply {
                // 0.17: an alarm's Snooze, before its Stop (as the Clock app has them).
                if (snoozeLabel != null) addAction(0, snoozeLabel, PendingIntent.getService(context, 3,
                    Intent(context, AdhanService::class.java).setAction(AdhanService.ACTION_SNOOZE), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT))
            }
            .addAction(0, stopLabel, stop)
            .setDeleteIntent(stop)
            .apply { folded(context, title, body, stopLabel, stop, test)?.let { setCustomContentView(it) } }
            .apply { fullScreen(context)?.let { setFullScreenIntent(it, true) } }
            .also { b -> runCatching { context.alertHost?.decoratePlaying(context, id, b, title) } }
            .build()
    }

    /**
     * (25 December 2026) The ringing notification folded, with Stop on it: folded, as on the lock screen, Android shows no
     * action, so Stop was two touches away. Only this view: opened, and as it comes down over an app, it stays Android's own
     * with its actions. From Android 12, which frames an app's view as its own (icon, colour, arrow); before it, and on a
     * watch, as it was. The words have their own ground in the card's colour, should a phone not paint the card with it.
     */
    private fun folded(context: Context, title: String, body: String, stopLabel: String, stop: PendingIntent, test: Boolean): android.widget.RemoteViews? {
        if (android.os.Build.VERSION.SDK_INT < 31 || context.packageManager.hasSystemFeature(android.content.pm.PackageManager.FEATURE_WATCH)) return null
        val dip = android.util.TypedValue.COMPLEX_UNIT_DIP
        // (In large text the button and the second line stop growing, so that the prayer's name and its time have room.)
        val sp = context.resources.displayMetrics.let { android.util.TypedValue.applyDimension(android.util.TypedValue.COMPLEX_UNIT_SP, 14f, it) / it.density }
        return android.widget.RemoteViews(context.packageName, R.layout.notification_ringing).apply {
            setInt(R.id.ringing_ground, "setColorFilter", GOLD)
            setTextViewText(R.id.ringing_title, title); setTextViewText(R.id.ringing_body, body); setTextViewText(R.id.ringing_stop, stopLabel)
            // (A test's line does not grow at all: beside Stop on a narrow phone "Aviso de prueba" lost its "prueba".)
            setTextViewTextSize(R.id.ringing_body, dip, minOf(sp, if (test) 14f else 20f)); setTextViewTextSize(R.id.ringing_stop, dip, minOf(sp, 18f))
            setOnClickPendingIntent(R.id.ringing_stop, stop)
        }
    }

    /**
     * (0.35) What the player's service shows for the moment it needs to be in the foreground and has nothing to play
     * (a request it cannot read): quiet, no screen, gone at once.
     */
    internal fun placeholder(context: Context): Notification =
        base(context, CHANNEL_SILENT, context.applicationInfo.loadLabel(context.packageManager).toString(), "", Instant.ofEpochMilli(AlertClock.nowMs()), alarm = false).build()

    /** The Adhan screen, shown over the lock screen while the Adhan plays (Android shows a heads-up instead if in use). */
    private fun fullScreen(context: Context): PendingIntent? {
        val intent = context.alertHost?.adhanScreen(context) ?: return null
        if (android.os.Build.VERSION.SDK_INT >= 34 && context.getSystemService(NotificationManager::class.java)?.canUseFullScreenIntent() != true) return null
        return PendingIntent.getActivity(context, 2, intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
    }

    /**
     * The prayer-time notification for notification-only and silent alerts, and after a sound has finished. [timeoutMs]:
     * how long it stays (a prayer's own: [prayerNoteStays], until the next prayer begins).
     */
    internal fun post(context: Context, id: Int, channel: String, title: String, body: String, at: Instant, note: String? = null,
                      timeoutMs: Long = PRAYER_NOTE_MS) {
        ensureChannels(context)
        if (!canPost(context, channel)) return
        val n = base(context, channel, title, body, at, alarm = id >= ID_ALARM_BASE)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(if (channel == CHANNEL_NOTIFY) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setTimeoutAfter(timeoutMs)
            .apply { if (note != null) setStyle(NotificationCompat.BigTextStyle().bigText("$body\n$note")) }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }

    /** The longest a prayer's notification stays in the shade (an hour and a half). */
    internal const val PRAYER_NOTE_MS = 90 * 60_000L

    /** When the prayer after the one at [at] begins (sunrise after Fajr), or null if the times cannot say. */
    internal fun nextPrayerAt(config: WatchConfig, at: Instant): Instant? =
        runCatching { config.events(at, 1).firstOrNull { it.at.isAfter(at) }?.at }.getOrNull()

    /**
     * How long a prayer's notification stays when posted at [nowMs] (0.22): until the next prayer begins ([nextAtMs];
     * 0 when unknown), at most [PRAYER_NOTE_MS], at least a minute. Until 0.21 it always stayed 90 minutes: in Dubai
     * Maghrib's "Time for Maghrib" was still in the shade when Isha had come (about 80 minutes later), and Fajr's after
     * sunrise, when Fajr's time had ended.
     */
    internal fun prayerNoteStays(nextAtMs: Long, nowMs: Long = AlertClock.nowMs()): Long =
        (if (nextAtMs > 0) minOf(PRAYER_NOTE_MS, nextAtMs - nowMs) else PRAYER_NOTE_MS).coerceAtLeast(60_000L)

    internal fun idFor(p: Prayer) = ID_PRAYER_BASE + p.ordinal

    /** 0.17: an alarm's own notification (a notification-only alarm, or one that could not ring). */
    internal fun alarmId(id: Int) = ID_ALARM_BASE + id
    /** 0.17: "Snoozed until 4:37 AM", while an alarm is snoozed ([id] 0: a tried alarm). */
    internal fun snoozedId(id: Int) = ID_ALARM_BASE + 50 + id
    private const val ID_ALARM_BASE = 4400
    /** (0.37) An alarm's notice before it rings, and "Skipped" in its place ([UpcomingAlarms]). */
    internal fun upcomingId(id: Int) = ID_ALARM_BASE + 100 + id
    /** How long a notification-only alarm stays in the shade when nothing makes it go sooner (an hour). */
    internal const val NOTE_STAYS_MS = 60 * 60_000L

    /**
     * 0.17: a notification-only alarm ("25 min before Fajr"), with the phone's notification sound. [timeoutMs]: how long
     * it stays (0.21: one before a prayer goes when the prayer begins, as the reminders it replaced did).
     */
    internal fun postAlarmNote(context: Context, id: Int, title: String, body: String, at: Instant, timeoutMs: Long = NOTE_STAYS_MS) {
        ensureChannels(context)
        if (!canPost(context, CHANNEL_REMIND)) return
        val n = base(context, CHANNEL_REMIND, title, body, at, alarm = true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setAutoCancel(true)
            .setTimeoutAfter(timeoutMs)
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(alarmId(id), n) }
    }

    /**
     * 0.17: while an alarm is snoozed: until when, with Dismiss (which cancels the snooze). (15 December 2026, as
     * Samsung's Clock: the alarm's name; "Snoozed until 6:05 AM", the time it rings again (Samsung before One UI 8.5);
     * and a clock counting down to it where the time of a notification stands (One UI 8.5's countdown). It can be
     * swiped away, as Samsung's can (the snooze still rings: Dismiss, here or on the alarm's card in the list, stops it);
     * until then it could not.)
     */
    internal fun postSnoozed(context: Context, id: Int, title: String, text: String, until: Instant, dismissLabel: String) {
        ensureChannels(context)
        if (!canPost(context, CHANNEL_SILENT)) return
        val n = snoozedNote(context, id, title, text, until, dismissLabel, countdown = phoneWritesDigitsOf(context, text))

        runCatching { NotificationManagerCompat.from(context).notify(snoozedId(id), n) }
    }

    /** (15 December 2026) The snoozed alarm's notification ([postSnoozed]) itself. */
    internal fun snoozedNote(context: Context, id: Int, title: String, text: String, until: Instant, dismissLabel: String,
                             countdown: Boolean = true): Notification {
        val dismiss = PendingIntent.getBroadcast(context, 7400 + id,
            Intent(context, AlertReceiver::class.java).setAction(AlertScheduler.ACTION_ALARM_DISMISS).putExtra(AlertScheduler.EXTRA_ALARM, id),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        return base(context, CHANNEL_SILENT, title, text, until, alarm = true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            // The countdown is Android's, written in the phone's digits: only where those are the ones Minhad writes in.
            // Elsewhere no time at all where it would stand (Android would write "in 5 min" in the phone's digits too).
            .apply { if (countdown) setUsesChronometer(true).setChronometerCountDown(true) else setShowWhen(false) }
            .setOnlyAlertOnce(true)
            .addAction(0, dismissLabel, dismiss)
            .build()
    }

    /**
     * (15 December 2026) Whether Android, counting in the phone's own language, writes digits of the same kind as [text]
     * (written by Minhad in the app's digits): Arabic-Indic on an English phone are not (an Android 14 emulator showed
     * "00:37" above "مؤجل حتى ٤:٣٩ م"). Text without digits: yes.
     */
    internal fun phoneWritesDigitsOf(context: Context, text: String): Boolean {
        val mine = text.firstOrNull { Character.isDigit(it) } ?: return true
        return phoneZero(context) == mine - Character.getNumericValue(mine)
    }

    /** The zero Android writes in the phone's own language (not the app's: see StatusNotification.systemLocale); replaceable in tests. */
    internal var phoneZero: (Context) -> Char = { context ->
        val locale = if (android.os.Build.VERSION.SDK_INT >= 33) {
            runCatching { context.getSystemService(android.app.LocaleManager::class.java)?.systemLocales }.getOrNull()
                ?.takeIf { !it.isEmpty }?.get(0)
        } else null
        String.format(locale ?: android.content.res.Resources.getSystem().configuration.locales[0], "%d", 0).firstOrNull() ?: '0'
    }

    internal fun cancel(context: Context, notificationId: Int) {
        runCatching { NotificationManagerCompat.from(context).cancel(notificationId) }
    }

    /**
     * (0.35 bug hunt) One of the user's alarms that Minhad could not ring itself: Android rings the phone's alarm sound
     * with this notification ([CHANNEL_ALARM_BACKUP]), again and again until it is opened or swiped away, for at most the
     * ten minutes an alarm rings; [note] says why. Where that channel is turned off, a plain notification.
     */
    internal fun postAlarmBackup(context: Context, id: Int, title: String, body: String, at: Instant, note: String?) {
        ensureChannels(context)
        if (!canPost(context, CHANNEL_ALARM_BACKUP)) { post(context, id, CHANNEL_NOTIFY, title, body, at, note, NOTE_STAYS_MS); return }
        val n = base(context, CHANNEL_ALARM_BACKUP, title, body, at, alarm = true)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(AlarmDispatcher.RING_SECONDS * 1000L)
            .apply { if (note != null) setStyle(NotificationCompat.BigTextStyle().bigText("$body\n$note")) }
            .build()
        n.flags = n.flags or Notification.FLAG_INSISTENT
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }

    /** The backup alert: Android plays the short Adhan of [CHANNEL_BACKUP] with it. Alarm category, so DND treats it as an alarm. */
    internal fun postBackup(context: Context, id: Int, title: String, body: String, at: Instant, note: String?, timeoutMs: Long = PRAYER_NOTE_MS) {
        ensureChannels(context)
        if (!canPost(context, CHANNEL_BACKUP)) { post(context, id, CHANNEL_NOTIFY, title, body, at, note, timeoutMs); return }
        val n = base(context, CHANNEL_BACKUP, title, body, at, alarm = false)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .setTimeoutAfter(timeoutMs)
            .apply { if (note != null) setStyle(NotificationCompat.BigTextStyle().bigText("$body\n$note")) }
            .build()
        runCatching { NotificationManagerCompat.from(context).notify(id, n) }
    }

    fun post(context: Context, config: WatchConfig, p: Prayer, date: LocalDate, at: Instant, channel: String, note: String? = null) {
        val text = AlertText(context, config)
        post(context, idFor(p), channel, text.title(p, date), text.body(p, at), at, note,
            prayerNoteStays(nextPrayerAt(config, at)?.toEpochMilli() ?: 0L))
    }

    /**
     * A quiet note that a prayer time passed while the device could not alert (switched off or in deep sleep). (0.36: it
     * stays [LATE_NOTE_MS] from when it is posted. It stayed until the next prayer, like the prayer's own note, at least
     * a minute; but this one comes late, often after the next prayer has begun (Fajr's after sunrise, the phone switched
     * on at 7), and then it was gone a minute later, before anyone had seen it.)
     */
    fun postLate(context: Context, config: WatchConfig, p: Prayer, date: LocalDate, at: Instant) {
        val text = AlertText(context, config)
        post(context, idFor(p), CHANNEL_SILENT, text.title(p, date), text.body(p, at), at, text.string(R.string.noor_alert_late, text.time(at)), LATE_NOTE_MS)
    }

    /** (0.36) How long the note of a prayer that could not alert on time stays: an hour and a half, whatever came since. */
    internal const val LATE_NOTE_MS = PRAYER_NOTE_MS
}
