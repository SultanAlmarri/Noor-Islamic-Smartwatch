package com.noor.alerts

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.media.MediaPlayer
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.SystemClock

/**
 * How one play ended. [played] is false only when no sound came out at all; [error] then says why (for the alert
 * history), and the caller tries something else.
 */
data class PlayResult(
    val played: Boolean, val playedMs: Long, val stoppedByUser: Boolean = false, val error: String? = null,
    /** How it ended and what happened on the way (focus, recoveries), for the alert history. */
    val report: String? = null,
    /** (0.35) Ended because a call began (or was in progress): an alarm is put off, not dropped ([AdhanService]). */
    val byCall: Boolean = false,
)

/**
 * Plays one alert sound on the alarm stream: asks for audio focus (music pauses, calls win), rises gradually to the
 * chosen volume, stops after an optional limit with a short fade, and always releases everything when done.
 * Used by the Adhan service and by the previews in the app, so a preview sounds exactly like the real alert.
 */
class AlertPlayer(
    context: Context,
    /**
     * (0.33 bug hunt) The app's previews: they stop when another sound takes the audio (a prayer's Adhan coming while a
     * preview played was heard twice over, the preview going on under it; and music started meanwhile played over a
     * preview). The alerts themselves keep sounding, as before ([requestFocus]).
     */
    private val yields: Boolean = false,
) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())
    /** (0.35) The phone's alarm volume, set to Minhad's level while this plays and put back after ([AlarmVolume]). */
    private val volume = AlarmVolume(app)
    private var player: MediaPlayer? = null
    private var focus: AudioFocusRequest? = null
    /** Android refused [focus] ([askFocusAgain]). */
    private var refused = false
    private var onEnd: ((PlayResult) -> Unit)? = null
    private var target = 1f
    private var startedAt = 0L
    private var rampMs = 0L
    private var fadingOut = false
    /** The player was told to start ([startedAt]): the rise, the time limit and the previews' bar count from then. */
    private var begun = false
    /**
     * (Bug hunt, 11 December 2026) Sound has come out: the player's place has moved past 0 ([listen]), or the sound ran
     * to its end. Until then "started" meant only that the player was told to start: on a starved emulator the decoder
     * then failed four times in a row, each failure was "recovered" as if the Adhan had been sounding, and the history
     * said it played for 3.5 minutes while nothing was heard, and neither the fallback nor Android's backup Adhan came.
     * A failure before this goes to the caller as nothing heard ([PlayResult.played] false), which tries the next sound.
     */
    private var heard = false
    /** When [listen] began waiting for the first sound (moved on while a preview is held by [pause]). */
    private var listenFrom = 0L
    private var source: SoundSource? = null
    private var recoveries = 0
    /** Where in the sound (ms) the player opened last begins: past 0 after a recovery. */
    private var openedAt = 0
    /**
     * The play's time limit in seconds (0 = none), as asked of [play]. (0.32 bug hunt: a recovery reopened the player
     * with no limit and passed that on, so after a second recovery an alarm's 10 minutes, or an Adhan's "Stop after",
     * no longer applied and it rang until stopped by hand.)
     */
    private var limitSeconds = 0
    /** 0.17: an alarm's sound plays over and over until it is stopped (or its time limit). */
    private var loop = false
    private val events = ArrayList<String>()

    val isPlaying: Boolean get() = player != null

    /** (0.33) How long the sound loaded now has sounded (ms); 0 before any sound has come out and when none is loaded. */
    val playedMs: Long get() = if (player != null && heard) SystemClock.elapsedRealtime() - startedAt else 0L

    // ---- 0.27: the app's player for previews (the owner, 28 November 2026: "when I press on the adhan ... have a
    // progress bar. I can move, and I can pause it, and continue playing it"). Alerts never pause or seek. ----

    private var paused = false

    /** True while a sound is loaded and held by [pause]. */
    val isPaused: Boolean get() = player != null && paused

    /** Where the sound is, in milliseconds from its start (0 until it has started). */
    val positionMs: Int get() = player?.takeIf { begun }?.let { runCatching { it.currentPosition }.getOrNull() } ?: 0

    /** How long the sound is, in milliseconds (0 until it has started, or for a stream of unknown length). */
    val durationMs: Int get() = player?.takeIf { begun }?.let { runCatching { it.duration }.getOrNull() }?.takeIf { it > 0 } ?: 0

    /** Holds the sound where it is (a time limit, if any, is dropped: a preview held is the listener's). */
    fun pause() {
        val mp = player ?: return
        if (!begun || paused) return
        runCatching { mp.pause() }.onSuccess { paused = true; main.removeCallbacks(limit) }
    }

    /** Plays on from where [pause] held it. */
    fun resume() {
        val mp = player ?: return
        if (!paused) return
        runCatching { mp.start() }.onSuccess { paused = false }
    }

    /** Moves to [ms] from the start (playing or held). */
    fun seekTo(ms: Int) {
        val mp = player ?: return
        if (!begun) return
        runCatching { mp.seekTo(ms.coerceIn(0, (durationMs - 1).coerceAtLeast(0))) }
    }

    private val attrs = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_ALARM)
        .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
        .build()

    /**
     * @param volumePercent Minhad's volume, percent of the alarm stream's full loudness (perceptual curve): since 0.35
     *   whatever the phone's alarm volume is ([AlarmVolume]), except on a phone whose volume is fixed.
     * @param fromMs where in the sound to begin (a ring that goes on, [RingNet]); 0: its beginning.
     * @param onEnd called once on the main thread with how it ended.
     */
    fun play(source: SoundSource, volumePercent: Int, gradualSeconds: Int, maxSeconds: Int, loop: Boolean = false, fromMs: Int = 0, onEnd: (PlayResult) -> Unit) {
        stop(notify = false)
        this.loop = loop
        this.onEnd = onEnd
        this.source = source
        target = volume.take(this, gain(volumePercent))
        rampMs = gradualSeconds.coerceAtLeast(0) * 1000L
        fadingOut = false
        begun = false
        heard = false
        paused = false
        recoveries = 0
        limitSeconds = maxSeconds.coerceAtLeast(0)
        events.clear()

        // Focus is a courtesy between apps, not a permission: an alarm sounds even if another app keeps focus.
        // (Calls are handled before playing: the dispatcher never starts an alert during a call.)
        val got = requestFocus()
        refused = got == AudioManager.AUDIOFOCUS_REQUEST_FAILED
        events += "focus " + when (got) {
            AudioManager.AUDIOFOCUS_REQUEST_GRANTED -> "granted"
            AudioManager.AUDIOFOCUS_REQUEST_DELAYED -> "delayed"
            else -> "refused"
        }
        open(source, seekMs = fromMs, maxSeconds = maxSeconds)
        main.postDelayed(callWatch, CALL_CHECK_MS)
    }

    /**
     * (26 December 2026) Asks once more for the focus Android refused. Android 15's first release gives it only to an app with
     * "while in use" rights, which a service started by an alarm has not: the Adhan sounded, and another app's music played on
     * under it. With the ringing screen in front Minhad has them ([AdhanService.screenInFront]). Nothing else changes: it
     * sounds with or without.
     */
    fun askFocusAgain() {
        if (player == null || !refused) return
        val got = requestFocus()
        refused = got == AudioManager.AUDIOFOCUS_REQUEST_FAILED
        if (!refused) events += "focus granted at ${elapsedS()} s, asked again"
    }

    /** Opens a player on [source] from [seekMs] and starts it when ready. */
    private fun open(source: SoundSource, seekMs: Int, maxSeconds: Int) {
        val mp = MediaPlayer()
        player = mp
        openedAt = seekMs
        try {
            mp.setAudioAttributes(attrs)
            mp.setWakeMode(app, PowerManager.PARTIAL_WAKE_LOCK)
            when (source) {
                is SoundSource.Asset -> app.assets.openFd(source.path).use { fd -> mp.setDataSource(fd.fileDescriptor, fd.startOffset, fd.length) }
                is SoundSource.LocalFile -> mp.setDataSource(source.file.absolutePath)
                is SoundSource.System -> mp.setDataSource(app, android.net.Uri.parse(source.uri))
            }
            mp.isLooping = loop
            val v = if (begun) currentGain() else if (rampMs > 0) START_GAIN * target else target
            mp.setVolume(v, v)
            mp.setOnPreparedListener {
                if (player !== it) return@setOnPreparedListener
                main.removeCallbacks(watchdog)
                if (seekMs > 0) runCatching { it.seekTo(seekMs) }
                it.start()
                if (!begun) {
                    // (16 December 2026) When the sound is first heard, in the log: the ringing screen is measured from it.
                    android.util.Log.i("NoorAlert", "Sound started")
                    startedAt = SystemClock.elapsedRealtime()
                    begun = true
                    listenFrom = startedAt
                    main.postDelayed(listen, LISTEN_MS)
                    if (rampMs > 0) main.post(ramp)
                    if (maxSeconds > 0) main.postDelayed(limit, maxSeconds * 1000L)
                }
            }
            mp.setOnCompletionListener { done ->
                // A recording that "completes" well before its end was cut off by the system: carry on from there.
                val dur = runCatching { done.duration }.getOrDefault(-1)
                val pos = runCatching { done.currentPosition }.getOrDefault(-1)
                if (player === done && dur > 0 && pos in 0 until dur - EARLY_END_MS) {
                    if (pos > 0) heard = true
                    // (11 December 2026) Ended at once, nothing having come out: nothing heard, the caller tries the next sound.
                    val early = "ended early at ${pos / 1000} of ${dur / 1000} s"
                    val own = (source as? SoundSource.LocalFile)?.file
                    if (!heard) finish("ended at once, before any sound came out")
                    // (25 December 2026) The length of one of the user's own recordings may be a guess of Android's, far too
                    // long (an mp3 without the header that says it): its end was taken as a cut, and the recording opened
                    // again, so its last seconds were heard up to three times more. Where its last sound is is looked up first.
                    else if (own != null) lookUpEnd(own) { end ->
                        if (player !== done) return@lookUpEnd
                        if (end != null && pos >= end - EARLY_END_MS) finish(null, reason = "completed") else recover(early, pos, maxSeconds)
                    }
                    else recover(early, pos, maxSeconds)
                } else {
                    // (Run to its end: a sound shorter than [listen]'s first look was heard all the same.)
                    heard = true
                    finish(null, reason = "completed")
                }
            }
            mp.setOnErrorListener { failed, what, extra ->
                val pos = runCatching { failed.currentPosition }.getOrDefault(0)
                // (11 December 2026) Only a sound that has been heard is recovered; a failure before (the decoder that
                // could not be set up) is nothing heard: the caller goes on to the fallback, then Android's backup Adhan.
                if (heard) recover("player error $what/$extra at ${pos / 1000} s", pos, maxSeconds)
                else finish("player error $what/$extra" + if (begun) " before any sound came out" else "")
                true
            }
            mp.prepareAsync()
            // A player that never becomes ready must not leave the alert hanging in silence.
            main.removeCallbacks(watchdog)
            main.postDelayed(watchdog, PREPARE_TIMEOUT_MS)
        } catch (e: Exception) {
            if (heard) recover("${e.javaClass.simpleName}: ${e.message}", seekMs, maxSeconds)
            else finish("${e.javaClass.simpleName}: ${e.message}")
        }
    }

    /** [then], on the main thread, with where the last sound in [file] is ([lastSoundMs]); the phone kept awake meanwhile. */
    private fun lookUpEnd(file: java.io.File, then: (Long?) -> Unit) {
        val awake = runCatching { app.getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "minhad:sound-end").apply { acquire(LOOK_UP_MS) } }.getOrNull()
        Thread({
            val end = lastSoundMs(file)
            main.post { try { then(end) } finally { runCatching { if (awake?.isHeld == true) awake.release() } } }
        }, "minhad-sound-end").start()
    }

    /** Something interrupted a sound that had started: open it again where it stopped (a few times at most). */
    private fun recover(why: String, positionMs: Int, maxSeconds: Int) {
        events += why
        val src = source
        player?.let { mp -> runCatching { mp.release() } }
        player = null
        if (src == null || recoveries >= MAX_RECOVERIES) { finish(null, reason = "stopped: $why"); return }
        recoveries++
        events += "resumed"
        // The limit keeps counting from the first start; only what is left of it applies. (The play's own limit, not
        // the [maxSeconds] the player that failed was opened with, which is 0 after a first recovery; and a fade that
        // the failure cut short starts again when the limit comes round, instead of being taken as under way.)
        val max = limitSeconds
        val left = if (max > 0) (max - ((SystemClock.elapsedRealtime() - startedAt) / 1000).toInt()).coerceAtLeast(1) else 0
        main.removeCallbacks(limit)
        fadingOut = false
        if (max > 0) main.postDelayed(limit, left * 1000L)
        open(src, positionMs, maxSeconds = 0)
    }

    /** Stops playing. [notify] = the owner is told (as stopped by the user); false = released quietly. */
    fun stop(notify: Boolean = true) {
        if (player == null) return
        if (notify) finish(null, byUser = true) else release()
    }

    /** Fades out over [ms] and then stops. */
    fun fadeOutAndStop(ms: Long = FADE_MS) {
        val mp = player ?: return
        if (fadingOut) return
        fadingOut = true
        main.removeCallbacks(ramp)
        val from = currentGain()
        val start = SystemClock.elapsedRealtime()
        main.post(object : Runnable {
            override fun run() {
                if (player !== mp) return
                val f = ((SystemClock.elapsedRealtime() - start).toFloat() / ms).coerceIn(0f, 1f)
                val v = from * (1f - f)
                runCatching { mp.setVolume(v, v) }
                if (f >= 1f) finish(null, reason = "time limit reached") else main.postDelayed(this, STEP_MS)
            }
        })
    }

    private fun currentGain(): Float {
        if (rampMs <= 0) return target
        val f = ((SystemClock.elapsedRealtime() - startedAt).toFloat() / rampMs).coerceIn(0f, 1f)
        return target * (START_GAIN + (1 - START_GAIN) * f * f)
    }

    private val ramp = object : Runnable {
        override fun run() {
            val mp = player ?: return
            if (fadingOut) return
            val v = currentGain()
            runCatching { mp.setVolume(v, v) }
            if (SystemClock.elapsedRealtime() - startedAt < rampMs) main.postDelayed(this, STEP_MS)
        }
    }

    private val limit = Runnable { events += "time limit"; fadeOutAndStop() }
    /**
     * (25 December 2026) Also for a player opened again after an error ([recover]): one that never became ready was left
     * "playing" in silence for good, with the service, its notification and the changed alarm volume. It is taken as one
     * more error, from the same place in the sound.
     */
    private val watchdog = Runnable {
        val why = "not ready after ${PREPARE_TIMEOUT_MS / 1000} s"
        if (!begun) finish(why) else recover(why, openedAt, maxSeconds = 0)
    }

    /**
     * (11 December 2026) Watches for the first sound once the player is told to start: [heard] as soon as its place moves
     * past 0. A player whose place has not moved after [HEARD_TIMEOUT_MS] plays nothing (a decoder that never got going):
     * nothing heard, and the caller tries the next sound, as for a player that never became ready ([watchdog]).
     */
    private val listen = object : Runnable {
        override fun run() {
            val mp = player ?: return
            if (heard) return
            val now = SystemClock.elapsedRealtime()
            if (paused) { listenFrom = now; main.postDelayed(this, LISTEN_MS); return }
            // (Past where it was opened: a ring that goes on begins there, before any sound has come out.)
            if ((runCatching { mp.currentPosition }.getOrNull() ?: 0) > openedAt) {
                heard = true
                // (Slow to come out: noted for the history, which helps to tell a starved device.)
                if (now - startedAt >= SLOW_SOUND_MS) events += "sound came out after ${(now - startedAt) / 1000} s"
                return
            }
            if (now - listenFrom >= HEARD_TIMEOUT_MS) { finish("no sound came out within ${HEARD_TIMEOUT_MS / 1000} s"); return }
            main.postDelayed(this, LISTEN_MS)
        }
    }

    /** A call starting (ringing, or in a call) ends the alert: the Adhan never talks over a call. */
    private val callWatch = object : Runnable {
        override fun run() {
            if (player == null) return
            if (inCall()) { finish(null, reason = "a call started", call = true); return }
            main.postDelayed(this, CALL_CHECK_MS)
        }
    }

    private fun inCall(): Boolean = audio?.mode.let { it == AudioManager.MODE_IN_CALL || it == AudioManager.MODE_IN_COMMUNICATION || it == AudioManager.MODE_RINGTONE }

    /**
     * 0.9.7: losing audio focus no longer ends the Adhan. Focus is how apps share sound politely, and a prayer alarm,
     * like an alarm clock, keeps sounding; on Android 17 the system may also deny or withdraw focus from an app that is
     * not in front (its background-audio rules), which used to stop the Adhan a second after it began. Only a call
     * stops it (checked here and every second).
     */
    private fun requestFocus(): Int {
        val req = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
            .setAudioAttributes(attrs)
            .setOnAudioFocusChangeListener({ change ->
                when (change) {
                    AudioManager.AUDIOFOCUS_LOSS, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT, AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK -> {
                        events += "focus lost ($change) at ${elapsedS()} s"
                        if (inCall()) finish(null, reason = "a call started", call = true)
                        else if (yields && change != AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK && player != null) finish(null, reason = "another sound took over")
                    }
                    AudioManager.AUDIOFOCUS_GAIN -> events += "focus regained at ${elapsedS()} s"
                }
            }, main)
            .build()
        focus = req
        return runCatching { audio?.requestAudioFocus(req) }.getOrNull() ?: AudioManager.AUDIOFOCUS_REQUEST_FAILED
    }

    private fun elapsedS(): Long = if (begun) (SystemClock.elapsedRealtime() - startedAt) / 1000 else 0

    /** Ends the current play. [error] = why nothing could be heard (only meaningful before any sound came out). */
    private fun finish(error: String?, byUser: Boolean = false, reason: String? = null, call: Boolean = false) {
        val cb = onEnd
        onEnd = null
        // (11 December 2026) Once sound has come out ([heard]: not merely the player told to start), it played,
        // whatever ends it later.
        val wasHeard = heard
        val playedMs = if (wasHeard) SystemClock.elapsedRealtime() - startedAt else 0L
        events += reason ?: when {
            byUser -> "stopped by the user"
            fadingOut -> "time limit reached"
            error != null -> error
            else -> "ended"
        }
        val report = events.joinToString("; ")
        release()
        cb?.invoke(PlayResult(played = wasHeard, playedMs = playedMs, stoppedByUser = byUser,
            error = if (wasHeard) null else error ?: if (byUser) "stopped before it started" else "ended before it started", report = report, byCall = call))
    }

    private fun release() {
        main.removeCallbacks(ramp); main.removeCallbacks(limit); main.removeCallbacks(watchdog); main.removeCallbacks(callWatch); main.removeCallbacks(listen)
        player?.let { mp -> runCatching { mp.stop() }; runCatching { mp.release() } }
        player = null
        paused = false
        focus?.let { f -> runCatching { audio?.abandonAudioFocusRequest(f) } }
        focus = null
        volume.giveBack(this)
    }

    companion object {
        private const val STEP_MS = 100L
        private const val FADE_MS = 1500L
        private const val START_GAIN = 0.05f
        private const val PREPARE_TIMEOUT_MS = 8_000L
        /** How often [listen] looks for the first sound, and how long it waits for it (as long as for the player's preparing). */
        private const val LISTEN_MS = 250L
        private const val HEARD_TIMEOUT_MS = 8_000L
        private const val SLOW_SOUND_MS = 2_000L
        private const val CALL_CHECK_MS = 1_000L
        private const val EARLY_END_MS = 2_500
        /** The most the phone is kept awake to look up a recording's end. */
        private const val LOOK_UP_MS = 15_000L
        private const val MAX_RECOVERIES = 3

        /** When the last sound in one of the user's recordings is (ms), read through from its start; null: unreadable. For tests, replaceable. */
        @Volatile internal var lastSoundMs: (java.io.File) -> Long? = ::readLastSoundMs

        private fun readLastSoundMs(file: java.io.File): Long? = runCatching {
            val x = android.media.MediaExtractor()
            try {
                x.setDataSource(file.absolutePath)
                val track = (0 until x.trackCount).first { x.getTrackFormat(it).getString(android.media.MediaFormat.KEY_MIME)?.startsWith("audio/") == true }
                x.selectTrack(track)
                var last = -1L
                while (x.sampleTime >= 0) { last = x.sampleTime; if (!x.advance()) break }
                if (last < 0) null else last / 1000
            } finally { x.release() }
        }.getOrNull()

        /** Percent to linear gain on a perceptual (square) curve: 50% sounds about half as loud, not barely quieter. */
        fun gain(percent: Int): Float { val p = percent.coerceIn(0, 100) / 100f; return p * p }

        /**
         * (0.35) Whether Minhad's sounds play at Minhad's own volume, whatever the phone's alarm volume ([AlarmVolume]):
         * false only where the phone's volume is fixed. Then (and only then) an alarm volume at zero silences them.
         */
        fun ownVolume(context: Context): Boolean =
            context.getSystemService(AudioManager::class.java)?.let { !AlarmVolume.fixed(it) } ?: false

        /** The alarm stream volume, 0..1, for warnings such as "your alarm volume is off". */
        fun alarmVolume(context: Context): Float {
            val am = context.getSystemService(AudioManager::class.java) ?: return 1f
            val max = am.getStreamMaxVolume(AudioManager.STREAM_ALARM).coerceAtLeast(1)
            return am.getStreamVolume(AudioManager.STREAM_ALARM).toFloat() / max
        }
    }
}
