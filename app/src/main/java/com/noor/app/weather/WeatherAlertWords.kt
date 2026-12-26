package com.noor.app.weather

import android.content.Context
import com.noor.app.R
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.hourString
import com.noor.prayer.geo.dayIn
import java.time.Instant
import java.time.ZoneId

/**
 * (0.36, weather alerts) What an alert says, in the user's language, units and digits: the same words on the weather
 * page and in the notification (rain and dust in the page's own words, "70% chance from 3 PM"). A time on another day
 * than today says so ("2:00 PM tomorrow"; a span, once after its end).
 */
object WeatherAlertWords {
    fun title(c: Context, k: AlertKind): String = c.getString(when (k) {
        AlertKind.THUNDER -> R.string.wxa_title_thunder; AlertKind.RAIN -> R.string.wxa_title_rain; AlertKind.DUST -> R.string.wxa_title_dust
        AlertKind.FOG -> R.string.wxa_title_fog; AlertKind.HEAT -> R.string.wxa_title_heat; AlertKind.WIND -> R.string.wxa_title_wind
    })

    /** The kind's name in Settings. */
    fun kindName(c: Context, k: AlertKind): String = c.getString(when (k) {
        AlertKind.THUNDER -> R.string.wxa_kind_thunder; AlertKind.RAIN -> R.string.wxa_kind_rain; AlertKind.DUST -> R.string.wxa_kind_dust
        AlertKind.FOG -> R.string.wxa_kind_fog; AlertKind.HEAT -> R.string.wxa_kind_heat; AlertKind.WIND -> R.string.wxa_kind_wind
    })

    fun body(c: Context, a: WxAlert, units: WxUnits, zone: ZoneId, now: Instant): String {
        val f = units.f
        fun day(t: Instant) = t.dayIn(zone)
        // (Night hunt, 25 December 2026) A day later than tomorrow by its name: rain and dust are followed to their end.
        fun at(t: Instant): String = com.noor.app.ui.weather.dayTime(units.time(t, zone), t, now, zone, { c.getString(R.string.wxa_tomorrow, it) }) { d, s -> f.weekdayShort(d) + " " + s }
        fun vis(m: Float): String? = if (m.isNaN()) null else
            c.getString(R.string.wxa_vis_down, units.dist(m / 1000f) + " " + c.getString(if (units.fahrenheit) R.string.wx_mi else R.string.wx_km))
        val until = at(a.until)
        // (In a span the day is said once, after its end: "4:00 AM – 8:00 AM tomorrow"; one that starts on another day than
        // today and ends on a third says both.)
        val start = if (day(a.from) == day(a.until)) units.time(a.from, zone) else at(a.from)
        return when (a.kind) {
            AlertKind.RAIN -> if (a.ongoing) c.hourString(R.string.wxa_now_until, until)
                else c.hourString(R.string.wx_ins_rain_v, f.percent(a.value.toInt()), at(a.from))
            AlertKind.THUNDER -> when {
                a.ongoing -> c.hourString(R.string.wxa_now_until, until)
                a.value >= 0f -> c.hourString(R.string.wxa_thunder_v, at(a.from), f.percent(a.value.toInt()))
                else -> c.hourString(R.string.wxa_from, at(a.from))
            }
            AlertKind.DUST -> listOfNotNull(
                if (a.ongoing) c.hourString(R.string.wx_ins_dust_now, until) else c.getString(R.string.wx_ins_dust_v, start, until),
                vis(a.visibility)?.takeIf { a.visibility < WeatherAlerts.DUST_VISIBILITY_M },
            ).joinToString(" · ")
            AlertKind.FOG -> listOfNotNull(
                when {
                    a.ongoing -> c.hourString(R.string.wxa_now_until, until)
                    a.nearFajr -> c.getString(R.string.wxa_fog_fajr, start, until)
                    else -> c.getString(R.string.wxa_from_until, start, until)
                },
                vis(a.value),
            ).joinToString(" · ")
            AlertKind.HEAT -> if (a.ongoing) c.hourString(R.string.wxa_heat_now, units.temp(a.value), until)
                else c.getString(R.string.wxa_heat_v, units.temp(a.value), start, until)
            AlertKind.WIND -> {
                val gust = units.speed(a.value) + " " + c.getString(if (units.fahrenheit) R.string.wx_mph else R.string.wx_kmh)
                if (a.ongoing) c.hourString(R.string.wxa_wind_now, gust, until) else c.hourString(R.string.wxa_wind_v, gust, at(a.from))
            }
        }
    }

    /**
     * The weather page's detail an alert opens (the in-app alerts' mapping, round 11: rain's page for rain, the air's for
     * dust; and thunder's rain, fog's visibility, heat's feels-like, wind's wind). The name of its `Detail`.
     */
    fun detail(k: AlertKind): String = when (k) {
        AlertKind.THUNDER, AlertKind.RAIN -> "RAIN"; AlertKind.DUST -> "AIR"; AlertKind.FOG -> "VISIBILITY"
        AlertKind.HEAT -> "FEELS"; AlertKind.WIND -> "WIND"
    }
}
