package com.noor.wear.ui

import android.app.Application
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.preferencesDataStore
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.prayer.dhikr.TasbihState
import com.noor.prayer.geo.GazPlace
import com.noor.wear.NoorWearApp
import com.noor.wear.data.PhoneLink
import com.noor.wear.data.WatchLocation
import com.noor.wear.data.WatchState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val android.content.Context.wearPrefs by preferencesDataStore("noor_watch_ui")

/** State and actions behind the watch app's screens. Survives screen changes; work runs in [viewModelScope]. */
class WearViewModel(app: Application) : AndroidViewModel(app) {
    private val noor = app as NoorWearApp
    private val keyVibrate = booleanPreferencesKey("tasbih_vibrate")

    val state: StateFlow<WatchState?> = noor.config.state.stateIn(viewModelScope, SharingStarted.Eagerly, null)
    /**
     * The counter as it stands. 0.35 (bug hunt): held here and changed at once by [saveTasbih], then written; the stored
     * value is taken up only while no write of this screen's is on its way. Until 0.34 the screen kept its own copy, taken
     * when it was first drawn: a preset chosen or a reset (on the options page) was written to storage while the counter
     * went on showing, and counting from, the old one, and its next count wrote the old preset back over the choice.
     */
    private val _tasbih = MutableStateFlow<TasbihState?>(null)
    val tasbih: StateFlow<TasbihState?> = _tasbih.asStateFlow()
    /** Writes on their way (the main thread only). */
    private var writing = 0
    val tasbihVibrate: StateFlow<Boolean> = app.wearPrefs.data.map { it[keyVibrate] ?: true }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

    private val _phone = MutableStateFlow<PhoneLink.Phone?>(null)
    val phone: StateFlow<PhoneLink.Phone?> = _phone.asStateFlow()
    private val _sync = MutableStateFlow(Progress.IDLE)
    val sync: StateFlow<Progress> = _sync.asStateFlow()
    private val _locate = MutableStateFlow<LocateStatus>(LocateStatus.Idle)
    val locate: StateFlow<LocateStatus> = _locate.asStateFlow()
    private val _results = MutableStateFlow<List<GazPlace>?>(null)
    val results: StateFlow<List<GazPlace>?> = _results.asStateFlow()
    private val _searching = MutableStateFlow(false)
    val searching: StateFlow<Boolean> = _searching.asStateFlow()

    val versionName: String = runCatching { app.packageManager.getPackageInfo(app.packageName, 0).versionName }.getOrNull() ?: ""

    init {
        viewModelScope.launch { noor.tasbih.state.collect { if (writing == 0) _tasbih.value = it } }
        viewModelScope.launch { _phone.value = noor.phone.phone() }
        viewModelScope.launch { noor.config.refreshLocal() }
    }

    fun refreshPhone() { viewModelScope.launch { _phone.value = noor.phone.phone() } }

    fun requestSync() {
        if (_sync.value == Progress.WORKING) return
        viewModelScope.launch {
            _sync.value = Progress.WORKING
            val before = noor.config.receivedAt.first()
            val sent = noor.phone.requestSync()
            _sync.value = answer(sent) { delay(500); noor.config.pullFromDataLayer(); noor.config.receivedAt.first() != before }
            delay(4000)
            if (_sync.value != Progress.WORKING) _sync.value = Progress.IDLE
        }
    }

    /** Finds the watch's position and, when found, makes it the place the watch calculates for. */
    fun locate(onFound: () -> Unit) {
        if (_locate.value == LocateStatus.Working) return
        viewModelScope.launch {
            _locate.value = LocateStatus.Working
            when (val r = noor.location.locate()) {
                is WatchLocation.Result.Found -> { pick(r.place); _locate.value = LocateStatus.Idle; onFound() }
                WatchLocation.Result.NoPermission -> _locate.value = LocateStatus.NoPermission
                WatchLocation.Result.Unavailable -> _locate.value = LocateStatus.Unavailable
            }
        }
    }

    private val _follow = MutableStateFlow<LocateStatus>(LocateStatus.Idle)
    /** How the watch's own look for its place stands ([followPlace]). */
    val follow: StateFlow<LocateStatus> = _follow.asStateFlow()
    private var following: Job? = null

    /**
     * (25 December 2026) The app is opened: a place the watch found itself is looked for again when its clock has moved to
     * another zone or a day has gone by. Until then only "Use my location" did: flown from Dubai to London, the watch took
     * London's clock and went on calculating for Dubai. Only a position of now counts; without one all stays as it is.
     */
    fun followPlace() {
        if (following?.isActive == true || _locate.value == LocateStatus.Working) return
        following = viewModelScope.launch {
            val old = noor.config.placeDue() ?: return@launch
            _follow.value = LocateStatus.Working
            _follow.value = when (val r = withContext(Dispatchers.Default) { noor.location.locate(WatchLocation.FRESH_MS) }) {
                is WatchLocation.Result.Found -> { noor.config.placeFound(old, r.place); LocateStatus.Idle }
                WatchLocation.Result.NoPermission -> LocateStatus.NoPermission
                WatchLocation.Result.Unavailable -> LocateStatus.Unavailable
            }
        }
    }

    fun locationDenied() { _locate.value = LocateStatus.NoPermission }

    fun hasLocationPermission(): Boolean = noor.location.hasPermission()

    // (0.36) Read and saved in one step (ConfigRepository.updateSetup): two quick taps both count.
    fun pick(place: SetupPlace) {
        viewModelScope.launch { noor.config.updateSetup { it.copy(place = place) } }
    }

    fun updateSetup(transform: (LocalSetup) -> LocalSetup) {
        viewModelScope.launch { noor.config.updateSetup(transform = transform) }
    }

    fun useWatchSettings(watch: Boolean) { viewModelScope.launch { noor.config.useWatchSettings(watch) } }

    fun search(query: String) {
        val q = query.trim()
        if (q.length < 2) { _results.value = emptyList(); return }
        viewModelScope.launch {
            _searching.value = true
            _results.value = runCatching { noor.gazetteer.get().search(q, limit = 12) }.getOrDefault(emptyList())
            _searching.value = false
        }
    }

    private var lastSave: Job? = null
    /** Counting is instant on screen; each count is then written in order (DataStore queues the writes). */
    fun saveTasbih(s: TasbihState) {
        _tasbih.value = s
        writing++
        lastSave = viewModelScope.launch { try { noor.tasbih.save(s) } finally { writing-- } }
    }

    /** Leaving the counter: the complication and tile show the new day total. */
    fun tasbihLeft() { viewModelScope.launch { lastSave?.join(); noor.tasbih.refreshSurfaces() } }

    fun setTasbihVibrate(on: Boolean) { viewModelScope.launch { getApplication<Application>().wearPrefs.edit { it[keyVibrate] = on } } }

    fun openPhoneDownload() { viewModelScope.launch { noor.phone.openDownloadOnPhone() } }

    companion object {
        /**
         * "Sync with phone" once the request has gone ([sent]): looks [tries] times whether the phone's answer has come
         * ([look]). 0.37 (bug hunt): done only when it has. Until 0.36 the watch said "Up to date" whenever the request
         * could be sent, though nothing came back (Minhad not set up on the phone, or too slow to start): now it says to
         * open Minhad on the phone.
         */
        internal suspend fun answer(sent: Boolean, tries: Int = 16, look: suspend () -> Boolean): Progress {
            var arrived = false
            if (sent) repeat(tries) { if (!arrived) arrived = look() }
            return if (arrived) Progress.DONE else Progress.FAILED
        }
    }
}
