package com.noor.app.ui.today

import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.data.ResolvedPlace
import com.noor.prayer.CalculationProfile
import com.noor.prayer.authority.Authority
import com.noor.prayer.geo.KnownZones
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.FlowCollector
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import java.time.ZoneId

/**
 * (26 December 2026) A page's state that stands on the clock (a time, a day, the next prayer). [source] gives it while the
 * page is looked at; while nobody looks nothing runs. Whoever looks again is never given what was kept from the last
 * look as it was: first [now] makes of it what it is at this moment.
 *
 * Until then these states were `stateIn(WhileSubscribed(5_000))`, which hands over the last value first: back on the home
 * screen after 70 seconds, the countdown read 70 seconds too much for about a tenth of a second; after a night, last
 * night's prayer and day (filmed on an Android 14 emulator).
 *
 * [now] is asked on the main thread: it looks nothing up and works out no more than a day or two of times; and it is given
 * back as it is what is of this moment already.
 */
@OptIn(kotlinx.coroutines.ExperimentalForInheritanceCoroutinesApi::class)
internal class NowState<T : Any>(scope: CoroutineScope, source: Flow<T>, private val now: (T) -> T) : StateFlow<T?> {
    private val held = MutableStateFlow<T?>(null)

    init {
        scope.launch {
            held.subscriptionCount.map { it > 0 }.distinctUntilChanged().collectLatest { looked ->
                // (A second counted before the phone fell asleep may come after it woke: it, too, is made this moment's.)
                if (looked) source.collect { held.value = now(it) }
            }
        }
    }

    override val value: T? get() {
        val had = held.value ?: return null
        val t0 = System.nanoTime()
        return now(had).also { android.util.Log.i("NoorNow", "${had::class.java.simpleName} new=${it !== had} ${(System.nanoTime() - t0) / 1000} us on ${Thread.currentThread().name}"); if (it !== had) held.compareAndSet(had, it) }
    }
    override val replayCache: List<T?> get() = listOf(value)
    override suspend fun collect(collector: FlowCollector<T?>): Nothing {
        value
        held.collect(collector)
    }
}

/**
 * (26 December 2026) What a page's times stand on, but for the clock: the settings, and the place, the method and the
 * authority found from them. Found once for each change of the settings, off the main thread ([flow]), and kept.
 */
internal class Ground private constructor(
    val settings: AppSettings, private val found: ResolvedPlace?, val profile: CalculationProfile?, val authority: Authority?,
    /** The place has no time zone of its own: it is the phone's, as [PrayerProvider.place] has it. */
    private val phoneZone: Boolean,
) {
    /** The place, in the zone the phone is in now (it changes on a journey, with nothing else changed). */
    val place: ResolvedPlace? get() {
        val p = found ?: return null
        if (!phoneZone) return p
        val zone = ZoneId.systemDefault()
        return if (zone == p.zone) p else p.copy(zone = zone)
    }

    companion object {
        fun of(s: AppSettings): Ground {
            val place = PrayerProvider.place(s) ?: return Ground(s, null, null, null, false)
            val pinned = s.manualPlace?.takeIf { s.locationMode == LocationMode.MANUAL }
            return Ground(s, place, PrayerProvider.profile(s, place), PrayerProvider.authority(s, place),
                phoneZone = place.fromGps || (pinned != null && KnownZones.saved(pinned.zoneId, pinned.countryCode) == null))
        }

        /**
         * The ground of [settings] as they change, for as long as [scope] lives: a listener without a clock, so nothing runs
         * while nothing changes. [ready] works out ahead what the first frame on coming back will ask of it.
         */
        fun flow(settings: Flow<AppSettings>, scope: CoroutineScope, ready: (Ground) -> Unit = {}): StateFlow<Ground?> =
            settings.map { s -> of(s).also { g -> runCatching { ready(g) } } }.stateIn(scope + Dispatchers.Default, SharingStarted.Eagerly, null)
    }
}

/**
 * (26 December 2026) How often the moment on show has leapt: the page was out of sight ([away]), or the clock was set. What
 * moves from one second to the next (the digits roll, the next prayer's name comes in, the gold line glides) then stands at
 * once: rolling in from the old time, it showed that time once more. A phone that stands still for a moment is no leap.
 */
internal class Leaps {
    private var last: java.time.Instant? = null
    private var away = false
    var count = 0
        private set

    /** The page went out of sight. */
    fun away() { away = true }

    fun at(now: java.time.Instant): Int {
        val was = last; last = now
        if (was == null || was == now) return count
        val most = (LEAP_MS * maxOf(1.0, HomeClock.speed)).toLong()
        if (away || kotlin.math.abs(java.time.Duration.between(was, now).toMillis()) > most) count++
        away = false
        return count
    }

    private companion object { const val LEAP_MS = 10_000L }
}

/** [Leaps.count] on the home screen; 0 elsewhere. */
internal val LocalLeaps = androidx.compose.runtime.compositionLocalOf { 0 }
