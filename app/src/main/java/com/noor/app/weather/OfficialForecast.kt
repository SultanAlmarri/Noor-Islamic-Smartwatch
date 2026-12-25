package com.noor.app.weather

import android.content.Context
import android.util.Log
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter

/** A city of the WMO World Weather Information Service: its id there, its country and where it is. */
class WwisCity(val id: Int, val country: String, val name: String, val nameAr: String, val lat: Double, val lon: Double)

/**
 * (0.36, official forecast) A national service's own forecast for a city, as the WMO World Weather Information Service
 * (WWIS) publishes it: every word and number exactly as given (its terms: "Acknowledgement must be given to the WMO
 * World Weather Information Service ... as the source" and the information "must be reproduced accurately").
 */
class OfficialForecast(
    val city: WwisCity,
    /** The city's name as WWIS gives it, in the language asked for. */
    val cityName: String,
    /** How far the prayer place is from the city, km. */
    val distanceKm: Double,
    /** The national service, as WWIS names it, in the language asked for. */
    val org: String,
    /** When the service issued it, the city's own clock (WWIS gives no zone; "Local"). */
    val issued: LocalDateTime?,
    val days: List<Day>,
    val arabic: Boolean,
) {
    /** One day: the service's words, and its lowest and highest in °C and in °F, as it gave them. */
    class Day(val date: LocalDate, val weather: String, val minC: String, val maxC: String, val minF: String, val maxF: String)

    /** The city's page on WWIS, in the language shown. */
    val page: String get() = "https://worldweather.wmo.int/${if (arabic) "ar" else "en"}/city.html?cityId=${city.id}"

    companion object {
        /**
         * Reads WWIS's city file (the documented `/en/json/{id}_en.json`, or the Arabic `/ar/json/{id}_ar.xml`, which is
         * JSON too). Days before [today] are left out; null when no day is left (many cities carry none).
         */
        fun parse(json: String, city: WwisCity, distanceKm: Double, arabic: Boolean, today: LocalDate): OfficialForecast? {
            val c = JSONObject(json).getJSONObject("city")
            val f = c.optJSONObject("forecast") ?: return null
            val a = f.optJSONArray("forecastDay") ?: return null
            val days = (0 until a.length()).mapNotNull { k ->
                val d = a.getJSONObject(k)
                val date = runCatching { LocalDate.parse(d.getString("forecastDate")) }.getOrNull() ?: return@mapNotNull null
                fun s(n: String) = d.optString(n).trim().takeIf { !d.isNull(n) } ?: ""
                Day(date, s("weather"), s("minTemp"), s("maxTemp"), s("minTempF"), s("maxTempF"))
            }.filter { !it.date.isBefore(today) }
            if (days.isEmpty()) return null
            val issued = runCatching { LocalDateTime.parse(f.getString("issueDate"), DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")) }.getOrNull()
            val member = c.optJSONObject("member")
            return OfficialForecast(city, c.optString("cityName").ifBlank { if (arabic) city.nameAr else city.name }, distanceKm,
                member?.optString("orgName")?.trim().orEmpty(), issued, days, arabic)
        }
    }
}

object OfficialForecasts {
    private const val TAG = "NoorWwis"
    /** Only a city this close stands for the prayer place. */
    const val MAX_KM = 50.0
    /** WWIS's forecasts are issued once or twice a day: asked for again after this long. */
    const val FRESH_HOURS = 3L
    private const val RETRY_MINUTES = 30L

    /**
     * The WWIS cities whose services gave a forecast there on 9 December 2026 (the Gulf's: every WWIS city of the UAE,
     * Saudi Arabia, Kuwait, Qatar, Bahrain and Oman was read once; those with no forecast days are left out). Names and
     * positions are WWIS's own.
     */
    val CITIES: List<WwisCity> = listOf(
        WwisCity(222, "AE", "Abu Dhabi", "أبوظبي", 24.433333, 54.466667),
        WwisCity(1190, "AE", "Dubai", "دبي", 25.25, 55.33),
        WwisCity(1191, "AE", "Ras Al Khaimah", "رأس الخيمة", 25.62, 55.93),
        WwisCity(220, "BH", "Bahrain/Manama", "المنامة", 26.27, 50.65),
        WwisCity(1882, "QA", "Al-Ruwais", "الرويس", 26.146, 51.208),
        WwisCity(221, "QA", "Doha", "الدوحة", 25.25, 51.57),
        WwisCity(1881, "QA", "Dukhan", "دخان", 25.418, 50.783),
        WwisCity(861, "SA", "Abha", "أبها", 18.23, 42.65),
        WwisCity(862, "SA", "Al-Baha", "البهاء", 20.3, 41.63),
        WwisCity(1887, "SA", "Arar", "عرعر", 30.9, 41.14),
        WwisCity(1888, "SA", "Buraydah", "بريدة", 26.3, 43.76),
        WwisCity(860, "SA", "Dammam", "دمام", 26.4, 50.1),
        WwisCity(863, "SA", "Hail", "الحائل", 27.434, 41.691),
        WwisCity(699, "SA", "Jeddah", "جدة", 21.68, 39.15),
        WwisCity(698, "SA", "Jizan", "جيزان", 16.88, 42.53),
        WwisCity(695, "SA", "Madinah", "مدينة", 24.55, 39.7),
        WwisCity(700, "SA", "Makkah", "مكة", 21.42, 39.8),
        WwisCity(1889, "SA", "Najran", "نجران", 17.61, 44.41),
        WwisCity(216, "SA", "Riyadh", "الرياض", 24.72, 46.73),
        WwisCity(1890, "SA", "Sakaka", "سكاكا", 29.78, 40.09),
        WwisCity(1891, "SA", "Sharurah", "شرورة", 17.46, 47.1),
        WwisCity(697, "SA", "Tabouk", "تبوك", 28.38, 36.57),
        WwisCity(864, "SA", "Taif", "الطائف", 21.48, 40.55),
        WwisCity(1892, "SA", "Yanbu", "ينبع", 24.0231757, 38.1899782),
    )

    /**
     * The WWIS city standing for [p]: the nearest within [MAX_KM], in the place's own country ([countryCode]; a city
     * across a border is not used, the brief's "country data shown only in that country").
     */
    fun nearest(p: GeoPoint, countryCode: String?): Pair<WwisCity, Double>? = CITIES
        .filter { countryCode == null || it.country.equals(countryCode, ignoreCase = true) }
        .map { it to com.noor.prayer.geo.Gazetteer.distanceKm(p, GeoPoint(it.lat, it.lon)) }
        .filter { it.second <= MAX_KM }
        .minByOrNull { it.second }

    private val lock = Mutex()
    /** (Bug hunt) When each file (a city in a language) was last asked for: one failure does not hold back the others. */
    private val lastTry = HashMap<String, Long>()
    private fun dir(context: Context) = File(context.applicationContext.filesDir, "weather/wwis")

    /**
     * The official forecast for [p], from the phone's copy if it is younger than [FRESH_HOURS], else fetched from WWIS
     * (nothing about the place is sent: the request names the city). Null where no WWIS city stands for the place, or
     * none has been fetched. Call only while the Real weather switch is on.
     */
    suspend fun load(context: Context, p: GeoPoint, countryCode: String?, arabic: Boolean, today: LocalDate): OfficialForecast? = lock.withLock {
        withContext(Dispatchers.IO) {
            val (city, km) = nearest(p, countryCode) ?: return@withContext null
            val lang = if (arabic) "ar" else "en"
            val f = File(dir(context), "${city.id}_$lang.json")
            val now = System.currentTimeMillis()
            val fresh = f.exists() && recent(now, f.lastModified(), FRESH_HOURS * 3_600_000L, 60_000L)
            if (!fresh && !recent(now, lastTry[f.name] ?: 0L, RETRY_MINUTES * 60_000L, 60_000L)) {
                lastTry[f.name] = now
                // (WWIS's documented files: English as JSON, Arabic in a file named .xml that holds the same JSON.)
                val url = if (arabic) "https://worldweather.wmo.int/ar/json/${city.id}_ar.xml" else "https://worldweather.wmo.int/en/json/${city.id}_en.json"
                runCatching {
                    val body = OfficialWarnings.get(url, "application/json")
                    JSONObject(body).getJSONObject("city")   // (only a real answer is kept)
                    f.parentFile?.mkdirs(); f.writeText(body)
                }.onFailure { Log.i(TAG, "${city.id}: ${it.message}") }
            }
            if (!f.exists()) null else runCatching { OfficialForecast.parse(f.readText(), city, km, arabic, today) }.getOrNull()
        }
    }

    /** Forgets every forecast kept (the switch turned off). */
    suspend fun clear(context: Context) = lock.withLock { withContext(Dispatchers.IO) { dir(context).deleteRecursively(); lastTry.clear() } }
}
