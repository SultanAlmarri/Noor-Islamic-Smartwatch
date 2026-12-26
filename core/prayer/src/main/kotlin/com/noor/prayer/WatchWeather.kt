package com.noor.prayer

import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * (0.36 glance) The weather the phone sends the watch: a small snapshot of the forecast it fetched for the prayer place,
 * enough for the watch's weather complication and tile ([PATH], one Data Layer item of its own, so a watch app that does
 * not know it simply ignores it and [WatchConfig]'s format is untouched). The watch never asks a weather service itself.
 *
 * Temperatures are always in °C here; [fahrenheit] says how the user reads them. Times are epoch seconds. The same
 * tolerant key=value lines as [WatchConfig]: an unknown key is ignored, a value that cannot be read is left out.
 */
data class WatchWeather(
    /** The phone's "Real weather" switch: off, the snapshot holds nothing else (the watch says it is off). */
    val on: Boolean,
    /** When the phone received the forecast (epoch seconds; 0 = it has none yet). */
    val fetchedAt: Long = 0L,
    /** When the phone made this snapshot (epoch ms). */
    val sentAt: Long = 0L,
    val fahrenheit: Boolean = false,
    /** Where the forecast is for (the prayer place on the phone), in English and Arabic, and roughly where (0.1°). */
    val placeEn: String = "",
    val placeAr: String? = null,
    val lat: Double = Double.NaN,
    val lon: Double = Double.NaN,
    /** The weather at [sentAt]. */
    val now: Hour? = null,
    val feelsLike: Float = Float.NaN,
    /** [day]'s highest and lowest at the place ([day] the place's date when sent). */
    val day: LocalDate? = null,
    val high: Float = Float.NaN,
    val low: Float = Float.NaN,
    /** The whole hours from the one holding [sentAt], up to [HOURS] of them, in order. */
    val hours: List<Hour> = emptyList(),
) {
    /** The kinds of sky (the phone's weather page's own, by name). */
    enum class Sky { CLEAR, PARTLY, MOSTLY, CLOUDY, FOG, HAZE, DRIZZLE, RAIN, SHOWERS, SNOW, THUNDER }

    /**
     * One hour: [temperature] °C, [rainChance] in percent (-1 = not given), Open-Meteo's (WMO) weather [code] (-1 = not
     * given), the kind of sky as the phone's weather page reads it ([sky]; null = one this watch app does not know: the
     * code is used), and whether it is night then.
     */
    data class Hour(val at: Long, val temperature: Float, val rainChance: Int = -1, val code: Int = -1, val sky: Sky? = null, val night: Boolean = false) {
        /** The kind of sky, from [sky] or else from the [code]. */
        val kind: Sky? get() = sky ?: skyOfCode(code)
    }

    /** How the watch may show it at [nowMs]. */
    enum class State {
        /** The phone's Real weather switch is off. */
        OFF,
        /** On, but the phone has no forecast yet. */
        NONE,
        /**
         * Older than [STALE_MS], or its hours no longer reach [nowMs]: not shown as the weather now. (26 December 2026) Or fetched ahead
         * of now: the phone's clock was ahead then and is right again; its hours begin later, and the first of them was shown as now's.
         */
        STALE,
        FRESH,
    }

    fun state(nowMs: Long): State = when {
        !on -> State.OFF
        fetchedAt <= 0L || hours.isEmpty() -> State.NONE
        nowMs - fetchedAt * 1000L > STALE_MS || fetchedAt * 1000L - nowMs > AHEAD_MS -> State.STALE
        nowMs / 1000L > hours.last().at + 3600L -> State.STALE
        else -> State.FRESH
    }

    /** When it turns stale ([State.STALE]), epoch ms. */
    val staleAtMs: Long get() = minOf(fetchedAt * 1000L + STALE_MS + 1L, ((hours.lastOrNull()?.at ?: 0L) + 3600L) * 1000L + 1L)

    /** The temperature at [epochSec], straight between the hours around it (the hours' first before them); NaN without hours. */
    fun temperatureAt(epochSec: Long): Float {
        if (hours.isEmpty()) return now?.temperature ?: Float.NaN
        if (epochSec <= hours.first().at) return hours.first().temperature
        for (i in 0 until hours.size - 1) {
            val a = hours[i]; val b = hours[i + 1]
            if (epochSec in a.at..b.at) {
                val f = (epochSec - a.at).toFloat() / (b.at - a.at).coerceAtLeast(1L)
                return if (a.temperature.isNaN() || b.temperature.isNaN()) a.temperature else a.temperature + (b.temperature - a.temperature) * f
            }
        }
        return hours.last().temperature
    }

    /** The hour holding [epochSec], or null past the hours. */
    fun hourAt(epochSec: Long): Hour? = hours.lastOrNull { it.at <= epochSec }?.takeIf { epochSec < it.at + 3600L } ?: hours.firstOrNull()?.takeIf { epochSec < it.at }

    /** Today's high and low at the place, when the snapshot's day is [date]. */
    fun highLow(date: LocalDate): Pair<Float, Float>? = if (day == date && !high.isNaN() && !low.isNaN()) high to low else null

    fun encode(): String = buildString {
        fun put(k: String, v: Any?) { if (v != null) append(k).append('=').append(v.toString().replace("\n", " ")).append('\n') }
        fun num(v: Float) = if (v.isNaN()) null else ((v * 10f).roundToInt() / 10f)
        put("v", VERSION)
        put("on", on)
        if (!on) { put("sent", sentAt); return@buildString }
        put("at", fetchedAt); put("sent", sentAt); put("f", fahrenheit)
        put("place", placeEn); put("placeAr", placeAr)
        if (!lat.isNaN() && !lon.isNaN()) { put("lat", (lat * 10).roundToInt() / 10.0); put("lon", (lon * 10).roundToInt() / 10.0) }
        now?.let { put("now", hourText(it)) }
        put("feels", num(feelsLike))
        put("day", day); put("hi", num(high)); put("lo", num(low))
        if (hours.isNotEmpty()) put("h", hours.joinToString(";") { hourText(it) })
    }

    companion object {
        /** 1: the first form (0.36). A watch reports the highest it reads in [WatchReport.weatherLevel]. */
        const val VERSION = 1
        const val LEVEL = 1
        const val PATH = "/noor/weather"
        const val KEY = "weather"
        /** How many hours ahead the snapshot holds. */
        const val HOURS = 13
        /** Past this the watch no longer shows it as the weather now (the owner's rule: say so honestly). */
        const val STALE_MS = 3 * 60 * 60 * 1000L
        /** How far the watch's clock and the phone's may differ. */
        const val AHEAD_MS = 15 * 60 * 1000L

        private fun hourText(h: Hour): String {
            fun num(v: Float) = if (v.isNaN()) "" else ((v * 10f).roundToInt() / 10f).toString()
            return listOf(h.at.toString(), num(h.temperature), h.rainChance.toString(), h.code.toString(), h.sky?.name ?: "", if (h.night) "1" else "0").joinToString(",")
        }

        private fun hourOf(text: String): Hour? = runCatching {
            val p = text.split(',')
            Hour(
                at = p[0].trim().toLong(),
                temperature = p.getOrNull(1)?.toFloatOrNull() ?: Float.NaN,
                rainChance = p.getOrNull(2)?.toIntOrNull()?.coerceIn(-1, 100) ?: -1,
                code = p.getOrNull(3)?.toIntOrNull() ?: -1,
                sky = p.getOrNull(4)?.let { n -> Sky.entries.firstOrNull { it.name == n } },
                night = p.getOrNull(5) == "1",
            )
        }.getOrNull()

        fun decode(text: String?): WatchWeather? = runCatching {
            if (text.isNullOrBlank()) return null
            val m = text.lineSequence().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
            val on = m["on"]?.let { it == "true" } ?: return null
            val sent = m["sent"]?.toLongOrNull() ?: 0L
            if (!on) return WatchWeather(false, sentAt = sent)
            WatchWeather(
                on = true,
                fetchedAt = m["at"]?.toLongOrNull() ?: 0L,
                sentAt = sent,
                fahrenheit = m["f"] == "true",
                placeEn = m["place"] ?: "",
                placeAr = m["placeAr"]?.takeIf { it.isNotBlank() },
                lat = m["lat"]?.toDoubleOrNull() ?: Double.NaN,
                lon = m["lon"]?.toDoubleOrNull() ?: Double.NaN,
                now = m["now"]?.let(::hourOf),
                feelsLike = m["feels"]?.toFloatOrNull() ?: Float.NaN,
                day = m["day"]?.let { runCatching { LocalDate.parse(it) }.getOrNull() },
                high = m["hi"]?.toFloatOrNull() ?: Float.NaN,
                low = m["lo"]?.toFloatOrNull() ?: Float.NaN,
                hours = m["h"]?.split(';')?.mapNotNull(::hourOf)?.sortedBy { it.at }.orEmpty(),
            )
        }.getOrNull()

        /** The kind of sky for a WMO weather code alone (no cloud layers): for an hour sent without the phone's reading. */
        fun skyOfCode(code: Int): Sky? = when (code) {
            0 -> Sky.CLEAR
            1 -> Sky.PARTLY
            2 -> Sky.MOSTLY
            3 -> Sky.CLOUDY
            45, 48 -> Sky.FOG
            in 51..57 -> Sky.DRIZZLE
            in 61..67 -> Sky.RAIN
            in 71..77, 85, 86 -> Sky.SNOW
            in 80..82 -> Sky.SHOWERS
            95, 96, 99 -> Sky.THUNDER
            else -> null
        }

        /** [celsius] in the unit the user reads, whole degrees. */
        fun degrees(celsius: Float, fahrenheit: Boolean): Int = (if (fahrenheit) celsius * 9f / 5f + 32f else celsius).roundToInt()

        /** Whether two places are the same for the weather (within about 25 km). */
        fun near(aLat: Double, aLon: Double, bLat: Double, bLon: Double): Boolean {
            if (aLat.isNaN() || bLat.isNaN()) return true
            val dLat = aLat - bLat; val dLon = (aLon - bLon) * kotlin.math.cos(Math.toRadians((aLat + bLat) / 2))
            return dLat * dLat + dLon * dLon < 0.25 * 0.25
        }

        /** The instant [epochSec] (for callers that format it). */
        fun instant(epochSec: Long): Instant = Instant.ofEpochSecond(epochSec)
    }
}
