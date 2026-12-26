package com.noor.app.ui.today

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.app.NoorApplication
import com.noor.app.ui.adhan.AdhanViewModel
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.LocationRepository
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.adhan.lookTwice
import com.noor.shared.geo.OfficialTimetables
import com.noor.app.data.ResolvedDay
import com.noor.app.data.ResolvedPlace
import com.noor.prayer.authority.Authority
import com.noor.prayer.CalculationProfile
import com.noor.prayer.PrayerDay
import com.noor.prayer.Schedule
import com.noor.prayer.ScheduleState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.transform
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate

data class TodayUi(
    val settings: AppSettings,
    val place: ResolvedPlace?,
    val profile: CalculationProfile?,
    /** The authority behind the times (null for a manually chosen method without one). */
    val authority: Authority? = null,
    val now: Instant,
    val state: ScheduleState?,
    val today: LocalDate?,
    /** (0.34) The locate button's search is under way (the button turns). */
    val refreshing: Boolean,
    /** (0.34) The locate button's last answer, to show once (null: none, or long gone). */
    val lastRefresh: com.noor.app.data.Relocator.Event?,
    /** (0.21) The official timetables' version: the days on show are worked out again when a newer table is stored. */
    val tablesVersion: Int = 0,
    /** (25 December 2026) What Android lets this phone's alerts do, as the Adhan tab knows it: the bells tell by it. */
    val readiness: com.noor.app.ui.adhan.Readiness = com.noor.app.ui.adhan.Readiness(),
    /** (25 December 2026) The alerts are the watch's alone and no watch will ring: why, as the Adhan tab knows it. Null: nothing known to be wrong. */
    val watchGap: com.noor.app.ui.adhan.WatchGap? = null,
)

/**
 * Resolves any day on demand (official timetable where the app has one, otherwise calculated) and remembers recent
 * ones; the per-second clock never recalculates astronomy.
 */
class DayCache(private val tables: OfficialTimetables? = null, private val capacity: Int = 96) {
    private var key: Any? = null
    private val map = object : LinkedHashMap<LocalDate, ResolvedDay>(capacity, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LocalDate, ResolvedDay>?) = size > capacity
    }

    @Synchronized
    fun resolved(s: AppSettings, place: ResolvedPlace, profile: CalculationProfile, date: LocalDate): ResolvedDay {
        // (0.21: and the timetables' version: a newer table downloaded while the app runs is used at once. Until 0.20 the
        // days already worked out from the old one stayed until the settings changed or the app was closed.)
        val k = listOf(place, profile.id, s.asrSchool, s.highLatitudeRule, s.offsets, s.hijriAdjust, s.profileId, tables?.version)
        if (k != key) { map.clear(); key = k }
        return map.getOrPut(date) { PrayerProvider.resolve(date, place, profile, s, tables) }
    }

    fun get(s: AppSettings, place: ResolvedPlace, profile: CalculationProfile, date: LocalDate): PrayerDay = resolved(s, place, profile, date).day
}

/**
 * (0.18) The day's sun paths (241 positions of the Sun each, by the prayer engine's own solar position code), worked
 * out once, off the main thread where it can be ([TodayViewModel] does it with the day's times), and shared. Until
 * 0.17 the home screen worked its path out on the main thread as it first drew, and again at every return to it.
 */
internal object SunPaths {
    private val map = LinkedHashMap<Triple<LocalDate, com.noor.prayer.GeoPoint, java.time.ZoneId>, com.noor.prayer.astro.SunPath>()

    @Synchronized
    fun of(date: LocalDate, point: com.noor.prayer.GeoPoint, zone: java.time.ZoneId): com.noor.prayer.astro.SunPath {
        val k = Triple(date, point, zone)
        map[k]?.let { return it }
        val p = com.noor.prayer.astro.SunPath.of(date, point, zone)
        map[k] = p
        while (map.size > 4) map.remove(map.keys.first())
        return p
    }
}

class TodayViewModel(app: Application) : AndroidViewModel(app) {

    private val container = (app as NoorApplication).container
    private val refreshing = MutableStateFlow(false)
    private val readiness = MutableStateFlow(AdhanViewModel.lastReadiness ?: com.noor.app.ui.adhan.Readiness())
    private val watchGap = MutableStateFlow<com.noor.app.ui.adhan.WatchGap?>(null)
    private val cache = DayCache(container.timetables)

    /**
     * The moment, each second. (0.24, the owner: the countdown must change exactly with the phone's clock.) Each second is
     * given a little ahead of its start ([TICK_LEAD_MS]), as the instant just after it: the countdown's digits roll into
     * place (NoorMotion.Standard), and the roll, begun that much early, is half done, the new digit read, on the second.
     */
    private val ticker = flow {
        emit(HomeClock.now())
        var last = System.currentTimeMillis() / 1000L * 1000L
        while (true) {
            // (16 December 2026, debug and bench builds only: another moment set by HOME_CLOCK, given ten times a second
            // when it runs faster than the clock, else on each of its own seconds.)
            if (HomeClock.set) {
                delay(if (HomeClock.speed > 1.0 || HomeClock.speed <= 0.0) 100L else maxOf(50L, 1000L - HomeClock.nowMs() % 1000L))
                emit(HomeClock.now()); last = System.currentTimeMillis() / 1000L * 1000L
                continue
            }
            val now = System.currentTimeMillis()
            // (0.35 bug hunt) The phone's clock set back (by hand, or corrected by the network): the second last given is
            // now in the future, and waiting for the one after it froze the countdown and the sky for the whole jump.
            if (now < last - 1000L) last = now / 1000L * 1000L
            val next = maxOf((now / 1000L + 1) * 1000L, last + 1000L)
            // (Without animations the digits change at once: on the second itself.)
            val lead = if (com.noor.app.ui.components.animationsOn(getApplication())) TICK_LEAD_MS else 0L
            delay(maxOf(0L, next - lead - now))
            last = next
            emit(Instant.ofEpochMilli(next + 1))
        }
    }

    /** The place and the method, found off the main thread, with the days a first frame needs ([days]). */
    private val ground = Ground.flow(container.settings.settings, viewModelScope) { g -> g.place?.let { days(g, it, HomeClock.now()) } }

    val ui: StateFlow<TodayUi?> = NowState(viewModelScope,
        combine(ground.filterNotNull(), ticker, container.relocator.running, container.relocator.last, combine(readiness, watchGap, ::Pair)) { g, now, r, lr, (ready, gap) ->
            g.place?.let { days(g, it, now) }
            shown(g, now, r, lr, ready, gap)
        }.transform { u ->
            emit(u)
            // And then tomorrow's, so that a return after midnight finds them done.
            if (u.place != null && u.profile != null && u.today != null) {
                cache.get(u.settings, u.place, u.profile, u.today.plusDays(2)); SunPaths.of(u.today.plusDays(1), u.place.point, u.place.zone)
            }
        }.flowOn(kotlinx.coroutines.Dispatchers.Default)) { u ->
        // (26 December 2026) As it is this moment, worked out at once from what is known ([NowState]).
        val g = ground.value; val now = HomeClock.now()
        val ofNow = kotlin.math.abs(java.time.Duration.between(u.now, now).toMillis()) < SAME_MOMENT_MS * maxOf(1.0, HomeClock.speed)
        if (g == null || (ofNow && u.settings == g.settings && u.place?.zone == g.place?.zone)) u
        else shown(g, now, container.relocator.running.value, container.relocator.last.value, readiness.value, watchGap.value)
    }

    /**
     * (0.18) The home screen's day is worked out here, off the main thread: its sun path, and the days on either side that
     * the list of times can be swiped to.
     */
    private fun days(g: Ground, place: ResolvedPlace, now: Instant) {
        val profile = g.profile ?: return
        val today = now.atZone(place.zone).toLocalDate()
        for (d in -1L..1L) cache.get(g.settings, place, profile, today.plusDays(d))
        SunPaths.of(today, place.point, place.zone)
    }

    private fun shown(g: Ground, now: Instant, refreshing: Boolean, last: com.noor.app.data.Relocator.Event?, ready: com.noor.app.ui.adhan.Readiness, gap: com.noor.app.ui.adhan.WatchGap?): TodayUi {
        val s = g.settings
        val place = g.place; val profile = g.profile
        if (place == null || profile == null) return TodayUi(s, null, null, null, now, null, null, refreshing, last, readiness = ready, watchGap = gap)
        val state = Schedule.state(now, place.zone) { d -> cache.get(s, place, profile, d) }
        return TodayUi(s, place, profile, g.authority, now, state, now.atZone(place.zone).toLocalDate(), refreshing, last, container.timetables.version, ready, gap)
    }

    /** Times for any date in [DateWindow], for the current place and settings, with their source. */
    fun day(u: TodayUi, date: LocalDate): ResolvedDay? {
        val place = u.place ?: return null
        val profile = u.profile ?: return null
        return cache.resolved(u.settings, place, profile, date)
    }

    /** Fetches a newer official timetable when the authority publishes one as open data (at most weekly). */
    fun refreshTimetables() = viewModelScope.launch {
        val s = container.settings.current()
        val place = PrayerProvider.place(s) ?: return@launch
        container.timetableUpdater.refreshIfDue(PrayerProvider.publishing(s, place))
    }

    /** Refresh on open when automatic and the last fix is older than 30 minutes. */
    fun refreshIfStale() = viewModelScope.launch {
        val s = container.settings.current()
        if (s.locationMode != LocationMode.AUTO) return@launch
        if (placeStale(s.lastLocation?.fixedAtEpochMs, System.currentTimeMillis())) refresh()
    }

    /**
     * A prayer's alert on or off from its bell (0.15). With the alerts off altogether, turning one on turns them on
     * for that prayer alone, as on the Adhan tab.
     */
    fun setAlert(p: com.noor.prayer.Prayer, on: Boolean) {
        viewModelScope.launch {
            container.settings.updateAlerts { s ->
                if (on && !s.enabled) com.noor.prayer.Prayer.entries.fold(s.copy(enabled = true)) { x, q -> x.with(q, x.alert(q).copy(enabled = q == p)) }
                else s.with(p, s.alert(p).copy(enabled = on))
            }
        }
    }

    /** The sky has been drawn along: its hint has done its work (0.15). */
    fun scrubLearned() { viewModelScope.launch { container.settings.setScrubHintDone() } }

    /** (25 December 2026) Asks Android again whether this phone's alerts can sound, as the Adhan tab does: each time the screen is taken up. */
    fun checkAlerts() {
        // (Asked again while an answer is on its way: only the last answer counts, never an older one after it.)
        checking?.cancel()
        checking = viewModelScope.launch {
            val r = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) { AdhanViewModel.readinessOf(getApplication()) }
            AdhanViewModel.lastReadiness = r
            readiness.value = r
            // (The watch is asked only where it alone alerts: whether it will, as the Adhan tab asks.)
            val a = container.settings.current().alerts
            watchGap.value = if (a.enabled && !a.device.includes(com.noor.prayer.alerts.AlertDevice.PHONE)) com.noor.app.ui.adhan.watchGapOf(container.watchSetup.lookTwice(getApplication())) else null
        }
    }

    /** (25 December 2026) No watch will ring: this phone alerts, as the Adhan tab's own button makes it. */
    fun usePhone() { viewModelScope.launch { container.settings.updateAlerts { it.copy(device = com.noor.prayer.alerts.AlertDevice.PHONE) } } }
    /** (0.37) The Hijri date a day earlier or later, from the calendar: the same setting as Settings' own. */
    fun stepHijri(delta: Int) { viewModelScope.launch { container.settings.stepHijriAdjust(delta) } }
    private var checking: kotlinx.coroutines.Job? = null

    /** The app's own look for the place (on opening): quiet, nothing on the screen says it. */
    fun refresh() = viewModelScope.launch {
        if (refreshing.value) return@launch
        refreshing.value = true
        // (0.35 bug hunt) An error (the settings file, a permission taken back half way) left `refreshing` true for good,
        // and the place was never looked for again until the app was closed; and it reached viewModelScope unhandled.
        try { container.location.refresh() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) {
            android.util.Log.w("NoorToday", "Location refresh failed", e)
        } finally { refreshing.value = false }
    }

    /**
     * (0.34) The locate button: where the phone is now, in the app's scope (it ends and is saved even if the screen is
     * left meanwhile), off the main thread. A touch while one runs does nothing.
     */
    fun relocate() {
        awaitingLocation = false
        container.scope.launch { if (container.relocator.run() == com.noor.app.data.Relocator.Outcome.NoPermission) askLocation.tryEmit(Unit) }
    }

    /** (0.34) The permission went missing between the touch and the search: the screen asks for it (once). */
    val askLocation = kotlinx.coroutines.flow.MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    /** Whether the location permission is held (the screen asks for it, in context, when it is not). */
    fun locatePermitted(): Boolean = container.location.permitted()

    /** (0.34) Android's dialog refused the location: the answer says the place on show stays. */
    fun locateRefused(place: ResolvedPlace?) = container.relocator.post(com.noor.app.data.Relocator.Outcome.Refused(place))

    /** Sent to the phone's location settings by the answer "Location is off": looked for again on return, if now on. */
    @Volatile private var awaitingLocation = false

    fun awaitLocationSettings() { awaitingLocation = true }

    /** (0.34) Back on the screen: after "Turn on", the search the user asked for is made, once location is on. */
    fun resumedForLocate() {
        if (!awaitingLocation) return
        awaitingLocation = false
        container.scope.launch { if (container.location.servicesOn()) container.relocator.run() }
    }
}

/** A moment this near to now is now: a second is given up to [TICK_LEAD_MS] ahead and stands until the next. */
private const val SAME_MOMENT_MS = 1_500L

/** How long before each second the home screen is given it (TodayViewModel's ticker): about the countdown roll's first half. */
internal const val TICK_LEAD_MS = 110L

/**
 * Whether the place on show, fixed at [fixedAt] (null: never), is to be looked for again at [now]: half an hour old.
 * (25 December 2026) Or from the future: fixed while the phone's clock was ahead, it counted as fresh until the clock
 * came round to that moment again, days or years of travel later.
 */
internal fun placeStale(fixedAt: Long?, now: Long): Boolean = fixedAt == null || kotlin.math.abs(now - fixedAt) > 30 * 60_000L
