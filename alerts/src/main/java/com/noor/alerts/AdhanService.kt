package com.noor.alerts

import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.os.Build
import android.os.IBinder
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.app.ActivityManager
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.io.File
import java.time.Instant

/** Everything the service needs, prepared by the dispatcher so the service can show its notification at once. */
internal data class PlayRequest(
    val notificationId: Int,
    val title: String,
    val body: String,
    val atMs: Long,
    val detail: String?,
    val stopLabel: String,
    val source: SoundSource,
    val volumePercent: Int,
    val gradualSeconds: Int,
    val maxSeconds: Int,
    val vibrate: Boolean,
    /** Post a regular prayer notification when the sound ends, so the time stays visible. */
    val keepNotification: Boolean,
    /** The alert-history entry to complete when the sound ends (0 = previews and tests outside the history). */
    val logId: Long = 0,
    /** Played if [source] cannot be played (Noor's default short Adhan or chime). */
    val fallback: SoundSource? = null,
    val fallbackNote: String? = null,
    val failedNote: String? = null,
    /** 0.17: an alarm ([PrayerAlarm][com.noor.prayer.alerts.PrayerAlarm] id), 0 for the Adhan and its tests. */
    val alarmId: Int = 0,
    /** With an alarm: the minutes Snooze puts it off by (0 = no Snooze). */
    val snoozeMinutes: Int = 0,
    /** Played again and again until stopped (alarms), within [maxSeconds]. */
    val loop: Boolean = false,
    /** An alarm's prayer date, for Snooze. */
    val alarmDate: String? = null,
    /** The Snooze button's words ("Snooze 10 min"), in the user's language and digits; null for none. */
    val snoozeLabel: String? = null,
    /** A tried alarm (not saved, or not due): the alarm itself, so its Snooze rings the same again. */
    val alarmText: String? = null,
    /** 0.22: when the next prayer begins (0 = unknown): the prayer's notification left after the sound goes then. */
    val nextPrayerAtMs: Long = 0L,
    /**
     * (0.35 bug hunt) An alarm that a call ends before this time (ms) is put off for a few minutes rather than dropped;
     * 0 (the Adhan, a tried alarm): a call ends it, as before.
     */
    val callSnoozeUntilMs: Long = 0L,
    /**
     * (15 December 2026) An alarm: how many times this ring has been snoozed already (0: its own ring); a snooze made
     * now is one more ([AlertScheduler.snooze]). A call's put-off is not counted.
     */
    val snoozeCount: Int = 0,
    /**
     * (15 December 2026, Samsung) An alarm left ringing until its time is up snoozes by itself (its snooze minutes)
     * instead of stopping, while its repeats last ([com.noor.prayer.alerts.PrayerAlarm.snoozesByItself]).
     */
    val snoozeByItself: Boolean = false,
    /** (25 December 2026) A ring that goes on after Android ended Minhad in the middle of it ([RingNet]): where in the sound it goes on. */
    val fromMs: Long = 0L,
    /** With it: how long it had sounded when Minhad was ended; 0: an ordinary ring. */
    val closedMs: Long = 0L,
    /** With it: [source] is the sound that was played in the chosen one's place. */
    val onFallback: Boolean = false,
    /** (25 December 2026) The line the ringing screen reads, where the notification's own ([body]) says more (a test's); null: the same. */
    val screenBody: String? = null,
) {
    val test: Boolean get() = screenBody != null && screenBody != body

    fun toIntent(context: Context): Intent = Intent(context, AdhanService::class.java).setAction(AdhanService.ACTION_PLAY)
        .putExtra("id", notificationId).putExtra("title", title).putExtra("body", body).putExtra("at", atMs)
        .putExtra("detail", detail).putExtra("stop", stopLabel)
        .putExtra("asset", (source as? SoundSource.Asset)?.path).putExtra("file", (source as? SoundSource.LocalFile)?.file?.absolutePath)
        .putExtra("uri", (source as? SoundSource.System)?.uri).putExtra("fbUri", (fallback as? SoundSource.System)?.uri)
        .putExtra("alarm", alarmId).putExtra("snooze", snoozeMinutes).putExtra("loop", loop).putExtra("alarmDate", alarmDate).putExtra("snoozeLabel", snoozeLabel).putExtra("alarmText", alarmText)
        .putExtra("volume", volumePercent).putExtra("gradual", gradualSeconds).putExtra("max", maxSeconds)
        .putExtra("vibrate", vibrate).putExtra("keep", keepNotification)
        .putExtra("log", logId)
        .putExtra("fbAsset", (fallback as? SoundSource.Asset)?.path).putExtra("fbFile", (fallback as? SoundSource.LocalFile)?.file?.absolutePath)
        .putExtra("fbNote", fallbackNote).putExtra("failNote", failedNote).putExtra("nextAt", nextPrayerAtMs).putExtra("callUntil", callSnoozeUntilMs)
        .putExtra("snoozeCount", snoozeCount).putExtra("snoozeAuto", snoozeByItself).putExtra("screenBody", screenBody)
        .putExtra("from", fromMs).putExtra("closed", closedMs).putExtra("onFb", onFallback)

    companion object {
        fun from(i: Intent): PlayRequest? {
            val source = i.getStringExtra("asset")?.let { SoundSource.Asset(it) }
                ?: i.getStringExtra("file")?.let { SoundSource.LocalFile(File(it)) }
                ?: i.getStringExtra("uri")?.let { SoundSource.System(it) } ?: return null
            return PlayRequest(i.getIntExtra("id", AlertNotifications.ID_PLAYING), i.getStringExtra("title") ?: return null,
                i.getStringExtra("body") ?: "", i.getLongExtra("at", System.currentTimeMillis()), i.getStringExtra("detail"),
                i.getStringExtra("stop") ?: "Stop", source, i.getIntExtra("volume", 80), i.getIntExtra("gradual", 0),
                i.getIntExtra("max", 0), i.getBooleanExtra("vibrate", false), i.getBooleanExtra("keep", true),
                logId = i.getLongExtra("log", 0L),
                fallback = i.getStringExtra("fbAsset")?.let { SoundSource.Asset(it) } ?: i.getStringExtra("fbFile")?.let { SoundSource.LocalFile(File(it)) }
                    ?: i.getStringExtra("fbUri")?.let { SoundSource.System(it) },
                fallbackNote = i.getStringExtra("fbNote"), failedNote = i.getStringExtra("failNote"),
                alarmId = i.getIntExtra("alarm", 0), snoozeMinutes = i.getIntExtra("snooze", 0), loop = i.getBooleanExtra("loop", false),
                alarmDate = i.getStringExtra("alarmDate"), snoozeLabel = i.getStringExtra("snoozeLabel"),
                alarmText = i.getStringExtra("alarmText"), nextPrayerAtMs = i.getLongExtra("nextAt", 0L), callSnoozeUntilMs = i.getLongExtra("callUntil", 0L),
                snoozeCount = i.getIntExtra("snoozeCount", 0), snoozeByItself = i.getBooleanExtra("snoozeAuto", false), screenBody = i.getStringExtra("screenBody"),
                fromMs = i.getLongExtra("from", 0L), closedMs = i.getLongExtra("closed", 0L), onFallback = i.getBooleanExtra("onFb", false))
        }
    }
}

/**
 * Plays the Adhan (or another alert sound) as a foreground service, so it keeps playing with the screen off and the
 * user always has a visible Stop button. The service exists only while a sound plays.
 */
class AdhanService : Service() {
    private lateinit var player: AlertPlayer
    private var current: PlayRequest? = null
    /** Whether [current] is sounding with its fallback (the chosen sound could not be played). */
    private var currentFallback = false
    /** The notification of [current] vibrates itself ([AlertNotifications.CHANNEL_ADHAN_BUZZ]). */
    private var currentBuzz = false
    /** The watch was in theater mode when [current] began: Android muted it ([AlertNotifications.theaterMode]). */
    private var currentTheater = false
    /**
     * (11 December 2026) The request whose sound [player] was last asked to play. Since the sound starts in a message
     * after onStartCommand, the player may for a moment still hold the alert a new one is taking the place of.
     */
    private var sounding: PlayRequest? = null
    /** When [current] was accepted (since the phone's start, ms): a Stop after it and before its sound leaves it without a net ([RingNet.begin]). */
    private var acceptedAt = 0L
    private val main = Handler(Looper.getMainLooper())
    /**
     * (0.35 bug hunt) The latest start delivered: the service stops for it only ([shutdown]), so a start Android has
     * queued and not yet delivered (an alarm due just as an Adhan ends) is not stopped with the service before it calls
     * startForeground, which Android answers by closing the app (and the alarm is lost).
     */
    private var lastStartId = 0
    /**
     * (0.35 bug hunt) Held from the moment a sound is asked for until it has had time to start (the player holds its
     * own once playing): with the screen off nothing kept the processor awake between the alarm's delivery and the
     * sound's start (up to a second waiting for the foreground, and the player's preparing).
     */
    private var starting: android.os.PowerManager.WakeLock? = null
    /**
     * (Alerts audit, 16 December 2026) The id the playing notification has now: [AlertNotifications.ID_PLAYING] or
     * [AlertNotifications.ID_PLAYING_2]. An alert taking the place of one still sounding is posted under the other
     * ([foreground]), so Android sees a new notification and decides on its full-screen screen again: until now it was
     * an update of the same one, and on Android 16 an update never opens the screen (Fajr's Adhan replacing an alarm
     * whose screen had been put away, the phone asleep, sounded with no screen and so no Volume-down Stop).
     */
    private var playingId = AlertNotifications.ID_PLAYING
    /** The volume keys, from just before the sound to its end ([VolumeKeys]: Android 17 and later). */
    internal var keys: VolumeKeys? = null

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        player = AlertPlayer(this)
        live = this
        // (ANR, 11 December 2026) Only when one is missing: the app makes them at its start, and onCreate is timed by
        // Android with onStartCommand (making them all, in the app's language, is some ten calls to Android).
        AlertNotifications.ensureChannelsIfMissing(this)
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        lastStartId = startId
        when (intent?.action) {
            ACTION_PLAY -> {
                val req = intent.let(PlayRequest::from)
                if (req == null) {
                    // (0.35 bug hunt) Started with startForegroundService: in the foreground first (or Android closes the
                    // app), then stopped, unless something is sounding.
                    runCatching {
                        val n = current?.let { AlertNotifications.playing(this, it.title, it.body, Instant.ofEpochMilli(it.atMs), it.detail, it.stopLabel, snooze(it), id = playingId, buzz = currentBuzz, test = it.test) }
                            ?: AlertNotifications.placeholder(this)
                        foreground(playingId, n)
                    }
                    if (current == null) shutdown()
                    return START_NOT_STICKY
                }
                holdAwake()
                // (0.33 bug hunt) An Adhan sounding now is never cut short by an alarm. The dispatcher sends an alarm
                // as a notification while an Adhan plays, but an alarm due in the same minute as a prayer is sent before
                // the Adhan has begun (both alarms arrive at once): it reached here second and replaced the Adhan a
                // moment after it began. Here the order is known: the Adhan stays, the alarm comes as a notification.
                // (Nor does a ring that goes on take the place of one begun since: its spare came due between that one's start and
                // this moment, when nothing sounded yet. It is closed, as [RingNet.fired] closes one that comes a moment later.)
                current?.takeIf { req.closedMs > 0 || it.alarmId == 0 && req.alarmId != 0 }?.let { adhan ->
                    val n = AlertNotifications.playing(this, adhan.title, adhan.body, Instant.ofEpochMilli(adhan.atMs), adhan.detail, adhan.stopLabel, snooze(adhan), id = playingId, buzz = currentBuzz, test = adhan.test)
                    // (25 December 2026: refused, the Adhan goes on as it was, and the alarm is still told.)
                    runCatching { foreground(playingId, n) }
                    if (req.closedMs > 0) { RingNet.close(this, req, req.closedMs); return START_NOT_STICKY }
                    AlertNotifications.post(this, req.notificationId, AlertNotifications.CHANNEL_NOTIFY, req.title, req.body, Instant.ofEpochMilli(req.atMs),
                        timeoutMs = if (req.nextPrayerAtMs > 0) AlertNotifications.prayerNoteStays(req.nextPrayerAtMs) else AlertNotifications.NOTE_STAYS_MS)
                    return START_NOT_STICKY
                }
                // (0.35 bug hunt: one taking another's place alerts again, so its screen and heads-up come. Alerts audit,
                // 16 December 2026: posted anew under the other playing id, the service in the foreground with it before
                // the old one is taken away, since Android 16 opens the screen only for a notification newly posted.)
                val replacing = current != null
                val newId = if (replacing) otherPlayingId(playingId) else playingId
                // (Wear alerts audit, 16 December 2026) On the watch a prayer set to vibrate has its notification vibrate,
                // the player's own vibration left out, so the watch vibrates once and the notice comes up as a heads-up.
                val shakes = req.vibrate || AudioOutputs.silentDevice(this)
                val buzz = shakes && req.alarmId == 0 && !req.loop && AlertNotifications.canBuzz(this)
                val n = AlertNotifications.playing(this, req.title, req.body, Instant.ofEpochMilli(req.atMs), req.detail, req.stopLabel, snooze(req),
                    alertAgain = replacing, id = newId, buzz = buzz, test = req.test)
                // (25 December 2026) Android may refuse here too, not only as the service is started: from Android 15 a
                // service that plays media may not go to the foreground in the 20 seconds after a restart's broadcast, when a
                // prayer that came while the phone was restarting is delivered. Uncaught, it ended the app: no Adhan, no
                // notification, "starting" in the history. Now Android plays the backup itself, as where it refuses the start.
                try { foreground(newId, n) } catch (e: Exception) {
                    android.util.Log.w("NoorAlert", "The foreground was refused", e)
                    // (A ring that goes on was heard already: the backup would begin it anew.)
                    if (req.closedMs > 0) RingNet.close(this, req, req.closedMs)
                    else {
                        log(req) { it.copy(outcome = AlertOutcome.BACKUP_SOUND, detail = listOfNotNull(it.detail, "${e.javaClass.simpleName}: ${e.message}").joinToString("; ")) }
                        backup(req)
                    }
                    // (What sounds already goes on.)
                    if (current == null) shutdown()
                    return START_NOT_STICKY
                }
                current?.let { old ->
                    // (0.33 bug hunt) What the next alert cuts short is closed in the history as what was heard of it.
                    // Until 0.32 its entry stayed "started playing; Android closed Minhad before the end could be
                    // recorded" for good, which was not what happened.
                    val heardMs = player.playedMs
                    log(old) { r -> if (r.outcome != AlertOutcome.STARTING) r else r.copy(outcome = if (currentFallback) AlertOutcome.PLAYED_FALLBACK else AlertOutcome.PLAYED,
                        playedMs = heardMs, detail = listOfNotNull(r.detail, "ended by the next alert").joinToString("; ")) }
                    finishNotification(old, null)
                    // (0.17: an alarm cut short by the Adhan, or by another alarm, stays in the shade, so it is not lost.)
                    if (old.alarmId != 0) AlertNotifications.post(this, old.notificationId, AlertNotifications.CHANNEL_SILENT, old.title, old.body, Instant.ofEpochMilli(old.atMs),
                        timeoutMs = AlertNotifications.prayerNoteStays(old.nextPrayerAtMs))
                }
                // (An alarm's vibration repeats until stopped: it never runs on into what replaces it.)
                stopVibration(this)
                current = req
                currentBuzz = buzz
                currentTheater = AlertNotifications.theaterMode(this)
                currentFallback = false
                playing.value = Playing(req.title, req.screenBody ?: req.body, req.atMs, req.alarmId, snooze(req),
                    // (0.33, for the ringing screen to read: nothing here changes what is played or when.)
                    prayer = if (req.alarmId == 0) com.noor.prayer.Prayer.entries.firstOrNull { AlertNotifications.idFor(it) == req.notificationId } else null,
                    asset = (req.source as? SoundSource.Asset)?.path, file = (req.source as? SoundSource.LocalFile)?.file?.absolutePath,
                    gradualSeconds = req.gradualSeconds, maxSeconds = req.maxSeconds, loop = req.loop, snoozeMinutes = if (req.alarmId != 0) req.snoozeMinutes else 0,
                    snoozeSlot = AlertScheduler.snoozeSlot(req))
                // (An alarm vibrates until it is stopped, as an alarm clock does.)
                // (0.33: and on a device with no speaker and no headphones, a watch say, whatever the setting: the sound
                // cannot be heard there, and the prayer would pass without a sign.)
                // (Wear alerts audit) Also when Do Not Disturb, theater mode or the charger keeps Android from vibrating for it: once.
                if (shakes && !(buzz && AlertNotifications.noticeVibrates(this))) vibrate(this, repeat = req.loop)
                // Claim audio only once Android counts this service as running in the foreground (normally at once;
                // at most a second): on Android 17 a request made a moment too early is refused as from the background.
                // (ANR, 11 December 2026) Never inside onStartCommand: Android allows it 20 seconds, with onCreate,
                // and setting the sound up (the alarm volume: a dozen calls to Android's audio service and two writes to
                // the disk; audio focus; opening the player) took more than 16 of them on a starved emulator after the
                // notification was up. In a message of its own it starts a moment later, once onStartCommand has
                // returned. ([current] === [req]: a Stop or another alert that came first is not undone.)
                val since = SystemClock.elapsedRealtime()
                acceptedAt = since
                main.post { if (current === req && keys == null) keys = VolumeKeys.listen(this) { onVolumeKey() } }
                main.post { whenForeground(since) { if (current === req) start(req, req.source, usingFallback = req.onFallback) } }
            }
            ACTION_STOP -> {
                RingNet.end(this, byUser = true)
                val req = current
                when {
                    player.isPlaying && sounding === req -> player.stop()
                    // (0.32 bug hunt) Stop in the moment before the sound starts (up to a second, [whenForeground]):
                    // ended as a stop by the user, so the prayer's notification stays in the shade and its history
                    // entry is closed, as when Stop comes a second later. (It used to be dropped: no notification,
                    // and the history said "starting" for good.) (11 December 2026: what the player still holds then is
                    // the alert this one is taking the place of, and it goes too.)
                    req != null -> {
                        player.stop(notify = false)
                        log(req) { it.copy(outcome = AlertOutcome.PLAYED, playedMs = 0, stoppedByUser = true) }
                        done(req, note = null)
                    }
                    else -> { stopVibration(this); shutdown() }
                }
            }
            // 0.17: an alarm put off for its snooze minutes: armed again, and a note says until when.
            ACTION_SNOOZE -> {
                val req = current
                if (req != null && req.alarmId != 0 && req.snoozeMinutes > 0) {
                    current = null
                    player.stop(notify = false)
                    stopVibration(this)
                    AlertScheduler.snooze(this, req)
                    shutdown()
                }
                // (0.33 bug hunt) Snooze pressed in the moment the Adhan took the ringing alarm's place (or on anything that
                // cannot be snoozed): until 0.32 it ended whatever was sounding, the Adhan included, with no notification
                // left and "started" for good in the history. Now it ends nothing but an empty service.
                else if (req == null) shutdown()
            }
            // 0.33: the ringing screen's "Stop alarm" on a snoozed alarm: the snooze is cancelled, as its note's Dismiss
            // does. Sent through the service, so it is handled after the Snooze it follows (the intents come in order).
            // Nothing that is sounding is touched.
            ACTION_CANCEL_SNOOZE -> {
                val slot = intent.getIntExtra(EXTRA_SLOT, -1)
                if (slot >= 0) AlertScheduler.cancelSnooze(this, slot)
                if (current == null) shutdown()
            }
            else -> shutdown()
        }
        return START_NOT_STICKY
    }

    /** As the ringing screen's rule: the Adhan stops, an alarm with Snooze snoozes, one without stops. */
    private fun onVolumeKey() { current?.let { if (snooze(it) != null) snooze(this) else stop(this) } }

    private fun forgetKeys() { keys?.release(); keys = null }

    private fun start(req: PlayRequest, source: SoundSource, usingFallback: Boolean) {
        currentFallback = usingFallback
        sounding = req
        // (From here on the ring is brought back should Android end Minhad before its end: [RingNet].)
        RingNet.begin(this, req, usingFallback, acceptedAt)
        main.removeCallbacks(netStep)
        main.postDelayed(netStep, NET_FIRST_MS)
        player.play(source, req.volumePercent, req.gradualSeconds, req.maxSeconds, req.loop, fromMs = req.fromMs.toInt()) { result ->
            ended(req, if (req.closedMs > 0 && result.played) result.copy(playedMs = req.closedMs + result.playedMs) else result, usingFallback)
        }
    }

    /** While a ring sounds, its spare alarm is moved on ([RingNet.step]): first soon, when the sound's length is known. */
    private val netStep = object : Runnable {
        override fun run() {
            val req = current ?: return
            if (sounding === req && player.isPlaying) RingNet.step(this@AdhanService, req, player.positionMs.toLong(), player.durationMs.toLong())
            main.postDelayed(this, RingNet.STEP_MS)
        }
    }

    private fun whenForeground(since: Long, action: () -> Unit) {
        val info = ActivityManager.RunningAppProcessInfo()
        runCatching { ActivityManager.getMyMemoryState(info) }
        if (info.importance <= ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND_SERVICE ||
            SystemClock.elapsedRealtime() - since >= FOREGROUND_WAIT_MS) action()
        else main.postDelayed({ whenForeground(since, action) }, 50)
    }

    /** One play ended: record it, or, if nothing was heard, try the next way of making the prayer heard. */
    private fun ended(req: PlayRequest, result: PlayResult, usingFallback: Boolean) {
        if (current !== req) return
        // (0.35 bug hunt) One of the user's alarms ended by a call is put off for a few minutes, as an alarm clock does,
        // not dropped (until 0.34: a silent note, and no wake-up). The Adhan keeps its rule: a call ends it.
        if (result.byCall && req.alarmId != 0 && AlertClock.nowMs() < req.callSnoozeUntilMs) {
            current = null
            stopVibration(this)
            AlertScheduler.snoozeAlarm(this, AlertScheduler.snoozeSlot(req), req.alarmId, req.alarmDate ?: java.time.LocalDate.now().toString(),
                AlertScheduler.CALL_SNOOZE_MINUTES, req.title, req.alarmText, byCall = true, count = req.snoozeCount)
            shutdown()
            return
        }
        // (Bug hunt, 10 December 2026) A call that began before the Adhan's sound came out ends it, as a call does once it
        // plays: a silent note, never the fallback sound or Android's backup Adhan during the call.
        if (result.byCall && req.alarmId == 0 && !result.played) {
            log(req) { it.copy(outcome = AlertOutcome.SILENT, detail = listOfNotNull(it.detail, "a call began", result.report).joinToString("; ")) }
            stopVibration(this)
            current = null
            AlertNotifications.post(this, req.notificationId, AlertNotifications.CHANNEL_SILENT, req.title, req.body,
                Instant.ofEpochMilli(req.atMs), timeoutMs = AlertNotifications.prayerNoteStays(req.nextPrayerAtMs))
            shutdown()
            return
        }
        if (result.played) {
            log(req) { it.copy(outcome = if (usingFallback) AlertOutcome.PLAYED_FALLBACK else AlertOutcome.PLAYED,
                playedMs = result.playedMs, stoppedByUser = result.stoppedByUser,
                detail = listOfNotNull(it.detail, result.report).joinToString("; ").ifEmpty { null }) }
            // (15 December 2026, as Samsung's: "if you miss the alarm while snooze is on, it keeps sounding up to the set
            // count". An alarm nobody stopped, its time up, snoozes by itself while its repeats last.)
            if (req.alarmId != 0 && !result.stoppedByUser && req.snoozeByItself && req.snoozeMinutes > 0) {
                current = null
                stopVibration(this)
                AlertScheduler.snooze(this, req)
                shutdown()
                return
            }
            // (0.17: an alarm nobody stopped, silenced after its ten minutes, stays in the shade, as a missed alarm does.)
            if (req.alarmId != 0 && !result.stoppedByUser) AlertNotifications.post(this, req.notificationId, AlertNotifications.CHANNEL_SILENT, req.title, req.body,
                Instant.ofEpochMilli(req.atMs), timeoutMs = AlertNotifications.prayerNoteStays(req.nextPrayerAtMs))
            done(req, note = if (usingFallback) req.fallbackNote else null)
            return
        }
        val fb = req.fallback
        if (!usingFallback && fb != null && !result.stoppedByUser) {
            log(req) { it.copy(detail = "chosen sound: ${result.error}") }
            val n = AlertNotifications.playing(this, req.title, req.body, Instant.ofEpochMilli(req.atMs),
                listOfNotNull(req.detail, req.fallbackNote).joinToString("\n"), req.stopLabel, snooze(req), buzz = currentBuzz, test = req.test)
            runCatching { androidx.core.app.NotificationManagerCompat.from(this).notify(playingId, n) }
            start(req, fb, usingFallback = true)
            return
        }
        if (result.stoppedByUser) {
            log(req) { it.copy(outcome = AlertOutcome.PLAYED, playedMs = 0, stoppedByUser = true,
                detail = listOfNotNull(it.detail, result.report).joinToString("; ").ifEmpty { null }) }
            done(req, note = null); return
        }
        // Noor's own player could not play anything on this device: Android's notification system plays the backup Adhan.
        log(req) { it.copy(outcome = AlertOutcome.BACKUP_SOUND, detail = listOfNotNull(it.detail, "player: ${result.error}", result.report).joinToString("; ")) }
        stopVibration(this)
        current = null
        backup(req)
        shutdown()
    }

    /** Android itself makes [req] heard, with a notification: the backup Adhan, or for an alarm the phone's alarm sound. */
    private fun backup(req: PlayRequest) {
        // (An alarm never falls back to the backup Adhan: an Adhan before or after its time would mislead. 0.35 bug hunt:
        // Android rings the phone's own alarm sound with a notification instead, the alarms' backup; until 0.34 a plain
        // notification ding.)
        if (req.alarmId != 0) AlertNotifications.postAlarmBackup(this, req.notificationId, req.title, req.body,
            Instant.ofEpochMilli(req.atMs), req.failedNote)
        else AlertNotifications.postBackup(this, req.notificationId, req.title, req.body, Instant.ofEpochMilli(req.atMs),
            listOfNotNull(req.detail, req.failedNote).joinToString("\n").ifEmpty { null }, AlertNotifications.prayerNoteStays(req.nextPrayerAtMs))
    }

    /**
     * (ANR, 11 December 2026) Written on [alertScope], in order ([AlertLog.updateSoon]): the history is a file read and
     * written whole, and this runs on the main thread, in onStartCommand too (an alert cut short, a Stop).
     */
    private fun log(req: PlayRequest, change: (AlertRecord) -> AlertRecord) {
        if (req.logId == 0L) return
        val muted = req === current && currentTheater
        AlertLog.updateSoon(this, req.logId) { mutedByTheater(change(it), muted) }
    }

    private fun done(req: PlayRequest, note: String?) {
        if (current !== req) return
        stopVibration(this)
        finishNotification(req, note)
        current = null
        shutdown()
    }

    /**
     * What is playing now, for the Adhan screen. 0.33: the ringing screen also reads which prayer it is ([prayer], null
     * for an alarm), what was asked to sound ([asset]: a bundled file's path, [file]: a recording of the user's; both null
     * for the phone's own alarm sound), the rise ([gradualSeconds]), the limit ([maxSeconds], 0 = none), whether it is
     * played over and over ([loop]) and an alarm's Snooze in minutes ([snoozeMinutes], 0 = none), and which snooze it
     * makes ([snoozeSlot], for [cancelSnooze]: the alarm's id, 0 for a tried alarm).
     */
    data class Playing(val title: String, val body: String, val atMs: Long, val alarmId: Int = 0, val snoozeLabel: String? = null,
        val prayer: com.noor.prayer.Prayer? = null, val asset: String? = null, val file: String? = null,
        val gradualSeconds: Int = 0, val maxSeconds: Int = 0, val loop: Boolean = false, val snoozeMinutes: Int = 0, val snoozeSlot: Int = 0)

    /** 0.33: where the sound is and how long it is, in milliseconds (0 until it has started, or for an unknown length). */
    data class Progress(val positionMs: Int, val durationMs: Int)

    /** The Snooze button's label for [req] ("Snooze 10 min"), or null for none. */
    private fun snooze(req: PlayRequest): String? = if (req.alarmId != 0 && req.snoozeMinutes > 0) req.snoozeLabel else null

    private fun finishNotification(req: PlayRequest, note: String?) {
        if (req.keepNotification) AlertNotifications.post(this, req.notificationId, AlertNotifications.CHANNEL_SILENT, req.title, req.body,
            Instant.ofEpochMilli(req.atMs), listOfNotNull(req.detail, note).joinToString("\n").ifEmpty { null },
            AlertNotifications.prayerNoteStays(req.nextPrayerAtMs))
    }

    private fun shutdown() {
        main.removeCallbacks(netStep)
        RingNet.end(this)
        current = null
        forgetKeys()
        playing.value = null
        letSleep()
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        runCatching { alertHost?.playingEnded(this) }
        stopSelf(lastStartId)
    }

    /**
     * In the foreground with [n] under [id]. (Alerts audit, 16 December 2026) When [id] is not the one shown until now,
     * Android takes the old one away itself as the service moves to the new; it is cancelled here too, after, so the
     * service is never without its notification and no stale playing notification can stay.
     */
    private fun foreground(id: Int, n: android.app.Notification) {
        ServiceCompat.startForeground(this, id, n, if (Build.VERSION.SDK_INT >= 29) ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK else 0)
        val old = playingId
        playingId = id
        if (old != id) runCatching { getSystemService(android.app.NotificationManager::class.java)?.cancel(old) }
    }

    private fun holdAwake() {
        runCatching {
            val lock = starting ?: getSystemService(android.os.PowerManager::class.java)
                ?.newWakeLock(android.os.PowerManager.PARTIAL_WAKE_LOCK, "Minhad:alertStart")?.also { it.setReferenceCounted(false); starting = it }
            // (Long enough for the wait for the foreground and the player's preparing, with its own time limit.)
            lock?.acquire(START_AWAKE_MS)
        }
    }

    private fun letSleep() { runCatching { starting?.takeIf { it.isHeld }?.release() } }

    override fun onDestroy() {
        letSleep()
        RingNet.end(this)
        forgetKeys()
        main.removeCallbacksAndMessages(null)
        player.stop(notify = false)
        stopVibration(this)
        playing.value = null
        runCatching { alertHost?.playingEnded(this) }
        if (live === this) live = null
        super.onDestroy()
    }

    companion object {
        const val ACTION_PLAY = "com.noor.alerts.PLAY"
        const val ACTION_STOP = "com.noor.alerts.STOP"
        const val ACTION_SNOOZE = "com.noor.alerts.SNOOZE"
        /** 0.33: a snoozed alarm will not ring again ([EXTRA_SLOT]: [Playing.snoozeSlot]). */
        const val ACTION_CANCEL_SNOOZE = "com.noor.alerts.CANCEL_SNOOZE"
        private const val EXTRA_SLOT = "slot"
        private const val FOREGROUND_WAIT_MS = 1_000L
        /** (0.35) How long [holdAwake] keeps the processor awake at most: the foreground's wait and the player's preparing. */
        private const val START_AWAKE_MS = 15_000L
        /** When a ring's spare alarm is first told where the sound is and how long. */
        private const val NET_FIRST_MS = 2_000L

        private val playing = MutableStateFlow<Playing?>(null)
        /** The alert sounding now (null when none), for the Adhan screen. */
        val nowPlaying: StateFlow<Playing?> get() = playing

        private var live: AdhanService? = null
        /**
         * 0.33, read only, for the ringing screen: where the sound playing now is (null when none is). Call it on the
         * main thread, as everything of the service is.
         */
        val progress: Progress? get() = live?.player?.takeIf { it.isPlaying }?.let { Progress(it.positionMs, it.durationMs) }

        /** (26 December 2026) The ringing screen is in front, on the main thread: [AlertPlayer.askFocusAgain]. */
        fun screenInFront() { live?.player?.askFocusAgain() }

        internal fun start(context: Context, req: PlayRequest) =
            ContextCompat.startForegroundService(context, req.toIntent(context))

        fun stop(context: Context) {
            // (In the touch itself, before the service hears of it: stopped, it never comes back.)
            RingNet.end(context, byUser = true)
            runCatching { context.startService(Intent(context, AdhanService::class.java).setAction(ACTION_STOP)) }
        }

        /** 0.17: puts the alarm ringing now off by its snooze minutes. */
        fun snooze(context: Context) {
            if ((live?.current?.snoozeMinutes ?: 0) > 0) RingNet.end(context, byUser = true)
            runCatching { context.startService(Intent(context, AdhanService::class.java).setAction(ACTION_SNOOZE)) }
        }

        /**
         * 0.33: the alarm that was just snoozed ([slot]: its [Playing.snoozeSlot]) will not ring again: what the snoozed
         * alarm's note's Dismiss does ([AlertScheduler.cancelSnooze]), sent after the Snooze so it is handled after it.
         */
        fun cancelSnooze(context: Context, slot: Int) {
            runCatching { context.startService(Intent(context, AdhanService::class.java).setAction(ACTION_CANCEL_SNOOZE).putExtra(EXTRA_SLOT, slot)) }
        }


        private val PATTERN = AlertNotifications.BUZZ_PATTERN
        /** An alarm's: repeated until it stops. */
        private val ALARM_PATTERN = longArrayOf(0, 700, 600)

        internal fun vibrate(context: Context, repeat: Boolean = false) {
            val v = vibrator(context) ?: return
            if (!v.hasVibrator()) return
            val effect = if (repeat) VibrationEffect.createWaveform(ALARM_PATTERN, 0) else VibrationEffect.createWaveform(PATTERN, -1)
            if (Build.VERSION.SDK_INT >= 33) v.vibrate(effect, VibrationAttributes.createForUsage(VibrationAttributes.USAGE_ALARM))
            else @Suppress("DEPRECATION") v.vibrate(effect, AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build())
        }

        /** What the history says of an alert begun while the watch was in theater mode. */
        internal const val THEATER_MUTED = "muted by theater mode"

        /**
         * (Wear alerts audit) An alert that "played" while the watch was in theater mode ([muted]) was not heard: Android
         * muted it (the history said "played", alarm volume 0). It is recorded as quiet by the user's choice, with the
         * reason. (A record already closed otherwise, a backup sound or a call, stays as it is.)
         */
        internal fun mutedByTheater(r: AlertRecord, muted: Boolean): AlertRecord =
            if (!muted || (r.outcome != AlertOutcome.PLAYED && r.outcome != AlertOutcome.PLAYED_FALLBACK)) r
            else r.copy(outcome = AlertOutcome.QUIET_BY_CHOICE,
                detail = listOfNotNull(THEATER_MUTED, r.detail).joinToString("; "))

        /** The playing id an alert taking another's place is posted under: the other of the two. */
        internal fun otherPlayingId(id: Int) = if (id == AlertNotifications.ID_PLAYING) AlertNotifications.ID_PLAYING_2 else AlertNotifications.ID_PLAYING

        internal fun stopVibration(context: Context) { runCatching { vibrator(context)?.cancel() } }

        private fun vibrator(context: Context): Vibrator? =
            if (Build.VERSION.SDK_INT >= 31) context.getSystemService(VibratorManager::class.java)?.defaultVibrator
            else @Suppress("DEPRECATION") context.getSystemService(Vibrator::class.java)
    }
}
