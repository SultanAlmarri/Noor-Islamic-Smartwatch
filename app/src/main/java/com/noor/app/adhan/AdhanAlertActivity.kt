package com.noor.app.adhan

import android.content.Context
import android.os.Build
import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.appcompat.app.AppCompatActivity
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.noor.alerts.AdhanService
import com.noor.alerts.CustomSounds
import com.noor.alerts.SoundKind
import com.noor.alerts.SoundLibrary
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.adhan.clockAt
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.isArabicUi
import com.noor.app.ui.components.systemAllowsAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

/**
 * The Adhan screen (0.9.7): shown over the lock screen while the Adhan plays, or one of the user's alarms rings, as an
 * alarm clock shows its ringing screen. Being on screen also satisfies Android 17's rule that only apps the user can
 * see (or that are properly in the foreground) may play sound.
 *
 * 0.33: redesigned ([RingScreen]; docs/RING_033_NOTES.md). What the buttons do to the sound is what they did (Stop:
 * [AdhanService.stop]; Snooze: [AdhanService.snooze]; Hide: the screen goes and the sound plays on), and so are the
 * window's flags. New: when a sound has played to its end the screen says so calmly, with Done, for half a minute at
 * most and without holding the screen on (it used to vanish, in the middle of a glance, and after a three-second alert
 * sound almost as soon as it had come); and it leaves by dissolving, not at a stroke.
 *
 * 0.35: Stop is a button, tapped (the slide could not be done half asleep: docs/ALERTS.md); and a volume key, while it
 * rings, does what the largest button does, as Google's and Samsung's clocks do ([RingState.onVolumeKey]). Snoozed, the
 * screen says until when for a moment and goes ([SNOOZED_STAYS_MS]; the notification keeps "Stop alarm"). The sky is
 * the moment's, the Moon's and the afternoon's light included ([ringSkyAt]); the Adhan's light follows its voice
 * ([VoiceEnvelope]).
 */
class AdhanAlertActivity : AppCompatActivity() {
    private val ring = RingState()
    /** (0.37) Touches and keys while the du'a after the Adhan is on screen: each gives the reader another [DUA_READ_MS]. */
    private val touches = mutableIntStateOf(0)

    override fun onUserInteraction() { super.onUserInteraction(); touches.intValue++ }

    override fun attachBaseContext(newBase: Context) = super.attachBaseContext(inLockedLanguage(newBase))

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) { setShowWhenLocked(true); setTurnScreenOn(true) }
        else @Suppress("DEPRECATION") window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        // (0.33) The sky reaches under the status bar and the navigation bar on every Android (15 does it by itself), as
        // the app's own pages do; the bars' signs are the light ones, for the page is dark at every hour.
        enableEdgeToEdge(SystemBarStyle.dark(android.graphics.Color.TRANSPARENT), SystemBarStyle.dark(android.graphics.Color.TRANSPARENT))
        val settings = ringPrefs(this)
        setContent {
            val now by AdhanService.nowPlaying.collectAsState()
            val context = LocalContext.current
            val s by settings.collectAsState(initial = null)
            // (The settings are read in a few milliseconds. Until then the window's own dark stays, rather than a sky of
            // the wrong hour and a page without its clock that then change at a stroke; if they were ever slow, after a
            // moment the screen shows what it can.)
            var waited by remember { mutableStateOf(false) }
            LaunchedEffect(Unit) { delay(400); waited = true }
            val arabic = isArabicUi()
            val uiw = com.noor.app.ui.components.uiWords()
            val motion = systemAllowsAmbientMotion()
            // (0.25) The time of day, as the phone's own clock tells it, in the digits and the 12 or 24 hours chosen in
            // Minhad: looked at again each second, so it turns with the minute. (0.33: only what shows the time is
            // composed again, and only when its minute turns.)
            var at by remember { mutableLongStateOf(System.currentTimeMillis()) }
            LaunchedEffect(Unit) { while (true) { delay(1000 - System.currentTimeMillis() % 1000); at = System.currentTimeMillis() } }
            val formatter = remember(s, arabic, uiw) { s?.let { Formatter(arabic, it.numerals, it.timeFormat, uiw) } }
            val zone = remember(s) { s?.place?.second ?: ZoneId.systemDefault() }
            val clock by remember(formatter, zone) { derivedStateOf { formatter?.let { f -> Instant.ofEpochMilli(at).atZone(zone).let { f.time(it.hour * 60 + it.minute) } } } }
            val remaining by remember(formatter) { derivedStateOf { ring.remainingSeconds.takeIf { it >= 0 }?.let { (formatter ?: Formatter(arabic, Numerals.WESTERN, TimeFormat.H12, uiw)).countdown(Duration.ofSeconds(it.toLong())) } } }

            // What is sounding, or was: kept when the sound ends, for the screen's last state.
            val playing = ring.playing
            val sound by produceState<RingSound?>(null, playing?.asset, playing?.file, arabic) {
                val p = playing
                value = if (p == null) null else withContext(Dispatchers.Default) { ringSound(context, p.asset, p.file, arabic) }
            }
            LaunchedEffect(now, sound) { if (!ring.onNow(now, System.currentTimeMillis(), ((sound?.seconds ?: 0.0) * 1000).toLong())) finish() }
            // Where the sound is, four times a second while the screen is in sight (a read of the player's position: no drawing).
            val owner = LocalLifecycleOwner.current
            LaunchedEffect(owner) {
                owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
                    while (true) { ring.sample(AdhanService.progress, System.currentTimeMillis()); delay(250) }
                }
            }

            // The sky of this moment at the user's place, worked out off the main thread (the Sun, the afternoon, the
            // Moon: [ringSkyAt]) and again each minute; until it is known (a frame or two, while the screen is still
            // coming out of the dark) the screen waits, as it does for the settings, and after a moment shows the blue hour.
            val place = s?.place
            val minute by produceState(System.currentTimeMillis() / 60_000) {
                while (true) { delay(60_000 - System.currentTimeMillis() % 60_000); value = System.currentTimeMillis() / 60_000 }
            }
            val moment by produceState<RingSky?>(null, place, minute) {
                val p = place
                value = if (p == null) null else withContext(Dispatchers.Default) { runCatching { ringSkyAt(RingDebug.skyAtMs.takeIf { it > 0 }?.let(Instant::ofEpochMilli) ?: Instant.now(), p.first, p.second) }.getOrNull() }
            }
            val sky = moment ?: RingSky.Unknown
            // (0.35) The Adhan's voice as light: its envelope, for one of the library's Adhans; an alarm breathes in its beat.
            val envelope by produceState<VoiceEnvelope?>(null, playing?.asset, playing?.alarmId) {
                val p = playing
                value = if (p == null || p.alarmId != 0 || p.loop) null else withContext(Dispatchers.IO) { VoiceEnvelope.load(context, p.asset) }
            }
            val parted by remember(playing) { derivedStateOf { playing != null && playing.atMs / 60_000 != at / 60_000 } }
            val ui = remember(playing, arabic, uiw, zone, sky, sound, parted, ring.soundIsTheChosen) {
                playing?.let { ringUi(it, arabic, zone, sky, sound?.name?.takeIf { ring.soundIsTheChosen }, parted, adhan = sound?.adhan == true && ring.soundIsTheChosen, words = uiw) }
            }
            // The phases' own ends: an ended sound stays half a minute at most, no longer holding the screen on; a snoozed
            // alarm says until when for a moment and goes (0.35 review: a "Stop alarm" left where Stop was, for half a
            // minute, was there for a second drowsy tap to cancel the snooze, with no way back; the notification has it).
            // (0.37) An Adhan that ended with its du'a on screen holds the screen on a minute more for it to be read, each
            // touch another minute, then lets the screen time out as before.
            val reading = ring.phase == RingPhase.ENDED && ui?.dua == true
            LaunchedEffect(ring.phase, reading, if (reading) touches.intValue else 0) {
                when (ring.phase) {
                    RingPhase.RINGING -> window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                    RingPhase.SNOOZED -> { window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); delay(SNOOZED_STAYS_MS); ring.leave() }
                    RingPhase.ENDED -> {
                        if (reading) { window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); delay(DUA_READ_MS) }
                        window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON); delay(ENDED_STAYS_MS); ring.leave()
                    }
                    // (Stopped elsewhere: the notification's Stop, a call. The screen's own buttons close it at once, below.)
                    RingPhase.LEAVING -> close()
                }
            }
            // (0.37) The Adhan's last seconds: the du'a unfolds as the muezzin finishes.
            val duaNow by remember { derivedStateOf { ring.remainingSeconds in 0..DUA_LEAD_S } }
            val until = ring.snoozedUntilMs.takeIf { it > 0 }?.let { ms ->
                (formatter ?: Formatter(arabic, Numerals.WESTERN, TimeFormat.H12, uiw)).clockAt(Instant.ofEpochMilli(ms), zone)
            }
            NoorTheme(ThemeMode.DARK) {
                CompositionLocalProvider(LocalAmbientMotion provides motion) {
                    if (ui != null && ((s != null && (moment != null || place == null)) || waited)) RingScreen(
                        ui, ring.phase, clock = { clock },
                        onStop = ::stopSound,
                        onSnooze = ::snoozeAlarm,
                        onHide = { ring.leave(); close() }, onDone = { ring.leave(); close() },
                        progress = { ring.progress.floatValue }, remaining = { remaining }, level = { ring.level.floatValue },
                        snoozedAt = until,
                        numerals = s?.numerals ?: Numerals.WESTERN, duaNow = duaNow,
                        // (0.37) The home screen's own sky and scenery at this moment, at the user's place.
                        scenery = place?.let { pl -> { horizon, opening ->
                            val at = RingDebug.skyAtMs.takeIf { it > 0 }?.let(Instant::ofEpochMilli) ?: Instant.ofEpochMilli(minute * 60_000)
                            RingScenery(at, pl.first, pl.second, s?.scenery ?: com.noor.app.data.Scenery.DEFAULT, s?.skyGraphics ?: com.noor.app.data.SkyGraphics.AUTO,
                                s?.hijriAdjust ?: 0, horizon, opening)
                        } },
                        voice = voice@{
                            val e = envelope ?: return@voice -1f
                            val at = ring.positionAt(System.currentTimeMillis())
                            if (at < 0) -1f else e.at(at)
                        },
                    )
                }
            }
        }
    }

    /**
     * Stop (the button, a volume key): the sound stops and the screen is gone at once, in the same moment (0.35, the
     * owner: "if I turn off my alarm, I should be able to use my phone's screen immediately"). Nothing waits for an
     * animation: the window's own 200 ms exit ([close]) is all there is.
     */
    private fun stopSound() { AdhanService.stop(this); ring.leave(); close() }

    // (0.33 review: "Snoozed until" only once the service has done it: it ignores a Snooze that comes as the Adhan takes
    // the alarm's place, and the screen then turns to the Adhan.)
    private fun snoozeAlarm() { AdhanService.snooze(this); ring.snoozed(System.currentTimeMillis()) }

    /**
     * (0.35) A volume key while it rings: the Adhan stops, an alarm with Snooze snoozes, one without stops; the key is
     * taken, so the volume does not change. Not ringing (snoozed, ended, leaving), the keys set the volume as ever. (The
     * power key is the system's: an app cannot have it.)
     */
    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_VOLUME_UP || event.keyCode == KeyEvent.KEYCODE_VOLUME_DOWN) {
            when (ring.onVolumeKey(event.action == KeyEvent.ACTION_DOWN, event.repeatCount)) {
                VolumeKey.STOP -> { stopSound(); return true }
                VolumeKey.SNOOZE -> { snoozeAlarm(); return true }
                VolumeKey.TAKEN -> return true
                VolumeKey.PASS -> {}
            }
        }
        return super.dispatchKeyEvent(event)
    }

    /** Out of sight after the sound has ended (the screen timed out, or the user went elsewhere): nothing is left to show. */
    override fun onStop() {
        super.onStop()
        if (ring.phase != RingPhase.RINGING && !isFinishing) finish()
    }

    private fun close() {
        if (isFinishing) return
        // (0.35) At once; the window lets go of its light as it fades, in 200 ms, while what is behind it (the lock
        // screen or the app) is already the user's. With "Remove animations" Android skips even that.
        if (Build.VERSION.SDK_INT >= 34) { overrideActivityTransition(OVERRIDE_TRANSITION_CLOSE, 0, R.anim.ring_leave); finish() }
        else { finish(); @Suppress("DEPRECATION") overridePendingTransition(0, R.anim.ring_leave) }
    }

    internal companion object {
        const val ENDED_STAYS_MS = 30_000L
        /** (0.37) How long an ended Adhan holds the screen on for its du'a to be read (each touch: again). */
        const val DUA_READ_MS = 60_000L
        /** (0.37) How many seconds before the Adhan's end its du'a unfolds. */
        const val DUA_LEAD_S = 8
        /** (0.35 review) How long "Snoozed until …" is said before the screen goes. */
        const val SNOOZED_STAYS_MS = 2_500L
    }
}

/**
 * (0.36) What the ringing screen takes from the settings: the digits, the 12 or 24 hours, and the place (its point and
 * time zone, for the sky of the moment and the clock). Null [place]: none known (the blue hour, the phone's own zone).
 */
internal data class RingPrefs(val numerals: Numerals, val timeFormat: TimeFormat, val place: Pair<com.noor.prayer.GeoPoint, ZoneId>?,
    /** (0.37) The home screen's scenery and graphics, and the Hijri day's adjustment (the Moon): the scene behind the screen. */
    val scenery: com.noor.app.data.Scenery = com.noor.app.data.Scenery.DEFAULT,
    val skyGraphics: com.noor.app.data.SkyGraphics = com.noor.app.data.SkyGraphics.AUTO,
    val hijriAdjust: Int = 0,
) {
    companion object {
        fun of(s: com.noor.app.data.AppSettings) = RingPrefs(s.numerals, s.timeFormat,
            runCatching { PrayerProvider.place(s) }.getOrNull()?.let { it.point to it.zone }, s.scenery, s.skyGraphics, s.hijriAdjust)

        /** The copy the alarms keep for Direct Boot ([com.noor.prayer.WatchConfig], device-protected storage). */
        fun of(c: com.noor.prayer.WatchConfig?) = RingPrefs(if (c?.arabicDigits == true) Numerals.ARABIC_INDIC else Numerals.WESTERN,
            if (c?.use24h == true) TimeFormat.H24 else TimeFormat.H12, c?.let { cfg -> runCatching { cfg.point to cfg.zone }.getOrNull() })
    }
}

/**
 * (0.36) Where the ringing screen reads [RingPrefs] from. Once the phone has been unlocked, the app's settings, as
 * always. Before the first unlock after a restart (Direct Boot: Samsung phones restart themselves at night, and Fajr
 * may come before anyone unlocks), the app's settings are in storage Android keeps locked until then and its parts
 * cannot start ([NoorApplication.container] refuses), so the screen reads the copy the alarms keep in device-protected
 * storage ([com.noor.alerts.AlertScheduler.lockedConfig]), the same copy the Adhan itself was called from. Nothing else the
 * screen touches is kept in locked storage: what sounds comes from the service, the sound's name and length from the
 * bundled library (assets), the Adhan's light from assets, the sky from the engine. (A recording of the user's own is
 * never played before the unlock: the default Adhan plays, AlertDispatcher.) Until 0.35 the screen was not allowed to
 * open before the first unlock at all (it was not `directBootAware`): only the notification with Stop showed.
 */
internal fun ringPrefs(activity: android.app.Activity): Flow<RingPrefs> =
    if (androidx.core.os.UserManagerCompat.isUserUnlocked(activity)) (activity.application as NoorApplication).container.settings.settings.map { RingPrefs.of(it) }
    else flow { emit(RingPrefs.of(com.noor.alerts.AlertScheduler.lockedConfig(activity.applicationContext))) }.flowOn(Dispatchers.IO)

/**
 * (Bug hunt, 11 December 2026) The ringing screen's language before the first unlock after a restart. Android keeps the
 * language chosen for Minhad (Android 13+'s "App languages", which Minhad's own Language setting writes) in storage it
 * locks until then, so it cannot apply it: with Minhad in Arabic on a phone in English, Fajr after a nightly restart rang
 * with "Fajr", "Stop" and "Hide and keep playing" in English beside Arabic-Indic digits, while its notification (from
 * the alarms' copy) was in Arabic; after the unlock the same screen is Arabic, right to left. Before the unlock the
 * language is taken from that copy ([com.noor.alerts.AlertScheduler.lockedConfig], device-protected storage), as the
 * screen's digits and clock already are ([ringPrefs]). Once unlocked, Android's own is used, as always.
 */
internal fun inLockedLanguage(base: Context): Context {
    if (runCatching { androidx.core.os.UserManagerCompat.isUserUnlocked(base) }.getOrDefault(true)) return base
    val tag = runCatching { com.noor.alerts.AlertScheduler.lockedConfig(base.applicationContext ?: base)?.language }.getOrNull()
        ?.takeIf { it.isNotEmpty() } ?: return base
    val locale = java.util.Locale.forLanguageTag(tag)
    val now = base.resources.configuration
    if (now.locales[0].language == locale.language) return base
    return base.createConfigurationContext(android.content.res.Configuration(now).apply { setLocale(locale); setLayoutDirection(locale) })
}

/**
 * What the ringing screen knows of the sound as it goes (0.33): kept apart from the screen so its decisions can be
 * tested without a phone. All of it is read from [AdhanService] (what plays, where the player is); nothing is told to it
 * but through the service's own Stop and Snooze.
 */
internal class RingState {
    /** What is sounding, or what sounded last. */
    var playing by mutableStateOf<AdhanService.Playing?>(null)
        private set
    var phase by mutableStateOf(RingPhase.RINGING)
        private set
    /** How far the sound has come, 0..1; below 0 when it cannot be said. */
    val progress = mutableFloatStateOf(-1f)
    /** The whole seconds it has left; below 0 when that cannot be said. */
    var remainingSeconds by mutableIntStateOf(-1)
        private set
    /** "Start softly": the sound's loudness against what it rises to, 0..1. */
    val level = mutableFloatStateOf(1f)
    /** Until when the alarm is snoozed (0: it is not). */
    var snoozedUntilMs by mutableLongStateOf(0L)
        private set
    /** False once the player is heard to play something of another length than what was chosen (the default sound, played because the chosen one could not be): its name is then not shown. */
    var soundIsTheChosen by mutableStateOf(true)
        private set

    private var seenAtMs = 0L
    /** (0.35) The player's last known place in the sound and when it was read: where it is now is worked out from them. */
    private var anchorPositionMs = -1L
    private var anchorAtMs = 0L
    private var heardAtMs = 0L
    private var lastPositionMs = 0
    private var lastDurationMs = 0
    private var knownMs = 0L

    /**
     * What the service says is sounding ([now]; null: nothing any more), with the length the library gives for it
     * ([knownDurationMs], 0 if unknown). False: there is nothing to show at all, and the screen closes at once.
     */
    fun onNow(now: AdhanService.Playing?, nowMs: Long, knownDurationMs: Long): Boolean {
        knownMs = knownDurationMs
        if (now != null) {
            // A new sound (or one that comes after the last has ended or been snoozed: the service said "nothing" between
            // them) rings afresh. The same sound told again (0.33 review: the effect that tells it runs again when the
            // sound's name has been read) changes nothing: a screen that is leaving after Stop or Hide keeps leaving.
            if (playing != now || phase == RingPhase.ENDED || phase == RingPhase.SNOOZED) {
                seenAtMs = nowMs; heardAtMs = 0L; lastPositionMs = 0; lastDurationMs = 0; anchorPositionMs = -1L
                progress.floatValue = -1f; remainingSeconds = -1; soundIsTheChosen = true; snoozedUntilMs = 0L; snoozeAskedMs = 0L
                level.floatValue = if (now.gradualSeconds > 0) RISE_FROM else 1f
                phase = RingPhase.RINGING
            }
            playing = now
            return true
        }
        val was = playing ?: return false
        // The sound is over. Played to its end, it stays in sight; stopped (from the notification, by a call, an alarm
        // nobody stopped in its ten minutes), the screen goes, as it always did. Snoozed a moment ago: the service has
        // done it, and the screen says until when.
        if (phase == RingPhase.RINGING) {
            if (snoozeAskedMs > 0 && nowMs - snoozeAskedMs in 0..SNOOZE_ANSWER_MS && was.snoozeMinutes > 0) {
                snoozedUntilMs = snoozeAskedMs + was.snoozeMinutes * 60_000L
                phase = RingPhase.SNOOZED
            } else if (endedByItself(was, lastPositionMs, lastDurationMs, knownMs, if (heardAtMs > 0) nowMs - heardAtMs else 0L, nowMs - seenAtMs)) {
                progress.floatValue = if (was.loop) -1f else 1f
                remainingSeconds = -1
                phase = RingPhase.ENDED
            } else phase = RingPhase.LEAVING
        }
        return true
    }

    /** The player's place in the sound ([p]; null while nothing plays yet), read now and then. */
    fun sample(p: AdhanService.Progress?, nowMs: Long) {
        val now = playing ?: return
        if (phase != RingPhase.RINGING || p == null) return
        if (heardAtMs == 0L && p.positionMs > 0) heardAtMs = nowMs - p.positionMs
        if (p.positionMs > 0) { anchorPositionMs = p.positionMs.toLong(); anchorAtMs = nowMs }
        if (now.gradualSeconds > 0 && heardAtMs > 0) {
            // (The player's own rise: from a twentieth to the whole, as the square of the time.)
            val f = ((nowMs - heardAtMs) / (now.gradualSeconds * 1000f)).coerceIn(0f, 1f)
            level.floatValue = RISE_FROM + (1f - RISE_FROM) * f * f
        } else if (heardAtMs > 0) level.floatValue = 1f
        if (now.loop) return
        val duration = if (p.durationMs > 0) p.durationMs.toLong() else knownMs
        if (duration <= 0) return
        if (p.durationMs > 0) {
            lastPositionMs = p.positionMs; lastDurationMs = p.durationMs
            if (knownMs > 0) soundIsTheChosen = kotlin.math.abs(p.durationMs - knownMs) < 3000
        }
        // (With "Stop after", the end is the limit's, not the recording's.)
        val whole = if (now.maxSeconds > 0) minOf(duration, now.maxSeconds * 1000L) else duration
        val at = p.positionMs.toLong().coerceIn(0L, whole)
        progress.floatValue = at.toFloat() / whole
        remainingSeconds = ((whole - at + 999) / 1000).toInt()
    }

    /**
     * Snooze was pressed at [nowMs]. The screen says until when once the service has done it (the sound stops: [onNow]
     * with nothing, within [SNOOZE_ANSWER_MS]); a Snooze the service ignores (the Adhan has just taken the alarm's
     * place) leaves the screen ringing, and it turns to what sounds now. Without minutes to say, the screen just leaves.
     */
    fun snoozed(nowMs: Long) {
        val minutes = playing?.snoozeMinutes ?: 0
        if (minutes > 0) snoozeAskedMs = nowMs else phase = RingPhase.LEAVING
    }
    private var snoozeAskedMs = 0L

    fun leave() { phase = RingPhase.LEAVING }

    /**
     * (0.35) Where the player is in the sound at [nowMs] (ms), from its last reading moved on by the time since (at most a
     * second: a player that has stalled is not run ahead of); below 0 when it is not known or the sound is not ringing.
     */
    fun positionAt(nowMs: Long): Long =
        if (anchorPositionMs < 0 || phase != RingPhase.RINGING) -1L else anchorPositionMs + (nowMs - anchorAtMs).coerceIn(0L, 1000L)

    /** Whether the volume key now held down was taken by the screen (its repeats and its release are taken too). */
    private var keyTaken = false

    /**
     * (0.35) A volume key went down ([down]; [repeat]: how many times it has repeated while held) or up. While the sound
     * rings, its first press stops it, or snoozes an alarm that has Snooze; that key's repeats and its release are then
     * taken as well, so the volume does not change. Otherwise the key is the volume's.
     */
    fun onVolumeKey(down: Boolean, repeat: Int): VolumeKey {
        if (!down) return if (keyTaken) { keyTaken = false; VolumeKey.TAKEN } else VolumeKey.PASS
        if (keyTaken) return VolumeKey.TAKEN
        val now = playing
        if (repeat != 0 || now == null || phase != RingPhase.RINGING) return VolumeKey.PASS
        keyTaken = true
        return if (now.alarmId != 0 && now.snoozeLabel != null && now.snoozeMinutes > 0) VolumeKey.SNOOZE else VolumeKey.STOP
    }

    companion object {
        /** The player's `START_GAIN`. */
        const val RISE_FROM = 0.05f
        /** How soon after Snooze the service's answer (the sound stopping) is taken for it. */
        const val SNOOZE_ANSWER_MS = 5_000L

        /**
         * Whether a sound that is over played to its own end (or to its "Stop after"), rather than being stopped: its
         * last known place was within three seconds of its end (the player itself takes an end 2.5 s early for an end),
         * or its limit has passed, or, for a sound too short to have been caught playing, its whole length has passed
         * since the screen first saw it. An alarm ([AdhanService.Playing.loop]) never ends by itself: after its ten
         * minutes it was missed.
         */
        fun endedByItself(p: AdhanService.Playing, positionMs: Int, durationMs: Int, knownMs: Long, heardForMs: Long, seenForMs: Long): Boolean = when {
            p.loop -> false
            durationMs > 0 && positionMs >= durationMs - 3000 -> true
            p.maxSeconds > 0 && heardForMs >= p.maxSeconds * 1000L - 500 -> true
            durationMs == 0 && knownMs > 0 && seenForMs >= knownMs - 1000 -> true
            else -> false
        }
    }
}

/** (0.35) What a volume key does to the ringing screen ([RingState.onVolumeKey]). */
internal enum class VolumeKey {
    /** Nothing: the key sets the volume. */
    PASS,
    /** Nothing more, but the key is the screen's (the release, or the repeats, of a press that stopped or snoozed). */
    TAKEN,
    STOP, SNOOZE,
}

/** A sound's name as the library or the user gave it, its length in seconds, and whether it is one of the library's Adhans. */
internal data class RingSound(val name: String?, val seconds: Double, val adhan: Boolean = false)

/** What the library (a bundled file, [asset]) or the user's own sounds ([file]) say of what is asked to play; null if neither knows it. */
internal fun ringSound(context: Context, asset: String?, file: String?, arabic: Boolean): RingSound? = runCatching {
    when {
        asset != null -> SoundLibrary.get(context).entries.firstNotNullOfOrNull { e ->
            when (asset) {
                e.file -> RingSound(e.title(arabic), e.seconds, e.kind == SoundKind.ADHAN)
                e.shortFile -> RingSound(e.title(arabic), e.shortSeconds ?: 0.0, e.kind == SoundKind.ADHAN)
                else -> null
            }
        }
        file != null -> CustomSounds(context).let { c -> c.list().firstOrNull { c.file(it)?.absolutePath == file }?.let { RingSound(it.name, it.seconds) } }
        else -> null
    }
}.getOrNull()

/**
 * What the screen says for what is sounding ([p]). An alarm: its name, and under the clock its prayer, that prayer's time
 * and the place (the alert's own line, `AlertText.alarmBody`). A prayer's alert: the prayer's name alone as the largest
 * word (the alert's sentence, "Time for Fajr", is what a screen reader says), and under the clock the place; the
 * prayer's own time joins it once the clock has moved on from it ([parted]), and not before, when the two would say the
 * same time twice. Shuruq keeps the alert's own words: "Shuruq", and "Fajr time has ended" under the clock. [adhan]: what
 * sounds is one of the library's Adhans ("Makkah Adhan"; never at Shuruq, which has none).
 */
internal fun ringUi(p: AdhanService.Playing, arabic: Boolean, zone: ZoneId, sky: RingSky, sound: String? = null, parted: Boolean = false, adhan: Boolean = false,
                    /** (0.34) The words of a language other than English and Arabic. */ words: com.noor.prayer.text.Words? = null): RingUi {
    val body = p.body.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
    if (p.alarmId != 0) return RingUi(true, null, p.title, p.title, body, null, p.snoozeLabel, sky)
    val parts = p.title.split(" · ").map { it.trim() }.filter { it.isNotEmpty() }
    val prayer = p.prayer
    val name = when (prayer) {
        null, Prayer.SHURUQ -> parts.firstOrNull() ?: p.title
        else -> Formatter(arabic, Numerals.WESTERN, TimeFormat.H12, words).prayerName(prayer, Instant.ofEpochMilli(p.atMs).atZone(zone).toLocalDate())
    }
    // (0.35 review: once the clock has moved on, the prayer's own time says whose it is: "Fajr 5:12 AM · Dubai", not two
    // unlabelled times one over the other.)
    val own = if (parted) body.take(1).map { if (prayer == null || prayer == Prayer.SHURUQ) it else "$name $it" } else emptyList()
    val facts = (if (prayer == Prayer.SHURUQ || prayer == null) parts.drop(1) else emptyList()) + own + body.drop(1)
    // (0.37) A prayer's Adhan (one of the library's: what is known to be an Adhan) brings its du'a; Shuruq has none.
    return RingUi(false, prayer, name, p.title, facts, sound, null, sky, adhan = adhan && prayer != Prayer.SHURUQ, dua = adhan && prayer != null && prayer != Prayer.SHURUQ)
}

/**
 * The ringing screen for [now] as it stands while the sound plays, with the time [clock] and the sky for the Sun at
 * [sun] (its height in degrees, and whether it is after noon): for the renders and the tests of the app's screens.
 */
@Composable
internal fun AdhanScreen(now: AdhanService.Playing?, onStop: () -> Unit, onClose: () -> Unit, onSnooze: () -> Unit = {}, clock: Pair<String, String?>? = null,
                         sun: Pair<Double, Boolean>? = null, zone: ZoneId = ZoneId.systemDefault()) {
    now ?: return
    val arabic = isArabicUi()
    val words = com.noor.app.ui.components.uiWords()
    val ui = remember(now, arabic, words, sun) { ringUi(now, arabic, zone, sun?.let { RingSky.of(it.first, it.second) } ?: RingSky.Unknown, words = words) }
    RingScreen(ui, RingPhase.RINGING, { clock }, onStop, onSnooze, onClose, onClose)
}
