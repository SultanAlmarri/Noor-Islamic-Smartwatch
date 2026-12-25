package com.noor.app.ui.location

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.app.data.FoundPlace
import com.noor.app.data.LocationMode
import com.noor.app.data.PickedPlace
import com.noor.app.data.PrayerProvider
import com.noor.app.data.Relocator
import com.noor.app.data.ResolvedPlace
import com.noor.app.data.WorldStore
import com.noor.prayer.GeoPoint
import com.noor.prayer.PrayerDay
import com.noor.prayer.geo.Coordinates
import com.noor.prayer.geo.PlaceSpellings
import com.noor.prayer.geo.WorldPlaces
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

/** What the search box finds: the offline list at once, the phone's geocoder a moment later, and typed coordinates. */
data class SearchState(
    val query: String = "",
    val coordinates: GeoPoint? = null,
    val offline: List<WorldPlaces.Place> = emptyList(),
    val online: List<FoundPlace> = emptyList(),
    val searchingOnline: Boolean = false,
)

/**
 * A place about to be chosen, with what its times will be (computed exactly as the app will compute them). [city]: for
 * a point (the map, coordinates) that took its name from a district of the offline list, the city that district is in,
 * so the confirmation leads with the city and gives the district under it (0.25, second review: the Kaaba's coordinates
 * were titled "Ḩārat al Bāb wa ash Shāmīyah"). Display only: what is saved is [picked], as before.
 */
data class Preview(val picked: PickedPlace, val day: PrayerDay?, val official: Boolean, val methodEn: String, val methodAr: String,
                   val city: WorldPlaces.Place? = null, val asrCalculated: Boolean = false, val zoom: Double = POINT_ZOOM)

/** The satellite picture's zoom for a point put on the map or typed in: the very place, street by street. */
internal const val POINT_ZOOM = 15.5

/**
 * (Polish hunt, 16 December 2026, seen on the emulator) The zoom the confirmation's satellite picture opens at for a
 * place picked from the list. It always opened at street level ([POINT_ZOOM]), so "Dubai" showed a motorway junction
 * near Wadi Al Safa (the list's point for the city, from GeoNames, which the prayer times are worked out for): a city
 * now shows the city around its point, some 35 km across for a city of a million or more, a district its streets.
 */
internal fun confirmZoom(p: WorldPlaces.Place): Double = when {
    p.neighbourhood -> 13.5
    p.population >= 1_000_000 -> 10.5
    p.population >= 100_000 -> 11.5
    else -> 12.5
}

class LocationViewModel(app: Application) : AndroidViewModel(app) {
    private val container = (app as NoorApplication).container
    val store = container.world
    val settings: StateFlow<AppSettings?> = container.settings.settings.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    val world = MutableStateFlow<WorldPlaces?>(null)
    val search = MutableStateFlow(SearchState())
    val preview = MutableStateFlow<Preview?>(null)
    /** True while a picked place is being named or its times computed. */
    val resolving = MutableStateFlow(false)

    init { viewModelScope.launch { world.value = store.places() } }

    private var searchJob: Job? = null

    fun setQuery(q: String, arabic: Boolean) {
        search.value = search.value.copy(query = q, coordinates = Coordinates.parse(q))
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            delay(120)
            val w = world.value ?: store.places().also { world.value = it }
            val offline = withContext(Dispatchers.Default) { w.search(q, 60, store.countryNames(lang())).also { onOfflineSearch?.invoke(q) } }
            search.value = search.value.copy(offline = offline, online = emptyList(), searchingOnline = q.trim().length >= 3 && search.value.coordinates == null)
            if (q.trim().length < 3 || search.value.coordinates != null) return@launch
            delay(650)
            val online = com.noor.app.util.orNull { store.searchOnline(q, arabic, lang()) }.orEmpty()
            // Online results that are the same place as an offline one (within 1 km, same name) are not repeated.
            // (0.32 bug hunt: in Arabic too. The geocoder then names the place in Arabic, which never equalled the offline
            // list's English name, and the same city was listed twice.)
            val fresh = tellApart(online, offline, arabic, lang()).filter { o -> offline.none { sameName(it, o.title) && com.noor.prayer.geo.Gazetteer.distanceKm(it.point, o.point) < 1.0 } }
            search.value = search.value.copy(online = fresh, searchingOnline = false)
        }
    }

    fun pick(p: WorldPlaces.Place) = resolve(pinned = false, zoom = confirmZoom(p)) { store.picked(p) }

    internal companion object {
        /** Two places of one name nearer than this are one place to a person looking for it. */
        private const val SAME_PLACE_KM = 50.0

        /**
         * (25 December 2026) [online] without rows that read the same ("Abu Dhabi, United Arab Emirates" three times, and
         * nothing told the three apart): the one nearest a place of that name in the offline list stays, or the first where
         * the list has none; and none of them where a row of the offline list itself reads so ([readsTheSame]). Places of the
         * same words in two districts, or more than [SAME_PLACE_KM] apart, are two places: each stays, with the district it
         * lies in where the answer names one.
         */
        fun tellApart(online: List<FoundPlace>, offline: List<WorldPlaces.Place>, arabic: Boolean, lang: com.noor.prayer.text.Lang): List<FoundPlace> =
            online.groupBy { Triple(it.title, it.subtitle, it.countryCode) }.values.flatMap { same ->
                val listed = offline.filter { readsTheSame(it, same[0], lang) }
                if (same.size == 1 && listed.isEmpty()) return@flatMap same
                val named = offline.filter { sameName(it, same[0].title) }
                val nearest = same.minBy { f -> named.minOfOrNull { com.noor.prayer.geo.Gazetteer.distanceKm(it.point, f.point) } ?: 0.0 }
                val kept = ArrayList<FoundPlace>()
                fun near(a: GeoPoint, b: GeoPoint) = com.noor.prayer.geo.Gazetteer.distanceKm(a, b) <= SAME_PLACE_KM
                for (f in listOf(nearest) + same) {
                    if (f.area == null && listed.any { near(it.point, f.point) }) continue
                    if (kept.none { it.area == f.area && near(it.point, f.point) }) kept += f
                }
                if (kept.size == 1 && listed.isEmpty()) kept
                else kept.map { f -> if (f.area == null) f else f.copy(subtitle = listOfNotNull(f.area, f.subtitle).joinToString(if (arabic) "، " else ", ")) }
            }

        /**
         * Whether the row of [p] in the offline list tells all that the online result [o] does: its name, and every region
         * and country named under it. (Not for a neighbourhood: its row says that it is one.)
         */
        private fun readsTheSame(p: WorldPlaces.Place, o: FoundPlace, lang: com.noor.prayer.text.Lang): Boolean {
            if (p.neighbourhood || !sameName(p, o.title)) return false
            val said = (listOfNotNull(p.regionName, p.regionNameAr, p.regionNameIn(lang), PlaceText.en(p.regionName, p.countryCode)) +
                listOf(lang, com.noor.prayer.text.Langs.EN, com.noor.prayer.text.Langs.AR).map { WorldStore.countryName(p.countryCode, it) }).map(WorldPlaces::fold)
            return o.subtitle.orEmpty().split(',', '،').map { WorldPlaces.fold(it.trim()) }.all { it.isEmpty() || it in said }
        }

        /** For tests (0.33): told of each search of the offline list as it ends, on the thread that ran it. */
        @Volatile var onOfflineSearch: ((String) -> Unit)? = null

        /**
         * Whether an online result titled [title] names [p] (its English or Arabic name, folded as the search folds, or
         * another usual spelling of it: "Mecca" online is the list's "Makkah").
         */
        fun sameName(p: WorldPlaces.Place, title: String): Boolean {
            val t = WorldPlaces.fold(title.trim())
            return WorldPlaces.fold(p.name) == t || p.nameAr?.let { WorldPlaces.fold(it) == t } == true ||
                PlaceSpellings.searchKey(title) in PlaceSpellings.of(p.countryCode, p.name)
        }
    }
    fun pin(point: GeoPoint, title: String? = null) = resolve(pinned = title == null) { store.pinned(point, title, lang()) }

    /** (0.35) The language the app is shown in (names are asked for in it). */
    private fun lang(): com.noor.prayer.text.Lang =
        com.noor.prayer.text.Langs.of(settings.value?.language?.tag, android.content.res.Resources.getSystem().configuration.locales[0])

    private var resolveJob: Job? = null

    /**
     * Only the place asked for last is resolved (0.14): an earlier one still being named (a slow geocoder) is given up,
     * so it can no longer arrive late and put itself under the confirmation of the place chosen after it.
     */
    private fun resolve(pinned: Boolean, zoom: Double = POINT_ZOOM, block: suspend () -> PickedPlace) {
        resolveJob?.cancel()
        resolveJob = viewModelScope.launch {
            resolving.value = true
            preview.value = null
            try {
                val picked = block()
                preview.value = previewOf(picked).let { if (pinned) it.copy(city = cityOfDistrict(picked)) else it }.copy(zoom = zoom)
            } finally {
                if (resolveJob == coroutineContext[Job]) resolving.value = false
            }
        }
    }

    private suspend fun previewOf(p: PickedPlace): Preview = withContext(Dispatchers.Default) {
        val s = settings.value ?: container.settings.current()
        val place = ResolvedPlace(p.point, ZoneId.of(p.zoneId), p.nameEn, p.nameAr, false, p.countryCode, p.regionCode, null, p.contextEn, p.contextAr, true)
        val profile = PrayerProvider.profile(s, place)
        val auth = PrayerProvider.authority(s, place)
        val day = runCatching { PrayerProvider.resolve(LocalDate.now(place.zone), place, profile, s, container.timetables) }.getOrNull()
        Preview(p, day?.day, day?.official == true, auth?.nameEn ?: profile.nameEn, auth?.nameAr ?: profile.nameAr, asrCalculated = day?.asrCalculated == true)
    }

    /**
     * The city of a pinned point named after a district of the offline list (the name [WorldStore.pinned] gives when
     * the phone's geocoder has none): the district must be the very place nearest the point, as it was when named.
     */
    private suspend fun cityOfDistrict(p: PickedPlace): WorldPlaces.Place? = withContext(Dispatchers.Default) {
        val w = world.value ?: store.places()
        val district = w.nearest(p.point, 25.0)?.takeIf { it.neighbourhood && it.name == p.nameEn } ?: return@withContext null
        w.cityOf(p.point, district.countryCode)?.takeIf { it.row != district.row && it.name != district.name }
    }

    fun clearPreview() { resolveJob?.cancel(); preview.value = null }

    fun save(p: PickedPlace, done: () -> Unit) = viewModelScope.launch {
        container.settings.setManualPlace(p.toKnown())
        done()
    }

    fun hasLocationPermission() = container.location.hasForegroundPermission()
    /** (0.35 bug hunt) Whether the phone's location is switched on (off: "Use my current location" could find nothing). */
    fun locationServicesOn() = container.location.servicesOn()
    /** (25 December 2026) True while a position is looked for, and the answer to this page's own search ([useAutomatic]). */
    val locating: StateFlow<Boolean> = container.relocator.running
    val located: StateFlow<Relocator.Event?> = container.relocator.last.map { e -> e?.takeIf { it.asker == Relocator.Asker.PLACE } }
        // (26 December 2026) Followed all along: an answer long gone stood here again for the first frame on coming back.
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    /**
     * The place follows the phone from now on; [done] closes the page.
     *
     * (25 December 2026) A place chosen by hand stays, with its times and its alarms, until the phone's position is
     * there, and then gives way in one step, as at the home screen's locate button ([Relocator]). Until now the place
     * was automatic at once and the position looked for afterwards: with none ever saved the place was gone and every
     * alarm with it, until one came (indoors: perhaps never); with an old one saved, the times and the alarms were
     * meanwhile those of a city left long ago. The page stays while it looks, and says when nothing was found.
     *
     * With no place yet there is nothing to lose: automatic at once, and the first position arrives in the background
     * (the home screen shows it when it comes).
     *
     * One at a time: a touch while the page's last one is not finished starts nothing new. (Two quick touches both waited
     * for the one search, and both closed the page.)
     */
    fun useAutomatic(done: () -> Unit): Job = ownSearch?.takeIf { it.isActive } ?: viewModelScope.launch {
        // (Bug hunt, 10 December 2026) With the phone's location off, nothing could be found: the times, Qibla and alarms
        // quietly moved to the last saved position (or "Set location"). Android's location page is opened instead, and
        // the chosen place stays until the person comes back with location on.
        if (!locationServicesOn()) {
            runCatching { getApplication<Application>().startActivity(android.content.Intent(android.provider.Settings.ACTION_LOCATION_SOURCE_SETTINGS).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK)) }
            return@launch
        }
        val before = container.settings.current()
        if (before.locationMode == LocationMode.MANUAL && PrayerProvider.place(before) != null) {
            // (In the app's own scope: it is found and saved even if the page is left meanwhile.)
            container.scope.launch { runCatching { container.relocator.run(Relocator.Asker.PLACE) } }.join()
            // (A search already begun elsewhere, by the home screen's button, does the same and is waited for.)
            container.relocator.running.first { !it }
            if (container.settings.current().locationMode == LocationMode.AUTO) done()
            return@launch
        }
        container.settings.setLocationMode(LocationMode.AUTO)
        container.scope.launch { runCatching { container.location.refresh() } }
        done()
    }.also { ownSearch = it }
    private var ownSearch: Job? = null

    /**
     * The phone's last known position, for the map's "my location" (null without permission or a fix). (0.33 bug hunt:
     * Google's location service only, until 0.32: on a phone without Google Play services, or when it had no last
     * position, the button did nothing. Then Android's own last-known positions, then the last automatic fix Minhad
     * saved. Nothing new is asked of the GPS: as before, only what the phone already knows.)
     */
    @Suppress("MissingPermission")
    suspend fun lastPosition(): GeoPoint? {
        if (!container.location.hasForegroundPermission()) return null
        val app = getApplication<Application>()
        // (0.33) Google's service only where it is there (a phone without Google Play services: Android's own).
        val fused = if (com.noor.app.data.PlayServices.available(app)) runCatching {
            kotlinx.coroutines.withTimeoutOrNull(3_000) {
                com.google.android.gms.location.LocationServices.getFusedLocationProviderClient(app).lastLocation.await()
            }
        }.getOrNull() else null
        val l = fused ?: withContext(Dispatchers.IO) { com.noor.shared.location.PlatformLocation.lastKnown(app) }
        return l?.let { GeoPoint(it.latitude, it.longitude) } ?: container.settings.current().lastLocation?.point
    }
}
