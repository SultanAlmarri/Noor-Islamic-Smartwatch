package com.noor.app.ui.adhan

import com.noor.prayer.alerts.PrayerAlarm
import java.time.Instant
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.getAndUpdate

/** (26 December 2026) What was just done to the alarms, for their list to say once ([AlarmWordAtFoot]). */
internal sealed interface AlarmWord {
    /** An alarm was saved, and rings next [at]. */
    class Saved(val at: Instant) : AlarmWord
    /** [gone] were deleted, as they were; [before]: the numbers of all alarms then, in their order. */
    class Deleted(val gone: List<PrayerAlarm>, val before: List<Int>) : AlarmWord
}

/** One at a time, for the whole app: the editor and the list, each with a view model of its own, share it. */
internal object AlarmWords {
    /** How long it waits for a list to say it. */
    const val LIFE_MS = 30_000L
    private val word = MutableStateFlow<AlarmWord?>(null)
    val now: StateFlow<AlarmWord?> = word.asStateFlow()
    /** [w] in the place of the one before, which is returned (and is over). */
    fun say(w: AlarmWord): AlarmWord? = word.getAndUpdate { w }
    /** True, once, for the one who ends [w]. */
    fun take(w: AlarmWord): Boolean = word.compareAndSet(w, null)
}
