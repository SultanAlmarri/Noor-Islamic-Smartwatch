package com.noor.app.weather

import android.content.Context
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import kotlin.math.ceil

/**
 * (12 Dec 2026) Open-Meteo's free limits for the forecast's own requests (the forecast, the air, the sea and the
 * ensemble; the weather map keeps its own budget). The free API allows each IP about 600 calls a minute, 5,000 an hour and
 * 10,000 a day, and a refusal (HTTP 429) holds for the whole IP: one PC's testing blocked the main forecast for an hour
 * on 11 Dec 2026. People behind one office network or one carrier's NAT share that IP.
 *
 * After a refusal nothing is asked of Open-Meteo until the time it gave (Retry-After, in seconds or as an HTTP date,
 * at most an hour), or, when it gave none, after 1, 2, 4 … up to 60 minutes as refusals follow each other. The wait is
 * kept on the phone, so a restarted app or a widget's process does not ask again early.
 */
class TooManyRequests(
    /** How long Open-Meteo asked to wait (ms), from its Retry-After; null when it gave none. */
    val retryAfterMs: Long?,
) : java.io.IOException("429")

object OpenMeteoLimit {
    /** The longest wait taken from a Retry-After (and the longest backoff). */
    const val MAX_WAIT_MS = 60 * 60_000L
    /** The shortest wait after a refusal, whatever Retry-After says: never straight back. */
    const val MIN_WAIT_MS = 60_000L

    /**
     * Open-Meteo's Retry-After as a wait from [nowMs], in ms, between [MIN_WAIT_MS] and [MAX_WAIT_MS]: whole seconds
     * ("120") or an HTTP date ("Sat, 12 Dec 2026 21:00:00 GMT"). Null when absent or unreadable.
     */
    fun retryAfterMs(value: String?, nowMs: Long): Long? {
        val v = value?.trim().orEmpty()
        if (v.isEmpty()) return null
        val ms = v.toLongOrNull()?.let { if (it < 0) null else it * 1000L }
            ?: runCatching { ZonedDateTime.parse(v, DateTimeFormatter.RFC_1123_DATE_TIME).toInstant().toEpochMilli() - nowMs }.getOrNull()
            ?: return null
        return ms.coerceIn(MIN_WAIT_MS, MAX_WAIT_MS)
    }

    /** The wait after the [strikes]th refusal in a row with no Retry-After: 1, 2, 4, 8, 16, 32, then 60 minutes. */
    fun backoffMs(strikes: Int): Long {
        val n = (strikes - 1).coerceIn(0, 6)
        return minOf(MAX_WAIT_MS, 60_000L shl n)
    }

    /**
     * The weight Open-Meteo counts for one request [url], as its free terms count it: places × ⌈variables × models / 10⌉
     * × ⌈days / 14⌉ (the hourly, daily and current variables together; models as asked, one by default; days, the days
     * back and ahead, seven ahead by default). For tests and the record: the requests' cost is checked against it.
     */
    fun weight(url: String): Int {
        val q = url.substringAfter('?').split('&').associate { it.substringBefore('=') to it.substringAfter('=', "") }
        fun count(k: String) = q[k]?.split(',')?.count { it.isNotBlank() } ?: 0
        val variables = count("hourly") + count("daily") + count("current") + count("minutely_15")
        val models = count("models").coerceAtLeast(1)
        val places = count("latitude").coerceAtLeast(1)
        val days = (q["past_days"]?.toIntOrNull() ?: 0) + (q["forecast_days"]?.toIntOrNull() ?: 7)
        return places * ceil(variables * models / 10.0).toInt().coerceAtLeast(1) * ceil(days / 14.0).toInt().coerceAtLeast(1)
    }
}

/**
 * The wait after Open-Meteo's refusals, shared by every request of the forecast's (all from the same IP). [store]
 * keeps it on the phone; [clock] is the time now (ms); [jitter] spreads the phones of one network that were refused
 * together over up to [JITTER_MS] more (a number in 0–1).
 */
class RateGate(
    private val store: Store,
    private val clock: () -> Long = System::currentTimeMillis,
    private val jitter: () -> Double = Math::random,
) {
    interface Store {
        fun read(): Pair<Long, Int>
        fun write(until: Long, strikes: Int)
    }

    /** In memory only (tests). */
    class MemoryStore(private var until: Long = 0L, private var strikes: Int = 0) : Store {
        override fun read() = until to strikes
        override fun write(until: Long, strikes: Int) { this.until = until; this.strikes = strikes }
    }

    private val _until = MutableStateFlow(0L)
    /**
     * Until when (epoch ms) nothing is asked of Open-Meteo; 0 or past when it may be. The weather shows "busy" until
     * then. 0 until the wait kept on the phone is read ([warm]): reading this touches no disk.
     */
    val until: StateFlow<Long> get() = _until
    /** Read from the phone on first use, never at the app's start (ColdStartMainThreadTest): see [warm]. */
    private val state: MutableStateFlow<Pair<Long, Int>> by lazy { MutableStateFlow(store.read()).also { _until.value = it.value.first } }

    /** Reads the wait kept on the phone, if not read yet: called off the main thread before the first request. */
    fun warm() { state }

    /** Until when nothing is asked. A wait longer than any ever given was kept before the phone's clock was put back: it is over. */
    @Synchronized private fun until(): Long { if (state.value.first - clock() > Long.MAX_VALUE) set(0L, state.value.second); return state.value.first }
    /** Whether a request may go now. */
    fun allowed(): Boolean = clock() >= until()
    /** How long until a request may go (ms), 0 if now. */
    fun waitMs(): Long = (until() - clock()).coerceAtLeast(0L)
    /** Whether Open-Meteo is refusing now (the "busy" the weather shows). */
    fun busy(): Boolean = !allowed()

    /** A refusal: wait as Open-Meteo asked ([retryAfterMs]), or the next step of the backoff. Returns the time to wait until. */
    @Synchronized fun refused(retryAfterMs: Long?): Long {
        val now = clock()
        val strikes = state.value.second + 1
        val wait = retryAfterMs?.coerceIn(OpenMeteoLimit.MIN_WAIT_MS, OpenMeteoLimit.MAX_WAIT_MS) ?: OpenMeteoLimit.backoffMs(strikes)
        // A later refusal of a request already under way never shortens a longer wait.
        val until = maxOf(until(), now + wait + (jitter().coerceIn(0.0, 1.0) * JITTER_MS).toLong())
        set(until, strikes)
        return until
    }

    /** An answer: the refusals are over. */
    @Synchronized fun answered() { if (state.value.second != 0 || state.value.first != 0L) set(0L, 0) }

    /** Forgets everything (the Real weather switch turned off). */
    @Synchronized fun clear() = set(0L, 0)

    private fun set(until: Long, strikes: Int) {
        state.value = until to strikes; _until.value = until
        runCatching { store.write(until, strikes) }
    }

    companion object {
        const val JITTER_MS = 30_000L
        /** No wait is longer. */
        private const val LONGEST_MS = OpenMeteoLimit.MAX_WAIT_MS + JITTER_MS
    }
}

/** The forecast's [RateGate], kept in the app's preferences: one for the whole app (one IP). */
object ForecastGate {
    @Volatile private var shared: RateGate? = null
    /** For tests: the gate used in place of the phone's. */
    @Volatile var forTests: RateGate? = null

    fun of(context: Context): RateGate = forTests ?: shared ?: synchronized(this) {
        shared ?: RateGate(PrefsStore(context.applicationContext)).also { shared = it }
    }

    private class PrefsStore(context: Context) : RateGate.Store {
        private val prefs by lazy { context.getSharedPreferences("open_meteo_limit", Context.MODE_PRIVATE) }
        override fun read() = prefs.getLong("until", 0L) to prefs.getInt("strikes", 0)
        override fun write(until: Long, strikes: Int) { prefs.edit().putLong("until", until).putInt("strikes", strikes).apply() }
    }
}

/**
 * (12 Dec 2026) What the weather says over the sky while it has nothing to show for now: Open-Meteo refusing ([busy]:
 * a calm "busy, trying again shortly", not an error, also on a first install with nothing kept), the first forecast on
 * its way (none kept), or none to be reached ([unreached]), or the one kept too old and no newer one fetched.
 */
object ForecastWaitWords {
    fun of(hasForecast: Boolean, busy: Boolean, unreached: Boolean = false): Int = when {
        busy -> com.noor.app.R.string.wx_busy
        !hasForecast && !unreached -> com.noor.app.R.string.wx_waiting
        else -> com.noor.app.R.string.wx_offline
    }
}
