package com.noor.app.ui.watch

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.app.NoorApplication
import com.noor.app.data.WatchSetupState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus

/** An action the user started on the phone that finishes on the watch. */
data class Pending(val startedAtMs: Long, val reached: Boolean)

class WatchViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as NoorApplication).container
    val setup = container.watchSetup

    /** Watches already nudged; each gets at most one automatic re-send per visit. */
    private val nudged = mutableSetOf<String>()

    val state: StateFlow<WatchSetupState?> = setup.states()
        .onEach { st ->
            // A watch that has Noor but has not confirmed receiving settings (new install, or installed while the
            // phone app was closed) gets them re-sent now; a re-sent item always reaches its listener.
            val waiting = st.withNoor.filter { st.reports[it]?.configReceivedAtMs == null && it !in nudged }
            if (waiting.isNotEmpty()) { nudged += waiting; syncNow() }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val settings = container.settings.settings
    val lastSent = container.wear.lastSent

    private val _installs = MutableStateFlow<Map<String, Pending>>(emptyMap())
    val installs: StateFlow<Map<String, Pending>> = _installs.asStateFlow()
    private val _faces = MutableStateFlow<Map<String, Pending>>(emptyMap())
    val faces: StateFlow<Map<String, Pending>> = _faces.asStateFlow()
    private val _syncing = MutableStateFlow(false)
    val syncing: StateFlow<Boolean> = _syncing.asStateFlow()
    /**
     * When the last "Sync now" failed (null: it did not). (0.35 bug hunt C11: a Boolean that outranked "received" and
     * stayed until the next manual sync, for every watch, even after a watch confirmed the settings; now a watch whose
     * receipt is later than the failure says it received them.)
     */
    private val _syncFailedAt = MutableStateFlow<Long?>(null)
    val syncFailedAt: StateFlow<Long?> = _syncFailedAt.asStateFlow()

    /**
     * (0.33 bug hunt) One of each request to a watch at a time: two quick taps on "Install", "Use Minhad's face", "Open"
     * or "Sync now" sent the watch two requests (two store pages opened on the watch, two faces sent).
     */
    private val inFlight: MutableSet<String> = java.util.Collections.synchronizedSet(mutableSetOf())
    private fun once(key: String, block: suspend () -> Unit) =
        if (!inFlight.add(key)) null else viewModelScope.launch { try { block() } finally { inFlight.remove(key) } }

    fun installOnWatch(nodeId: String) = once("install $nodeId") {
        val reached = setup.openPlayStoreOnWatch(nodeId)
        _installs.update { it + (nodeId to Pending(System.currentTimeMillis(), reached)) }
    }

    fun useNoorFace(nodeId: String) = once("face $nodeId") {
        val reached = setup.openFaceSetupOnWatch(nodeId)
        _faces.update { it + (nodeId to Pending(System.currentTimeMillis(), reached)) }
    }

    fun openOnWatch(nodeId: String) = once("open $nodeId") { setup.openNoorOnWatch(nodeId) }

    /** The face being chosen in the editor (0.9.8). */
    private val _faceChoice = MutableStateFlow(setup.faceChoice)
    val faceChoice: StateFlow<com.noor.prayer.WatchFaces.Choice> = _faceChoice.asStateFlow()

    fun selectFace(choice: com.noor.prayer.WatchFaces.Choice) { _faceChoice.value = choice; setup.faceChoice = choice }

    /**
     * Puts the chosen face on the watch. If Noor's face is not yet the active one and the watch app may still make
     * it so (Wear OS allows that once, with a confirmation on the watch), its face screen is opened on the watch too.
     */
    fun sendFace(nodeId: String, report: com.noor.prayer.WatchReport?) = once("send $nodeId") {
        val sent = setup.sendFace(_faceChoice.value)
        if (sent && report != null && !report.faceActive && report.faceNeedsPick != true) setup.openFaceSetupOnWatch(nodeId)
        // (0.35 bug hunt C11) "Sending…" only when the face was sent: until 0.34, a send that failed while the watch's face
        // page did open still read as sending for five minutes. A face not sent reads as not reached.
        _faces.update { it + (nodeId to Pending(System.currentTimeMillis(), sent)) }
    }

    // (0.31's setAlertDevice went in 0.32: the row opens the Adhan tab's "Devices and silent mode" page, which sets it.)
    fun syncNow() = once("sync") {
        _syncing.value = true
        val ok = container.wear.syncNow()
        _syncFailedAt.value = if (ok) null else System.currentTimeMillis()
        _syncing.value = false
    }

    /** The configuration worked out for [settings] (null: no place, or not worked out yet). */
    data class Worked(val settings: com.noor.app.data.AppSettings, val config: com.noor.prayer.WatchConfig?)

    private val ground = com.noor.app.ui.today.Ground.flow(settings, viewModelScope)
    /** As the settings change, whether the page is looked at or not: the app has the result ready for its alerts. */
    private val bySettings = ground.filterNotNull().map { Worked(it.settings, com.noor.app.data.DailyConfig.get(it.settings, container.timetables)) }
        .stateIn(viewModelScope + Dispatchers.Default, SharingStarted.Eagerly, null)

    /**
     * The configuration the page's preview and its Studio card are drawn from: WearSync.configFor(s, 0L), worked out
     * off the main thread once for each settings value and day at the place, not every second (it calculates eight
     * weeks of times). (0.21: with the official timetables, as the watch is sent it; until 0.20 this page asked
     * without them, so where the authority publishes its times, Dubai's IACAD among them, the preview showed the
     * calculated minutes, which can differ by one from what the watch shows.)
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    val config: StateFlow<Worked?> = com.noor.app.ui.today.NowState(viewModelScope,
        ground.filterNotNull().flatMapLatest { g -> com.noor.app.data.DailyConfig.flow(flowOf(g.settings), container.timetables).map { Worked(g.settings, it) } }) { w ->
        // (26 December 2026) Back on the page: never the place, the method or the time zone it was left with.
        val g = ground.value; val new = bySettings.value
        val mine = if (new != null && g != null && w.settings != g.settings && new.settings == g.settings) new else w
        if (g != null && mine.config != null && (mine.settings != g.settings || mine.config.zoneId != g.place?.zone?.id)) Worked(g.settings, null) else mine
    }

    /** Whether the phone has a configuration to send: configFor is null exactly when the settings give no place. */
    fun configAvailable(s: com.noor.app.data.AppSettings?) = s?.let { com.noor.app.data.PrayerProvider.place(it) } != null

    companion object {
        /** After this long without the watch reporting back, a pending action is shown as not finished. */
        const val PENDING_TIMEOUT_MS = 5 * 60_000L

        fun wearOsName(sdk: Int): String = when (sdk) {
            30 -> "3"; 33 -> "4"; 34 -> "5"; 35 -> "5.1"; 36 -> "6"
            else -> if (sdk > 36) "6+" else "API $sdk"
        }
    }
}
