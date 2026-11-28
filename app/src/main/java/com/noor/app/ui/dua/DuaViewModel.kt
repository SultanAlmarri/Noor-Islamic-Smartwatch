package com.noor.app.ui.dua

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.today.DayCache
import com.noor.prayer.PrayerDay
import com.noor.prayer.dua.DuaTime
import com.noor.prayer.dua.DuaTimes
import com.noor.prayer.dua.DuaWindow
import com.noor.prayer.dua.NightMarks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * (0.27) What the page of the times of du'a shows at [now] (to the minute; the countdown reads the clock itself): what
 * is under way, tonight's night, and when each time comes next. [zone] is null where no place is set.
 */
data class DuaUi(
    val settings: AppSettings,
    val zone: ZoneId?,
    val now: Instant,
    val active: List<DuaWindow> = emptyList(),
    val night: NightMarks? = null,
    val next: Map<DuaTime, DuaWindow> = emptyMap(),
) {
    val today: LocalDate? get() = zone?.let { now.atZone(it).toLocalDate() }

    companion object {
        /** Everything the page needs, from the days' prayer times ([compute]: the home screen's own days). */
        fun of(settings: AppSettings, zone: ZoneId, now: Instant, compute: (LocalDate) -> PrayerDay): DuaUi {
            val adj = settings.hijriAdjust
            return DuaUi(
                settings, zone, now,
                active = DuaTimes.active(now, zone, adj, compute),
                night = DuaTimes.tonight(now, zone, compute),
                next = DuaTime.entries.mapNotNull { k -> DuaTimes.next(k, now, zone, adj, compute)?.let { k to it } }.toMap(),
            )
        }
    }
}

class DuaViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as NoorApplication).container
    private val days = DayCache(container.timetables)

    /** Each minute on the minute. */
    private val minutes = flow {
        while (true) {
            emit(Instant.now().truncatedTo(ChronoUnit.MINUTES))
            delay(60_000L - System.currentTimeMillis() % 60_000L + 40L)
        }
    }

    val ui: StateFlow<DuaUi?> = combine(container.settings.settings, minutes) { s, now ->
        val place = PrayerProvider.place(s) ?: return@combine DuaUi(s, null, now)
        val profile = PrayerProvider.profile(s, place)
        runCatching { DuaUi.of(s, place.zone, now) { d -> days.get(s, place, profile, d) } }.getOrElse { DuaUi(s, place.zone, now) }
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}
