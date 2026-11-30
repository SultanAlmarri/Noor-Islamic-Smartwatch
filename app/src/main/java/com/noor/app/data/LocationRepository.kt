package com.noor.app.data

import com.noor.shared.geo.GazetteerStore
import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.location.Address
import android.location.Geocoder
import android.os.Build
import androidx.core.content.ContextCompat
import com.google.android.gms.location.CurrentLocationRequest
import com.google.android.gms.location.LocationServices
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.noor.prayer.GeoPoint
import com.noor.prayer.Places
import com.noor.prayer.authority.Authorities
import com.noor.prayer.geo.AddressParts
import com.noor.prayer.geo.Gazetteer
import com.noor.prayer.geo.PlaceNaming
import com.noor.prayer.geo.ZoneCountries
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Battery-conscious location: one fix on demand (no continuous tracking), the device's last fix as a fallback.
 *
 * Precision follows what the user granted: precise location → high-accuracy fix and the most specific name the
 * geocoder knows (neighbourhood/district); approximate → balanced-power fix and the town or city only.
 *
 * Names: Android's Geocoder (the platform service; no third-party account, nothing sent by Noor itself), in English
 * and Arabic, cached while the user stays within a few hundred metres (precise) or kilometres (approximate);
 * without network, the offline GeoNames gazetteer names the place. Nothing is invented: if neither knows a name,
 * coordinates are shown.
 */
/** When a fix was taken, for the record: its own time, never in the future, "now" if it has none. */
internal fun fixTime(fixTime: Long, now: Long = System.currentTimeMillis()): Long = if (fixTime <= 0L) now else minOf(fixTime, now)

class LocationRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    private val gazetteer: GazetteerStore,
    /** The offline time-zone map, whose zone at a position also gives its country when nothing names the place. */
    private val world: WorldStore? = null,
) {

    sealed interface Result {
        data class Updated(val location: KnownLocation) : Result
        data object NoPermission : Result
        data object Unavailable : Result
    }

    fun hasForegroundPermission(): Boolean = hasPrecise() ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasPrecise(): Boolean =
        ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

    fun hasBackgroundPermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

    @SuppressLint("MissingPermission")
    suspend fun refresh(): Result {
        if (!hasForegroundPermission()) return Result.NoPermission
        val precise = hasPrecise()
        val client = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder()
            .setPriority(if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(2 * 60_000L)
            .setDurationMillis(20_000L)
            .build()
        val fix = withTimeoutOrNull(25_000) {
            runCatching { client.getCurrentLocation(request, cts.token).await() }.getOrNull()
        } ?: runCatching { client.lastLocation.await() }.getOrNull()
            // (0.32 bug hunt) Without Google Play services (some phones, e.g. Huawei's) the fused client has nothing:
            // "Use my current location" then did nothing at all, silently. Android's own location service is asked.
            ?: platformFix(precise)
        cts.cancel()
        if (fix == null) return Result.Unavailable

        val point = GeoPoint(fix.latitude, fix.longitude, if (fix.hasAltitude()) fix.altitude else 0.0)
        // (0.32 bug hunt) A last-known fix keeps its own time: saved as "now", an hours-old fix (another city's, after
        // a flight) looked fresh, and the home screen did not look again for 30 minutes.
        val known = describe(point, precise, settings.current().lastLocation, fixedAt = fixTime(fix.time))
        settings.saveLocation(known)
        return Result.Updated(known)
    }

    /**
     * Android's own location service, for a phone without Google Play services: a fresh fix (Android 11+), else the
     * newest last-known fix of its providers. Null if it has none.
     */
    @SuppressLint("MissingPermission")
    private suspend fun platformFix(precise: Boolean): android.location.Location? = runCatching {
        val lm = context.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager ?: return null
        val providers = buildList {
            if (precise) add(android.location.LocationManager.GPS_PROVIDER)
            add(android.location.LocationManager.NETWORK_PROVIDER)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) add(android.location.LocationManager.FUSED_PROVIDER)
            add(android.location.LocationManager.PASSIVE_PROVIDER)
        }.filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        val fresh = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) providers.firstOrNull { it != android.location.LocationManager.PASSIVE_PROVIDER }?.let { provider ->
            withTimeoutOrNull(20_000) {
                suspendCancellableCoroutine<android.location.Location?> { cont ->
                    val cancel = android.os.CancellationSignal()
                    cont.invokeOnCancellation { cancel.cancel() }
                    lm.getCurrentLocation(provider, cancel, ContextCompat.getMainExecutor(context)) { if (cont.isActive) cont.resume(it) }
                }
            }
        } else null
        fresh ?: providers.mapNotNull { runCatching { lm.getLastKnownLocation(it) }.getOrNull() }.maxByOrNull { it.time }
    }.getOrNull()

    /** Names a position, reusing the previous name when the user has not moved meaningfully. */
    suspend fun describe(point: GeoPoint, precise: Boolean, previous: KnownLocation?, fixedAt: Long = System.currentTimeMillis()): KnownLocation {
        val now = fixedAt
        val reuseKm = if (precise) 0.3 else 3.0
        if (previous != null && previous.placeName != null && previous.precise == precise &&
            Gazetteer.distanceKm(previous.point, point) <= reuseKm
        ) return previous.copy(point = point, zoneId = ZoneId.systemDefault().id, fixedAtEpochMs = now,
            countryCode = previous.countryCode ?: offlineCountry(point))

        // (0.33) The two names at once, not one after the other: the same answers, in half the wait (each may wait up to
        // 8 s for the geocoder; offline or on a slow network a new place waited for both in turn).
        val (en, ar) = kotlinx.coroutines.coroutineScope {
            val enAsk = async { reverseGeocode(point, Locale.ENGLISH) }
            val arAsk = async { reverseGeocode(point, Locale.forLanguageTag("ar")) }
            enAsk.await() to arAsk.await()
        }
        var label = en?.let { PlaceNaming.label(it.parts(), precise) }
        var labelAr = ar?.let { PlaceNaming.label(it.parts(), precise) }
        val gaz = runCatching { gazetteer.get().nearest(point, 30.0, specific = precise) }.getOrNull()
        if (label == null && gaz != null) { label = PlaceNaming.label(gaz, false); labelAr = PlaceNaming.label(gaz, true) }

        val near = Places.nearest(point)
        // The country chooses the prayer-time authority (Authorities.forPlace), so it must be right wherever the user
        // travels, also offline: the geocoder; else the offline time-zone map, whose zones follow each country's
        // border (ZoneCountries); else the nearest town of the gazetteer; else a bundled city within 150 km.
        // (0.18 review: a gazetteer town within 5 km comes before the map, whose simplified borders can put the other
        // half of a twin border town, Al Ain and Al Buraimi say, in the wrong country.)
        val gazClose = gaz?.takeIf { Gazetteer.distanceKm(it.point, point) <= 5.0 }
        val country = en?.countryCode ?: gazClose?.countryCode ?: offlineCountry(point) ?: gaz?.countryCode
            ?: near.countryCode.takeIf { Places.distanceKm(near.point, point) < 150 }
        val region = regionCode(en) ?: gaz?.region ?: near.region.takeIf { Places.distanceKm(near.point, point) < 40 }
        return KnownLocation(
            point = point, zoneId = ZoneId.systemDefault().id,
            placeName = label?.primary, countryCode = country, regionCode = region, fixedAtEpochMs = now,
            placeNameAr = labelAr?.primary, placeContext = label?.context, placeContextAr = labelAr?.context, precise = precise,
        )
    }

    /** The country of the time zone at [p] on the offline map; null at sea or if the map cannot be read. */
    private suspend fun offlineCountry(p: GeoPoint): String? = world?.let { w ->
        runCatching { ZoneCountries.of(w.timeZones().zoneAt(p.latitude, p.longitude)) }.getOrNull()
    }

    private fun Address.parts() = AddressParts(subLocality, locality, subAdminArea, adminArea, countryCode, WorldStore.countryName(this))

    /** Dubai emirate is IACAD's jurisdiction; the English geocoder names its admin area "Dubai". */
    private fun regionCode(a: Address?): String? {
        val admin = a?.adminArea ?: return null
        return when {
            a.countryCode == "AE" && (admin.contains("Dubai", true) || admin.contains("دبي")) -> Authorities.DUBAI_REGION
            a.countryCode == "AE" -> "AE-OTHER"
            else -> null
        }
    }

    private suspend fun reverseGeocode(p: GeoPoint, locale: Locale): Address? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val geocoder = Geocoder(context, locale)
        withTimeoutOrNull(8_000) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                suspendCancellableCoroutine { cont ->
                    geocoder.getFromLocation(p.latitude, p.longitude, 1, object : Geocoder.GeocodeListener {
                        override fun onGeocode(addresses: MutableList<Address>) { if (cont.isActive) cont.resume(addresses.firstOrNull()) }
                        override fun onError(errorMessage: String?) { if (cont.isActive) cont.resume(null) }
                    })
                }
            } else {
                @Suppress("DEPRECATION")
                runCatching { geocoder.getFromLocation(p.latitude, p.longitude, 1)?.firstOrNull() }.getOrNull()
            }
        }
    }
}
