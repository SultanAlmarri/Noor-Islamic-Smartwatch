package com.noor.wear.weather

import android.content.Context
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchWeather
import com.noor.prayer.WatchWeather.Sky
import com.noor.wear.R
import com.noor.wear.WearText
import java.time.Instant
import java.time.ZoneId

/**
 * (0.36 glance) How the watch writes the weather the phone sent ([WatchWeather]): in the language and digits chosen for
 * Minhad, in °C or °F as on the phone. [context] is already in Minhad's language (`localizedFor`).
 */
class WeatherWords(private val context: Context, val config: WatchConfig?, val w: WatchWeather?) {
    val t = WearText(config)
    val zone: ZoneId = config?.zone ?: ZoneId.systemDefault()

    /** "31°", "−3°" (whole degrees); "--°" with nothing to show. */
    fun deg(celsius: Float): String {
        if (celsius.isNaN() || w == null) return NONE
        val d = WatchWeather.degrees(celsius, w.fahrenheit)
        // (0.36) Below zero held left to right by a mark around each character (as the phone's Formatter.signedDegrees):
        // in Arabic "−3°" read "3°−", and with Arabic-Indic digits one mark on each side was not enough.
        return if (d < 0) ("−" + t.digits(kotlin.math.abs(d).toString()) + "°").let { s -> buildString { append('\u200E'); for (ch in s) { append(ch); append('\u200E') } } } else t.digits(d.toString()) + "°"
    }

    /** The place the weather is for (its first part: "Dubai"), or "" when not known. */
    val place: String get() = (own() ?: if (t.arabic || com.noor.prayer.geo.PlaceNaming.arabicStandsIn(t.lang)) w?.placeAr?.takeIf { it.isNotBlank() } ?: w?.placeEn else w?.placeEn).orEmpty()
        .split(',', '،').first().trim()

    /**
     * (Bug hunt, 22 December 2026) In the languages other than Arabic, the prayer place's name as the watch shows it when
     * the weather is for that place (an Urdu watch wrote "Dubai", in Latin letters; 25 December 2026: an English one "Al
     * Buraymī" beside "Al Buraymi"); else null.
     */
    private fun own(): String? {
        val c = config ?: return null
        if (t.lang == com.noor.prayer.text.Langs.AR) return null
        fun first(s: String?) = s?.split(',', '،')?.first()?.trim()
        return c.place(t.lang).takeIf { first(w?.placeEn).equals(first(c.placeEn), ignoreCase = true) }
    }

    /** What it is like at [atMs]: the state, and when fresh the temperature, the sky and its words. */
    fun at(atMs: Long): Moment {
        val state = w?.state(atMs) ?: WatchWeather.State.NONE
        if (w == null || state != WatchWeather.State.FRESH) return Moment(state, NONE, null, false, context.getString(R.string.wxg_unknown), null)
        val sec = atMs / 1000L
        val hour = w.hourAt(sec)
        val sky = hour?.kind ?: w.now?.kind
        val night = hour?.night ?: w.now?.night ?: false
        val date = Instant.ofEpochMilli(atMs).atZone(zone).toLocalDate()
        val hl = w.highLow(date)
        return Moment(state, deg(w.temperatureAt(sec)), sky, night, sky(sky, night),
            hl?.let { context.getString(R.string.wxg_high_low, deg(it.first), deg(it.second)) }, w.temperatureAt(sec), hl)
    }

    /** The words of a kind of sky. */
    fun sky(s: Sky?, night: Boolean): String = context.getString(when (s) {
        Sky.CLEAR -> if (night) R.string.wxg_clear_night else R.string.wxg_clear_day
        Sky.PARTLY -> R.string.wxg_partly; Sky.MOSTLY -> R.string.wxg_mostly; Sky.CLOUDY -> R.string.wxg_cloudy
        Sky.FOG -> R.string.wxg_fog; Sky.HAZE -> R.string.wxg_haze; Sky.DRIZZLE -> R.string.wxg_drizzle
        Sky.RAIN -> R.string.wxg_rain; Sky.SHOWERS -> R.string.wxg_showers; Sky.SNOW -> R.string.wxg_snow
        Sky.THUNDER -> R.string.wxg_thunder; null -> R.string.wxg_unknown
    })

    /** What the watch says when it has no weather to show at [atMs] (the switch off, none yet, too old); null when it has. */
    fun why(atMs: Long): String? = when (w?.state(atMs) ?: WatchWeather.State.NONE) {
        WatchWeather.State.OFF -> context.getString(R.string.wxg_off)
        WatchWeather.State.NONE -> context.getString(R.string.wxg_none)
        WatchWeather.State.STALE -> context.getString(R.string.wxg_stale, updatedAt(atMs))
        WatchWeather.State.FRESH -> null
    }

    /** When the phone fetched it: its time, or its date and time on another day. */
    fun updatedAt(atMs: Long): String {
        val fetched = Instant.ofEpochSecond(w?.fetchedAt ?: 0L)
        val day = fetched.atZone(zone).toLocalDate()
        val today = Instant.ofEpochMilli(atMs).atZone(zone).toLocalDate()
        return if (day == today) t.time(fetched, zone) else t.date(day, today) + " " + t.time(fetched, zone)
    }

    /** Its time alone: enough beside the weather now, which is never more than three hours old. */
    fun updatedTime(): String = t.time(Instant.ofEpochSecond(w?.fetchedAt ?: 0L), zone)

    /** An hour ahead: "5 PM", "٥ م" (or "17:00" with the 24-hour clock). */
    fun hour(at: Instant): String = t.time(at, zone).let { s -> if (' ' in s) s.replace(Regex(":[0٠]{2}"), "") else s }

    fun updated(atMs: Long): String = context.getString(R.string.wxg_updated, updatedAt(atMs))

    /** What a screen reader says: "Weather in Dubai: Sunny, 31°. High 34°, low 24°", or why there is none. */
    fun said(atMs: Long): String {
        why(atMs)?.let { return it }
        val m = at(atMs)
        val head = if (place.isNotEmpty()) context.getString(R.string.wxg_cd_now, place, m.condition, m.temp) else m.condition + t.comma + m.temp
        val hl = m.highLow?.let { (h, l) -> context.getString(R.string.wxg_cd_hl, deg(h), deg(l)) }
        return listOfNotNull(head, hl).joinToString(". ")
    }

    class Moment(
        val state: WatchWeather.State,
        val temp: String,
        val sky: Sky?,
        val night: Boolean,
        val condition: String,
        /** "H:34° L:24°", or null when the snapshot has no high and low for that day. */
        val hl: String?,
        val celsius: Float = Float.NaN,
        val highLow: Pair<Float, Float>? = null,
    )

    companion object {
        const val NONE = "--°"

        /** The monochrome sign of a kind of sky (complications and the tile). */
        fun icon(s: Sky?, night: Boolean): Int = when (s) {
            Sky.CLEAR -> if (night) R.drawable.ic_wx_clear_night else R.drawable.ic_wx_clear_day
            Sky.PARTLY, Sky.MOSTLY -> if (night) R.drawable.ic_wx_partly_night else R.drawable.ic_wx_partly_day
            Sky.CLOUDY -> R.drawable.ic_wx_cloudy
            Sky.FOG, Sky.HAZE -> R.drawable.ic_wx_fog
            Sky.DRIZZLE, Sky.RAIN, Sky.SHOWERS -> R.drawable.ic_wx_rain
            Sky.SNOW -> R.drawable.ic_wx_snow
            Sky.THUNDER -> R.drawable.ic_wx_thunder
            null -> R.drawable.ic_wx_unknown
        }

        /** Every sign ([icon]), for the tile's resources. */
        val ICONS = listOf(R.drawable.ic_wx_clear_day, R.drawable.ic_wx_clear_night, R.drawable.ic_wx_partly_day, R.drawable.ic_wx_partly_night,
            R.drawable.ic_wx_cloudy, R.drawable.ic_wx_fog, R.drawable.ic_wx_rain, R.drawable.ic_wx_snow, R.drawable.ic_wx_thunder, R.drawable.ic_wx_unknown)

        /** The tile's resource id of [icon]'s drawable. */
        fun iconId(s: Sky?, night: Boolean): String = "wx" + ICONS.indexOf(icon(s, night))
    }
}
