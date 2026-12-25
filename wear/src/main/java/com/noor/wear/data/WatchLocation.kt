package com.noor.wear.data

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.noor.prayer.GeoPoint
import com.noor.prayer.Places
import com.noor.prayer.SetupPlace
import com.noor.prayer.geo.KnownZones
import com.noor.prayer.geo.PlaceNaming
import com.noor.shared.geo.GazetteerStore
import com.noor.shared.location.PlatformLocation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId

/**
 * One position from the watch, named offline. Wear OS gives the watch's own GPS, or the phone's location while the
 * phone is connected; either way only when the user has allowed location for Noor on the watch. The position is used
 * for prayer times and the Qibla and never leaves the watch.
 */
class WatchLocation(private val context: Context, private val gazetteer: GazetteerStore) {

    sealed interface Result {
        data class Found(val place: SetupPlace) : Result
        data object NoPermission : Result
        /** No fix in time: indoors, GPS off, or no phone connected on a watch without GPS. */
        data object Unavailable : Result
    }

    fun hasPermission(): Boolean = granted(Manifest.permission.ACCESS_COARSE_LOCATION) || granted(Manifest.permission.ACCESS_FINE_LOCATION)
    private fun precise(): Boolean = granted(Manifest.permission.ACCESS_FINE_LOCATION)
    private fun granted(p: String) = ContextCompat.checkSelfPermission(context, p) == PackageManager.PERMISSION_GRANTED

    /** True when the watch has its own GPS (most Galaxy and Pixel watches). Without it, the phone's position is used. */
    // (0.32: or the system has a GPS provider: the Wear OS 6 emulator has one without declaring the feature.)
    val hasGps: Boolean get() = context.packageManager.hasSystemFeature(PackageManager.FEATURE_LOCATION_GPS) ||
        runCatching { context.getSystemService(LocationManager::class.java)?.allProviders?.contains(LocationManager.GPS_PROVIDER) == true }.getOrDefault(false)

    /** Where the watch is. With no fresh fix to be had, one that is remembered, [oldestMs] old at most (an hour). */
    @SuppressLint("MissingPermission")
    suspend fun locate(oldestMs: Long = HOUR_MS): Result {
        if (!hasPermission()) return Result.NoPermission
        // (0.33) A watch without Google Play services asks Android itself at once (PlayServices says why).
        val google = PlayServices.available(context)
        val fix = (if (google) fused(oldestMs) else null) ?: platform(fresh = !google, oldestMs) ?: return Result.Unavailable
        return Result.Found(describe(GeoPoint(fix.latitude, fix.longitude, if (fix.hasAltitude()) fix.altitude else 0.0), precise()))
    }

    @SuppressLint("MissingPermission")
    private suspend fun fused(oldestMs: Long): Location? = runCatching {
        val client = LocationServices.getFusedLocationProviderClient(context)
        var fix: Location? = null
        for ((priority, seconds) in attempts(hasGps)) {
            val cts = CancellationTokenSource()
            val request = CurrentLocationRequest.Builder()
                .setPriority(priority)
                .setMaxUpdateAgeMillis(FRESH_MS)
                .setDurationMillis(seconds * 1000L)
                .build()
            fix = try {
                withTimeoutOrNull(seconds * 1000L + 5_000L) { runCatching { client.getCurrentLocation(request, cts.token).await() }.getOrNull() }
            } finally { cts.cancel() }
            if (fix != null) break
        }
        // (0.33: bounded like the requests above: the page says "Finding your location…" for as long as this waits.)
        // (25 December 2026) And not older than [oldestMs]: until then whatever Google remembered counted as today's, so
        // a watch just landed in London, indoors, could be set to Dubai again. Its age by the watch's running time, not
        // by its clock, which can be put right meanwhile.
        fix ?: withTimeoutOrNull(5_000L) { client.lastLocation.await() }
            ?.takeIf { (SystemClock.elapsedRealtimeNanos() - it.elapsedRealtimeNanos) / 1_000_000L in 0 until oldestMs }
    }.getOrNull()

    companion object {
        private const val HOUR_MS = 60 * 60_000L

        /** A position of now: what Google's service may give as fresh ([fused]). An hour ago can be before a flight. */
        const val FRESH_MS = 10 * 60_000L

        /** A place found by the watch itself is looked for again after a day ([due]). */
        private const val DAY_MS = 24 * 60 * 60_000L

        /**
         * (25 December 2026) Whether [place] is to be looked for again: found by the watch itself, and either its clock
         * has moved to another zone since ([zoneId] is the watch's now) or it was found more than a day ago. (Or in the
         * future: found while the watch's clock ran ahead.) A place chosen by hand never is. The zone's new name is no other
         * zone: a watch in Kyiv has "Europe/Kiev" until an update, or its phone, brings "Europe/Kyiv".
         */
        fun due(place: SetupPlace, zoneId: String, now: Long): Boolean = place.fromGps &&
            (!KnownZones.same(place.zoneId, zoneId) || place.fixedAtEpochMs.let { it == null || kotlin.math.abs(now - it) > DAY_MS })

        /**
         * What is asked of the fused provider, in turn: (priority, seconds). City-level accuracy is plenty for prayer
         * times (a minute is roughly 25 km east–west) and saves battery, so the balanced request comes first: it
         * answers at once with a recent position or the phone's. 0.32: a balanced request does not turn the watch's
         * own GPS on: on a Wear OS 6 emulator with no phone, "Use my location" always ended in "No location yet", and
         * found its place the moment GPS was asked for (a watch away from its phone and Wi-Fi is in the same position).
         * Where the watch has GPS, it is then asked for once, for at most 45 s.
         */
        internal fun attempts(hasGps: Boolean): List<Pair<Int, Long>> =
            if (hasGps) listOf(Priority.PRIORITY_BALANCED_POWER_ACCURACY to 15L, Priority.PRIORITY_HIGH_ACCURACY to 45L)
            else listOf(Priority.PRIORITY_BALANCED_POWER_ACCURACY to 45L)
    }

    /**
     * Android's own location service. After Google's gave nothing: a fix Android remembers from the last hour, as
     * before. On a watch without Google Play services ([fresh]): a fresh fix from Android's own providers (the first
     * to answer), then a remembered one.
     * (0.33: until now only a remembered fix was looked for, so such a watch found its place only by luck.)
     */
    private suspend fun platform(fresh: Boolean, oldestMs: Long): Location? = runCatching {
        if (fresh) PlatformLocation.current(context, precise(), timeoutMs = if (hasGps) 45_000L else 20_000L, lastKnownMaxAgeMs = oldestMs)
        else PlatformLocation.lastKnown(context, oldestMs)
    }.getOrNull()

    /**
     * Names a position with the offline gazetteer; falls back to coordinates rather than inventing a name.
     * (25 December 2026: the list's 44 000 places are gone through off the main thread.)
     */
    suspend fun describe(point: GeoPoint, precise: Boolean): SetupPlace = withContext(Dispatchers.Default) {
        val gaz = runCatching { gazetteer.get().nearest(point, 30.0, specific = precise) }.getOrNull()
        val near = Places.nearest(point)
        val en = gaz?.let { PlaceNaming.label(it, false)?.primary } ?: "%.3f, %.3f".format(java.util.Locale.ROOT, point.latitude, point.longitude)
        // (0.35) The place's Arabic name, else the larger town around it in Arabic (its parent, in the script the user
        // reads); never its Latin name in the Arabic slot (until 0.34: the Arabic watch showed "Al Barsha First").
        val ar = gaz?.let { PlaceNaming.label(it, true)?.primary }
            ?: gaz?.let { runCatching { gazetteer.get().nearest(point, 30.0, specific = false) }.getOrNull() }?.let { PlaceNaming.label(it, true)?.primary }
        val elevation = if (point.elevationM != 0.0) point.elevationM else gaz?.point?.elevationM ?: 0.0
        SetupPlace(
            point = GeoPoint(point.latitude, point.longitude, elevation),
            zoneId = ZoneId.systemDefault().id,
            nameEn = en,
            nameAr = ar,
            // The country chooses the authority: when no town is within 30 km, the nearest town within 300 km gives it.
            countryCode = gaz?.countryCode ?: runCatching { gazetteer.get().nearest(point, 300.0, specific = true) }.getOrNull()?.countryCode
                ?: near.countryCode.takeIf { Places.distanceKm(near.point, point) < 150 },
            regionCode = gaz?.region ?: near.region.takeIf { Places.distanceKm(near.point, point) < 40 },
            fromGps = true,
            fixedAtEpochMs = System.currentTimeMillis(),
            // (21 December 2026) Where the town is one of the bundled places, its names in every language.
            names = Places.namesFor(gaz?.let { PlaceNaming.label(it, false)?.primary }, gaz?.countryCode),
        )
    }
}
