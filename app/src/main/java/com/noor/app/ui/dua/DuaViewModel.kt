package com.noor.app.ui.dua

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.Ground
import com.noor.app.ui.today.HomeClock
import com.noor.app.ui.today.NowState
import com.noor.prayer.PrayerDay
import com.noor.prayer.dua.DuaTime
import com.noor.prayer.dua.DuaTimes
import com.noor.prayer.dua.DuaWindow
import com.noor.prayer.dua.NightMarks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import java.time.Duration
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
    /**
     * (0.35) When nothing is under way: when the wait for the next time began (the end of the last time of its kind, as
     * this morning's Fajr for tonight's last third), so its approach can be shown; null when that was long ago.
     */
    val since: Instant? = null,
    /** (0.35) Today's prayer times, for the colours of the day on the page's dial (the sky at each hour). */
    val day: PrayerDay? = null,
) {
    val today: LocalDate? get() = zone?.let { now.atZone(it).toLocalDate() }

    /** (0.35) The prayer of Dawud tonight, counted as the user chose (docs/DUA_TIMES.md 3.4). */
    val dawud: com.noor.prayer.dua.DawudPlan? get() = night?.dawud(if (settings.dawudFromIsha) com.noor.prayer.dua.DawudCount.ISHA else com.noor.prayer.dua.DawudCount.MAGHRIB)

    companion object {
        /** Everything the page needs, from the days' prayer times ([compute]: the home screen's own days). */
        fun of(settings: AppSettings, zone: ZoneId, now: Instant, compute: (LocalDate) -> PrayerDay): DuaUi {
            val adj = settings.hijriAdjust
            val active = DuaTimes.active(now, zone, adj, compute)
            val next = DuaTime.entries.mapNotNull { k -> DuaTimes.next(k, now, zone, adj, compute)?.let { k to it } }.toMap()
            // What the page counts down to when nothing is under way, and since when it has been awaited: the last end of
            // a time of its kind within a day and a half before it.
            val soonest = if (active.isEmpty()) next.values.minByOrNull { it.start } else null
            val since = soonest?.let { w ->
                DuaTimes.windows(now.minusSeconds(36 * 3600L), zone, adj, compute)
                    .filter { it.kind == w.kind && !it.end.isAfter(now) }.maxOfOrNull { it.end }
                    ?.takeIf { Duration.between(it, w.start) <= Duration.ofHours(36) }
            }
            return DuaUi(settings, zone, now, active = active, night = DuaTimes.tonight(now, zone, compute), next = next, since = since,
                day = compute(now.atZone(zone).toLocalDate()))
        }
    }
}

class DuaViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as NoorApplication).container
    private val days = DayCache(container.timetables)

    /** Each minute on the minute. */
    private val minutes = flow {
        while (true) {
            emit(HomeClock.now().truncatedTo(ChronoUnit.MINUTES))
            delay(60_000L - System.currentTimeMillis() % 60_000L + 40L)
        }
    }

    private val ground = Ground.flow(container.settings.settings, viewModelScope)

    // (26 December 2026) Back on the page: what is under way at this moment from the first frame ([NowState]).
    val ui: StateFlow<DuaUi?> = NowState(viewModelScope, combine(ground.filterNotNull(), minutes, ::Pair).transform { (g, now) ->
        emit(shown(g, now))
        // And then tomorrow's days, so that a return after midnight finds them worked out.
        shown(g, now.plus(Duration.ofDays(1)))
    }.flowOn(Dispatchers.Default)) { u ->
        val g = ground.value; val now = HomeClock.now().truncatedTo(ChronoUnit.MINUTES)
        if (g == null || (u.now == now && u.settings == g.settings && u.zone == g.place?.zone)) u else shown(g, now)
    }

    private fun shown(g: Ground, now: Instant): DuaUi {
        val s = g.settings
        val place = g.place; val profile = g.profile
        if (place == null || profile == null) return DuaUi(s, null, now)
        return runCatching { DuaUi.of(s, place.zone, now) { d -> days.get(s, place, profile, d) } }.getOrElse { DuaUi(s, place.zone, now) }
    }

    /** (0.35) How the prayer of Dawud's night is counted (the card's own choice). */
    fun setDawudFromIsha(on: Boolean) { viewModelScope.launch { container.settings.setDawudFromIsha(on) } }
}
