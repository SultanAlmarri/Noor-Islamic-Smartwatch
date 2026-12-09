package com.noor.app.weather

import org.json.JSONArray
import org.json.JSONObject

/**
 * (0.36, fog) A live observation from an airport: its METAR, as aviationweather.gov's Data API (NOAA's Aviation Weather
 * Center) gives it. Temperatures in °C, wind in knots (as reported), visibility in metres. NaN where not reported.
 *
 * The visibility and the weather are read from the report's own text ([raw]), not from the API's "visib" (which is in
 * statute miles, "6+" for 6 or more): most of the world, the Gulf included, reports metres, and "9999" or CAVOK mean
 * 10 km or more ([visibilityAtLeast]).
 */
class Metar(
    val icao: String,
    /** When it was observed (epoch seconds). */
    val observed: Long,
    val raw: String,
    val temperature: Float,
    val dewPoint: Float,
    /** Where the wind comes from (degrees); -1 when variable, NaN-like -2 when not reported. */
    val windFrom: Int,
    val windKt: Float,
    val gustKt: Float,
    val visibility: Float,
    val visibilityAtLeast: Boolean,
    val weather: List<PresentWeather>,
    val latitude: Double = Double.NaN,
    val longitude: Double = Double.NaN,
) {
    /** The relative humidity (%) from the temperature and the dew point (Magnus), NaN without them. */
    val humidity: Float get() {
        if (temperature.isNaN() || dewPoint.isNaN()) return Float.NaN
        fun e(t: Float) = Math.exp(17.625 * t / (243.04 + t))
        return (100.0 * e(dewPoint) / e(temperature)).toFloat().coerceIn(0f, 100f)
    }

    /** The words for what the airport reports, each group once, in the report's order. */
    val words: List<WxWord> get() = weather.map { MetarText.word(it) }.distinct()

    /** Whether the airport reports fog (at the airport, not only nearby; mist is not fog). */
    val fog: Boolean get() = weather.any { !it.vicinity && "FG" in it.phenomena }

    companion object {
        /**
         * Reads the Data API's JSON answer (`/api/data/metar?ids=...&format=json`): a list, newest report of each
         * airport. Reports that cannot be read are left out.
         */
        fun parseList(json: String): List<Metar> {
            val t = json.trim()
            if (t.isEmpty()) return emptyList()
            val a = JSONArray(t)
            return (0 until a.length()).mapNotNull { i -> runCatching { parse(a.getJSONObject(i)) }.getOrNull() }
        }

        fun parse(o: JSONObject): Metar {
            val raw = o.getString("rawOb")
            val vis = MetarText.visibility(raw)
            fun num(k: String): Float = if (!o.has(k) || o.isNull(k)) Float.NaN else o.optDouble(k, Double.NaN).toFloat()
            val wdir = when {
                !o.has("wdir") || o.isNull("wdir") -> -2
                o.optString("wdir").equals("VRB", ignoreCase = true) -> -1
                else -> o.optInt("wdir", -2)
            }
            return Metar(
                o.getString("icaoId"), o.getLong("obsTime"), raw, num("temp"), num("dewp"), wdir, num("wspd"), num("wgst"),
                vis?.first ?: Float.NaN, vis?.second ?: false, MetarText.weather(raw),
                o.optDouble("lat", Double.NaN), o.optDouble("lon", Double.NaN),
            )
        }
    }
}

/** One present-weather group of a METAR ("-RA", "+TSRA", "BCFG", "VCSH"...). */
data class PresentWeather(
    /** -1 light, 0 moderate, 1 heavy. */
    val intensity: Int,
    val vicinity: Boolean,
    /** MI, PR, BC, DR, BL, SH, TS or FZ; null when none. */
    val descriptor: String?,
    /** Two-letter codes: DZ RA SN SG IC PL GR GS UP BR FG FU VA DU SA HZ PO SQ FC SS DS. */
    val phenomena: List<String>,
)

/** What a present-weather group is, in words a person uses (strings: ui/weather/FogViews.kt, English and Arabic). */
enum class WxWord {
    FOG, FOG_SHALLOW, FOG_PATCHES, FOG_PARTIAL, FOG_FREEZING, FOG_NEARBY, MIST, HAZE, SMOKE, ASH,
    DUST, DUST_BLOWING, DUST_DRIFTING, SAND, SAND_BLOWING, SAND_DRIFTING, DUSTSTORM, DUSTSTORM_HEAVY, SANDSTORM, SANDSTORM_HEAVY,
    STORM_NEARBY, WHIRLS, SQUALLS, FUNNEL, TORNADO,
    DRIZZLE_LIGHT, DRIZZLE, DRIZZLE_HEAVY, DRIZZLE_FREEZING, RAIN_LIGHT, RAIN, RAIN_HEAVY, RAIN_FREEZING,
    SHOWERS_LIGHT, SHOWERS, SHOWERS_HEAVY, SHOWERS_NEARBY,
    THUNDER, THUNDER_RAIN, THUNDER_RAIN_HEAVY, THUNDER_HAIL, THUNDER_NEARBY,
    SNOW_LIGHT, SNOW, SNOW_HEAVY, SNOW_SHOWERS, SNOW_BLOWING, SLEET, HAIL, HAIL_SMALL, ICE_PELLETS, ICE_CRYSTALS, SNOW_GRAINS,
    PRECIPITATION,
}

/** Reading a METAR's text: its main part (before the trend and remarks), its visibility and its weather groups. */
object MetarText {
    private val STOP = setOf("TEMPO", "BECMG", "NOSIG", "RMK", "PROB30", "PROB40", "INTER")
    private const val PHEN = "DZ|RA|SN|SG|IC|PL|GR|GS|UP|BR|FG|FU|VA|DU|SA|HZ|PO|SQ|FC|SS|DS"
    private val GROUP = Regex("^(-|\\+|VC)?(MI|PR|BC|DR|BL|SH|TS|FZ)?((?:$PHEN)*)$")
    private const val METRES_PER_SM = 1609.344f

    /** The report's main part, as words: from the station to just before the trend ("TEMPO", "NOSIG"...) or remarks. */
    fun body(raw: String): List<String> {
        val t = raw.trim().split(Regex("\\s+")).toMutableList()
        if (t.firstOrNull() == "METAR" || t.firstOrNull() == "SPECI") t.removeAt(0)
        val end = t.indexOfFirst { it in STOP || it.startsWith("FM") && it.length == 8 && it.drop(2).all(Char::isDigit) }
        return if (end >= 0) t.subList(0, end) else t
    }

    /** The prevailing visibility in metres, and whether it is "that or more"; null when the report has none. */
    fun visibility(raw: String): Pair<Float, Boolean>? {
        val b = body(raw)
        // (After the station, the time and the wind; the first visibility group is the prevailing one.)
        for ((k, w) in b.withIndex()) {
            if (k < 2) continue
            if (w == "CAVOK") return 10000f to true
            if (Regex("^\\d{4}(NDV)?$").matches(w)) {
                val m = w.take(4).toInt()
                return if (m == 9999) 10000f to true else m.toFloat() to false
            }
            val sm = Regex("^(P|M)?(\\d+)?(?:/(\\d+))?SM$").find(w)
            if (sm != null) {
                val (pm, a, d) = sm.destructured
                var miles = if (d.isNotEmpty()) (a.toFloatOrNull() ?: 0f) / d.toFloat() else a.toFloatOrNull() ?: continue
                // "1 1/2SM": the whole miles stand before the fraction.
                if (d.isNotEmpty() && k > 0 && Regex("^\\d$").matches(b[k - 1])) miles += b[k - 1].toFloat()
                return miles * METRES_PER_SM to (pm == "P" || (pm.isEmpty() && d.isEmpty() && miles >= 10f))
            }
        }
        return null
    }

    /** The present-weather groups of the main part (not the recent weather "RE..", not the trend). */
    fun weather(raw: String): List<PresentWeather> {
        val b = body(raw)
        return b.drop(2).mapNotNull { w ->
            if (w.length < 2 || w == "NSW") return@mapNotNull null
            val m = GROUP.matchEntire(w) ?: return@mapNotNull null
            val (pre, desc, phen) = m.destructured
            if (desc.isEmpty() && phen.isEmpty()) return@mapNotNull null
            PresentWeather(
                when (pre) { "-" -> -1; "+" -> 1; else -> 0 }, pre == "VC", desc.ifEmpty { null },
                phen.chunked(2),
            )
        }
    }

    /** The words for a group. */
    fun word(g: PresentWeather): WxWord {
        val p = g.phenomena; val d = g.descriptor; val i = g.intensity
        fun has(vararg c: String) = c.any { it in p }
        if (d == "TS") return when {
            g.vicinity -> WxWord.THUNDER_NEARBY
            has("GR", "GS") -> WxWord.THUNDER_HAIL
            has("RA", "DZ", "SN", "PL", "UP") -> if (i > 0) WxWord.THUNDER_RAIN_HEAVY else WxWord.THUNDER_RAIN
            else -> WxWord.THUNDER
        }
        if (g.vicinity) when {
            has("FG") -> return WxWord.FOG_NEARBY
            d == "SH" -> return WxWord.SHOWERS_NEARBY
            has("SS", "DS") -> return WxWord.STORM_NEARBY
        }
        return when {
            has("FG") -> when (d) { "MI" -> WxWord.FOG_SHALLOW; "BC" -> WxWord.FOG_PATCHES; "PR" -> WxWord.FOG_PARTIAL; "FZ" -> WxWord.FOG_FREEZING; else -> WxWord.FOG }
            has("DS") -> if (i > 0) WxWord.DUSTSTORM_HEAVY else WxWord.DUSTSTORM
            has("SS") -> if (i > 0) WxWord.SANDSTORM_HEAVY else WxWord.SANDSTORM
            has("FC") -> if (i > 0) WxWord.TORNADO else WxWord.FUNNEL
            has("SQ") -> WxWord.SQUALLS
            has("PO") -> WxWord.WHIRLS
            d == "SH" && has("SN") && !has("RA") -> WxWord.SNOW_SHOWERS
            d == "SH" && has("GR") -> WxWord.HAIL
            d == "SH" && has("GS") -> WxWord.HAIL_SMALL
            d == "SH" -> when { i < 0 -> WxWord.SHOWERS_LIGHT; i > 0 -> WxWord.SHOWERS_HEAVY; else -> WxWord.SHOWERS }
            d == "FZ" && has("DZ") -> WxWord.DRIZZLE_FREEZING
            d == "FZ" && has("RA") -> WxWord.RAIN_FREEZING
            has("RA") && has("SN") -> WxWord.SLEET
            has("RA") -> when { i < 0 -> WxWord.RAIN_LIGHT; i > 0 -> WxWord.RAIN_HEAVY; else -> WxWord.RAIN }
            has("DZ") -> when { i < 0 -> WxWord.DRIZZLE_LIGHT; i > 0 -> WxWord.DRIZZLE_HEAVY; else -> WxWord.DRIZZLE }
            has("SN") -> when { d == "BL" || d == "DR" -> WxWord.SNOW_BLOWING; i < 0 -> WxWord.SNOW_LIGHT; i > 0 -> WxWord.SNOW_HEAVY; else -> WxWord.SNOW }
            has("GR") -> WxWord.HAIL
            has("GS") -> WxWord.HAIL_SMALL
            has("PL") -> WxWord.ICE_PELLETS
            has("IC") -> WxWord.ICE_CRYSTALS
            has("SG") -> WxWord.SNOW_GRAINS
            has("DU") -> when (d) { "BL" -> WxWord.DUST_BLOWING; "DR" -> WxWord.DUST_DRIFTING; else -> WxWord.DUST }
            has("SA") -> when (d) { "BL" -> WxWord.SAND_BLOWING; "DR" -> WxWord.SAND_DRIFTING; else -> WxWord.SAND }
            has("BR") -> WxWord.MIST
            has("HZ") -> WxWord.HAZE
            has("FU") -> WxWord.SMOKE
            has("VA") -> WxWord.ASH
            else -> WxWord.PRECIPITATION
        }
    }
}
