package com.noor.shared.location

import android.annotation.SuppressLint
import android.content.Context
import android.location.Location
import android.location.LocationManager
import android.os.Build
import android.os.CancellationSignal
import androidx.core.location.LocationManagerCompat
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.produceIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.util.concurrent.Executor
import kotlin.coroutines.resume

/**
 * (0.33) One position from Android's own location service, for a phone or watch without Google Play services (Huawei
 * since 2019, phones sold in China, phones with Google removed) or where Google's fused provider gave nothing.
 *
 * Every provider that is switched on is asked at once (GPS only with the precise permission, the network, and from
 * Android 12 the system's own fused provider) and the first answer is used: indoors the network answers in a second
 * or two where GPS may never. On Android 8 to 10, which have no "current location" call, a single update is asked
 * for (androidx's LocationManagerCompat does both). One fix on demand, as with Google's provider: no tracking.
 *
 * The caller checks the location permission first; without it, or with location off, the answer is null.
 */
object PlatformLocation {

    /** The providers to ask, in the order of the answer preferred when several are old: never the passive one. */
    internal fun askable(lm: LocationManager, precise: Boolean, sdk: Int = Build.VERSION.SDK_INT): List<String> = buildList {
        // (Below Android 12 the GPS provider refuses an app that holds only the approximate permission.)
        if (precise) add(LocationManager.GPS_PROVIDER)
        add(LocationManager.NETWORK_PROVIDER)
        if (sdk >= Build.VERSION_CODES.S) add(LocationManager.FUSED_PROVIDER)
    }.filter { p -> runCatching { lm.isProviderEnabled(p) }.getOrDefault(false) }

    /**
     * A fresh fix from whichever provider answers first, within [timeoutMs]; else the newest fix Android remembers
     * (no older than [lastKnownMaxAgeMs]); else null. With the precise permission, a first answer that is only rough
     * (the network's, from mobile masts) waits [graceMs] more for a sharper one (GPS), which names the neighbourhood.
     */
    suspend fun current(
        context: Context, precise: Boolean, timeoutMs: Long = 20_000L, lastKnownMaxAgeMs: Long = Long.MAX_VALUE, graceMs: Long = 5_000L,
    ): Location? {
        val lm = manager(context) ?: return null
        val providers = askable(lm, precise)
        var best: Location? = null
        if (providers.isNotEmpty()) withTimeoutOrNull<Unit>(timeoutMs) {
            // (The channel ends as soon as every provider has answered, with a fix or with none.)
            val fixes = channelFlow { for (p in providers) launch { one(lm, p)?.let { send(it) } } }.produceIn(this)
            try {
                best = fixes.receiveCatching().getOrNull() ?: return@withTimeoutOrNull
                if (precise && !sharp(best)) withTimeoutOrNull<Unit>(graceMs) {
                    for (f in fixes) {
                        if (f.hasAccuracy() && (best?.hasAccuracy() != true || f.accuracy < best!!.accuracy)) best = f
                        if (sharp(f)) break
                    }
                }
            } finally { fixes.cancel() }
        }
        return best ?: lastKnown(context, lastKnownMaxAgeMs)
    }

    /** Good enough to name a neighbourhood by. */
    private fun sharp(l: Location?): Boolean = l != null && l.hasAccuracy() && l.accuracy <= 100f

    /**
     * The newest fix Android remembers from any provider that is on (the passive one included), or null. (A provider
     * that refuses this app, GPS below Android 12 with the approximate permission only, is passed over.)
     */
    @SuppressLint("MissingPermission")
    fun lastKnown(context: Context, maxAgeMs: Long = Long.MAX_VALUE, now: Long = System.currentTimeMillis()): Location? {
        val lm = manager(context) ?: return null
        return runCatching { lm.getProviders(true) }.getOrDefault(emptyList())
            .mapNotNull { p -> runCatching { lm.getLastKnownLocation(p) }.getOrNull() }
            .filter { maxAgeMs == Long.MAX_VALUE || now - it.time < maxAgeMs }
            .maxByOrNull { it.time }
    }

    private fun manager(context: Context): LocationManager? =
        runCatching { context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager }.getOrNull()

    private val direct = Executor { it.run() }

    /** One fix from [provider], or null when it has none to give (it is off, it timed out, the permission is missing). */
    @SuppressLint("MissingPermission")
    private suspend fun one(lm: LocationManager, provider: String): Location? = suspendCancellableCoroutine { cont ->
        val cancel = CancellationSignal()
        cont.invokeOnCancellation { runCatching { cancel.cancel() } }
        runCatching {
            LocationManagerCompat.getCurrentLocation(lm, provider, cancel, direct) { fix -> if (cont.isActive) cont.resume(fix) }
        }.onFailure { if (cont.isActive) cont.resume(null) }
    }
}
