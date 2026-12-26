package com.noor.app.weather

import com.noor.prayer.GeoPoint
import com.noor.prayer.geo.Gazetteer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale

/**
 * (0.36, plan 036 places) A place added to the weather by the user, besides the place of the prayer times. Only for the
 * weather: it never changes the prayer times, the home screen, the sky, the map or the notification, which all follow
 * the prayer place. [zoneId] is the place's own time zone (the offline time-zone map's, as for a place chosen on the
 * Location page).
 */
data class SavedPlace(
    val id: String,
    val latitude: Double,
    val longitude: Double,
    val zoneId: String,
    val nameEn: String,
    val nameAr: String?,
    val countryCode: String?,
    val regionCode: String? = null,
    val contextEn: String? = null,
    val contextAr: String? = null,
) {
    val point: GeoPoint get() = GeoPoint(latitude, longitude)

    fun toJson(): JSONObject = JSONObject().put("id", id).put("lat", latitude).put("lon", longitude).put("zone", zoneId)
        .put("en", nameEn).put("ar", nameAr ?: "").put("cc", countryCode ?: "").put("region", regionCode ?: "")
        .put("ctxEn", contextEn ?: "").put("ctxAr", contextAr ?: "")

    companion object {
        fun idOf(latitude: Double, longitude: Double): String = String.format(Locale.ROOT, "p%.3f_%.3f", latitude, longitude)

        fun fromJson(o: JSONObject): SavedPlace = SavedPlace(
            o.getString("id"), o.getDouble("lat"), o.getDouble("lon"), o.getString("zone"), o.getString("en"),
            o.optString("ar").ifBlank { null }, o.optString("cc").ifBlank { null }, o.optString("region").ifBlank { null },
            o.optString("ctxEn").ifBlank { null }, o.optString("ctxAr").ifBlank { null },
        )
    }
}

/** One page of the weather: the prayer place (always the first, never removed) or a place the user added. */
sealed interface WeatherPlace {
    data object Prayer : WeatherPlace
    data class Extra(val place: SavedPlace) : WeatherPlace
}

/**
 * The rules of the list, without Android (tests check them): at most [MAX_PLACES] pages in all, the prayer place's
 * first; a place already in the list (within [SAME_KM]) is not added twice; the extra places keep the order the user
 * gives them.
 */
object SavedPlacesRules {
    /** The most pages the weather has: the prayer place and nine more. */
    const val MAX_PLACES = 10
    const val MAX_EXTRA = MAX_PLACES - 1
    /** Two places closer than this are the same place for the weather (its position is rounded to about 5 km). */
    const val SAME_KM = 5.0

    enum class Added { ADDED, ALREADY, FULL }

    fun add(list: List<SavedPlace>, p: SavedPlace): Pair<List<SavedPlace>, Added> = when {
        list.any { Gazetteer.distanceKm(it.point, p.point) < SAME_KM } -> list to Added.ALREADY
        list.size >= MAX_EXTRA -> list to Added.FULL
        else -> (list + p) to Added.ADDED
    }

    fun remove(list: List<SavedPlace>, id: String): List<SavedPlace> = list.filterNot { it.id == id }

    /** Moves the extra place [id] by [by] steps (negative: towards the front), never before the prayer place. */
    fun move(list: List<SavedPlace>, id: String, by: Int): List<SavedPlace> {
        val i = list.indexOfFirst { it.id == id }
        if (i < 0) return list
        val j = (i + by).coerceIn(0, list.size - 1)
        if (i == j) return list
        return list.toMutableList().apply { add(j, removeAt(i)) }
    }

    /**
     * The pages: the prayer place, then the extra places in their order. An extra place that is where the prayer place
     * now is (the prayer place moved there) is not shown twice; it stays in the list for when the prayer place moves on.
     */
    fun pages(list: List<SavedPlace>, prayerPoint: GeoPoint?): List<WeatherPlace> =
        listOf(WeatherPlace.Prayer) + list.take(MAX_EXTRA)
            .filter { prayerPoint == null || Gazetteer.distanceKm(it.point, prayerPoint) >= SAME_KM }
            .map { WeatherPlace.Extra(it) }

    fun encode(list: List<SavedPlace>): String = JSONObject().put("v", 1).put("places", JSONArray().apply { list.forEach { put(it.toJson()) } }).toString()

    fun decode(text: String): List<SavedPlace> {
        val a = JSONObject(text).optJSONArray("places") ?: return emptyList()
        return (0 until a.length()).mapNotNull { runCatching { SavedPlace.fromJson(a.getJSONObject(it)) }.getOrNull() }.take(MAX_EXTRA)
    }
}

/**
 * The user's extra weather places, kept in one small file on the phone (never sent anywhere; only the rounded position
 * of a place is sent to Open-Meteo, when its weather is looked at).
 */
class SavedPlacesStore(private val file: File) {
    private val _places = MutableStateFlow<List<SavedPlace>>(emptyList())
    val places: StateFlow<List<SavedPlace>> = _places
    private val lock = Mutex()
    @Volatile private var loaded = false

    suspend fun load() = lock.withLock { loadLocked() }

    private suspend fun loadLocked() {
        if (loaded) return
        _places.value = withContext(Dispatchers.IO) { runCatching { SavedPlacesRules.decode(file.readText()) }.getOrDefault(emptyList()) }
        loaded = true
    }

    suspend fun add(p: SavedPlace): SavedPlacesRules.Added = lock.withLock {
        loadLocked()
        val (next, result) = SavedPlacesRules.add(_places.value, p)
        if (result == SavedPlacesRules.Added.ADDED) save(next)
        result
    }

    suspend fun remove(id: String) = lock.withLock { loadLocked(); save(SavedPlacesRules.remove(_places.value, id)) }

    suspend fun move(id: String, by: Int) = lock.withLock { loadLocked(); save(SavedPlacesRules.move(_places.value, id, by)) }

    /** (26 December 2026) Each place with the names [change] gives it; its id, its point and its turn in the list stay. */
    suspend fun rename(change: (SavedPlace) -> SavedPlace) = lock.withLock {
        loadLocked()
        val next = _places.value.map { p -> change(p).let { p.copy(nameEn = it.nameEn, nameAr = it.nameAr) } }
        if (next != _places.value) save(next)
    }

    private suspend fun save(list: List<SavedPlace>) {
        // (25 December 2026: written first. Not taken by the disk, the list on the screen is the one that stands.)
        withContext(Dispatchers.IO) {
            file.parentFile?.mkdirs()
            val tmp = File(file.parentFile, file.name + ".tmp")
            tmp.writeText(SavedPlacesRules.encode(list))
            tmp.renameTo(file) || run { file.delete(); tmp.renameTo(file) }
        }
        _places.value = list
    }
}
