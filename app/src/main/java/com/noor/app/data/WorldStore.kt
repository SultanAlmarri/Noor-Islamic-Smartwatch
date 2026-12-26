package com.noor.app.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import android.os.Build
import android.util.Log
import com.noor.prayer.GeoPoint
import com.noor.prayer.authority.Authorities
import com.noor.prayer.geo.AddressParts
import com.noor.prayer.geo.Coordinates
import com.noor.prayer.geo.Gazetteer
import com.noor.prayer.geo.KnownZones
import com.noor.prayer.geo.ZoneLaw
import com.noor.prayer.geo.PlaceNaming
import com.noor.prayer.geo.PlaceScript
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
import com.noor.prayer.geo.TimeZoneMap
import com.noor.prayer.geo.WorldPlaces
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.json.JSONObject
import java.lang.ref.SoftReference
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.time.ZoneId
import java.util.Locale
import kotlin.coroutines.resume

/**
 * Where a place chosen by hand is, in full (0.9.7): its exact point, its time zone, and its names. Prayer times are
 * computed for [point] itself, in [zoneId] (with that zone's daylight-saving rules), never for a nearby city's centre.
 */
data class PickedPlace(
    val point: GeoPoint,
    val zoneId: String,
    val nameEn: String,
    val nameAr: String?,
    val contextEn: String?,
    val contextAr: String?,
    val countryCode: String?,
    val regionCode: String?,
    /** (0.35) Its names in the languages other than English and Arabic. */
    val names: Map<String, PlaceName> = emptyMap(),
) {
    fun toKnown(): KnownLocation = KnownLocation(point, zoneId, nameEn, countryCode, regionCode, 0L, nameAr, contextEn, contextAr, precise = true, names = names)
}

/** One search result: offline (GeoNames) or online (the phone's geocoder). */
data class FoundPlace(
    val point: GeoPoint, val title: String, val subtitle: String?, val countryCode: String?, val online: Boolean,
    val offline: WorldPlaces.Place? = null,
    /** (25 December 2026) The county or district it lies in, said only where two results would read the same without it. */
    val area: String? = null,
)

/**
 * The phone's location data (0.9.7): the offline places and time-zone map (loaded on first use and let go when memory
 * is needed), and the phone's own geocoder for online search and for naming a point on the map. (0.35) The offline
 * places are the gazetteer's ([GazetteerStore], about 1 MB, shared with the watch): world.bin (7.8 MB) was removed.
 *
 * Online search uses Android's Geocoder (the platform service, Google's on most phones: no account or key, nothing
 * sent by Noor itself); on phones without one, Photon (photon.komoot.io, OpenStreetMap data). Only the words typed
 * are sent, never the user's position.
 */
class WorldStore(private val context: Context, private val gazetteer: com.noor.shared.geo.GazetteerStore = com.noor.shared.geo.GazetteerStore(context)) {
    private val lock = Mutex()
    @Volatile private var world: SoftReference<WorldPlaces>? = null
    @Volatile private var zones: SoftReference<TimeZoneMap>? = null

    suspend fun places(): WorldPlaces = world?.get() ?: lock.withLock {
        world?.get() ?: withContext(Dispatchers.Default) { WorldPlaces.of(gazetteer.get().places) }.also { world = SoftReference(it) }
    }

    suspend fun timeZones(): TimeZoneMap = zones?.get() ?: lock.withLock {
        zones?.get() ?: withContext(Dispatchers.IO) { context.assets.open("tzmap.bin").use { TimeZoneMap.read(it) } }.also { zones = SoftReference(it) }
    }

    /**
     * The time zone at [p]: the offline map's, if this phone's Android knows that zone or Minhad its law ([ZoneLaw]; first the
     * one that stands in for it here: [KnownZones]), else the nearest place's.
     */
    suspend fun zoneAt(p: GeoPoint): String = withContext(Dispatchers.Default) {
        val z = timeZones().zoneAt(p.latitude, p.longitude)
        KnownZones.of(z) ?: z.takeIf(ZoneLaw::knows) ?: places().nearest(p, 100.0)?.zoneId?.let { KnownZones.of(it) } ?: ZoneId.systemDefault().id
    }

    /** What [countryNames] made last, and for which language. */
    @Volatile private var named: Pair<Lang, Map<String, Set<String>>>? = null

    /**
     * (25 December 2026) The countries of the offline list by name, for a search of a city with its country: in [lang], in
     * English and in Arabic, and the usual short ones ("UK"). The names are the ones the app shows ([countryName]).
     */
    suspend fun countryNames(lang: Lang): Map<String, Set<String>> = named?.takeIf { it.first == lang }?.second ?: withContext(Dispatchers.Default) {
        val m = HashMap<String, MutableSet<String>>()
        for (cc in places().countries()) for (name in setOf(lang, Langs.EN, Langs.AR).map { countryName(cc, it) } + WorldPlaces.COUNTRY_SHORT[cc].orEmpty())
            m.getOrPut(WorldPlaces.countryKey(name)) { LinkedHashSet() } += cc
        m.also { named = lang to it }
    }

    /** A place from the offline list, chosen in the browser or the search. */
    suspend fun picked(p: WorldPlaces.Place): PickedPlace {
        // The list's zone is GeoNames'; the map's is the boundary's. They agree almost everywhere; the map decides.
        val zone = zoneAt(p.point)
        val context = listOfNotNull(p.regionName.takeIf { it.isNotBlank() && it != p.name }, countryName(p.countryCode, false)).distinct().joinToString(", ")
        val contextAr = listOfNotNull(p.regionNameAr, countryName(p.countryCode, true)).distinct().joinToString("، ")
        val place = places()
        // A neighbourhood is named with its city: "Al Karama", "Dubai, United Arab Emirates".
        val city = if (p.neighbourhood) place.cityOf(p.point, p.countryCode)?.takeIf { it.row != p.row } else null
        return PickedPlace(p.point, zone, p.name, p.nameAr,
            city?.let { listOf(it.name, countryName(p.countryCode, false)).joinToString(", ") } ?: context.ifBlank { null },
            // (0.35) A city with no Arabic name is left out of the Arabic line (never two scripts in one line).
            city?.let { listOfNotNull(it.nameAr, countryName(p.countryCode, true)).joinToString("، ") } ?: contextAr.ifBlank { null },
            p.countryCode, p.region)
    }

    /**
     * A point picked on the map, typed as coordinates or found online: named by the phone's geocoder (the
     * neighbourhood when it knows one), else by the nearest place in the offline list, else by its coordinates.
     *
     * (0.35) [title], an online result's own name, is kept as the name of the language it is written in ([lang], the
     * app's, when it is in its script; else English or Arabic by its script): until 0.34 it was stored as the English
     * name whatever its language, and an Arabic search left an Arabic "English" name. A name in a language's slot is
     * always in that language's script ([PlaceScript]); never the English name in the Arabic one.
     */
    suspend fun pinned(p: GeoPoint, title: String? = null, lang: Lang = Langs.EN): PickedPlace = withContext(Dispatchers.Default) {
        // (0.33) The names are asked for at once, not one after the other: the same answers, in a fraction of the wait
        // (each may wait up to 6 s for the geocoder; offline or on a slow network the confirmation waited for each in turn).
        val langs = linkedSetOf(Langs.EN, Langs.AR, lang).toList()
        val asks = langs.map { l -> async { reverse(p, l.locale()) } }
        val zone = zoneAt(p)
        val answers = asks.map { it.await() }
        val byLang = langs.zip(answers).toMap()
        val labels = byLang.mapValues { (l, a) -> a?.let { PlaceNaming.label(it.parts(), precise = true, lang = l) } }
        val label = labels[Langs.EN]
        val labelAr = labels[Langs.AR]
        val near = places().nearest(p, 25.0)
        val nearKm = near?.let { Gazetteer.distanceKm(it.point, p) }
        val geo = byLang[Langs.EN] ?: answers.firstOrNull { it?.countryCode != null }
        val cc = geo?.countryCode ?: near?.countryCode?.takeIf { nearKm!! < 25 }
        val region = regionCode(geo) ?: near?.region?.takeIf { nearKm!! < 5 }
        val coords = Coordinates.format(p)
        val titleLang = title?.let { t -> langs.firstOrNull { PlaceScript.fits(t, it) } }
        fun titleIn(l: Lang) = title?.takeIf { titleLang == l }
        val close = near?.takeIf { nearKm!! < 3 }
        val names = HashMap<String, PlaceName>()
        if (lang != Langs.EN && lang != Langs.AR) {
            (titleIn(lang)?.let { PlaceName(it, labels[lang]?.context) } ?: labels[lang]?.let { PlaceName(it.primary, it.context) })?.let { names[lang.tag] = it }
        }
        val nameEn = titleIn(Langs.EN) ?: label?.primary ?: close?.name ?: coords
        // (21 December 2026) A bundled city's own name in the language (Urdu «دبئی») where no source had one.
        if (lang != Langs.EN && lang != Langs.AR && lang.tag !in names)
            com.noor.prayer.Places.namesFor(nameEn, cc)[lang.tag]?.let { names[lang.tag] = PlaceName(it) }
        PickedPlace(
            point = p, zoneId = zone,
            nameEn = nameEn,
            // (0.35) The offline place's Arabic name only where it is the place named in English (never another place's).
            nameAr = titleIn(Langs.AR) ?: labelAr?.primary ?: close?.nameAr?.takeIf { Gazetteer.fold(close.name) == Gazetteer.fold(nameEn) },
            contextEn = label?.context ?: near?.let { listOfNotNull(it.regionName.ifBlank { null }, countryName(it.countryCode, false)).joinToString(", ") },
            contextAr = labelAr?.context ?: near?.let { listOfNotNull(it.regionNameAr, countryName(it.countryCode, true)).joinToString("، ") },
            countryCode = cc, regionCode = region, names = names,
        )
    }

    /** Online search: the phone's geocoder (or Photon without one). Empty when offline or nothing is found. */
    suspend fun searchOnline(query: String, arabic: Boolean, lang: Lang? = null): List<FoundPlace> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.length < 3) return@withContext emptyList()
        // (0.35) In the app's language (the nine included: until 0.34 English unless the app was in Arabic).
        val locale = lang?.locale() ?: if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
        val found = if (Geocoder.isPresent()) geocode(q, locale)?.mapNotNull { a ->
            if (!a.hasLatitude() || !a.hasLongitude()) return@mapNotNull null
            val label = PlaceNaming.label(a.parts(), precise = true)
            val title = a.featureName?.takeIf { it.isNotBlank() && !it.matches(Regex("^[0-9\\s\\-]+$")) && it != label?.primary } ?: label?.primary ?: return@mapNotNull null
            val sub = listOfNotNull(label?.primary?.takeIf { it != title }, a.locality?.takeIf { it != title && it != label?.primary }, a.adminArea?.takeIf { it != title }, countryName(a))
                .distinct().joinToString(if (arabic) "، " else ", ")
            FoundPlace(GeoPoint(a.latitude, a.longitude), title, sub.ifBlank { null }, a.countryCode, online = true,
                area = a.subAdminArea?.takeIf { it.isNotBlank() && it != title && it !in sub })
        } else photon(q, arabic)
        // (25 December 2026) One row for a place answered twice: "mecca" brought Mecca, Ohio twice at one point.
        found.orEmpty().distinctBy { Triple(it.point.latitude, it.point.longitude, it.title) }
    }

    private fun Address.parts() = AddressParts(subLocality, locality, subAdminArea, adminArea, countryCode, countryName(this))

    private fun regionCode(a: Address?): String? {
        val admin = a?.adminArea ?: return null
        return when {
            a.countryCode == "AE" && (admin.contains("Dubai", true) || admin.contains("دبي")) -> Authorities.DUBAI_REGION
            a.countryCode == "AE" -> "AE-OTHER"
            else -> null
        }
    }

    private fun Lang.locale(): Locale = Locale.forLanguageTag(if (this == Langs.IN) "id" else tag)

    /** (Journeys, 25 December 2026) What the phone's place-name service calls [p] when asked in [lang], in whatever script it answers. */
    suspend fun nameAt(p: GeoPoint, lang: Lang): String? = reverse(p, lang.locale())?.let { PlaceNaming.label(it.parts(), precise = true)?.primary }

    private suspend fun reverse(p: GeoPoint, locale: Locale): Address? = withContext(Dispatchers.IO) {
        if (!Geocoder.isPresent()) return@withContext null
        val g = Geocoder(context, locale)
        withTimeoutOrNull(6_000) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) suspendCancellableCoroutine { cont ->
                g.getFromLocation(p.latitude, p.longitude, 1, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) { if (cont.isActive) cont.resume(addresses.firstOrNull()) }
                    override fun onError(errorMessage: String?) { if (cont.isActive) cont.resume(null) }
                })
            } else @Suppress("DEPRECATION") runCatching { g.getFromLocation(p.latitude, p.longitude, 1)?.firstOrNull() }.getOrNull()
        }
    }

    private suspend fun geocode(q: String, locale: Locale): List<Address>? {
        val g = Geocoder(context, locale)
        return withTimeoutOrNull(8_000) {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) suspendCancellableCoroutine { cont ->
                g.getFromLocationName(q, 12, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) { if (cont.isActive) cont.resume(addresses) }
                    override fun onError(errorMessage: String?) { if (cont.isActive) cont.resume(null) }
                })
            } else @Suppress("DEPRECATION") runCatching { g.getFromLocationName(q, 12) }.getOrNull()
        }
    }

    /** Photon (komoot, OpenStreetMap data): only on phones without a geocoder. */
    private fun photon(q: String, arabic: Boolean): List<FoundPlace>? = runCatching {
        val url = URL("https://photon.komoot.io/api/?limit=12&q=" + URLEncoder.encode(q, "UTF-8") + if (arabic) "" else "&lang=en")
        val c = (url.openConnection() as HttpURLConnection).apply {
            connectTimeout = 6_000; readTimeout = 8_000; setRequestProperty("User-Agent", USER_AGENT)
        }
        // (Read before the stream: a refusal's own message is the whole address, with the words searched for, and it is logged.)
        val code = c.responseCode
        if (code !in 200..299) error("HTTP $code")
        val body = c.inputStream.bufferedReader().use { it.readText() }
        val features = JSONObject(body).getJSONArray("features")
        (0 until features.length()).mapNotNull { i ->
            val f = features.getJSONObject(i)
            val xy = f.getJSONObject("geometry").getJSONArray("coordinates")
            val pr = f.getJSONObject("properties")
            val name = pr.optString("name").ifBlank { return@mapNotNull null }
            val cc = pr.optString("countrycode").ifBlank { null }?.uppercase()
            val sub = listOf("district", "city", "state", "country").mapNotNull { k ->
                (if (k == "country" && com.noor.prayer.geo.Flags.displayCountry(cc) == "PS") countryName("PS", arabic) else pr.optString(k)).ifBlank { null }?.takeIf { it != name }
            }.distinct()
                .joinToString(if (arabic) "، " else ", ")
            FoundPlace(GeoPoint(xy.getDouble(1), xy.getDouble(0)), name, sub.ifBlank { null }, cc, online = true,
                area = pr.optString("county").takeIf { it.isNotBlank() && it != name && it !in sub })
        }
    }.onFailure { Log.i("NoorPlaces", "photon: ${it.message}") }.getOrNull()

    companion object {
        val USER_AGENT = "Minhad/${com.noor.app.BuildConfigInfo.versionName} (Android; prayer times; https://github.com/SultanAlmarri/Noor-Islamic-Smartwatch)"

        /**
         * The country's name in English or Arabic, from Android's own locale data; Israel (IL) and the Palestinian
         * territories (PS) are both named Palestine (the display rule, as their flag: [com.noor.prayer.geo.Flags]).
         */
        fun countryName(code: String, arabic: Boolean): String = countryName(code, if (arabic) Langs.AR else Langs.EN)

        /**
         * (0.35, bug hunt E12) The country's name in any of the app's languages, from Android's own locale data (until
         * 0.34 English for every language but Arabic); Palestine as above, in each language's own word.
         */
        fun countryName(code: String, lang: Lang): String {
            val cc = com.noor.prayer.geo.Flags.displayCountry(code) ?: code
            if (cc == "PS") return PALESTINE[lang.tag] ?: "Palestine"
            return Locale("", cc).getDisplayCountry(Locale.forLanguageTag(if (lang == Langs.IN) "id" else lang.tag)).ifBlank { code }
        }

        /** "Palestine" in each language (Android's own data says "Palestinian Territories"). */
        private val PALESTINE = mapOf(
            "en" to "Palestine", "ar" to "فلسطين", "in" to "Palestina", "ms" to "Palestin", "tr" to "Filistin", "fr" to "Palestine",
            "de" to "Palästina", "es" to "Palestina", "ru" to "Палестина", "ur" to "فلسطین", "bn" to "ফিলিস্তিন",
        )

        /** A geocoder's country name, under the same rule as [countryName]. */
        fun countryName(a: Address): String? =
            if (com.noor.prayer.geo.Flags.displayCountry(a.countryCode) == "PS") countryName("PS", Langs.of(a.locale?.language, Locale.ENGLISH)) else a.countryName
    }
}
