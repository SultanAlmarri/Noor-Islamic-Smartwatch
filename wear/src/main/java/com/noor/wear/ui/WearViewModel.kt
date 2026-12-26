package com.noor.wear.ui

import android.app.Application
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.prayer.dhikr.TasbihState
import com.noor.prayer.geo.CountryNames
import com.noor.prayer.geo.GazPlace
import com.noor.wear.NoorWearApp
import com.noor.wear.WearText
import com.noor.wear.R
import com.noor.wear.data.PhoneItems
import com.noor.wear.data.PhoneLink
import com.noor.wear.data.WatchLocation
import com.noor.wear.data.WatchState
import com.noor.wear.data.readAgain
import com.noor.wear.localizedFor
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.NonCancellable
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
import java.io.IOException

private val android.content.Context.wearPrefs by com.noor.shared.settingsStore("noor_watch_ui")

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
    /** The count as it is stored. */
    private var stored: TasbihState? = null
    private var saves = 0
    private val _tasbihUnsaved = MutableStateFlow(false)
    /** The count on the screen could not be saved: a bead touched is a bead counted all the same ([saveTasbih]). */
    val tasbihUnsaved: StateFlow<Boolean> = _tasbihUnsaved.asStateFlow()
    val tasbihVibrate: StateFlow<Boolean> = app.wearPrefs.data.readAgain().map { it[keyVibrate] ?: true }.stateIn(viewModelScope, SharingStarted.Eagerly, true)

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
        viewModelScope.launch { noor.tasbih.state.collect {
            // (Not over a count that could not be saved.)
            val same = _tasbih.value == stored
            stored = it
            if (writing == 0 && same) _tasbih.value = it
        } }
        viewModelScope.launch { _phone.value = noor.phone.phone() }
        viewModelScope.launch { noor.config.refreshLocal(); runCatching { com.noor.wear.data.namesOfToday(noor, noor.config) { noor.gazetteer.get() } } }
    }

    fun refreshPhone() { viewModelScope.launch { _phone.value = noor.phone.phone() } }

    fun requestSync() {
        if (_sync.value == Progress.WORKING) return
        viewModelScope.launch {
            _sync.value = Progress.WORKING
            _sync.value = try {
                val before = noor.config.receivedAt.first()
                val sent = noor.phone.requestSync()
                viewModelScope.launch { PhoneItems.pull(noor) }
                var refused = false
                val answer = answer(sent) { delay(500); refused = !noor.config.pullFromDataLayer(); refused || noor.config.receivedAt.first() != before }
                // (The phone was reached: "Can't reach phone" would be the wrong word.)
                if (refused) { sayNotSaved(); Progress.IDLE } else answer
            } catch (e: IOException) { Progress.FAILED }   // (the watch's settings could not be read)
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
     *
     * One that is found and cannot be saved (the watch's storage is full) is kept and written again, after 2, 4, 8 and then
     * every 16 seconds; until it is taken the old place's times and alarms stand, and the first screen says that the new one
     * is not saved. After ten minutes the watch may be elsewhere: it is looked for anew when the app is next in front.
     */
    fun followPlace() {
        if (following?.isActive == true || _locate.value == LocateStatus.Working) return
        following = viewModelScope.launch {
            val old = noor.config.placeDue() ?: return@launch
            _follow.value = LocateStatus.Working
            _follow.value = when (val r = withContext(Dispatchers.Default) { noor.location.locate(WatchLocation.FRESH_MS) }) {
                is WatchLocation.Result.Found -> if (keepPlace(old, r.place)) LocateStatus.Idle else LocateStatus.NotSaved
                WatchLocation.Result.NoPermission -> LocateStatus.NoPermission
                WatchLocation.Result.Unavailable -> LocateStatus.Unavailable
            }
        }
    }

    private suspend fun keepPlace(old: SetupPlace, found: SetupPlace): Boolean {
        val began = SystemClock.elapsedRealtime()
        var wait = 2_000L
        while (true) {
            try { noor.config.placeFound(old, found); return true } catch (e: IOException) { Log.w("NoorStore", "the place found was not saved", e) }
            _follow.value = LocateStatus.NotSaved
            if (SystemClock.elapsedRealtime() - began > WatchLocation.FRESH_MS) return false
            delay(wait); wait = (wait * 2).coerceAtMost(16_000L)
        }
    }

    fun locationDenied() { _locate.value = LocateStatus.NoPermission }

    fun hasLocationPermission(): Boolean = noor.location.hasPermission()

    /**
     * A choice made on the watch. (25 December 2026) When it cannot be saved (the watch's storage is full), what was there
     * stays, on the screen as in the alarms, and a line says so. Until 0.37 the exception ended the app, and an Adhan
     * sounding with it.
     */
    private fun change(save: suspend () -> Unit) {
        viewModelScope.launch { try { save() } catch (e: IOException) { Log.w("NoorStore", "not saved", e); sayNotSaved() } }
    }

    private var said: Toast? = null
    private fun sayNotSaved() {
        said?.cancel()
        val context = getApplication<Application>().localizedFor(state.value?.config)
        said = Toast.makeText(context, context.getString(R.string.not_saved), Toast.LENGTH_LONG).also { it.show() }
    }

    // (0.36) Read and saved in one step (ConfigRepository.updateSetup): two quick taps both count.
    fun pick(place: SetupPlace) = change { noor.config.updateSetup { it.copy(place = place) } }

    fun updateSetup(transform: (LocalSetup) -> LocalSetup) = change { noor.config.updateSetup(transform = transform) }

    fun useWatchSettings(watch: Boolean) = change { noor.config.useWatchSettings(watch) }

    private var searchJob: Job? = null
    /**
     * (25 December 2026) A new search gives up the one before it, which else wrote its places over the newer answer.
     * (26 December 2026) The list's 44,000 places are gone through off the main thread: until then the circle that says
     * "searching" stood still, and no touch was taken, until the answer was there.
     */
    fun search(query: String) {
        val q = query.trim()
        searchJob?.cancel()
        if (q.length < 2) { _results.value = emptyList(); _searching.value = false; return }
        val lang = WearText(state.value?.config).lang
        searchJob = viewModelScope.launch {
            _searching.value = true
            val found = try { withContext(Dispatchers.Default) { noor.gazetteer.get().let { list -> list.search(q, limit = 12) { CountryNames.forSearch(list.places.mapTo(HashSet()) { it.countryCode }, lang) } } } } catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e } catch (_: Throwable) { emptyList() }
            _results.value = found
            _searching.value = false
        }
    }

    private var lastSave: Job? = null
    /**
     * Counting is instant on screen; each count is then written in order (DataStore queues the writes).
     * (25 December 2026) One that cannot be saved is counted all the same, for whoever counts without looking, and the
     * counter says so ([tasbihUnsaved]): each write holds the whole count, so the next one that is taken saves all of it.
     */
    fun saveTasbih(s: TasbihState) = writeTasbih(s) {}

    /** Another phrase, or "Start again": a choice, so when it cannot be saved the phrase and the count from before stand. */
    fun chooseTasbih(s: TasbihState) {
        val was = _tasbih.value
        writeTasbih(s) { _tasbih.value = was; sayNotSaved() }
    }

    private fun writeTasbih(s: TasbihState, refused: () -> Unit) {
        _tasbih.value = s
        writing++
        val n = ++saves
        lastSave = viewModelScope.launch {
            try { noor.tasbih.save(s); stored = s } catch (e: IOException) {
                Log.w("NoorStore", "count not saved", e)
                if (n == saves) refused()
            } finally { writing-- }
            if (writing == 0) _tasbihUnsaved.value = _tasbih.value != stored
        }
    }

    /** Leaving the counter: the complication and tile show the new day total, once it is stored (also when the app closes with it). */
    fun tasbihLeft() { viewModelScope.launch { withContext(NonCancellable) { lastSave?.join(); noor.tasbih.refreshSurfaces() } } }

    fun setTasbihVibrate(on: Boolean) = change { getApplication<Application>().wearPrefs.edit { it[keyVibrate] = on } }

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
