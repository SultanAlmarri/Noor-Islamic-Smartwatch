package com.noor.app.ui.adhan

import android.Manifest
import android.app.Application
import android.app.NotificationManager
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.alerts.AlertLog
import com.noor.alerts.AlertNotifications
import com.noor.alerts.AlertRecord
import com.noor.alerts.AlertPlayer
import com.noor.alerts.AlertScheduler
import com.noor.alerts.CustomSound
import com.noor.alerts.ImportResult
import com.noor.alerts.SoundLibrary
import com.noor.alerts.SoundSource
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.WatchNode
import com.noor.app.data.DailyConfig
import com.noor.app.data.PrayerProvider
import com.noor.prayer.Prayer
import com.noor.prayer.WatchReport
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.AlertMode
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertPlanner
import com.noor.prayer.alerts.PlannedAlarm
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PlannedAlert
import com.noor.prayer.alerts.PrayerAlert
import com.noor.prayer.alerts.SoundIds
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.transformLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.ZoneId

/** What stands between the user's choices and an alert that actually sounds, on this phone. */
data class Readiness(
    val notificationsAllowed: Boolean = true,
    /** Android 13+: the permission can be requested from the app. */
    val canRequestNotifications: Boolean = false,
    val adhanChannelBlocked: Boolean = false,
    val exactAlarms: Boolean = true,
    val alarmVolume: Float = 1f,
    /** (0.35) Minhad sets the alarm volume itself while it sounds ([AlertPlayer.ownVolume]): a phone's alarm volume at zero does not silence it. */
    val ownVolume: Boolean = true,
    val batteryRestricted: Boolean = false,
    /** 0.18: Android 14+ lets the Adhan's screen show over the lock screen (it keeps the sound playing on Android 17). */
    val fullScreenAllowed: Boolean = true,
)

/** The watch's side, from its last report. */
data class WatchAlertState(val node: WatchNode, val report: WatchReport?)

/**
 * 0.17: each alarm's next ring (by id), today's prayer times, and the zone they are told in. 0.35: [skipped], each alarm
 * that is on and has a ring skipped still to come ("Off for today"), by id: that ring, which will not ring.
 */
data class Rings(val next: Map<Int, PlannedAlarm> = emptyMap(), val today: Map<Prayer, Instant> = emptyMap(), val zone: ZoneId = ZoneId.systemDefault(),
                 val skipped: Map<Int, PlannedAlarm> = emptyMap(),
                 /** (Polish hunt, 15 Dec 2026) Each prayer's next time from now: today's, or tomorrow's once today's has passed. */
                 val upcoming: Map<Prayer, Instant> = emptyMap(),
                 /** (25 December 2026) The settings this was worked out for; null: not worked out yet. See [NextAnswer]. */
                 val of: AppSettings? = null) {
    /** Whether an alarm of [now]'s that has no ring here has none, and is not one still being worked out. */
    fun knowsAlarmsOf(now: AlertSettings): Boolean = of?.alerts?.alarms == now.alarms
}

/**
 * (Polish hunt, 15 December 2026) Each prayer's next time after [now]: [today]'s where it is still to come, else
 * [tomorrow]'s. A prayer's page said "Today at 5:34 AM" at nine in the evening, when the next Fajr was tomorrow's.
 */
internal fun upcomingTimes(today: Map<Prayer, Instant>, tomorrow: Map<Prayer, Instant>, now: Instant): Map<Prayer, Instant> =
    (today.keys + tomorrow.keys).mapNotNull { p -> (today[p]?.takeIf { it > now } ?: tomorrow[p])?.let { p to it } }.toMap()

/**
 * (25 December 2026) [AdhanViewModel.next] and [AdhanViewModel.rings] as a page shows them: worked out for the settings [s] as
 * they are, in the page's first frame already where the times are worked out; else the last answer there is ([NextAnswer.of],
 * [Rings.of] tell), and before the first the times' room alone ([AdhanViewModel.roomFor]). (26 December: only the first frame
 * asks at once. It is the main thread's work: a switch touched waits for the flow, with the last answer meanwhile.)
 */
@Composable
internal fun AdhanViewModel.nextNow(s: AppSettings): NextAnswer? {
    val n by next.collectAsStateWithLifecycle()
    val first = remember { if (next.value?.of == s) null else nextIfReady(s) }
    return n?.takeIf { it.of == s } ?: first?.takeIf { it.of == s } ?: n
}

@Composable
internal fun AdhanViewModel.ringsNow(s: AppSettings): Rings {
    val r by rings.collectAsStateWithLifecycle()
    val first = remember { if (rings.value.of == s) null else ringsIfReady(s) ?: if (rings.value.of == null) roomFor(s) else null }
    return if (first != null && r.of != s && (first.of == s || r.of == null)) first else r
}

/** The next alert this phone will give. */
data class NextAlert(val planned: PlannedAlert, val zone: ZoneId)

/**
 * (25 December 2026) The next alert as worked out for the settings [of]; [alert] null: none comes. No answer at all is
 * another thing: not worked out yet. The page took it for "none", and said "No prayer is on." for a moment each time it
 * opened first after a start, or the alerts were switched on.
 */
data class NextAnswer(val alert: NextAlert?, val of: AppSettings) {
    /** The alert as it may be said while the settings are [now]: one of older settings only while its prayer still alerts. */
    fun alertFor(now: AppSettings): NextAlert? = alert?.takeIf { of == now || now.alerts.enabled && now.alerts.alert(it.planned.prayer).enabled }
}

data class PreviewKey(val id: String, val short: Boolean)

/**
 * 0.27: the player of the sound pickers (the owner: "have a progress bar. I can move, and I can pause it, and continue
 * playing it"): what is loaded ([key]), where it is and how long it is (milliseconds; 0 until known), and whether it is
 * playing or held.
 */
data class PlayerState(val key: PreviewKey, val positionMs: Int, val durationMs: Int, val playing: Boolean,
                       /** (25 December 2026) How loud it is from start to end ([SoundShape]); null: not known (yet), a plain line. */
                       val shape: FloatArray? = null)

class AdhanViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as NoorApplication).container
    private val repo = container.settings
    val library: SoundLibrary = SoundLibrary.get(app)

    val settings: StateFlow<AppSettings?> = repo.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /** Counts the times the screen has come back, so what depends on the clock is worked out again. */
    private val shownAgain = MutableStateFlow(0)

    /**
     * Computed from the same plan the scheduler arms, so what is shown is what will happen. Worked out again when the
     * settings change, when the screen comes back, and once the alert it names has come (0.14: it used to stay on a
     * prayer that had passed for as long as the page lived, which with the tabs' saved state can be hours).
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val next: StateFlow<NextAnswer?> = combine(repo.settings, shownAgain) { s, _ -> s }.transformLatest { s ->
        while (true) {
            val n = nextOf(s, DailyConfig.get(s, container.timetables))
            emit(n)
            val at = n.alert?.planned?.at ?: break
            kotlinx.coroutines.delay((java.time.Duration.between(Instant.now(), at).toMillis() + 1_000).coerceAtLeast(1_000))
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * 0.17: when each alarm rings next (by id), from the same planner the scheduler arms, and today's prayer times for
     * the prayers' rows; worked out again when the settings change, the screen comes back, or an alarm has rung.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val rings: StateFlow<Rings> = combine(repo.settings, shownAgain) { s, _ -> s }.transformLatest { s ->
        while (true) {
            val now = Instant.now()
            val r = ringsOf(s, DailyConfig.get(s, container.timetables), now)
            emit(r)
            // (Worked out again when a skipped ring's time has passed too: the card is then as before.)
            val soonest = (r.next.values.map { it.at } + r.skipped.values.map { it.at } + r.today.values.filter { it > now } + listOfNotNull(java.time.LocalDate.now(r.zone).plusDays(1).atStartOfDay(r.zone).toInstant())).minOrNull() ?: break
            kotlinx.coroutines.delay((java.time.Duration.between(Instant.now(), soonest).toMillis() + 1_000).coerceIn(1_000, 3_600_000))
        }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, Rings())

    private fun nextOf(s: AppSettings, c: com.noor.prayer.WatchConfig?): NextAnswer =
        NextAnswer(c?.alerts?.let { a -> AlertPlanner.plan(c, a, AlertDevice.PHONE, Instant.now()).firstOrNull() }?.let { NextAlert(it, c.zone) }, s)

    private fun ringsOf(s: AppSettings, c: com.noor.prayer.WatchConfig?, now: Instant): Rings {
        if (c == null) return Rings(of = s)
        fun timesOn(date: java.time.LocalDate) = c.day(date).let { d -> Prayer.entries.mapNotNull { p -> d.instant(p)?.let { p to it } }.toMap() }
        val todayTimes = timesOn(java.time.LocalDate.now(c.zone))
        return Rings(
            AlertScheduler.toCome(getApplication<Application>(), c, AlarmPlanner.nextOfEach(c, c.alerts?.alarms.orEmpty(), now)),
            todayTimes,
            c.zone,
            skippedRings(c, c.alerts?.alarms.orEmpty(), now),
            upcomingTimes(todayTimes, timesOn(java.time.LocalDate.now(c.zone).plusDays(1)), now), s)
    }

    /**
     * (25 December 2026) What [next] and [rings] will say for [s], at once, where the times are already worked out (as they
     * are soon after the app's start), so that a page opens with its answers; null where they are not.
     */
    internal fun nextIfReady(s: AppSettings): NextAnswer? = DailyConfig.peek(s, container.timetables)?.let { nextOf(s, it) }
    internal fun ringsIfReady(s: AppSettings): Rings? = DailyConfig.peek(s, container.timetables)?.let { ringsOf(s, it, Instant.now()) }

    /**
     * Where they are not: times about as wide and as near as today's will be, only for the room they will take ([Rings.of] is
     * null: not to be shown), so that nothing moves when the answer comes. No prayer time is worked out for it: it is the main
     * thread's work, and the first one after a start took 80 to 115 ms of a fast PC (26 December 2026). A prayer that alerts
     * has the alert Android is armed with, the others an hour of as many digits. (Nor is the place looked up, but its zone read
     * from the settings: its names in every language, or the city nearest to it, were as much again the first time.)
     */
    internal fun roomFor(s: AppSettings): Rings {
        val zone = (if (s.locationMode != com.noor.app.data.LocationMode.MANUAL) s.lastLocation?.let { ZoneId.systemDefault() }
            else s.manualPlace?.let { runCatching { ZoneId.of(it.zoneId) }.getOrDefault(ZoneId.systemDefault()) }
                ?: s.manualCityId?.let { com.noor.prayer.Places.byId(it) }?.let { ZoneId.of(it.zoneId) }) ?: return Rings()
        val now = Instant.now()
        val armed = AlertScheduler.armedPrayers(getApplication())
        val tomorrow = java.time.LocalDate.now(zone).plusDays(1)
        val about = Prayer.entries.associateWith { p -> armed[p]?.takeIf { it > now } ?: tomorrow.atTime(if (p == Prayer.DHUHR) 12 else 6, 0).atZone(zone).toInstant() }
        return Rings(today = about, zone = zone, upcoming = about)
    }

    /**
     * 0.17: when [alarm] would ring next if saved as it is (the editor's line "Tomorrow at 4:27 AM"). Off the main
     * thread: the configuration is worked out once for the settings and the day, then only the alarm is planned.
     */
    suspend fun nextRing(alarm: PrayerAlarm): PlannedAlarm? = withContext(Dispatchers.Default) {
        val s = settings.value ?: return@withContext null
        val c = DailyConfig.get(s, container.timetables) ?: return@withContext null
        // (0.35: as it will be once saved: saving an alarm ends its skip.)
        AlarmPlanner.next(c, alarm.normalized().copy(skipDate = null), Instant.now())
    }

    /**
     * The same at once, when the configuration is already worked out (the editor's first frame, so it opens with its
     * answer); null when it is not yet, and [nextRing] gives it a moment later.
     */
    fun nextRingIfReady(alarm: PrayerAlarm): PlannedAlarm? {
        val s = settings.value ?: return null
        val c = DailyConfig.peek(s, container.timetables) ?: return null
        return AlarmPlanner.next(c, alarm.normalized().copy(skipDate = null), Instant.now())
    }

    /** (26 December 2026) The user's own Shuruq and Maghrib, by which the Sun in an alarm's sky rises and sets; read, never changed. */
    internal suspend fun sunTimes(): SunTimes? = settings.value?.let { DailyConfig.get(it, container.timetables) }?.let { SunTimes(it.copy(alerts = null)) }
    /** The same at once, when the configuration is already worked out. */
    internal fun sunTimesIfReady(): SunTimes? = settings.value?.let { DailyConfig.peek(it, container.timetables) }?.let { SunTimes(it.copy(alerts = null)) }

    /**
     * Saves [alarm] (new with id 0); a snooze of an alarm that was changed is cancelled (it would ring as it was). In
     * the app's scope, not the screen's: the editor closes at once.
     */
    fun saveAlarm(alarm: PrayerAlarm) = container.scope.launch {
        // (0.35: an alarm edited and saved rings as set from its next ring on: a skip ends, as Samsung's and Pixel's do.)
        var id = alarm.id
        repo.updateAlerts { s -> if (alarm.id == 0) id = s.nextAlarmId() ?: 0; s.withAlarm(alarm.copy(skipDate = null)) }
        // (A new alarm too: its number may be one a deleted alarm had, whose snooze is still kept for Undo.)
        if (id != 0) AlertScheduler.cancelSnooze(getApplication(), id)
        // (26 December 2026) Then the list says when it rings: "Alarm in 8 h 42 min" ([AlarmWord]).
        nextRing(alarm)?.let { say(AlarmWord.Saved(it.at)) } ?: AlarmWords.now.value?.let { endWord(it) }
    }

    /** (26 December 2026) What the alarms' list says once at its foot: a saved alarm's next ring, or what was deleted, with Undo. */
    internal val alarmWord: StateFlow<AlarmWord?> = AlarmWords.now

    private fun say(w: AlarmWord) {
        AlarmWords.say(w)?.let { forget(it) }
        // (It is over when the list has said it. Should no list be on show, a little later.)
        val shown = if (android.os.Build.VERSION.SDK_INT < 29) 0 else getApplication<Application>().getSystemService(android.view.accessibility.AccessibilityManager::class.java)
            ?.getRecommendedTimeoutMillis(10_000, android.view.accessibility.AccessibilityManager.FLAG_CONTENT_TEXT or android.view.accessibility.AccessibilityManager.FLAG_CONTENT_CONTROLS) ?: 0
        container.scope.launch { kotlinx.coroutines.delay(maxOf(AlarmWords.LIFE_MS, shown + 5_000L)); endWord(w) }
    }

    /** [w] has been said, and what it offered is over. */
    internal fun endWord(w: AlarmWord) { if (AlarmWords.take(w)) forget(w) }

    /** (A deleted alarm's snooze is kept while Undo can bring the alarm back; it does not ring meanwhile, the alarm not being there.) */
    private fun forget(w: AlarmWord) {
        if (w is AlarmWord.Deleted) container.scope.launch(Dispatchers.IO) { for (a in w.gone) AlertScheduler.cancelSnooze(getApplication(), a.id) }
    }

    fun setAlarmOn(id: Int, on: Boolean) = viewModelScope.launch {
        AlarmWords.now.value?.let { if (it is AlarmWord.Saved) endWord(it) }
        // (0.35: turned off or on, it rings as set again: a skip ends.)
        repo.updateAlerts { s -> s.alarms.firstOrNull { it.id == id }?.let { s.withAlarm(it.copy(enabled = on, skipDate = null)) } ?: s }
        if (!on) AlertScheduler.cancelSnooze(getApplication(), id)
    }

    /**
     * 0.35: "Skip" on an alarm's card (the owner: "turn off an alarm just for today, and I want it to automatically turn
     * on for tomorrow"): its next ring, the one after now, does not ring; the one after it does, with nothing to turn
     * back on. Named by that ring's prayer date ([PrayerAlarm.skipDate]). A snooze of the alarm is cancelled with it.
     * In the app's scope: the list may be left at once.
     */
    fun skipNext(id: Int) = container.scope.launch {
        AlarmWords.now.value?.let { if (it is AlarmWord.Saved) endWord(it) }
        val s = settings.value ?: repo.current()
        val c = withContext(Dispatchers.Default) { DailyConfig.get(s, container.timetables) } ?: return@launch
        val now = Instant.now()
        repo.updateAlerts { a ->
            val alarm = a.alarms.firstOrNull { it.id == id && it.enabled } ?: return@updateAlerts a
            val target = AlarmPlanner.skipTarget(c, alarm, now) ?: return@updateAlerts a
            a.withSkip(id, target.date, java.time.LocalDate.now(c.zone))
        }
        AlertScheduler.cancelSnooze(getApplication(), id)
    }

    /** (15 December 2026) The alarms snoozed now, by id, and when each rings again (ms): "Snoozed" on its card. */
    val snoozed: StateFlow<Map<Int, Long>> = AlertScheduler.snoozed(getApplication())

    /** (15 December 2026) Dismiss on a snoozed alarm's card: as its notification's Dismiss, it will not ring again. */
    fun dismissSnooze(id: Int) = container.scope.launch(Dispatchers.IO) { AlertScheduler.cancelSnooze(getApplication(), id) }

    /** 0.35: Undo on a skipped alarm's card: it rings as set again. */
    fun unskip(id: Int) = container.scope.launch {
        repo.updateAlerts { a -> a.withSkip(id, null, java.time.LocalDate.now(rings.value.zone)) }
    }

    /** Deletes the alarms [ids], at once and together; the list says so, with Undo (26 December 2026: they were gone for good at one touch). */
    fun deleteAlarms(ids: Set<Int>) = container.scope.launch {
        var before = emptyList<PrayerAlarm>()
        repo.updateAlerts { s -> before = s.alarms; s.withoutAlarms(ids) }
        val gone = before.filter { it.id in ids }
        if (gone.isNotEmpty()) say(AlarmWord.Deleted(gone, before.map { it.id }))
    }

    fun deleteAlarm(id: Int) = deleteAlarms(setOf(id))

    /** Undo: every one of them as it was, its snooze too. */
    internal fun undoDelete(w: AlarmWord.Deleted) {
        if (AlarmWords.take(w)) container.scope.launch {
            try { repo.updateAlerts { it.withAlarmsBack(w.gone, w.before) } } catch (e: com.noor.app.data.NotSaved) { say(w); throw e }
        }
    }

    /** (0.35) The ring each alarm on has skipped, by id, while it is still to come (its time not yet passed). */
    private fun skippedRings(c: com.noor.prayer.WatchConfig, alarms: List<PrayerAlarm>, now: Instant): Map<Int, PlannedAlarm> =
        alarms.mapNotNull { a ->
            val date = a.skipDate?.takeIf { a.enabled } ?: return@mapNotNull null
            val prayerAt = c.day(date).instant(a.prayer) ?: return@mapNotNull null
            PlannedAlarm(a, date, prayerAt, prayerAt.plus(a.offset)).takeIf { it.at.isAfter(now) }
        }.associateBy { it.alarm.id }

    /** [alarm] rings in five seconds, as it will (saved or not). */
    fun tryAlarm(alarm: PrayerAlarm) {
        val ctx = getApplication<Application>()
        stopPreview()
        _message.value = if (AlertScheduler.tryAlarm(ctx, alarm, TEST_SECONDS)) ctx.getString(com.noor.app.R.string.alarm_try_sent, digits(TEST_SECONDS))
            else ctx.getString(com.noor.app.R.string.adhan_test_failed)
    }

    /** A recording added for an alarm: [onAdded] gets its id. */
    fun importForAlarm(uri: Uri, onAdded: (String) -> Unit) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val result = withContext(Dispatchers.IO) { container.customSounds.import(ctx.contentResolver, uri, null) }
        reloadCustom()
        if (result is ImportResult.Ok) { onAdded(result.sound.id); _message.value = ctx.getString(com.noor.app.R.string.adhan_import_ok, result.sound.name) }
        else importSoundResult(result)
    }

    // (configFor is null exactly when the settings give no place: the same answer without eight weeks of times.)
    val hasLocation: StateFlow<Boolean> = repo.settings.map { PrayerProvider.place(it) != null }
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Eagerly, true)

    // (Read from disk off the main thread, in init; until then the list as this app last read it.)
    private val _custom = MutableStateFlow(lastCustom ?: emptyList())
    val custom: StateFlow<List<CustomSound>> = _custom.asStateFlow()

    /** (25 December 2026) Whether [custom] has been read: an empty list before that does not mean that there are none. */
    private val _customRead = MutableStateFlow(lastCustom != null)
    val customRead: StateFlow<Boolean> = _customRead.asStateFlow()

    // (Asked of the system off the main thread, in refresh(); until then as it was last time this app asked.)
    private val _readiness = MutableStateFlow(lastReadiness ?: Readiness())
    val readiness: StateFlow<Readiness> = _readiness.asStateFlow()

    private val _watches = MutableStateFlow<List<WatchAlertState>>(emptyList())
    val watches: StateFlow<List<WatchAlertState>> = _watches.asStateFlow()

    /** Why "Watch" alone would leave the prayers without a sound; null: nothing known, or not looked yet. */
    private val _watchGap = MutableStateFlow<WatchGap?>(null)
    internal val watchGap: StateFlow<WatchGap?> = _watchGap.asStateFlow()

    /** What happened at the last alerts on this phone, newest first; null until it has been read (25 December 2026). */
    private val _history = MutableStateFlow<List<AlertRecord>?>(null)
    val history: StateFlow<List<AlertRecord>?> = _history.asStateFlow()

    private val _preview = MutableStateFlow<PreviewKey?>(null)
    val preview: StateFlow<PreviewKey?> = _preview.asStateFlow()

    /** 0.27: the pickers' player: what is loaded, where it is, how long it is; null when nothing is. */
    private val _player = MutableStateFlow<PlayerState?>(null)
    val playerState: StateFlow<PlayerState?> = _player.asStateFlow()
    private var ticker: kotlinx.coroutines.Job? = null
    /** The loaded sound's shape, once it has been read, and the reading of it. */
    private var shape: FloatArray? = null
    private var shaping: kotlinx.coroutines.Job? = null

    /** One-off messages (import results, "test in 10 seconds"). */
    private val _message = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = _message.asStateFlow()

    /**
     * 0.26 review: a change for every prayer that overwrote prayers that differed, offered back once ("Set for every
     * prayer · Undo"); null when there is nothing to undo.
     */
    private val _undo = MutableStateFlow<EveryUndo?>(null)
    internal val undo: StateFlow<EveryUndo?> = _undo.asStateFlow()

    // (0.33: a preview gives way to another sound, a prayer's Adhan above all: AlertPlayer.yields.)
    private val player = AlertPlayer(app, yields = true)

    init {
        refresh()
        viewModelScope.launch { reloadCustom() }
        viewModelScope.launch(Dispatchers.IO) { container.watchSounds.syncIfNeeded(repo.current().alerts) }
    }

    /** True until the screen is first shown: init has just done what being shown does. */
    private var refreshedByInit = true

    /** The screen is shown (again): [refresh], except the first time, right after init's own. */
    fun onShown() {
        if (refreshedByInit) { refreshedByInit = false; return }
        refresh()
    }

    /**
     * Re-reads permissions and device state (called when the screen is shown again). The system is asked, the
     * notification channels made and the alerts re-armed off the main thread; the answers are published as state.
     */
    fun refresh() {
        shownAgain.value++
        val ctx = getApplication<Application>()
        viewModelScope.launch {
            val r = withContext(Dispatchers.IO) {
                AlertNotifications.ensureChannels(ctx)
                readinessOf(ctx)
            }
            _readiness.value = r
            lastReadiness = r
        }
        viewModelScope.launch {
            _history.value = withContext(Dispatchers.IO) { AlertLog.all(ctx) }
            // (As the alert receivers do, on a background thread: AlarmManager may be called from any.)
            withContext(Dispatchers.Default) { AlertScheduler.reschedule(ctx) }
            val snap = container.watchSetup.lookTwice(ctx)
            _watches.value = snap.connected.filter { it.id in snap.withNoor }.map { WatchAlertState(it, snap.reports[it.id]) }
            _watchGap.value = watchGapOf(snap)
        }
    }

    /** The user's own sounds, read from disk off the main thread. */
    private suspend fun reloadCustom() {
        val list = withContext(Dispatchers.IO) { container.customSounds.list() }
        _custom.value = list
        _customRead.value = true
        lastCustom = list
    }

    private fun update(change: (AlertSettings) -> AlertSettings) = viewModelScope.launch {
        // (Not saved: nothing changed for every prayer, and there is nothing to undo.)
        try { repo.updateAlerts(change) } catch (e: com.noor.app.data.NotSaved) { _undo.value = null; throw e }
    }

    fun setEnabled(on: Boolean) = update { it.copy(enabled = on) }
    /** (15 December 2026) Minutes before each alarm its "Upcoming alarm" notice comes (the re-arming that follows moves it). */
    fun setAlarmNotice(minutes: Int) = update { it.copy(alarmNoticeMinutes = minutes.takeIf { m -> m in AlertSettings.ALARM_NOTICE_CHOICES } ?: AlertSettings.DEFAULT_ALARM_NOTICE) }
    /** The alerts turned on from one prayer's switch (0.15): that prayer alone alerts. */
    fun enableOnly(p: Prayer) = update { s -> Prayer.entries.fold(s.copy(enabled = true)) { x, q -> x.with(q, x.alert(q).copy(enabled = q == p)) } }
    fun setDevice(d: AlertDevice) = update { it.copy(device = d) }
    fun setGradual(seconds: Int) = update { it.copy(gradualSeconds = seconds) }
    /** The switch reads "Play in silent mode and Do Not Disturb": on = play like an alarm (the default). */
    fun setPlayInSilentMode(on: Boolean) = update { it.copy(quietWhenSilent = !on) }
    fun setPrayer(p: Prayer, change: (PrayerAlert) -> PrayerAlert) = update { s -> s.with(p, change(s.alert(p))) }

    /** Adds or removes a library Adhan from the favourites ("Random from favourites" rotates through them). */
    fun toggleFavourite(id: String) = update { s ->
        val favs = if (id in s.favourites) s.favourites - id else s.favourites + id
        // A prayer set to "Random" keeps working when favourites run out: it falls back to the default Adhan by itself.
        s.copy(favourites = favs)
    }

    /** Picking a mode keeps a sensible sound for it (a Fajr Adhan for Fajr, the chime for sounds). */
    fun setMode(p: Prayer, mode: AlertMode) = setPrayer(p) { a ->
        val keep = when (mode) {
            AlertMode.ADHAN -> a.soundId?.takeIf { it == SoundIds.RANDOM } ?: a.soundId?.let { library.byId(it) }?.takeIf { it.hasFullRecording && it in library.adhansFor(p) }?.id
                ?: if (p == Prayer.FAJR) SoundIds.DEFAULT_FAJR_ADHAN else SoundIds.DEFAULT_ADHAN
            AlertMode.ADHAN_SHORT -> a.soundId?.takeIf { it == SoundIds.RANDOM } ?: a.soundId?.let { library.byId(it) }?.takeIf { it in library.adhansFor(p) }?.id
                ?: if (p == Prayer.FAJR) SoundIds.DEFAULT_FAJR_ADHAN else SoundIds.DEFAULT_ADHAN
            AlertMode.SOUND -> a.soundId?.takeIf { library.byId(it)?.let { e -> e in library.sounds } == true } ?: SoundIds.DEFAULT_SOUND
            AlertMode.CUSTOM -> a.soundId?.takeIf(SoundIds::isCustom) ?: _custom.value.firstOrNull()?.id
            AlertMode.NOTIFICATION, AlertMode.SILENT -> a.soundId
        }
        a.copy(enabled = true, mode = mode, soundId = keep)
    }

    fun previewLibrary(id: String, short: Boolean, volumePercent: Int = 80) {
        val e = library.byId(id) ?: return
        val path = (if (short) e.shortFile else e.file) ?: return
        play(PreviewKey(id, short), SoundSource.Asset(path), volumePercent)
    }

    fun previewCustom(id: String, volumePercent: Int = 80) {
        val s = container.customSounds.get(id) ?: return
        val f = container.customSounds.file(s) ?: return
        play(PreviewKey(id, false), SoundSource.LocalFile(f), volumePercent)
    }

    private fun play(key: PreviewKey, source: SoundSource, volumePercent: Int, maxSeconds: Int = 0) {
        if (_preview.value == key) { stopPreview(); return }
        start(key, source, volumePercent, maxSeconds)
    }

    /** Plays [source] from its start as [key], and follows where it is until it ends or is stopped. */
    private fun start(key: PreviewKey, source: SoundSource, volumePercent: Int, maxSeconds: Int = 0, shaped: Boolean = false) {
        ticker?.cancel(); shaping?.cancel()
        _preview.value = key
        shape = if (shaped) SoundShape.ready(getApplication(), source) else null
        // (Read beside the playing, never before it: the sound begins as soon as it did. It stops with the sound.)
        if (shaped && shape == null) shaping = viewModelScope.launch { SoundShape.of(getApplication(), source)?.let { if (_preview.value == key) { shape = it; _player.value = _player.value?.copy(shape = it) } } }
        _player.value = PlayerState(key, 0, 0, true, shape)
        player.play(source, volumePercent, gradualSeconds = 0, maxSeconds = maxSeconds) {
            if (_preview.value == key) { _preview.value = null; _player.value = null; ticker?.cancel(); shaping?.cancel() }
        }
        ticker = viewModelScope.launch {
            while (_preview.value == key) {
                if (player.isPlaying) _player.value = PlayerState(key, player.positionMs, player.durationMs, !player.isPaused, shape)
                kotlinx.coroutines.delay(PLAYER_TICK_MS)
            }
        }
    }

    fun stopPreview() { ticker?.cancel(); shaping?.cancel(); player.stop(); _preview.value = null; _player.value = null }

    /**
     * 0.27: a picker's row or its round button: [plays] loaded and playing from its start; touched again while it is
     * loaded, held where it is, and again, played on from there ([fajrApplies]: a voice's Fajr version is heard where
     * the row asks for it). Nothing to hear (Random, a silent notice): what plays stops.
     */
    internal fun listen(plays: Plays, fajrApplies: Boolean, volumePercent: Int) {
        val (key, source) = hear(plays, fajrApplies) ?: run { stopPreview(); return }
        if (_preview.value == key && player.isPlaying) {
            if (player.isPaused) player.resume() else player.pause()
            _player.value = PlayerState(key, player.positionMs, player.durationMs, !player.isPaused, shape)
            return
        }
        start(key, source, volumePercent, shaped = true)
    }

    /** 0.27: the loaded sound moved to [ms] from its start (its progress bar dragged). */
    fun seekPreview(ms: Int) {
        val k = _preview.value ?: return
        player.seekTo(ms)
        _player.value = PlayerState(k, ms.coerceIn(0, player.durationMs.coerceAtLeast(ms)), player.durationMs, player.isPlaying && !player.isPaused, shape)
    }

    /**
     * 0.27: the key [plays] is heard under (to show its row as the one loaded), worked out from the ids alone (no file
     * is read: it is asked while a page is drawn); null for nothing to hear (Random, a silent notice).
     */
    internal fun keyOf(plays: Plays, fajrApplies: Boolean): PreviewKey? = when (plays) {
        is Plays.Adhan -> plays.recording(fajrApplies, library, _custom.value).takeIf { it != SoundIds.RANDOM }?.let { id ->
            if (SoundIds.isCustom(id)) PreviewKey(id, false)
            else library.byId(id)?.let { e -> PreviewKey(id, plays.opening && e.shortFile != null || !e.hasFullRecording) }
        }
        is Plays.Effect -> library.byId(plays.id)?.takeIf { plays.id != SoundIds.RANDOM_SOUND }?.let { e -> PreviewKey(e.id, plays.short && e.shortFile != null) }
        is Plays.Own -> PreviewKey(plays.id, false)
        Plays.Notification -> PreviewKey(SYS_NOTIFICATION, false)
        Plays.PhoneAlarm -> PreviewKey(SYS_ALARM, false)
        Plays.Ringtone -> PreviewKey(SYS_RINGTONE, false)
        Plays.Silent -> null
    }

    /** 0.27: what [plays] is heard as: its key ([keyOf]) and where its sound is read from; null for nothing to hear. */
    internal fun hear(plays: Plays, fajrApplies: Boolean): Pair<PreviewKey, SoundSource>? {
        val key = keyOf(plays, fajrApplies) ?: return null
        val source: SoundSource? = when (plays) {
            is Plays.Adhan, is Plays.Own -> if (SoundIds.isCustom(key.id)) container.customSounds.get(key.id)?.let { container.customSounds.file(it) }?.let { SoundSource.LocalFile(it) }
                else library.byId(key.id)?.let { e -> (if (key.short) e.shortFile else e.file)?.let { SoundSource.Asset(it) } }
            is Plays.Effect -> library.byId(key.id)?.let { e -> library.effectFile(e, key.short)?.let { SoundSource.Asset(it.first) } }
            Plays.Notification -> systemSource(SYS_NOTIFICATION)
            Plays.PhoneAlarm -> systemSource(SYS_ALARM)
            Plays.Ringtone -> systemSource(SYS_RINGTONE)
            Plays.Silent -> null
        }
        return source?.let { key to it }
    }

    /** The phone's own sound [which] ([SYS_ALARM], [SYS_RINGTONE], [SYS_NOTIFICATION]). */
    private fun systemSource(which: String): SoundSource? {
        val ctx = getApplication<Application>()
        val type = when (which) {
            SYS_RINGTONE -> android.media.RingtoneManager.TYPE_RINGTONE
            SYS_NOTIFICATION -> android.media.RingtoneManager.TYPE_NOTIFICATION
            else -> android.media.RingtoneManager.TYPE_ALARM
        }
        val uri = runCatching { android.media.RingtoneManager.getActualDefaultRingtoneUri(ctx, type) }.getOrNull() ?: android.media.RingtoneManager.getDefaultUri(type) ?: return null
        return SoundSource.System(uri.toString())
    }

    /** 0.18: the phone's alarm sound ([SYS_ALARM]) or ringtone ([SYS_RINGTONE]), as an alarm would play it. */
    fun previewSystem(which: String) {
        play(PreviewKey(which, false), systemSource(which) ?: return, 90)
    }

    fun importSound(uri: Uri, replaceId: String? = null, forPrayer: Prayer? = null) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        val result = withContext(Dispatchers.IO) { container.customSounds.import(ctx.contentResolver, uri, replaceId) }
        reloadCustom()
        _message.value = when (result) {
            is ImportResult.Ok -> {
                if (forPrayer != null) setPrayer(forPrayer) { it.copy(enabled = true, mode = AlertMode.CUSTOM, soundId = result.sound.id) }
                // A replaced file has to reach the watch again.
                if (replaceId != null) container.watchSounds.syncIfNeeded(repo.current().alerts, resend = setOf(replaceId))
                ctx.getString(com.noor.app.R.string.adhan_import_ok, result.sound.name)
            }
            is ImportResult.Rejected -> rejected(result.reason)
        }
    }

    // ---- 0.16: the voice for every prayer at once, days, and reminders before and after ----

    /**
     * The Adhan's voice: a library recording, one of the user's own sounds ("custom.…"), or [SoundIds.RANDOM]; for
     * [target] alone, or for every prayer that calls the Adhan (or plays one of the user's sounds) when null. Fajr
     * keeps a Fajr Adhan (with "As-salatu khayrun min an-nawm") unless the voice is one, or it is chosen for Fajr alone.
     */
    fun applyVoice(target: Prayer?, voice: String) = update { s0 ->
        var s = s0
        // ("Random": a different one of the voices each time, Fajr's own recordings at Fajr.)
        if (voice == SoundIds.RANDOM) s = s.copy(favourites = library.adhans.map { it.id }.filter { id -> VOICE_LIBRARY_IDS.any { id == it || id == it + "_fajr" } })
        val custom = SoundIds.isCustom(voice)
        for (p in Prayer.entries) {
            if (p == Prayer.SHURUQ) continue
            if (target != null && p != target) continue
            val a = s.alert(p)
            // (For every prayer: those that call the Adhan; a prayer set to a notification or a sound keeps it.)
            if (target == null && a.mode !in VOICE_MODES) continue
            // 0.18: Fajr takes the voice's own Fajr recording ("As-salatu khayrun min an-nawm") when there is one; for
            // every prayer at once, a voice without one leaves Fajr on the Fajr Adhan it has (never a plain Adhan at Fajr).
            val own = if (p == Prayer.FAJR) fajrOf(voice, this, _custom.value) else voice
            if (p == Prayer.FAJR && target == null && own == voice && library.byId(a.soundId)?.fajr == true && voice != SoundIds.RANDOM) continue
            val id = own
            val entry = library.byId(id)
            val mode = when {
                custom -> AlertMode.CUSTOM
                a.mode == AlertMode.ADHAN_SHORT -> AlertMode.ADHAN_SHORT
                entry != null && !entry.hasFullRecording -> AlertMode.ADHAN_SHORT
                else -> AlertMode.ADHAN
            }
            s = s.with(p, a.copy(enabled = a.enabled || target != null, mode = mode, soundId = id))
        }
        s
    }

    /** 0.18: the volume of every prayer's alert at once (each can still have its own, on its page). */
    fun setVolumeAll(percent: Int) = update { s -> Prayer.entries.fold(s) { x, p -> x.with(p, x.alert(p).copy(volumePercent = percent)) } }

    /**
     * Files imported as one of the voices ([name]: "Al-Quds", "Egypt", "Dubai"…), then used as [applyVoice] would. 0.18:
     * a file whose name says Fajr ("… Fajr", "… الفجر") becomes the voice's Fajr recording, played at Fajr.
     */
    fun importVoice(uris: List<Uri>, name: String, target: Prayer?) = viewModelScope.launch {
        val ctx = getApplication<Application>()
        var main: String? = null
        for (uri in uris.take(2)) {
            // (0.33: the file's name asked off the main thread: it is a call to the app that holds the file, a cloud
            // drive's maybe, and can take a while.)
            val display = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
                    ?.use { c -> if (c.moveToFirst()) c.getString(0) else null } }.getOrNull().orEmpty()
            }
            val fajr = Regex("fajr|الفجر|فجر", RegexOption.IGNORE_CASE).containsMatchIn(display) && uris.size > 1
            val result = withContext(Dispatchers.IO) { container.customSounds.import(ctx.contentResolver, uri, null) }
            if (result !is ImportResult.Ok) { importSoundResult(result); continue }
            repo.saving { withContext(Dispatchers.IO) { container.customSounds.rename(result.sound.id, if (fajr) "$name Fajr" else name) } }
            if (!fajr) main = result.sound.id
        }
        reloadCustom()
        main?.let { applyVoice(target, it); _message.value = ctx.getString(com.noor.app.R.string.adhan_import_ok, name) }
    }

    private fun importSoundResult(result: ImportResult) {
        val ctx = getApplication<Application>()
        if (result is ImportResult.Rejected) _message.value = rejected(result.reason)
    }

    /** Why a file was refused, in a sentence (the largest size in the digits the user chose). */
    private fun rejected(reason: ImportResult.Reason): String {
        val ctx = getApplication<Application>()
        return when (reason) {
            ImportResult.Reason.UNSUPPORTED_TYPE -> ctx.getString(com.noor.app.R.string.adhan_import_unsupported)
            ImportResult.Reason.TOO_LARGE -> ctx.getString(com.noor.app.R.string.adhan_import_too_large,
                digits((com.noor.alerts.CustomSounds.MAX_BYTES / (1024 * 1024)).toInt()))
            ImportResult.Reason.NOT_AUDIO -> ctx.getString(com.noor.app.R.string.adhan_import_not_audio)
            ImportResult.Reason.UNREADABLE -> ctx.getString(com.noor.app.R.string.adhan_import_unreadable)
        }
    }

    fun setDays(p: Prayer, days: Int) = setPrayer(p) { it.copy(days = days) }

    fun renameSound(id: String, name: String) = viewModelScope.launch {
        repo.saving { withContext(Dispatchers.IO) { container.customSounds.rename(id, name) } }
        reloadCustom()
    }

    /** Prayers that use [id]; they move to the default Adhan when it is deleted. */
    fun usersOf(id: String): List<Prayer> = settings.value?.alerts?.let { a ->
        Prayer.entries.filter { a.alert(it).mode == AlertMode.CUSTOM && a.alert(it).soundId == id }
    }.orEmpty()

    /** 0.27: how many alarms ring with [id]; they ring with the phone's alarm sound when it is deleted. */
    fun alarmsUsing(id: String): Int = settings.value?.alerts?.alarms?.count { it.sound == com.noor.prayer.alerts.AlarmSound.CUSTOM && it.customId == id } ?: 0

    fun deleteSound(id: String) = viewModelScope.launch {
        if (_preview.value?.id == id) stopPreview()
        val users = usersOf(id)
        val name = _custom.value.firstOrNull { it.id == id }?.name
        repo.updateAlerts { s0 ->
            // (0.17: an alarm that rang with it rings with the phone's alarm sound.)
            val s = s0.alarms.filter { it.customId == id }.fold(s0) { acc, a -> acc.withAlarm(a.copy(sound = com.noor.prayer.alerts.AlarmSound.PHONE_ALARM, customId = null)) }
            users.fold(s) { acc, p ->
                acc.with(p, acc.alert(p).copy(mode = if (p == Prayer.SHURUQ) AlertMode.SOUND else AlertMode.ADHAN,
                    soundId = when (p) { Prayer.SHURUQ -> SoundIds.DEFAULT_SOUND; Prayer.FAJR -> SoundIds.DEFAULT_FAJR_ADHAN; else -> SoundIds.DEFAULT_ADHAN }))
            }
        }
        repo.saving { withContext(Dispatchers.IO) { container.customSounds.delete(id) } }
        reloadCustom()
        // (0.27: said, as the recording leaves its list.)
        if (name != null) _message.value = getApplication<Application>().getString(com.noor.app.R.string.a027_deleted, name)
    }

    fun test(p: Prayer) {
        val ctx = getApplication<Application>()
        stopPreview()
        _message.value = ctx.getString(
            if (AlertScheduler.scheduleTest(ctx, p, TEST_SECONDS)) com.noor.app.R.string.adhan_test_sent else com.noor.app.R.string.adhan_test_failed, digits(TEST_SECONDS))
    }

    /**
     * A real alert through the whole path in five seconds (0.27; ten until 0.26), for the next prayer that alerts (its
     * own sound and choices), so the user can lock the phone and hear exactly what will happen at prayer time.
     */
    fun testNext() {
        val ctx = getApplication<Application>()
        val p = next.value?.alert?.planned?.prayer
            ?: settings.value?.alerts?.let { a -> Prayer.entries.firstOrNull { a.alert(it).enabled && a.alert(it).mode.playsAudio } }
            ?: Prayer.DHUHR
        test(p)
        viewModelScope.launch { kotlinx.coroutines.delay(25_000); refresh() }
    }

    /** A plain-text report of this phone's alert set-up and history, to share when an alert did not sound. */
    fun report(): String {
        val ctx = getApplication<Application>()
        val r = _readiness.value
        val a = settings.value?.alerts
        val am = ctx.getSystemService(android.media.AudioManager::class.java)
        val zone = ZoneId.systemDefault()
        fun t(ms: Long) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime().withNano(0).toString()
        return buildString {
            appendLine("Minhad ${com.noor.app.BuildConfigInfo.versionName} alert report, ${t(System.currentTimeMillis())} ($zone)")
            appendLine("Device: ${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE} (API ${Build.VERSION.SDK_INT})")
            appendLine("Notifications allowed: ${r.notificationsAllowed}; Adhan category blocked: ${r.adhanChannelBlocked}")
            appendLine("Exact alarms: ${r.exactAlarms}; alarm volume: ${Math.round(r.alarmVolume * 100)}%; ringer mode: ${am?.ringerMode}")
            appendLine("Battery optimisation exempt: ${!r.batteryRestricted}; background restricted: ${
                runCatching { if (Build.VERSION.SDK_INT >= 28) ctx.getSystemService(android.app.ActivityManager::class.java).isBackgroundRestricted else false }.getOrNull()}")
            appendLine("Alerts: ${a?.encode()}")
            appendLine("Next: ${next.value.let { n -> if (n == null) "not worked out yet" else n.alert?.planned?.let { "${it.prayer} ${it.at}" } ?: "none" }}")
            appendLine()
            val list = AlertLog.all(ctx)
            if (list.isEmpty()) appendLine("No alerts recorded yet.")
            list.forEach { e ->
                appendLine("${t(e.dueAtMs)} ${e.prayer ?: "?"}${e.alarm?.let { " alarm \"$it\"" } ?: ""}${if (e.test) " TEST" else ""}: ${e.outcome}, played ${e.playedMs / 1000} s" +
                    "${if (e.stoppedByUser) " (stopped by user)" else ""}, ${(e.delayMs / 1000)} s after due, sound ${e.sound}," +
                    " exact ${e.exactAlarms}, volume ${e.alarmVolumePercent}%, ringer ${e.ringerMode}${e.detail?.let { ", $it" } ?: ""}")
            }
        }
    }

    // ---- 0.26: what plays, the volume, the soft start and vibration, for one prayer or for every prayer at once ----

    /**
     * [choice] for [target], or for the five prayers at once when null (sunrise keeps its own: it has no Adhan). Each
     * prayer keeps its switch, volume and days. At Fajr a voice plays its Fajr recording when it has one ([playing]).
     * (26 December 2026) A sound for every prayer wakes nobody who silenced one ([playingForAll]).
     */
    internal fun choose(target: Prayer?, choice: Plays) = update { s0 ->
        if (target == null) offerUndo(EverySetting.SOUND, s0)
        var s = s0
        // ("Random": a different one of the voices each time, Fajr's own recordings at Fajr.)
        if (choice is Plays.Adhan && choice.voice == SoundIds.RANDOM)
            s = s.copy(favourites = library.adhans.map { it.id }.filter { id -> VOICE_LIBRARY_IDS.any { id == it || id == it + "_fajr" } })
        val custom = _custom.value
        if (target == null) s.playingForAll(choice, library, custom)
        else s.with(target, s.alert(target).let { a -> if (target == Prayer.SHURUQ && choice is Plays.Adhan) a else a.playing(target, choice, library, custom, forAll = false) })
    }

    /** "Start softly" for [target], or for every prayer when null: a rise over [PrayerAlert.SOFT_START_SECONDS], or none. */
    fun setSoftStart(target: Prayer?, on: Boolean) = update { s ->
        if (target == null) offerUndo(EverySetting.SOFT_START, s)
        s.withEach(target?.let(::listOf) ?: Prayer.entries) { _, a -> a.copy(gradualSeconds = if (on) PrayerAlert.SOFT_START_SECONDS else 0) }
    }

    /** Vibration for [target], or for every prayer when null. */
    fun setVibrate(target: Prayer?, on: Boolean) = update { s ->
        if (target == null) offerUndo(EverySetting.VIBRATE, s)
        s.withEach(target?.let(::listOf) ?: Prayer.entries) { _, a -> a.copy(vibrate = on) }
    }

    /** The volume of [target] (every prayer when null), and a few seconds of what it plays at that volume. */
    fun setVolume(target: Prayer?, percent: Int) {
        if (target == null) update { s -> offerUndo(EverySetting.VOLUME, s); s.withEach { _, a -> a.copy(volumePercent = percent) } }
        else setPrayer(target) { it.copy(volumePercent = percent) }
        sample(target, percent)
    }

    /** [before]: the settings just before a change of [what] for every prayer; offered back when the prayers differed. */
    private fun offerUndo(what: EverySetting, before: AlertSettings) {
        _undo.value = if (before.differIn(what, library, _custom.value)) EveryUndo(what, before) else null
    }

    /** Gives every prayer back what the last change for every prayer overwrote (its Undo). */
    internal fun undoEveryPrayer(u: EveryUndo) {
        if (_undo.value === u) _undo.value = null
        stopPreview()
        update { it.undo(u) }
    }

    /** The offer [u] has been shown and has gone by (a newer one is left). */
    internal fun consumeUndo(u: EveryUndo) { if (_undo.value === u) _undo.value = null }

    /**
     * A few seconds of what [target] plays (for every prayer: what they share, or else Dhuhr's) at [percent], so that a
     * volume is heard as it is set: the Adhan's opening, an alert sound, the user's recording. Always from its start.
     */
    fun sample(target: Prayer?, percent: Int) {
        val s = settings.value?.alerts ?: return
        val p = target ?: Prayer.DHUHR
        val plays = (if (target == null) sharedPlays(s, library, _custom.value) else null) ?: playsOf(p, s.alert(p), library, _custom.value)
        val source: Pair<String, SoundSource>? = when (plays) {
            is Plays.Adhan -> {
                val id = (if (p == Prayer.FAJR) fajrSound(plays.voice, library, _custom.value) else plays.voice)
                    .let { if (it == SoundIds.RANDOM) library.byId(SoundIds.DEFAULT_ADHAN)?.id else it }
                when {
                    id == null -> null
                    SoundIds.isCustom(id) -> container.customSounds.get(id)?.let { container.customSounds.file(it) }?.let { id to SoundSource.LocalFile(it) }
                    else -> library.byId(id)?.let { e -> (e.shortFile ?: e.file)?.let { id to SoundSource.Asset(it) } }
                }
            }
            is Plays.Effect -> (if (plays.id == SoundIds.RANDOM_SOUND) library.sounds.firstOrNull() else library.byId(plays.id))
                ?.let { e -> library.effectFile(e, plays.short)?.let { e.id to SoundSource.Asset(it.first) } }
            is Plays.Own -> container.customSounds.get(plays.id)?.let { container.customSounds.file(it) }?.let { plays.id to SoundSource.LocalFile(it) }
            Plays.Notification, Plays.Silent, Plays.PhoneAlarm, Plays.Ringtone -> null
        }
        source ?: return
        stopPreview()
        play(PreviewKey(SAMPLE, false), source.second, percent, maxSeconds = 6)
    }

    /**
     * 0.27: a few seconds of what [alarm] rings with at [percent], as its volume is set (its own sound; a sound chosen
     * at random, one of its kind). A notification-only alarm has no volume of Minhad's.
     */
    fun sampleAlarm(alarm: PrayerAlarm, percent: Int) {
        val plays = alarm.plays(library, _custom.value).let { p ->
            when {
                p is Plays.Adhan && p.voice == SoundIds.RANDOM -> Plays.Adhan(SoundIds.DEFAULT_ADHAN, p.opening)
                p is Plays.Effect && p.id == SoundIds.RANDOM_SOUND -> library.sounds.firstOrNull()?.let { Plays.Effect(it.id, p.short) } ?: p
                else -> p
            }
        }
        val (_, source) = hear(plays, fajrApplies = true) ?: return
        stopPreview()
        play(PreviewKey(SAMPLE, false), source, percent, maxSeconds = 6)
    }

    fun openNoorOnWatch(nodeId: String) = viewModelScope.launch { container.watchSetup.openNoorOnWatch(nodeId) }

    fun consumeMessage() { _message.value = null }

    /** [n] in the digits the user chose and the app's language (for messages built here). */
    private fun digits(n: Int): String {
        val s = settings.value ?: return n.toString()
        val ar = androidx.appcompat.app.AppCompatDelegate.getApplicationLocales()[0]?.language == "ar" ||
            (androidx.appcompat.app.AppCompatDelegate.getApplicationLocales().isEmpty && java.util.Locale.getDefault().language == "ar")
        return com.noor.app.util.Formatter(ar, s.numerals, s.timeFormat).number(n)
    }

    override fun onCleared() { player.stop(notify = false) }

    internal companion object {
        /** 0.27: every test rings this many seconds after it is asked for (the owner: "should be reduced to 5 seconds"). */
        const val TEST_SECONDS = 5
        private const val PLAYER_TICK_MS = 200L
        /** What the last page asked of the system and read from disk: a new page starts from it, not from nothing. */
        @Volatile internal var lastReadiness: Readiness? = null
        @Volatile private var lastCustom: List<CustomSound>? = null

        /** What Android lets this phone's alerts do now (25 December 2026: asked by the home screen's bells too). Off the main thread. */
        internal fun readinessOf(ctx: Application): Readiness {
            val granted = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(ctx, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
            val nm = ctx.getSystemService(NotificationManager::class.java)
            return Readiness(
                notificationsAllowed = granted && NotificationManagerCompat.from(ctx).areNotificationsEnabled(),
                canRequestNotifications = Build.VERSION.SDK_INT >= 33 && !granted,
                adhanChannelBlocked = nm?.getNotificationChannel(AlertNotifications.CHANNEL_ADHAN)?.importance == NotificationManager.IMPORTANCE_NONE,
                exactAlarms = AlertScheduler.canScheduleExact(ctx),
                alarmVolume = AlertPlayer.alarmVolume(ctx),
                ownVolume = AlertPlayer.ownVolume(ctx),
                batteryRestricted = ctx.getSystemService(PowerManager::class.java)?.isIgnoringBatteryOptimizations(ctx.packageName) == false,
                fullScreenAllowed = Build.VERSION.SDK_INT < 34 || nm?.canUseFullScreenIntent() != false,
            )
        }
    }
}

/** Preview keys of the phone's own sounds. */
internal const val SYS_ALARM = "sys.alarm"
internal const val SYS_RINGTONE = "sys.ringtone"
/** 0.26: the phone's notification sound ("Notification only"). */
internal const val SYS_NOTIFICATION = "sys.notification"
/** 0.26: the few seconds heard while a volume is set. */
internal const val SAMPLE = "sample"

/** The kinds of alert a voice applies to: the Adhan, its opening, the user's own sound. */
internal val VOICE_MODES = setOf(AlertMode.ADHAN, AlertMode.ADHAN_SHORT, AlertMode.CUSTOM)

/** The library recordings behind the voices named as on the owner's clock (Makkah, Madinah). */
/** 0.18: the owner's five voices, as the library names them (a voice the library lacks is the user's own recording). */
internal val VOICE_LIBRARY_IDS = listOf("adhan.makkah", "adhan.madinah", "adhan.alquds", "adhan.egypt", "adhan.dubai")
