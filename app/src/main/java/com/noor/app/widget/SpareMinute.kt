package com.noor.app.widget

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.noor.app.notify.StatusNotification
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import java.util.EnumMap

/**
 * (25 December 2026) How the widgets' and the countdown notification's own alarms pass Android's battery saver, where the
 * app may set exact alarms.
 *
 * Under the saver Android holds back an app's ordinary alarms, exact ones as well, for as long as the app is idle: from
 * about a minute after it last did anything. One set for later than that was held back for good ("+30:00" ran on, the
 * date stayed yesterday's), and a minute's too once the chain of minutes was broken, or was begun while the app was idle
 * (a widget just placed): the widget stood still beside its turning seconds until Android's own half-hourly update.
 *
 * An alarm "while idle" is let through, but Android counts each one it delivers while the saver is on, and gives an app 72
 * an hour, all its alarms together: a prayer's reminder, a user's alarm's own notice and the ringing screen's picture need
 * theirs. So:
 *  - a change more than [AFTER_MS] away (a prayer, the end of a "+", midnight, a quarter hour) has one: a few an hour;
 *  - a minute's has not: an ordinary alarm, with one spare "while idle" behind them all, [AFTER_MS] after the first, moved
 *    on by each update. While the ordinary ones come it is never delivered; held back, it comes once, the app is no longer
 *    idle, and they come again. If they never did it would come every second minute: 30 an hour.
 *
 * None of them wakes a sleeping phone. (Without the permission for exact alarms Android gives an app 7 an hour, which are
 * the Adhan's: the callers set an ordinary, inexact alarm there, and no spare.)
 */
internal object SpareMinute {
    enum class Of { WIDGETS, STATUS }

    /** Past the next minute's change, so that the one after it is always a minute on; and past the minute an app stays active. */
    const val AFTER_MS = 65_000L
    private const val REQUEST = 7312

    /** When each one's ordinary alarm is due (wall clock, ms). */
    private val due = EnumMap<Of, Long>(Of::class.java)

    /** Sets [who]'s exact alarm [pi] for [at], as it is [now] (wall clock, ms), so that it comes under the battery saver too. */
    @Synchronized fun setExact(app: Context, am: AlarmManager, who: Of, at: Long, now: Long, pi: PendingIntent) {
        if (at - now > AFTER_MS) { am.setExactAndAllowWhileIdle(AlarmManager.RTC, at, pi); due.remove(who) }
        else { am.setExact(AlarmManager.RTC, at, pi); due[who] = at }
        spare(app, am)
    }

    /** [who] has no exact alarm any more. */
    @Synchronized fun none(app: Context, am: AlarmManager, who: Of) { if (due.remove(who) != null) spare(app, am) }

    /** Delivered: whatever still has a next change says so again as it is rebuilt. */
    @Synchronized internal fun delivered() = due.clear()

    private fun spare(app: Context, am: AlarmManager) {
        val intent = Intent(app, SpareMinuteReceiver::class.java)
        val first = due.values.minOrNull()
        if (first != null) am.setExactAndAllowWhileIdle(AlarmManager.RTC, first + AFTER_MS,
            PendingIntent.getBroadcast(app, REQUEST, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE))
        else PendingIntent.getBroadcast(app, REQUEST, intent, PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE)?.let { am.cancel(it); it.cancel() }
    }
}

/** The spare alarm came: the minutes' own were held back. Both are rebuilt, and set their next. */
class SpareMinuteReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        val done = com.noor.alerts.HeldBroadcast.hold(app, goAsync())
        android.util.Log.i("NoorWidgets", "the minutes' own alarms were held back: the spare one came")
        SpareMinute.delivered()
        CoroutineScope(Dispatchers.Default).launch {
            try {
                // (Each arms its next first of all: a failure is tried again.)
                runCatching { Widgets.ahead(app, Widgets.clock().toEpochMilli()) }
                runCatching { StatusNotification.refresh(app) }
            } finally { done() }
        }
    }
}
