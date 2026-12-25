package com.noor.alerts

import android.app.ActivityManager
import android.app.AlarmManager
import android.app.ApplicationExitInfo
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.media.AudioManager
import android.os.Build
import android.os.Process
import android.os.SystemClock
import android.util.Log
import androidx.annotation.RequiresApi
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import java.time.Instant

/**
 * (25 December 2026) The net under a ring. Android may end Minhad in the middle of the Adhan (a phone maker's battery
 * rule, memory, a screen that held the app's main thread), and until now the Adhan then went silent for good. While a ring
 * sounds, one spare alarm stands [AHEAD_MS] ahead and is moved on every [STEP_MS] by the service that plays it: it never
 * comes due while Minhad lives. If Minhad is gone it does, Android starts Minhad for it as for any prayer (before the first
 * unlock too), and the ring goes on from where it would be by then: never from its beginning (but for an alarm's sound, which
 * goes round and round), softly, once only, and not at all with less than [LEAST_LEFT_MS] of it left.
 *
 * Everything it needs stands in the alarm itself (its intent's extras, kept by Android): nothing is written to the phone,
 * so nothing can be left behind. Cancelling the alarm takes all of it away, which every end of a ring does ([end]), Stop
 * in the touch itself. A restart or a force stop takes the alarm away too: the ring does not come back after either; nor after the
 * user's own Stop in Android's list of active apps, which leaves the alarm standing ([endedByUser]), nor while another alert
 * sounds that came in the silence (one sound at a time; the prayer's note and the history then tell of the one cut short).
 *
 * It is a plain exact alarm on the clock that counts from the phone's start: it shows no alarm clock in the status bar, is
 * never "the next alarm", stands in nothing Minhad keeps of what is armed ([AlertStore], so not in [HeldBroadcast] or the
 * widgets), and a changed clock or time zone does not move it. Where exact alarms are not allowed there is no net.
 */
internal object RingNet {
    const val ACTION = "com.noor.alerts.SPARE"
    /** How far ahead the spare stands: the longest silence, after Minhad is gone, until it is called. */
    const val AHEAD_MS = 20_000L
    const val STEP_MS = 8_000L
    const val LEAST_LEFT_MS = 15_000L
    /** The ring that goes on rises over at least this long. */
    const val SOFT_SECONDS = 8
    private const val REQUEST = 7_900

    /** The rings begun in this process, by the moment each began: such a ring is never brought back here, its process is not gone. */
    private val begunHere = HashSet<Long>()
    private class Under(val req: PlayRequest, val fallback: Boolean, val beganAt: Long, val wasOn: Boolean)
    private var under: Under? = null
    /** The user's last Stop in this process (since the phone's start, ms): a spare set before it that is on its way already is void. */
    private var stoppedAt = 0L

    /**
     * [req], accepted by the service at [since] (since the phone's start, ms), begins to sound now, in its [fallback] sound or its
     * own. A ring that has been brought back once gets no net again; nor one stopped since: the service hears of that in a moment.
     */
    @Synchronized fun begin(context: Context, req: PlayRequest, fallback: Boolean, since: Long) {
        // The spare of a ring cut short before this process began: this alert has come before it. Delivered now, it is closed:
        // [AdhanService.nowPlaying] has been this alert since the service accepted it, an earlier message of the main thread than
        // this one, and the spare is received there in a later one, however slow the start.
        if (begunHere.isEmpty()) runCatching { pending(context, null, PendingIntent.FLAG_NO_CREATE)?.send() }
        end(context)
        val now = SystemClock.elapsedRealtime()
        if (req.closedMs > 0 || stoppedAt in since..now) return
        begunHere += now
        under = Under(req, fallback, now, on(req, AlertScheduler.lockedConfig(context)))
        set(context, 0L, 0L)
    }

    /** [req] still sounds, at [positionMs] of a sound [lengthMs] long (0: not known). */
    @Synchronized fun step(context: Context, req: PlayRequest, positionMs: Long, lengthMs: Long) {
        if (under?.req === req) set(context, positionMs, lengthMs)
    }

    /** The ring is over, or stopped ([byUser]): nothing is left. */
    @Synchronized fun end(context: Context, byUser: Boolean = false) {
        if (byUser) stoppedAt = SystemClock.elapsedRealtime()
        under = null
        runCatching { pending(context, null, PendingIntent.FLAG_NO_CREATE)?.let { pi -> context.getSystemService(AlarmManager::class.java)?.cancel(pi); pi.cancel() } }
    }

    /** The settings changed: a ring whose prayer or alarm has been turned off since it began is not brought back. */
    @Synchronized fun settingsChanged(context: Context, config: WatchConfig?) {
        val u = under ?: return
        if (u.wasOn && !on(u.req, config)) end(context)
    }

    private fun set(context: Context, positionMs: Long, lengthMs: Long) {
        val u = under ?: return
        if (!AlertScheduler.canScheduleExact(context)) return
        val now = SystemClock.elapsedRealtime()
        runCatching {
            val i = Intent(context, AlertReceiver::class.java).setAction(ACTION).putExtras(u.req.toIntent(context))
                .putExtra(BEGAN, u.beganAt).putExtra(AT, now).putExtra(POSITION, positionMs).putExtra(LENGTH, lengthMs)
                .putExtra(FALLBACK, u.fallback).putExtra(WAS_ON, u.wasOn).putExtra(PID, Process.myPid())
            val pi = pending(context, i, PendingIntent.FLAG_UPDATE_CURRENT) ?: return
            context.getSystemService(AlarmManager::class.java)?.setExactAndAllowWhileIdle(AlarmManager.ELAPSED_REALTIME_WAKEUP, now + AHEAD_MS, pi)
        }.onFailure { Log.w("NoorAlert", "No spare alarm", it) }
    }

    private fun pending(context: Context, i: Intent?, flag: Int): PendingIntent? =
        PendingIntent.getBroadcast(context, REQUEST, i ?: Intent(context, AlertReceiver::class.java).setAction(ACTION), flag or PendingIntent.FLAG_IMMUTABLE)

    /** What to do with a spare that has come due. */
    internal sealed interface Then {
        /** Nothing: Minhad is alive, or the ring was stopped. */
        data object Nothing : Then
        /** Too little left, a call, turned off meanwhile, ended by the user, or another sounds: the history says that it was cut, and the prayer's note stays. */
        data class Close(val req: PlayRequest, val closedMs: Long) : Then
        data class GoOn(val req: PlayRequest) : Then
    }

    /**
     * The spare [i] is delivered at [now] (since the phone's start). [goneAt]: when the process that played ended, as Android
     * tells it (null: not told, then the last step); [leave]: it is not to come back, whatever is left of it. Pure but for this
     * process's own memory.
     */
    @Synchronized internal fun decide(i: Intent, now: Long, goneAt: Long?, inCall: Boolean, config: WatchConfig?, leave: Boolean = false): Then {
        val req = PlayRequest.from(i) ?: return Then.Nothing
        val began = i.getLongExtra(BEGAN, 0L); val at = i.getLongExtra(AT, 0L)
        if (began in begunHere || at < stoppedAt || at > now) return Then.Nothing
        val closed = ((goneAt ?: at).coerceIn(at, now) - began).coerceAtLeast(1L)
        if (leave || inCall || i.getBooleanExtra(WAS_ON, false) && !on(req, config)) return Then.Close(req, closed)
        val limitLeft = if (req.maxSeconds > 0) req.maxSeconds * 1000L - (now - began) else Long.MAX_VALUE
        val length = i.getLongExtra(LENGTH, 0L)
        val position = i.getLongExtra(POSITION, 0L) + (now - at)
        val left = minOf(limitLeft, if (length > 0 && !req.loop) length - position else Long.MAX_VALUE)
        if (left < LEAST_LEFT_MS) return Then.Close(req, closed)
        val fb = req.fallback.takeIf { i.getBooleanExtra(FALLBACK, false) }
        return Then.GoOn(req.copy(
            source = fb ?: req.source, fallback = if (fb != null) null else req.fallback, onFallback = fb != null,
            // (An alarm's sound goes round and round: it begins again at its beginning. Opened near the end of a short one, it
            // was past that place too seldom for the player to know that it is heard, and the fallback took over.)
            fromMs = if (req.loop) 0L else position, closedMs = closed,
            maxSeconds = if (req.maxSeconds > 0) ((limitLeft + 999) / 1000).toInt() else 0,
            gradualSeconds = maxOf(SOFT_SECONDS, req.gradualSeconds - ((now - began) / 1000).toInt()),
            // (An alarm shakes until it is stopped; a prayer's one shake has been.)
            vibrate = req.vibrate && req.loop))
    }

    /** The spare has come due ([AlertReceiver]). */
    fun fired(context: Context, i: Intent) {
        val now = SystemClock.elapsedRealtime()
        val mode = context.getSystemService(AudioManager::class.java)?.mode
        val inCall = mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE
        val at = i.getLongExtra(AT, 0L)
        val another = AdhanService.nowPlaying.value != null
        // (Used: Android keeps the intent of an alarm that has come, and [begin] would take it for one still to come.)
        if (!another) runCatching { pending(context, null, PendingIntent.FLAG_NO_CREATE)?.cancel() }
        val leave = another || endedByUser(context, i.getIntExtra(PID, 0))
        when (val then = decide(i, now, goneAt(context, now, at), inCall, AlertScheduler.lockedConfig(context), leave)) {
            Then.Nothing -> Unit
            is Then.Close -> close(context, then.req, then.closedMs)
            is Then.GoOn -> {
                Log.i("NoorAlert", "Android closed Minhad ${then.req.closedMs / 1000} s into a ring: it goes on from ${then.req.fromMs / 1000} s")
                if (then.req.logId != 0L) AlertLog.updateSoon(context, then.req.logId) { it.copy(closedMs = then.req.closedMs) }
                try { AdhanService.start(context, then.req) } catch (e: Exception) {
                    Log.w("NoorAlert", "The ring could not go on", e)
                    close(context, then.req, then.req.closedMs)
                }
            }
        }
    }

    /** [req], cut short after [closedMs], does not go on. */
    fun close(context: Context, req: PlayRequest, closedMs: Long) {
        if (req.logId != 0L) AlertLog.updateSoon(context, req.logId) { it.copy(closedMs = closedMs, playedMs = closedMs) }
        // (As an ordinary end leaves it: the prayer's note, or an alarm nobody stopped.)
        if (req.keepNotification || req.alarmId != 0) AlertNotifications.post(context, req.notificationId, AlertNotifications.CHANNEL_SILENT, req.title, req.body,
            Instant.ofEpochMilli(req.atMs), timeoutMs = AlertNotifications.prayerNoteStays(req.nextPrayerAtMs))
    }

    /** Whether what [req] rings for is still on in [config]; true where that cannot be told. */
    private fun on(req: PlayRequest, config: WatchConfig?): Boolean {
        val alerts = config?.alerts ?: return true
        if (req.alarmText != null) return true
        if (req.alarmId != 0) return alerts.alarms.any { it.id == req.alarmId && it.enabled }
        val prayer = Prayer.entries.firstOrNull { AlertNotifications.idFor(it) == req.notificationId } ?: return true
        return alerts.enabled && alerts.alert(prayer).enabled
    }

    /**
     * When the process that played ended (since the phone's start, ms): after the spare was last moved on, [at], and before [now].
     * Android keeps its list by the phone's clock, so its newest may be of a day that has not come, after a clock that ran ahead.
     * Null: Android does not say (before Android 11), or nothing in its list fits.
     */
    internal fun goneAt(context: Context, now: Long, at: Long): Long? = if (Build.VERSION.SDK_INT < 30) null else
        endings(context).map { now - (System.currentTimeMillis() - it.timestamp) }.filter { it in at..now }.maxOrNull()

    /**
     * Whether the user ended the process [pid], which played, themselves: "Stop" in Android's list of active apps (Android 13 and
     * later). It ends the app and leaves its alarms standing, and tells the app nothing but this reason.
     */
    private fun endedByUser(context: Context, pid: Int): Boolean = Build.VERSION.SDK_INT >= 30 &&
        // (The newest with that number: Android gives the numbers out again.)
        endings(context).firstOrNull { it.pid == pid }?.reason.let { it == ApplicationExitInfo.REASON_USER_REQUESTED || it == ApplicationExitInfo.REASON_USER_STOPPED }

    @RequiresApi(30) private fun endings(context: Context): List<ApplicationExitInfo> = runCatching {
        context.getSystemService(ActivityManager::class.java).getHistoricalProcessExitReasons(context.packageName, 0, 0)
    }.getOrDefault(emptyList())

    /** For tests: this process is a new one. */
    @Synchronized internal fun forgetProcess() { begunHere.clear(); under = null; stoppedAt = 0L }

    private const val BEGAN = "netBegan"
    private const val AT = "netAt"
    private const val POSITION = "netPosition"
    private const val LENGTH = "netLength"
    private const val FALLBACK = "netFallback"
    private const val WAS_ON = "netOn"
    private const val PID = "netPid"
}
