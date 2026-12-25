package com.noor.app.ui.watch.studio

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.app.NoorApplication
import com.noor.app.data.WatchSetupState
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchReport
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Slot
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** Everything the editor shows; plain data, so every state can be rendered in tests. */
data class StudioState(
    val design: FaceDesign,
    val selected: Slot? = null,
    val undo: List<FaceDesign> = emptyList(),
    val redo: List<FaceDesign> = emptyList(),
    val saved: List<FaceDesign> = emptyList(),
    val ambient: Boolean = false,
    val sending: Boolean = false,
    val sendFailed: Boolean = false,
    /** When this phone last sent a design, and which. */
    val sentAt: Long? = null,
    val sentDesign: FaceDesign? = null,
    /** 0.32: the hint under the preview ("Tap a place …"), shown until the first place is opened or anything changed. */
    val hint: Boolean = true,
    /**
     * 0.33: designs left for another while they had changes that were not saved, by id: each keeps them, and the
     * gallery shows it so, until it is reset. (Until 0.32 choosing another design threw them away, but for Undo.)
     */
    val kept: Map<String, FaceDesign> = emptyMap(),
    /** 0.35: changes go to the watch by themselves ([liveOn]): a watch in reach shows the Studio face. */
    val live: Boolean = false,
    /** 0.35: a live change is waiting to go, or going. */
    val liveSending: Boolean = false,
)

/** Where the design stands with the watch, from the watch's own report. */
enum class StudioStatus {
    NONE, SENT, SHOWING, PICK, UNSUPPORTED, UPDATE, FAILED,
    /** 0.32: the design needs format level 2 (heart rate, steps, the extra-large time) and a watch's Minhad reads less. */
    UPDATE_LEVEL,
    /** 0.32: the watch shows the design but its face may not yet receive Samsung Health's heart rate and steps. */
    ALLOW_HEALTH,
}

fun studioStatus(s: StudioState, watches: WatchSetupState?): StudioStatus {
    if (s.sendFailed) return StudioStatus.FAILED
    val reports: Collection<WatchReport> = watches?.reports?.values.orEmpty()
    // (Unsupported only when no watch can show it: one older or Wear OS 6-native watch does not speak for the rest.)
    if (reports.isNotEmpty() && reports.all { it.studioSupported == false }) return StudioStatus.UNSUPPORTED
    // (0.32) Heart rate, steps and the extra-large time need a watch app that reads the format's level 2: an older one
    // draws the rest (the time at the medium size).
    if (s.design.level > 1 && reports.any { it.studioSupported == true && (it.studioLevel ?: 1) < s.design.level }) return StudioStatus.UPDATE_LEVEL
    val at = s.sentAt ?: return if (reports.any { it.studioActive == true }) health(s, reports, StudioStatus.SHOWING) else StudioStatus.NONE
    val got = reports.filter { it.studioStamp == at }
    return health(s, reports, when {
        got.any { it.studioActive == true } -> StudioStatus.SHOWING
        got.isNotEmpty() -> StudioStatus.PICK
        reports.isNotEmpty() && reports.all { it.studioSupported == null } -> StudioStatus.UPDATE
        watches?.connected.isNullOrEmpty() -> StudioStatus.NONE
        else -> StudioStatus.SENT
    })
}

/** Showing heart rate or steps on a watch that has not been allowed to read them: the line says where to allow it. */
private fun health(s: StudioState, reports: Collection<WatchReport>, status: StudioStatus): StudioStatus =
    if (status == StudioStatus.SHOWING && s.design.usesHealth && reports.any { it.studioActive == true && it.healthAllowed == false }) StudioStatus.ALLOW_HEALTH else status

class StudioViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as NoorApplication).container
    private val repo = StudioRepository(app)

    // (0.33: the design last sent is remembered with its stamp, so a design changed since, in an earlier visit, is not
    // said to be "on your watch" when the editor opens again.)
    private val _state = MutableStateFlow(StudioState(repo.draft, saved = repo.saved(), sentAt = repo.lastSentAt, sentDesign = repo.lastSentDesign,
        hint = !repo.hinted, kept = repo.kept()))
    val state: StateFlow<StudioState> = _state.asStateFlow()

    /** The configuration the phone sends the watch: the face's prayer data comes from exactly this. */
    val config: StateFlow<WatchConfig?> = container.settings.settings
        // (Eight weeks of times: off the main thread. 0.33: the app's one result for these settings, as the alerts and
        // the watch get it, rather than worked out once more: [com.noor.app.data.DailyConfig] is exactly configFor(s, 0L).)
        .map { com.noor.app.data.DailyConfig.get(it, container.timetables) }
        .flowOn(Dispatchers.Default)
        // (26 December 2026) Followed all along (the app has the result ready for its alerts): a place changed while the
        // page was out of sight left the old place's times on the watch for the first frames on coming back.
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val watches: StateFlow<WatchSetupState?> = container.watchSetup.states()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * (0.35, the owner: "it would update on my watch in real time") While the editor is open and a watch in reach shows
     * the Studio face, each change goes to it by itself, a moment after the last touch ([LiveSender]); quietly: a live
     * send that does not arrive says nothing alarming (the next change, or "Show on my watch", sends again).
     */
    private val live = LiveSender(viewModelScope, send = { repo.send(it) }, sent = { d, at ->
        if (at != null) _state.update { it.copy(sentAt = at, sentDesign = d) }
    })

    init {
        viewModelScope.launch {
            kotlinx.coroutines.flow.combine(watches, _state.map { it.design }.distinctUntilChanged()) { w, d -> liveOn(w, d) }
                .distinctUntilChanged().collect { on -> _state.update { it.copy(live = on) } }
        }
        viewModelScope.launch { live.busy.collect { b -> _state.update { it.copy(liveSending = b) } } }
    }

    /** After a change of the design in hand: to the watch, when live. */
    private fun changed(before: FaceDesign) {
        val s = _state.value
        if (s.live && s.design != before) live.offer(s.design)
    }

    override fun onCleared() { live.stop() }

    /** Every change goes through here: one undo step, and the draft is kept for next time. */
    fun edit(change: (FaceDesign) -> FaceDesign) {
        val before = _state.value.design
        _state.update { s ->
            val next = change(s.design)
            if (next == s.design) s else {
                repo.draft = next
                if (s.hint) repo.hinted = true
                s.copy(design = next, undo = (s.undo + s.design).takeLast(MAX_UNDO), redo = emptyList(), sendFailed = false, hint = false)
            }
        }
        changed(before)
    }

    fun undo() {
        val before = _state.value.design
        _state.update { s ->
            val prev = s.undo.lastOrNull() ?: return@update s
            repo.draft = prev
            s.copy(design = prev, undo = s.undo.dropLast(1), redo = s.redo + s.design, kept = leave(s, prev.id))
        }
        changed(before)
    }

    fun redo() {
        val before = _state.value.design
        _state.update { s ->
            val next = s.redo.lastOrNull() ?: return@update s
            repo.draft = next
            s.copy(design = next, redo = s.redo.dropLast(1), undo = s.undo + s.design, kept = leave(s, next.id))
        }
        changed(before)
    }

    /**
     * (0.33) The design in hand is being left for [nextId]: if it is another design, this one's changes since its
     * preset or its saved form are kept with it (and forgotten when it has none). Returns what is kept now.
     */
    private fun leave(s: StudioState, nextId: String): Map<String, FaceDesign> {
        val d = s.design
        if (d.id == nextId) return s.kept
        val origin = FaceTemplates.byId(d.id) ?: s.saved.firstOrNull { it.id == d.id }
        if (origin != null && origin != d) repo.keep(d) else repo.forget(d.id)
        return repo.kept()
    }

    fun select(slot: Slot?) = _state.update {
        if (slot != null && it.hint) repo.hinted = true
        it.copy(selected = if (it.selected == slot) null else slot, hint = it.hint && slot == null)
    }
    fun ambient(on: Boolean) = _state.update { it.copy(ambient = on) }

    /** Starts from a template or a saved design (an undo step, so it is never a loss). */
    fun use(d: FaceDesign) {
        _state.update { it.copy(kept = leave(it, d.id)) }
        edit { d }; _state.update { it.copy(selected = null) }
    }

    fun save(name: String) {
        val out = repo.save(_state.value.design, name)
        repo.draft = out
        _state.update { it.copy(design = out, saved = repo.saved()) }
    }

    fun delete(id: String) {
        repo.delete(id); repo.forget(id)
        _state.update { it.copy(saved = repo.saved(), kept = repo.kept()) }
    }

    /** (0.33) A deleted design put back ("Undo" on the word that says it was deleted). */
    fun restore(d: FaceDesign) {
        if (!d.id.startsWith("my_")) return
        repo.save(d, d.name)
        _state.update { it.copy(saved = repo.saved()) }
    }

    /** (0.33) A saved design's new name, wherever the design is: saved, kept with changes, in hand, or a step of Undo. */
    fun rename(id: String, name: String) {
        val to = name.trim().take(40)
        if (to.isEmpty() || !repo.rename(id, to)) return
        fun FaceDesign.named() = if (this.id == id) copy(name = to) else this
        _state.update { s ->
            val d = s.design.named()
            if (d != s.design) repo.draft = d
            s.copy(design = d, saved = repo.saved(), kept = repo.kept(), undo = s.undo.map { it.named() }, redo = s.redo.map { it.named() }, sentDesign = s.sentDesign?.named())
        }
    }

    /**
     * "Set on my watch": sends the design; if a watch in reach has the studio face but is not showing it, opens the
     * watch app's face page there, whose one button asks the system to show it (the user confirms on the watch).
     */
    fun send() {
        // (0.33 bug hunt) Once at a time: a second tap in the same frame, before the button showed "Sending…", sent the
        // design twice and opened the watch's face page twice.
        if (_state.value.sending) return
        _state.update { it.copy(sending = true, sendFailed = false) }
        sendNow()
    }

    private fun sendNow() = viewModelScope.launch {
        val d = _state.value.design
        _state.update { it.copy(sending = true, sendFailed = false) }
        val at = repo.send(d)
        _state.update { it.copy(sending = false, sendFailed = at == null, sentAt = at ?: it.sentAt, sentDesign = if (at != null) d else it.sentDesign) }
        val w = watches.value ?: return@launch
        for (node in w.connected) {
            val r = w.reports[node.id] ?: continue
            if (r.studioSupported == true && r.studioActive != true) container.watchSetup.openStudioOnWatch(node.id)
        }
    }

    private companion object { const val MAX_UNDO = 60 }
}
