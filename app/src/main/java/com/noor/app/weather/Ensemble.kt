package com.noor.app.weather

import com.noor.prayer.geo.dayIn
import org.json.JSONObject
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * (0.36, plan 036 places) ECMWF's ensemble, through Open-Meteo's Ensemble API: the same forecast run 51 times, each
 * started a little differently (the control and 50 members of IFS ENS at 0.25°, out to 15 days). Where the runs agree
 * the forecast is sure; where they spread apart it is not. Only temperature (°C) and precipitation (mm in the hour
 * before each time) are asked for.
 *
 * [temp] and [rain] are member by hour; NaN where the service gave nothing.
 */
class Ensemble(val time: LongArray, val temp: Array<FloatArray>, val rain: Array<FloatArray>, val fetchedAt: Long) {
    val members: Int get() = temp.size
    val hours: Int get() = time.size

    companion object {
        const val MODEL = "ecmwf_ifs025"

        /** Reads the answer; throws on one that is not an ensemble (fewer than ten members, or no hours). */
        fun parse(json: String, fetchedAt: Long): Ensemble {
            val h = JSONObject(json).getJSONObject("hourly")
            val t = h.getJSONArray("time").let { a -> LongArray(a.length()) { a.getLong(it) } }
            fun members(base: String): Array<FloatArray> {
                // The control is "<base>", the members "<base>_member01" to "_member50", in that order.
                val keys = h.keys().asSequence().filter { it == base || it.startsWith(base + "_member") }.sortedWith(compareBy({ it != base }, { it })).toList()
                return Array(keys.size) { m ->
                    val a = h.getJSONArray(keys[m])
                    FloatArray(t.size) { i -> if (i >= a.length() || a.isNull(i)) Float.NaN else a.optDouble(i, Double.NaN).toFloat() }
                }
            }
            val temp = members("temperature_2m"); val rain = members("precipitation")
            require(t.isNotEmpty() && temp.size >= 10) { "not an ensemble: ${temp.size} members, ${t.size} hours" }
            return Ensemble(t, temp, rain, fetchedAt)
        }

        /** The [q] quantile (0–1) of [v] (sorted in place), straight between the values around it; NaN for none. */
        fun quantile(v: FloatArray, n: Int, q: Float): Float {
            if (n == 0) return Float.NaN
            java.util.Arrays.sort(v, 0, n)
            val x = q * (n - 1); val i = x.toInt(); val f = x - i
            return if (i + 1 < n) v[i] + (v[i + 1] - v[i]) * f else v[i]
        }
    }
}

/**
 * How sure the forecast is, worked out from an [Ensemble] for a place in [zone]: hour by hour the 10th, 50th and 90th
 * percentiles of the temperature and the share of runs with rain in the hour; day by day the same for the day's high
 * and low, and the share of runs that bring at least [WET_DAY_MM] of rain in the day.
 *
 * The page does not draw these values as they are (the ensemble's grid and model are not those of the forecast it
 * shows): it draws the spread around its own forecast, [spreadAt] and [Day.highBelow]/[Day.highAbove].
 */
class Confidence(e: Ensemble, val zone: ZoneId) {
    val fetchedAt = e.fetchedAt
    val members = e.members
    val time: LongArray = e.time
    val p10 = FloatArray(e.hours); val p50 = FloatArray(e.hours); val p90 = FloatArray(e.hours)
    /** The share (0–1) of runs with at least [WET_HOUR_MM] in the hour before each time. */
    val wetHour = FloatArray(e.hours)
    val days: List<Day>

    data class Day(
        val date: LocalDate, val members: Int,
        val highP10: Float, val highP50: Float, val highP90: Float,
        val lowP10: Float, val lowP50: Float, val lowP90: Float,
        /** The share (0–1) of runs with at least [WET_DAY_MM] of rain in the day. */
        val rainShare: Float,
    ) {
        /** How far below and above the middle run the high goes (10th and 90th percentile), °C: ≤ 0 and ≥ 0. */
        val highBelow get() = highP10 - highP50
        val highAbove get() = highP90 - highP50
        val lowBelow get() = lowP10 - lowP50
        val lowAbove get() = lowP90 - lowP50
        val highSpread get() = highP90 - highP10

        /**
         * What is worth saying of the day, or null when nothing is: the page shows it only where it matters (the
         * runs split on rain; they agree on rain the forecast's own chance plays down, or on a dry day it makes
         * likely; the high is unsure by [UNSURE_HIGH] °C or more). [mainChance]: the forecast's own chance of rain for
         * the day (%), NaN if unknown.
         */
        fun say(mainChance: Float): Say? = when {
            rainShare.isNaN() -> null
            rainShare >= 0.3f && rainShare <= 0.7f -> Say.UnsureRain((rainShare * 10f).roundToInt() * 10)
            rainShare >= 0.9f && (mainChance.isNaN() || mainChance < 50f) -> Say.AgreeRain
            rainShare <= 0.1f && !mainChance.isNaN() && mainChance >= 40f -> Say.AgreeDry
            !highSpread.isNaN() && highSpread >= UNSURE_HIGH -> Say.UnsureHigh(highBelow, highAbove)
            else -> null
        }
    }

    sealed interface Say {
        data object AgreeRain : Say
        data object AgreeDry : Say
        /** [percent]: the share of runs bringing rain, to the nearest ten. */
        data class UnsureRain(val percent: Int) : Say
        /** The high's 10th and 90th percentiles, as offsets (°C) from the middle run. */
        data class UnsureHigh(val below: Float, val above: Float) : Say
    }

    init {
        val n = e.members; val buf = FloatArray(n)
        for (i in 0 until e.hours) {
            var k = 0; var wet = 0; var counted = 0
            for (m in 0 until n) {
                val v = e.temp[m][i]; if (!v.isNaN()) buf[k++] = v
                val r = e.rain.getOrNull(m)?.getOrNull(i) ?: Float.NaN
                if (!r.isNaN()) { counted++; if (r >= WET_HOUR_MM) wet++ }
            }
            p10[i] = Ensemble.quantile(buf, k, 0.1f); p50[i] = Ensemble.quantile(buf, k, 0.5f); p90[i] = Ensemble.quantile(buf, k, 0.9f)
            wetHour[i] = if (counted == 0) Float.NaN else wet.toFloat() / counted
        }
        // The days: the temperature of the hours from the day's midnight to the next; the rain of the hours that end in
        // the day (Open-Meteo's rain at a time fell in the hour before it). A day needs 20 hours of each.
        val byDay = LinkedHashMap<LocalDate, Pair<MutableList<Int>, MutableList<Int>>>()
        for (i in 0 until e.hours) {
            byDay.getOrPut(Instant.ofEpochSecond(e.time[i]).dayIn(zone)) { mutableListOf<Int>() to mutableListOf() }.first += i
            byDay.getOrPut(Instant.ofEpochSecond(e.time[i] - 1).dayIn(zone)) { mutableListOf<Int>() to mutableListOf() }.second += i
        }
        days = byDay.mapNotNull { (date, idx) ->
            val (tIdx, rIdx) = idx
            if (tIdx.size < 20 || rIdx.size < 20) return@mapNotNull null
            val hi = FloatArray(n); val lo = FloatArray(n); var kh = 0
            var wet = 0; var counted = 0
            for (m in 0 until n) {
                var mx = Float.NEGATIVE_INFINITY; var mn = Float.POSITIVE_INFINITY; var any = false
                for (i in tIdx) { val v = e.temp[m][i]; if (!v.isNaN()) { any = true; if (v > mx) mx = v; if (v < mn) mn = v } }
                if (any) { hi[kh] = mx; lo[kh] = mn; kh++ }
                val rm = e.rain.getOrNull(m)
                if (rm != null) {
                    var sum = 0f; var got = 0
                    for (i in rIdx) { val r = rm[i]; if (!r.isNaN()) { sum += r; got++ } }
                    if (got >= 20) { counted++; if (sum >= WET_DAY_MM) wet++ }
                }
            }
            val loCopy = lo.copyOf(kh)
            Day(date, n,
                Ensemble.quantile(hi, kh, 0.1f), Ensemble.quantile(hi, kh, 0.5f), Ensemble.quantile(hi, kh, 0.9f),
                Ensemble.quantile(loCopy, kh, 0.1f), Ensemble.quantile(loCopy, kh, 0.5f), Ensemble.quantile(loCopy, kh, 0.9f),
                if (counted == 0) Float.NaN else wet.toFloat() / counted)
        }
    }

    fun day(date: LocalDate): Day? = days.firstOrNull { it.date == date }

    /**
     * How far below and above the middle run the temperature goes at [epochSec] (10th and 90th percentiles, °C,
     * straight between the hours), or null outside the ensemble's hours.
     */
    fun spreadAt(epochSec: Long): Pair<Float, Float>? {
        if (time.size < 2 || epochSec < time[0] || epochSec > time[time.size - 1]) return null
        val x = (epochSec - time[0]) / 3600f; val i = x.toInt().coerceAtMost(time.size - 2); val f = x - i
        fun at(v: FloatArray) = v[i] + (v[i + 1] - v[i]) * f
        val mid = at(p50); val below = at(p10) - mid; val above = at(p90) - mid
        return if (below.isNaN() || above.isNaN()) null else below to above
    }

    /** Whether the ensemble is too old to show (its runs are six-hourly; after two days it says little of now). */
    fun stale(now: Instant): Boolean = now.epochSecond - fetchedAt > 48 * 3600L

    companion object {
        const val WET_DAY_MM = 1.0f
        const val WET_HOUR_MM = 0.1f
        const val UNSURE_HIGH = 5f
    }
}
