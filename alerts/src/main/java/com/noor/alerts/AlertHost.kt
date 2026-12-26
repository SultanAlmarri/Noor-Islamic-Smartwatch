package com.noor.alerts

import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice

/**
 * Implemented by each app's Application class. The alert components (alarm receiver, Adhan service) are started by
 * the system without any UI, so they ask the app for the current times and choices through this interface.
 */
interface AlertHost {
    /** Which device this app runs on. */
    val alertDevice: AlertDevice

    /** Small monochrome icon for notifications. */
    val notificationIcon: Int

    /**
     * The current place, times and alert choices (in [WatchConfig.alerts]), or null when there is no location yet.
     * Called off the main thread.
     */
    suspend fun alertConfig(): WatchConfig?

    /**
     * The language the user chose inside the app ("ar", "en"), or null to follow the device. Notification category
     * names shown in Android's settings use it, so they match the app's language.
     */
    val alertLanguage: String? get() = null

    /**
     * Called after a prayer alarm has been handled (the alarm wakes the device at the prayer time). The phone uses it to
     * bring its persistent notification up to date at that same moment.
     */
    fun onPrayerAlarm(context: Context) {}

    /** Opens the app; used when the notification is tapped. */
    fun launchIntent(context: Context): Intent

    /**
     * A full-screen Adhan screen to show while the Adhan plays with the phone locked (like an alarm clock's), or null
     * for none (the watch). Being visible also lets the sound play under Android 17's background-audio rules.
     */
    fun adhanScreen(context: Context): Intent? = null

    /**
     * 0.17: this device rings the user's alarms set before and after the prayers (the phone). False on the watch: its
     * alerts follow the phone's choice of device, the alarms do not (yet).
     */
    val ringsAlarms: Boolean get() = false

    /**
     * (0.37) The alarm [id]'s ring of the prayer date [date] skipped (an alarm's notice, "Skip today"), or, [date] null,
     * the skip of [undoing] lifted (its Undo; nothing is done when the alarm's skip is no longer [undoing]). [today] is the
     * place's date (skips gone by are cleared with it). Written where the app keeps its alarms, as its own Skip and Undo
     * write them. True when it was written; false when the alarm is off or gone, or the settings cannot be written (before
     * the first unlock after a restart). A device that does not ring alarms ([ringsAlarms] false) writes nothing.
     */
    suspend fun setAlarmSkip(id: Int, date: java.time.LocalDate?, undoing: java.time.LocalDate?, today: java.time.LocalDate): Boolean = false

    /** (0.37) The alarms' list, opened from an alarm's notice; null: the app as [launchIntent] opens it. */
    fun alarmsIntent(context: Context): Intent? = null

    /** (26 December 2026) The home screen itself, opened from a prayer's notice once its sound is over; null: the app as [launchIntent] opens it, on the page left there. */
    fun todayIntent(context: Context): Intent? = null

    /** Arm prayer alarms as alarm-clock alarms (the phone, for Android 17's background audio rules); false keeps exact alarms. */
    val alarmClockAlarms: Boolean get() = false

    /**
     * Last chance to add to the notification shown while a sound plays, before it is posted. The watch uses this to
     * make it an Ongoing Activity (an icon on the watch face and in Recents that leads back to the Stop button).
     */
    fun decoratePlaying(context: Context, notificationId: Int, builder: NotificationCompat.Builder, title: String) {}

    /**
     * (16 December 2026) The rings armed from now on ([RingAhead]: the prayers' alerts, the alarms, their snoozes), each
     * time they are armed again ([more] false: these are all of them) or a snooze is added ([more] true). The phone
     * draws its ringing screen's scene a few minutes before each, so that the screen opens on it whole.
     */
    fun onRingsArmed(context: Context, rings: List<RingAhead>, more: Boolean = false) {}

    /**
     * (Wear alerts audit, 16 December 2026) The playing notification itself vibrates, through its own channel
     * ([AlertNotifications.CHANNEL_ADHAN_BUZZ]), in place of the player's vibration, when the prayer is set to vibrate.
     * For the watch: Wear OS 6 does not open a full-screen intent, and brings up as a heads-up only a notification that
     * vibrates, so a quiet one never came to the screen. False (the phone): unchanged.
     */
    val buzzingNotice: Boolean get() = false

    /** (Wear alerts audit) The sound has ended and its notification gone: what [decoratePlaying] put up goes too. */
    fun playingEnded(context: Context) {}
}

/** (16 December 2026) A ring armed for [atMs]: a prayer's alert ([prayer]) or one of the user's alarms ([alarm]). */
data class RingAhead(val atMs: Long, val prayer: com.noor.prayer.Prayer?, val alarm: Boolean)

internal val Context.alertHost: AlertHost? get() = applicationContext as? AlertHost
