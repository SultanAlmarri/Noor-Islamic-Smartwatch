package com.noor.app.data

import com.noor.shared.geo.GazetteerStore
import com.noor.shared.location.PlatformLocation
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
import com.noor.prayer.geo.Flags
import com.noor.prayer.geo.Gazetteer
import com.noor.prayer.geo.PlaceLabel
import com.noor.prayer.geo.PlaceNaming
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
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

/** (0.34) How old a position may be and still be "now" for the locate button: a few seconds (another app's, just taken). */
internal const val FRESH_MS = 10_000L

/** Whether a position taken at [fixNanos] (Android's elapsed real time) is a fresh one at [nowNanos]; one without that time is taken as fresh. */
internal fun isFresh(fixNanos: Long, nowNanos: Long, maxAgeMs: Long = 60_000L): Boolean =
    fixNanos <= 0L || nowNanos - fixNanos <= maxAgeMs * 1_000_000L

/**
 * (0.34) Whether a fix saved at [saved] must be kept over one taken at [incoming]: it is newer, and recent (within ten
 * minutes of [now], so that a phone's clock set back can never stop the place from following).
 */
internal fun keepsNewer(saved: Long, incoming: Long, now: Long = System.currentTimeMillis()): Boolean =
    saved > incoming && saved <= now && now - saved < 10 * 60_000L

class LocationRepository(
    private val context: Context,
    private val settings: SettingsRepository,
    private val gazetteer: GazetteerStore,
    /** The offline time-zone map, whose zone at a position also gives its country when nothing names the place. */
    private val world: WorldStore? = null,
) : Relocator.Source {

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
        // (0.32 bug hunt) Without Google Play services (some phones, e.g. Huawei's) the fused client has nothing:
        // "Use my current location" then did nothing at all, silently. Android's own location service is asked.
        // (0.33) And it is asked at once there, without first trying Google's (PlayServices says why).
        val fix = (if (PlayServices.available(context)) fusedFix(precise) else null) ?: platformFix(precise)
        if (fix == null) return Result.Unavailable

        val point = GeoPoint(fix.latitude, fix.longitude, if (fix.hasAltitude()) fix.altitude else 0.0)
        // (0.32 bug hunt) A last-known fix keeps its own time: saved as "now", an hours-old fix (another city's, after
        // a flight) looked fresh, and the home screen did not look again for 30 minutes.
        val known = describe(point, precise, settings.current().lastLocation, fixedAt = fixTime(fix.time))
        // (0.34) Never over a newer fix: the home screen's locate button may have saved one while this waited (opened
        // after a flight, the app's own refresh fell back on a remembered fix of the city left behind, and put it back
        // over the fresh one the button had just found).
        settings.current().lastLocation?.let { saved -> if (keepsNewer(saved.fixedAtEpochMs, known.fixedAtEpochMs)) return Result.Updated(saved) }
        settings.saveLocation(known)
        return Result.Updated(known)
    }

    // (0.34) The home screen's locate button ([Relocator]): a position taken now, never a remembered one.

    override fun permitted(): Boolean = hasForegroundPermission()

    override fun servicesOn(): Boolean = runCatching {
        (context.getSystemService(Context.LOCATION_SERVICE) as? android.location.LocationManager)?.let { androidx.core.location.LocationManagerCompat.isLocationEnabled(it) }
    }.getOrNull() ?: true

    @SuppressLint("MissingPermission")
    override suspend fun freshFix(timeoutMs: Long): Relocator.Fix? {
        if (!hasForegroundPermission()) return null
        val precise = hasPrecise()
        val start = android.os.SystemClock.elapsedRealtime()
        // Google's provider where it is there; Android's own for what time is left (a phone without Google Play
        // services, or Google's gave nothing).
        val fused = if (PlayServices.available(context)) fusedFresh(precise, timeoutMs) else null
        val left = timeoutMs - (android.os.SystemClock.elapsedRealtime() - start)
        val fix = fused ?: if (left >= 2_000L) runCatching {
            PlatformLocation.current(context, precise, timeoutMs = left, lastKnownMaxAgeMs = FRESH_MS)
        }.getOrNull() else null
        if (fix == null || !isFresh(fix.elapsedRealtimeNanos, android.os.SystemClock.elapsedRealtimeNanos())) return null
        return Relocator.Fix(GeoPoint(fix.latitude, fix.longitude, if (fix.hasAltitude()) fix.altitude else 0.0), precise, fixTime(fix.time))
    }

    override suspend fun describe(fix: Relocator.Fix, previous: KnownLocation?): KnownLocation =
        describe(fix.point, fix.precise, previous, fixedAt = fix.atEpochMs)

    /** Google's fused provider, a position taken now (no older than [FRESH_MS]); never its last one. */
    @SuppressLint("MissingPermission")
    private suspend fun fusedFresh(precise: Boolean, timeoutMs: Long): android.location.Location? = runCatching {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder()
            .setPriority(if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(FRESH_MS)
            .setDurationMillis(timeoutMs)
            .build()
        try {
            withTimeoutOrNull(timeoutMs) { runCatching { client.getCurrentLocation(request, cts.token).await() }.getOrNull() }
        } finally { cts.cancel() }
    }.getOrNull()

    /** Google's fused provider: a fresh fix, else its last one. Null when it has none or cannot be reached. */
    @SuppressLint("MissingPermission")
    private suspend fun fusedFix(precise: Boolean): android.location.Location? = runCatching {
        val client = LocationServices.getFusedLocationProviderClient(context)
        val cts = CancellationTokenSource()
        val request = CurrentLocationRequest.Builder()
            .setPriority(if (precise) Priority.PRIORITY_HIGH_ACCURACY else Priority.PRIORITY_BALANCED_POWER_ACCURACY)
            .setMaxUpdateAgeMillis(2 * 60_000L)
            .setDurationMillis(20_000L)
            .build()
        try {
            withTimeoutOrNull(25_000) {
                runCatching { client.getCurrentLocation(request, cts.token).await() }.getOrNull()
            } ?: runCatching { client.lastLocation.await() }.getOrNull()
        } finally { cts.cancel() }
    }.getOrNull()

    /**
     * Android's own location service, for a phone without Google Play services: a fresh fix from whichever of its
     * providers answers first, else the newest fix it remembers. Null if it has none.
     * (0.33: until now a fresh fix was asked for on Android 11 and later only, and of one provider only, GPS first:
     * Huawei's phones without Google on Android 10 got a remembered fix or nothing, and indoors GPS used up the wait.)
     */
    private suspend fun platformFix(precise: Boolean): android.location.Location? =
        runCatching { PlatformLocation.current(context, precise) }.getOrNull()

    /** (0.35) The language the app is shown in: the one chosen in Minhad, else the phone's. */
    suspend fun uiLang(): Lang = Langs.of(settings.current().language.tag, android.content.res.Resources.getSystem().configuration.locales[0])

    /**
     * Names a position, reusing the previous name when the user has not moved meaningfully.
     *
     * (0.35, the owner: "even though I have the app language set in Arabic, the area that I'm in is still displayed in
     * English") Each language's name is kept only if it is written in that language's script ([PlaceScript]); a name
     * the geocoder did not give in a language is taken from the offline list on its own (until 0.34 only when the
     * English one was missing too); a reused name missing in the app's language is looked up again.
     *
     * (25 December 2026) A border may lie between the last position and this one, however close they are ([border]): the
     * place is then asked for again, and is the same only if the answer has it in the same country and emirate. Until then
     * Johor Bahru, 1.9 km from Woodlands, kept Singapore's name and times, and Sharjah and Dubai each other's.
     */
    suspend fun describe(point: GeoPoint, precise: Boolean, previous: KnownLocation?, fixedAt: Long = System.currentTimeMillis()): KnownLocation {
        val now = fixedAt
        val ui = uiLang()
        val reuseKm = if (precise) 0.3 else 3.0
        var english: Address? = null
        if (previous != null && previous.placeName != null && previous.precise == precise &&
            Gazetteer.distanceKm(previous.point, point) <= reuseKm
        ) {
            // (Not moved, but for the phone's own wavering: nothing to look into, and the point stays, so that many such
            // steps do not add up to a way over a border.)
            val still = Gazetteer.distanceKm(previous.point, point) < 0.05
            val border = if (still) Border.NONE else border(previous, point)
            if (border != Border.NONE) english = reverseGeocode(point, Langs.EN.locale())
            val here = english?.takeIf { it.countryCode != null }
            val same = when {
                border == Border.NONE -> true
                // The answer decides, not the nearest name: someone living beside a border stays where they are.
                here != null -> !differs(previous, here.countryCode, if (here.adminArea != null) regionCode(here) else previous.regionCode)
                // No answer (no network over there): the offline data alone, where all of it has the same other country.
                else -> border != Border.CROSSED
            }
            if (same) {
                val kept = previous.copy(zoneId = ZoneId.systemDefault().id, fixedAtEpochMs = now,
                    // (Not known which side: the next way is measured from the same point, so that no border is passed unseen.)
                    point = if (still || (border != Border.NONE && here == null)) previous.point else point,
                    countryCode = previous.countryCode ?: offlineCountry(point))
                // (0.35) Until 0.34 a missing Arabic name was carried forward for as long as the user stayed put.
                return if (kept.nameIn(ui) != null) kept else complete(kept, ui)
            }
        }

        // (0.33) The names at once, not one after the other: the same answers, in a fraction of the wait (each may wait
        // up to 8 s for the geocoder; offline or on a slow network a new place waited for each in turn).
        val langs = linkedSetOf(Langs.EN, Langs.AR, ui).toList()
        val answers = kotlinx.coroutines.coroutineScope {
            langs.map { l -> async { english?.takeIf { l == Langs.EN } ?: reverseGeocode(point, l.locale()) } }.map { it.await() }
        }
        val byLang = langs.zip(answers).toMap()
        val labels = byLang.mapValues { (l, a) -> a?.let { PlaceNaming.label(it.parts(), precise, l) } }
        val off = offline(point, precise)
        val label = labels[Langs.EN] ?: off?.en
        // The offline list's Arabic name only where it names the same place as the English one (never another place's
        // Arabic name beside this one's English: the owner's rule, its own name in the language or the English one).
        val labelAr = labels[Langs.AR] ?: off?.ar?.takeIf { off.isPlaceOf(label) }
        val names = HashMap<String, PlaceName>()
        if (ui != Langs.EN && ui != Langs.AR) (labels[ui]?.let { PlaceName(it.primary, it.context) } ?: off?.names?.get(ui.tag))?.let { names[ui.tag] = it }

        val near = Places.nearest(point)
        // The country chooses the prayer-time authority (Authorities.forPlace), so it must be right wherever the user
        // travels, also offline: the geocoder; else the offline time-zone map, whose zones follow each country's
        // border (ZoneCountries); else the nearest town of the gazetteer; else a bundled city within 150 km.
        // (0.18 review: a gazetteer town within 5 km comes before the map, whose simplified borders can put the other
        // half of a twin border town, Al Ain and Al Buraimi say, in the wrong country.)
        val geo = byLang[Langs.EN] ?: answers.firstOrNull { it?.countryCode != null }
        val country = geo?.countryCode ?: off?.countryCloseBy ?: offlineCountry(point) ?: off?.countryCode
            ?: near.countryCode.takeIf { Places.distanceKm(near.point, point) < 150 }
        val region = regionCode(geo) ?: off?.region ?: near.region.takeIf { near.countryCode == country && Places.distanceKm(near.point, point) < 40 }
        return KnownLocation(
            point = point, zoneId = ZoneId.systemDefault().id,
            placeName = label?.primary, countryCode = country, regionCode = region, fixedAtEpochMs = now,
            placeNameAr = labelAr?.primary, placeContext = label?.context, placeContextAr = labelAr?.context, precise = precise,
            names = names,
        )
    }

    /**
     * (0.35) [k] with its name in [lang] added where it has none: the geocoder asked in that language, else the offline
     * list. Unchanged when neither knows one (the screens then show the English name: a name is never made up).
     */
    suspend fun complete(k: KnownLocation, lang: Lang): KnownLocation {
        if (k.nameIn(lang) != null) return k
        val a = reverseGeocode(k.point, lang.locale(), timeoutMs = 5_000)
        val found = a?.let { PlaceNaming.label(it.parts(), k.precise, lang) } ?: offline(k.point, k.precise)?.takeIf { o ->
            lang == Langs.EN || k.placeName == null || o.isPlaceOf(PlaceLabel(k.placeName, null))
        }?.let { o ->
            when (lang) { Langs.EN -> o.en; Langs.AR -> o.ar; else -> o.names[lang.tag]?.let { PlaceLabel(it.name, it.context) } }
        } ?: return k
        return when (lang) {
            Langs.EN -> k.copy(placeName = found.primary, placeContext = found.context)
            Langs.AR -> k.copy(placeNameAr = found.primary, placeContextAr = found.context)
            else -> k.copy(names = k.names + (lang.tag to PlaceName(found.primary, found.context)))
        }
    }

    /**
     * (0.35) After the app's language changes: the saved places (the automatic one and the one chosen by hand) named in
     * [lang] where they have no name in it yet. Until 0.34 nothing was looked up again: a place named while the app was
     * in English stayed English in Arabic.
     */
    suspend fun nameIn(lang: Lang) {
        val s = settings.current()
        s.lastLocation?.let { l -> complete(l, lang).takeIf { it != l }?.let { settings.renameLocation(l, it) } }
        s.manualPlace?.let { m -> complete(m, lang).takeIf { it != m }?.let { settings.renameManualPlace(m, it) } }
    }

    /** What the offline data says of a point: its names (in every language it has), country and region. */
    internal class Offline(
        val en: PlaceLabel?, val ar: PlaceLabel?, val names: Map<String, PlaceName>,
        val countryCode: String?, val countryCloseBy: String?, val region: String?,
    ) {
        /** (0.35) True if this is the place [label] names (or [label] is null): its other names may stand beside it. */
        fun isPlaceOf(label: PlaceLabel?): Boolean =
            label == null || en == null || Gazetteer.fold(label.primary) == Gazetteer.fold(en.primary)
    }

    /**
     * The offline gazetteer's place for [point] (offline, at least the town or city the user is in): its English name
     * and its Arabic one where GeoNames has one (never a Latin name in the Arabic slot; never the larger town's Arabic
     * name in its place: the screens then show the English name, the owner's rule).
     */
    private suspend fun offline(point: GeoPoint, precise: Boolean): Offline? = withContext(Dispatchers.Default) {
        val g = runCatching { gazetteer.get() }.getOrNull() ?: return@withContext null
        // (25 December 2026) A place of the country the position is in, by the zone map, not one from over the border that
        // happens to be nearer; unless the map does not have the nearest place itself in its own country (Hanoi's zone is
        // Bangkok's there).
        val closest = g.nearest(point, 30.0, specific = true) ?: return@withContext null
        val country = offlineCountry(point).takeIf { offlineCountry(closest.point) == closest.countryCode }
        val gaz = g.nearest(point, 30.0, specific = precise, country = country) ?: return@withContext null
        Offline(PlaceNaming.label(gaz, false), PlaceNaming.label(gaz, true), emptyMap(), gaz.countryCode,
            gaz.countryCode.takeIf { Gazetteer.distanceKm(gaz.point, point) <= 5.0 }, gaz.region)
    }

    /** What the offline data says of the way from a named place to a point close by ([border]). */
    private enum class Border { NONE, POSSIBLE, CROSSED }

    /**
     * (25 December 2026) Whether [point] may lie in another country (or, in the Emirates, on the other side of Dubai's
     * border) than [previous], the place named a little way off: the nearest place of the offline list is another
     * country's or emirate's, or the zone map changes to another country on the way (POSSIBLE); or both, and to the same
     * country (CROSSED). NONE: no border known there, and nothing needs to be asked.
     */
    private suspend fun border(previous: KnownLocation, point: GeoPoint): Border = withContext(Dispatchers.Default) {
        val cc = previous.countryCode ?: return@withContext Border.NONE
        val near = runCatching { gazetteer.get() }.getOrNull()?.nearest(point, 30.0, specific = true)
        val zone = offlineCountry(point)
        val listOver = near != null && differs(previous, near.countryCode, near.region)
        val mapOver = zone != null && Flags.displayCountry(zone) != Flags.displayCountry(cc) && zone != offlineCountry(previous.point)
        when {
            mapOver && near != null && Flags.displayCountry(near.countryCode) == Flags.displayCountry(zone) -> Border.CROSSED
            listOver || mapOver -> Border.POSSIBLE
            else -> Border.NONE
        }
    }

    /** True if [country] and [region] are another country than [k]'s, or the other side of the emirate of Dubai's border. */
    private fun differs(k: KnownLocation, country: String?, region: String?): Boolean =
        Flags.displayCountry(country) != Flags.displayCountry(k.countryCode) ||
            (k.countryCode == "AE" && (region == Authorities.DUBAI_REGION) != (k.regionCode == Authorities.DUBAI_REGION))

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

    private fun Lang.locale(): Locale = Locale.forLanguageTag(if (this == Langs.IN) "id" else tag)

    /** For tests (0.35): what the geocoder answers, by language (null: Android's own geocoder). */
    internal var geocoderForTest: (suspend (GeoPoint, Locale) -> Address?)? = null

    private suspend fun reverseGeocode(p: GeoPoint, locale: Locale, timeoutMs: Long = 8_000): Address? = withContext(Dispatchers.IO) {
        geocoderForTest?.let { return@withContext it(p, locale) }
        if (!Geocoder.isPresent()) return@withContext null
        val geocoder = Geocoder(context, locale)
        withTimeoutOrNull(timeoutMs) {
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
