package com.noor.app.sky

import androidx.compose.runtime.mutableStateOf
import com.noor.app.ui.today.Weather
import com.noor.app.weather.Forecast
import java.time.Instant
import kotlin.math.abs
import kotlin.math.exp

/**
 * (0.36) The real weather of one local day, hour by hour (25 values, midnight to midnight), for the sky to follow
 * instead of drawing a day's weather of its own: how much low, middle and high cloud there is (0..1), the rain
 * (0..1, from millimetres an hour), thunder, showers, fog and dust (0..1). From the forecast the weather page shows
 * (Open-Meteo, Copernicus), only while the "Real weather" switch is on.
 *
 * The director still chooses which of the baked cloud sets pass, and passes them as before: by how closed the real
 * sky is, hour by hour, so the clouds keep gliding and never change at a stroke.
 */
internal class Observed(
    /** The day's first moment (unix seconds): the sky's day ([com.noor.app.ui.today.SkyScene]'s path) it belongs to. */
    val start: Long,
    val low: FloatArray, val mid: FloatArray, val high: FloatArray,
    val rain: FloatArray, val thunder: FloatArray, val showers: FloatArray,
    val fog: FloatArray, val dust: FloatArray,
) {
    /** For caching what is worked out from it: two days with the same weather share it. */
    val key: Int = listOf(low, mid, high, rain, thunder, showers, fog, dust).fold(start.hashCode()) { a, v -> 31 * a + v.contentHashCode() }

    /**
     * [v] at hour [h] of the day (0..24), straight between the hours. The rain, the thunder and the showers are those of the
     * hour that begins at each: they hold through it, and pass to the next hour's in the half hour round its end (straight
     * from hour to hour, a rain from 3 to 4 PM began at 2 and was over at 4, or before, at its end an hour late).
     */
    fun at(v: FloatArray, h: Float): Float {
        val x = h.coerceIn(0f, 24f); val i = x.toInt().coerceAtMost(23); val f = x - i
        if (v === rain || v === thunder || v === showers) {
            val k = Math.round(x); val d = x - k
            return if (k == 0 || abs(d) >= PASS) v[i] else v[k - 1] + (v[k] - v[k - 1]) * (d + PASS) / (2 * PASS)
        }
        return v[i] + (v[i + 1] - v[i]) * f
    }

    /** [v] over the two hours round hour [h] (their mean): for what must change slowly whatever the hours say. */
    fun around(v: FloatArray, h: Float): Float = (-4..4).map { at(v, h + it * 0.25f) }.average().toFloat()

    /** The kind of day it is, for what the director still asks of a day's character (fog only on a still day, and so on). */
    fun type(): Int {
        val mean = { v: FloatArray -> v.average().toFloat() }
        return when {
            thunder.max() > 0.5f -> if (mean(low) > 0.55f) Weather.STORMY else Weather.CONVECTIVE
            rain.max() > 0.35f && mean(low) > 0.5f -> Weather.RAINY
            mean(low) > 0.7f -> Weather.OVERCAST
            mean(mid) > 0.45f -> Weather.LAYERED
            showers.max() > 0.3f -> Weather.MIXED
            mean(low) > 0.15f -> Weather.FAIR
            else -> Weather.CLEAR
        }
    }

    /**
     * A copy whose hours up to [untilH] are [old]'s: a newer forecast changes only what is yet to come, so the clouds on
     * show (and the next to come) are not swapped for others when it arrives.
     */
    fun keeping(old: Observed?, untilH: Float): Observed {
        if (old == null || old.start != start) return this
        val n = (kotlin.math.ceil(untilH).toInt() + 1).coerceIn(0, 25)
        fun mix(a: FloatArray, b: FloatArray) = FloatArray(25) { if (it < n) b[it] else a[it] }
        return Observed(start, mix(low, old.low), mix(mid, old.mid), mix(high, old.high), mix(rain, old.rain), mix(thunder, old.thunder),
            mix(showers, old.showers), mix(fog, old.fog), mix(dust, old.dust))
    }

    companion object {
        /** How long before and after an hour's end its rain passes to the next hour's, in hours. */
        private const val PASS = 0.25f

        /** Today's real weather for the home sky (null: the switch is off, or there is no forecast for today). */
        val today = mutableStateOf<Observed?>(null)

        /** Rain of [mm] an hour as the sky shows it, 0..1: a drizzle faint, a downpour full. */
        fun rainLevel(mm: Float): Float = if (mm.isNaN() || mm < 0.05f) 0f else (1f - exp(-mm / 1.6f)).coerceIn(0f, 1f)

        private fun smooth(a: Float, b: Float, x: Float): Float { val t = ((x - a) / (b - a)).coerceIn(0f, 1f); return t * t * (3 - 2 * t) }

        /** The day from [start] to [end] (the sky's local day) out of [fc]; null where the forecast does not cover it. */
        fun of(fc: Forecast, start: Instant, end: Instant): Observed? {
            val h = fc.hourly
            if (h.size == 0 || start.epochSecond < h.time[0] - 3600 || end.epochSecond > h.time[h.size - 1] + 3600) return null
            val span = end.epochSecond - start.epochSecond
            val t = LongArray(25) { start.epochSecond + span * it / 24 }
            fun cover(v: FloatArray) = FloatArray(25) { (h.at(v, t[it]) / 100f).let { c -> if (c.isNaN()) 0f else c.coerceIn(0f, 1f) } }
            // The clouds and the fog at each hour; the rain and the thunder of the hour that begins there ([Forecast.Hourly.over]).
            val code = IntArray(25) { h.dryAt(t[it]) }; val wet = IntArray(25) { h.wetDuring(t[it]) }
            val dust = FloatArray(25) { k -> fc.air?.let { a -> a.at(a.dust, t[k]) }?.let { d -> if (d.isNaN()) 0f else smooth(60f, 500f, d) } ?: 0f }
            val fog = FloatArray(25) { k ->
                val vis = h.at(h.visibility, t[k]); val hum = h.at(h.humidity, t[k])
                val byCode = if (code[k] == 45 || code[k] == 48) 0.8f else 0f
                // (Low visibility in dry, dusty air is the dust, not fog.)
                val byVis = if (vis.isNaN() || hum.isNaN() || hum < 85f || dust[k] > 0.3f) 0f else 1f - smooth(600f, 5000f, vis)
                maxOf(byCode, byVis)
            }
            return Observed(
                start.epochSecond, cover(h.cloudLow), cover(h.cloudMid), cover(h.cloudHigh),
                FloatArray(25) { rainLevel(h.during(h.rain, t[it])) },
                FloatArray(25) { if (wet[it] in 95..99) 1f else 0f },
                FloatArray(25) { if (wet[it] in 80..82 || wet[it] in 85..86) 0.7f else 0f },
                fog, dust,
            )
        }
    }
}
