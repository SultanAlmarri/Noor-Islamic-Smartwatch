package com.noor.app.weather

import com.noor.prayer.geo.dayIn
import com.noor.prayer.geo.momentIn
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * (0.36, fog) Fog in the coming night and morning: when, how likely, and how far one may see. No Android here, so the
 * tests check it and the alerts can use it as it is.
 *
 * The best source is DWD's MOSMIX at a station near the place ([Mosmix.fog]: a calibrated probability of fog in each
 * hour). Where no station is near, Open-Meteo's forecast stands in: hours whose weather code is fog (45, 48), or whose
 * visibility falls under 1 km in air at least 90% humid, are fog, but with no probability ([DawnFog.chance] null),
 * since the model gives none.
 */
object FogOutlook {
    /** The lowest chance (%) worth a line on the weather page. */
    const val SHOW_CHANCE = 20
    /** From this chance (%) fog is "likely" rather than "possible". */
    const val LIKELY_CHANCE = 50
    /** Fog, by its definition: visibility under 1 km. */
    const val FOG_METRES = 1000f
    /** The morning ends, for fog, at this local hour: the window is the night and morning up to it. */
    val MORNING_ENDS: LocalTime = LocalTime.of(11, 0)

    enum class Source { MOSMIX, MODEL }

    /**
     * Fog ahead. [from] to [until] are the hours whose chance reaches the threshold around the likeliest one ([peakAt],
     * the start of that hour). [lowestVisibility] is the least visibility forecast in those hours (m, NaN if none).
     */
    data class DawnFog(
        val chance: Int?,
        val from: Instant,
        val until: Instant,
        val peakAt: Instant,
        val lowestVisibility: Float,
        val source: Source,
    ) {
        val likely: Boolean get() = (chance ?: 0) >= LIKELY_CHANCE
    }

    /**
     * The window fog is looked for in, from [now]: up to the next [MORNING_ENDS] that is at least three hours away
     * (so a morning that is nearly over gives way to the next night and morning).
     */
    fun window(now: Instant, zone: ZoneId): Pair<Instant, Instant> {
        val today = now.dayIn(zone)
        val end = today.atTime(MORNING_ENDS).momentIn(zone)
        return now to if (end.epochSecond - now.epochSecond < 3 * 3600) today.plusDays(1).atTime(MORNING_ENDS).momentIn(zone) else end
    }

    /**
     * Fog in the coming night and morning, or null when none reaches [minChance] (MOSMIX) or none is forecast (the
     * model). For the alerts: call it with the kept data ([FogRepository.mosmix] and the weather's forecast).
     */
    fun dawnFog(mosmix: Mosmix?, forecast: Forecast?, now: Instant, zone: ZoneId, minChance: Int = SHOW_CHANCE): DawnFog? {
        val (a, b) = window(now, zone)
        if (mosmix != null && mosmix.offers(mosmix.fog) && covers(mosmix, a, b)) return fromMosmix(mosmix, a, b, minChance)
        return forecast?.let { fromModel(it, a, b) }
    }

    /** Whether the station's forecast reaches over most of the window. */
    private fun covers(m: Mosmix, a: Instant, b: Instant): Boolean = m.size > 0 && m.time[0] <= a.epochSecond + 3600 && m.time[m.size - 1] >= b.epochSecond

    /** From MOSMIX: each step's fog chance is for the hour before it. */
    fun fromMosmix(m: Mosmix, a: Instant, b: Instant, minChance: Int = SHOW_CHANCE): DawnFog? {
        // The hours that end after [a] and begin before [b].
        val idx = m.time.indices.filter { m.time[it] > a.epochSecond && m.time[it] - 3600 < b.epochSecond && !m.fog[it].isNaN() }
        if (idx.isEmpty()) return null
        val peak = idx.maxBy { m.fog[it] }
        val top = m.fog[peak]
        if (top < minChance) return null
        // The run of hours at or above the threshold that holds the peak.
        var i0 = idx.indexOf(peak); var i1 = i0
        while (i0 > 0 && m.fog[idx[i0 - 1]] >= minChance && idx[i0 - 1] == idx[i0] - 1) i0--
        while (i1 < idx.size - 1 && m.fog[idx[i1 + 1]] >= minChance && idx[i1 + 1] == idx[i1] + 1) i1++
        val first = idx[i0]; val last = idx[i1]
        val vis = (first..last).map { m.visibility[it] }.filter { !it.isNaN() }.minOrNull() ?: Float.NaN
        return DawnFog(
            top.roundToInt(),
            Instant.ofEpochSecond(maxOf(a.epochSecond, m.time[first] - 3600)), Instant.ofEpochSecond(m.time[last]),
            Instant.ofEpochSecond(maxOf(a.epochSecond, m.time[peak] - 3600)), vis, Source.MOSMIX,
        )
    }

    /** From Open-Meteo's hours: fog where the visibility is under 1 km or the code says fog. No probability. */
    fun fromModel(fc: Forecast, a: Instant, b: Instant): DawnFog? {
        val h = fc.hourly
        // (Dust also brings the model's visibility under 1 km: without the fog code, only near-saturated air counts.)
        fun foggy(i: Int) = h.code.getOrElse(i) { -1 } in setOf(45, 48) ||
            (h.visibility.getOrElse(i) { Float.NaN }.let { !it.isNaN() && it < FOG_METRES } && h.humidity.getOrElse(i) { 0f } >= 90f)
        val idx = (0 until h.size).filter { h.time[it] >= a.epochSecond - 3599 && h.time[it] < b.epochSecond }
        val fogHours = idx.filter { foggy(it) }
        if (fogHours.isEmpty()) return null
        // The thickest hour (least visibility), and the run of fog hours around it.
        val peak = fogHours.minBy { h.visibility.getOrElse(it) { Float.NaN }.let { v -> if (v.isNaN()) FOG_METRES else v } }
        var i0 = peak; var i1 = peak
        while (i0 - 1 in idx && foggy(i0 - 1)) i0--
        while (i1 + 1 in idx && foggy(i1 + 1)) i1++
        val vis = (i0..i1).map { h.visibility.getOrElse(it) { Float.NaN } }.filter { !it.isNaN() }.minOrNull() ?: Float.NaN
        return DawnFog(null, Instant.ofEpochSecond(maxOf(a.epochSecond, h.time[i0])), Instant.ofEpochSecond(h.time[i1] + 3600),
            Instant.ofEpochSecond(maxOf(a.epochSecond, h.time[peak])), vis, Source.MODEL)
    }

    /** The hour and chance (%) of the likeliest thunderstorm from [a] to [b] at the station, or null below [minChance] or not offered. */
    fun thunder(m: Mosmix, a: Instant, b: Instant, minChance: Int = 10): Pair<Instant, Int>? {
        val idx = m.time.indices.filter { m.time[it] > a.epochSecond && m.time[it] - 3600 < b.epochSecond && !m.thunder[it].isNaN() }
        val peak = idx.maxByOrNull { m.thunder[it] } ?: return null
        if (m.thunder[peak] < minChance) return null
        return Instant.ofEpochSecond(maxOf(a.epochSecond, m.time[peak] - 3600)) to m.thunder[peak].roundToInt()
    }

    /** The station's least visibility from [a] to [b] and the start of its hour, or null without any. */
    fun lowestVisibility(m: Mosmix, a: Instant, b: Instant): Pair<Instant, Float>? {
        val idx = m.time.indices.filter { m.time[it] > a.epochSecond && m.time[it] - 3600 < b.epochSecond && !m.visibility[it].isNaN() }
        val low = idx.minByOrNull { m.visibility[it] } ?: return null
        return Instant.ofEpochSecond(maxOf(a.epochSecond, m.time[low] - 3600)) to m.visibility[low]
    }

    /** The highest of [v] from [a] to [b] (the hours ending in that span), NaN without any. */
    fun peakOf(m: Mosmix, v: FloatArray, a: Instant, b: Instant): Float =
        m.time.indices.filter { m.time[it] > a.epochSecond && m.time[it] - 3600 < b.epochSecond && !v[it].isNaN() }.maxOfOrNull { v[it] } ?: Float.NaN
}
