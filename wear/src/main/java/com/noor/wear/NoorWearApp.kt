package com.noor.wear

import android.app.Application
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.wear.ongoing.OngoingActivity
import androidx.wear.ongoing.Status
import com.noor.alerts.AlertHost
import com.noor.alerts.AlertNotifications
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertDevice
import com.noor.shared.geo.GazetteerStore
import com.noor.shared.geo.OfficialTimetables
import com.noor.wear.data.ConfigRepository
import com.noor.wear.data.PhoneLink
import com.noor.wear.data.TasbihRepository
import com.noor.wear.data.WatchLocation
import com.noor.wear.alert.WatchAdhanActivity
import com.noor.wear.ui.MainActivity

class NoorWearApp : Application(), AlertHost {
    val timetables by lazy { OfficialTimetables(this) }
    val gazetteer by lazy { GazetteerStore(this) }
    val config by lazy { ConfigRepository(this, timetables) }
    val tasbih by lazy { TasbihRepository(this) }
    val location by lazy { WatchLocation(this, gazetteer) }
    val phone by lazy { PhoneLink(this) }

    override val alertDevice = AlertDevice.WATCH
    override val notificationIcon = R.drawable.ic_notification
    override suspend fun alertConfig(): WatchConfig? = config.current()
    override fun launchIntent(context: Context): Intent = Intent(context, MainActivity::class.java)

    /**
     * (Wear alerts audit, 16 December 2026) The watch's Adhan screen, opened by the playing notification's full-screen
     * intent: until then the watch had none, and the Adhan sounded with the screen dark and Stop a swipe away.
     */
    override fun adhanScreen(context: Context): Intent = WatchAdhanActivity.intent(context)

    /**
     * While the Adhan plays, an Ongoing Activity puts Noor's icon on the watch face and in Recents; a tap on it opens the
     * Adhan's screen, with Stop. (Until the audit it opened the app, which has no Stop.)
     *
     * (Wear alerts audit, 16 December 2026) The Ongoing Activity is on a notification of its own ([ID_CHIP]), not on the
     * playing notification: on the Wear OS 6 emulator a notification that is an Ongoing Activity never vibrates or comes
     * up as a heads-up, so the playing notification (which now vibrates, [buzzingNotice]) must stay a plain one. The
     * icon's notification is quiet ([AlertNotifications.CHANNEL_ADHAN]) and goes when the sound ends ([playingEnded]).
     */
    override fun decoratePlaying(context: Context, notificationId: Int, builder: NotificationCompat.Builder, title: String) {
        val touch = PendingIntent.getActivity(context, 4, adhanScreen(context).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // (Wear alerts audit, 16 December 2026) A tap on the heads-up or on the notice in the list opens the Adhan screen
        // too (Wear OS 6 does not open the full-screen intent itself); its Stop button stops it in one tap from there.
        builder.setContentIntent(touch)
        val chip = NotificationCompat.Builder(context, AlertNotifications.CHANNEL_ADHAN)
            .setSmallIcon(R.drawable.ic_notification)
            .setColor(0xFFB4883A.toInt())
            .setContentTitle(title)
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setOngoing(true)
            .setOnlyAlertOnce(true)
            .setLocalOnly(true)
            .setContentIntent(touch)
            // (Should the process end before the sound did: never left on the face for long.)
            .setTimeoutAfter(CHIP_STAYS_MS)
        OngoingActivity.Builder(context, ID_CHIP, chip)
            .setStaticIcon(R.drawable.ic_notification)
            .setTouchIntent(touch)
            .setStatus(Status.Builder().addTemplate(title).build())
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .build()
            .apply(context)
        runCatching { androidx.core.app.NotificationManagerCompat.from(context).notify(ID_CHIP, chip.build()) }
    }

    override fun playingEnded(context: Context) {
        runCatching { androidx.core.app.NotificationManagerCompat.from(context).cancel(ID_CHIP) }
    }

    companion object {
        /** The Ongoing Activity's own notification while a sound plays ([decoratePlaying]). */
        const val ID_CHIP = 4102
        private const val CHIP_STAYS_MS = 30 * 60_000L
    }

    /** The playing notice vibrates itself, so Wear OS brings it up as a heads-up ([AlertHost.buzzingNotice]). */
    override val buzzingNotice: Boolean get() = true

    override fun onCreate() {
        super.onCreate()
        com.noor.shared.DeviceClock.install()
        // 0.34: the words of the languages other than English and Arabic (resources).
        com.noor.shared.CoreWords.install(this)
        // (0.35) An alarm volume left changed by a process that ended while an Adhan sounded is put back.
        runCatching { com.noor.alerts.AlarmVolume.recoverSoon(this) }
        AlertNotifications.ensureChannels(this)
        // (Wear alerts audit, 16 December 2026: Direct Boot) Started by a prayer's alarm or the restart before the watch's
        // first unlock: only the alerts run then. Minhad Studio's check reads the app's own files, which cannot be read
        // until the unlock (it would end the process): it waits for it.
        if (androidx.core.os.UserManagerCompat.isUserUnlocked(this)) com.noor.wear.studio.StudioStore.enableForDevice(this)
        else runCatching {
            registerReceiver(object : android.content.BroadcastReceiver() {
                override fun onReceive(c: Context, i: Intent) { runCatching { unregisterReceiver(this) }; com.noor.wear.studio.StudioStore.enableForDevice(this@NoorWearApp) }
            }, android.content.IntentFilter(Intent.ACTION_USER_UNLOCKED))
        }
    }
}
