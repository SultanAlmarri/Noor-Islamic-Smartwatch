package com.noor.prayer

import com.noor.prayer.astro.SolarPosition
import com.noor.prayer.geo.byNewerLaw
import com.noor.prayer.geo.offsetAt
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sqrt
import kotlin.math.tan

/** Times for one civil day. [seconds] are unrounded; [minutes] are the published (rounded + adjusted) values. */
data class PrayerDay(
    val date: LocalDate,
    val zone: ZoneId,
    val profileId: String,
    /** Unrounded event time, seconds after local midnight (NaN when the event does not occur). */
    val seconds: Map<Prayer, Double>,
    /** Final displayed time in minutes after local midnight, or null when the event does not occur. */
    val minutes: Map<Prayer, Int?>,
) {
    /**
     * The moment of [p]. Minutes count from midnight on the clock in force at local noon (the engine's reference),
     * so on daylight-saving change days the conversion uses that same offset rather than the one at midnight.
     */
    fun instant(p: Prayer): Instant? = minutes[p]?.let { Instant.ofEpochSecond(date.atStartOfDay().toEpochSecond(noon) + it * 60L) }

    /** (Read when the day is made, not when a moment is asked for: the moments stay where they are though the zone gets another clock, [com.noor.prayer.geo.byNewerLaw].) */
    private val noon: ZoneOffset = zone.offsetAt(date.atTime(12, 0))

    /**
     * [minutes] as the clock on the wall shows them, for the screens (25 December 2026). The two differ on one night a
     * year, where the clocks change and Fajr (or the Isha of the evening before) comes before the change: in March, from
     * about 61 N up (Tromso, 28 March 2027: 02:58 counted on noon's clock, a time that clock skips; the moment is 01:58).
     */
    val clock: Map<Prayer, Int?> by lazy {
        minutes.mapValues { (p, m) -> m?.plus((zone.offsetAt(instant(p)!!).totalSeconds - noon.totalSeconds) / 60) }
    }
}

/**
 * The prayer-time engine. Pure Kotlin, no Android dependencies, deterministic.
 * Solar positions: NREL SPA (topocentric, refraction handled explicitly by the profile).
 */
object PrayerEngine {

    private const val REFRACTION_DEG = 0.5667          // 34 arc-minutes at the horizon
    private const val IAC_DIP_PER_SQRT_M = 0.0353333    // IAC elevation formula, deg per sqrt(metre)

    /**
     * (0.33) The days worked out last, by everything they depend on. The engine is a pure function of these, so a day
     * found here is the very object [computeUncached] would make again (`ComputeCacheTest` checks it across places,
     * dates and methods). Every screen, widget, tile, complication, notification and alert planner asks for the same few
     * days again and again (the countdown's three days each minute, the alert planner's ten days for each of its plans);
     * each day costs about a hundred solar positions.
     */
    private data class DayKey(
        val date: LocalDate, val location: GeoPoint, val zone: ZoneId, val profile: CalculationProfile,
        val user: UserAdjustments, val isRamadan: Boolean, val newerLaw: Boolean,
    )

    private const val CACHE_DAYS = 64
    private val cache = object : LinkedHashMap<DayKey, PrayerDay>(CACHE_DAYS * 2, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<DayKey, PrayerDay>?) = size > CACHE_DAYS
    }

    fun compute(
        date: LocalDate,
        location: GeoPoint,
        zone: ZoneId,
        profile: CalculationProfile,
        user: UserAdjustments = UserAdjustments(),
        isRamadan: Boolean = false,
    ): PrayerDay {
        val key = DayKey(date, location, zone, profile, user, isRamadan, zone.byNewerLaw)
        synchronized(cache) { cache[key] }?.let { return it }
        // (Worked out outside the lock: two threads asking for the same new day at once both work it out, identically.)
        val day = computeUncached(date, location, zone, profile, user, isRamadan)
        synchronized(cache) { cache[key] = day }
        return day
    }

    /** [compute] without the cache (the tests compare the two). */
    internal fun computeUncached(
        date: LocalDate,
        location: GeoPoint,
        zone: ZoneId,
        profile: CalculationProfile,
        user: UserAdjustments,
        isRamadan: Boolean,
    ): PrayerDay {
        val point = referencePointFor(profile, location) ?: location
        val midOf = { d: LocalDate -> midnight(d, zone) }
        val mid = midOf(date)
        val (raw, minutes) = dayMinutes(date, mid, point, profile, user, isRamadan, midOf)
        // (0.35 bug hunt) The evening never runs past the next morning: Isha is never after the next day's Fajr. Where the
        // night is a few hours long or less (high latitudes in summer) a fixed interval after Maghrib (Umm al-Qura, Qatar,
        // Portugal: 80 to 120 minutes) can reach past the next Fajr, and the precaution minutes of a method (Dubai's Fajr
        // -2) or the user's own minutes can put Fajr a minute or two before the Isha of the night before (the middle of the
        // night puts both at the same moment): the countdown then went Maghrib, Fajr, Isha, and the Fajr Adhan rang before
        // the Isha Adhan. Isha then begins with that Fajr (the night's two ends meet, as the middle of the night rule has
        // them). Where the next day has no Fajr at all (no high-latitude rule) and Isha would come after the next sunrise,
        // there is no Isha that night. Elsewhere (Isha more than four hours before this day's Fajr a day later: the next
        // Fajr is within minutes of it) the next day is not looked at and nothing changes. (Where this day has no Fajr, the
        // next may have one: Oslo's ISNA Fajr comes back on 12 August, and it is looked at.)
        val isha = minutes[Prayer.ISHA]
        val fajr = minutes[Prayer.FAJR]
        if (isha != null && (fajr == null || isha + 240 > fajr + 1440)) {
            val next = date.plusDays(1)
            val nextMid = midOf(next)
            // (Only Fajr and sunrise of the next day are read: this bound changes Isha alone, so they are its final times.)
            val nextDay = dayMinutes(next, nextMid, point, profile, user, false, midOf).second
            val shift = Math.round((nextMid - mid) / 60.0).toInt()
            val nextFajr = nextDay[Prayer.FAJR]?.plus(shift)
            val nextShuruq = nextDay[Prayer.SHURUQ]?.plus(shift)
            when {
                nextFajr != null -> if (isha > nextFajr) minutes[Prayer.ISHA] = nextFajr
                nextShuruq != null -> if (isha > nextShuruq) minutes[Prayer.ISHA] = null
            }
        }
        return PrayerDay(date, zone, profile.id, raw, minutes)
    }

    /** Local midnight of [date] on the clock in force at its noon, in epoch seconds (the engine's reference). */
    private fun midnight(date: LocalDate, zone: ZoneId): Double {
        val offset: ZoneOffset = zone.offsetAt(date.atTime(12, 0))
        return date.atStartOfDay().toEpochSecond(offset).toDouble()
    }

    /** One day's continuous times and its minutes (the method's, then the user's), before the bound across days. */
    private fun dayMinutes(
        date: LocalDate, mid: Double, point: GeoPoint, profile: CalculationProfile, user: UserAdjustments, isRamadan: Boolean,
        midOf: (LocalDate) -> Double,
    ): Pair<Map<Prayer, Double>, LinkedHashMap<Prayer, Int?>> {
        val dT = SolarPosition.deltaT(date.year)
        val raw = rawEvents(date, mid, point, profile, user, dT, isRamadan, midOf)
        // The method's own minutes (rounded, with its precaution minutes), then the user's.
        val method = HashMap<Prayer, Int>()
        for (p in Prayer.entries) {
            val s = raw.getValue(p)
            if (!s.isNaN()) method[p] = round(s, profile.rounding(p)) + profile.offset(p, point.latitude)
        }
        // (0.33 bug hunt) Asr never before Dhuhr. Where the Sun barely clears the horizon at noon (the Arctic and the
        // Antarctic in the weeks around polar night) one more shadow length comes within a minute or two of noon, and a
        // method that adds more precaution minutes to Dhuhr than to Asr (Dubai +2/0, the Moonsighting Committee +5/0,
        // Morocco +5/0, ...) put Asr before Dhuhr: the countdown then ran to Asr first, and the list showed them out of
        // order. Asr then begins with Dhuhr. Nowhere else can this change a time.
        val dhuhr = method[Prayer.DHUHR]
        val asr = method[Prayer.ASR]
        if (dhuhr != null && asr != null && asr < dhuhr) method[Prayer.ASR] = dhuhr
        val minutes = LinkedHashMap<Prayer, Int?>()
        for (p in Prayer.entries) minutes[p] = method[p]?.let { it + (user.minuteOffsets[p] ?: 0) }
        return raw to minutes
    }

    /** The profile's reference point if [location] is inside its area, else null. */
    fun referencePointFor(profile: CalculationProfile, location: GeoPoint): GeoPoint? =
        profile.referencePoint?.takeIf { Places.distanceKm(it, location) <= profile.referenceRadiusKm }

    private fun round(sec: Double, mode: Rounding): Int = when (mode) {
        Rounding.UP -> ceil(sec / 60.0 - 1e-9).toInt()
        Rounding.NEAREST -> floor(sec / 60.0 + 0.5).toInt()
    }

    /** Continuous event times in seconds after local midnight. */
    internal fun rawEvents(
        date: LocalDate, mid: Double, p: GeoPoint, profile: CalculationProfile, user: UserAdjustments,
        dT: Double, isRamadan: Boolean,
        /** Local midnight of another date, for the middle of the night rule's real nights (by default 24 hours a day). */
        midOf: (LocalDate) -> Double = { d -> mid + (d.toEpochDay() - date.toEpochDay()) * 86400.0 },
    ): Map<Prayer, Double> {
        val lat = p.latitude
        val lon = p.longitude
        val transit = transitLocal(date, mid, lon, dT)
        val altNoon = SolarPosition.elevation(mid + transit, lat, lon, 0.0, dT)
        val zNoon = (90.0 - altNoon) * PI / 180.0
        val shadow = (user.asrSchool ?: profile.asrSchool).shadowFactor
        val asrAlt = atan(1.0 / (shadow + tan(zNoon))) * 180.0 / PI

        val horizon = horizon(date, p, profile)

        val tH = transit / 3600.0
        fun solve(target: Double, guessH: Double, before: Boolean): Double =
            sideOfNoon(solveAltitude(mid, guessH, target, lat, lon, dT), transit, before)

        val shuruq = solve(horizon, tH - 5.8, true)
        val sunset = solve(horizon, tH + 5.8, false)
        val asr = solve(asrAlt, tH + 3.3, false)
        var fajr = solve(-profile.fajrAngle, tH - 7.0, true)
        var maghrib = profile.maghribAngle?.let { solve(-it, tH + 5.9, false) } ?: sunset
        val ishaMin = if (isRamadan) profile.ishaMinutesAfterMaghribRamadan ?: profile.ishaMinutesAfterMaghrib else profile.ishaMinutesAfterMaghrib
        var isha = when {
            ishaMin != null -> if (sunset.isNaN()) Double.NaN else sunset + ishaMin * 60.0
            else -> solve(-(profile.ishaAngle ?: 18.0), tH + 7.0, false)
        }

        val shafaq = profile.seasonalTwilight
        if (shafaq != null) {
            // Moonsighting Committee Worldwide: the seasonal bounds take the place of a high-latitude rule.
            if (!shuruq.isNaN() && !sunset.isNaN()) {
                if (lat >= 55.0) {
                    val seventh = (86400.0 - (sunset - shuruq)) / 7.0
                    fajr = shuruq - seventh
                    if (ishaMin == null) isha = sunset + seventh
                }
                val safeFajr = shuruq - MoonsightingSeason.secondsBeforeSunrise(lat, date)
                if (fajr.isNaN() || fajr < safeFajr) fajr = safeFajr
                if (ishaMin == null) {
                    val safeIsha = sunset + MoonsightingSeason.secondsAfterSunset(lat, date, shafaq)
                    if (isha.isNaN() || isha > safeIsha) isha = safeIsha
                }
            }
        } else if (user.highLatitudeRule != HighLatitudeRule.NONE && !shuruq.isNaN() && !sunset.isNaN()) {
            // High-latitude safeguard (applies only when twilight is missing or longer than the rule allows)
            val night = 86400.0 - (sunset - shuruq)
            // (0.35 bug hunt) The middle of the night is the middle of a real night: Fajr's of the night that ends with this
            // sunrise (from the day before's sunset), Isha's (and a Maghrib by angle) of the night that begins with this
            // sunset (to the next day's sunrise). Until 0.34 both were taken from this day's own sunrise and sunset (24 hours
            // less the day), as praytimes.org's reference code does: the Isha of one night and the Fajr that ends it then
            // fell on two slightly different "middles", and on about one day in five Fajr came a minute before the Isha of
            // the night before (Oslo, Edinburgh, Reykjavik in summer). Now both are the same moment. The other rules keep
            // this day's night: their portions (at most 18/60 or 1/7 of it on each side) leave hours between the two.
            val nightBefore: Double
            val nightAfter: Double
            if (user.highLatitudeRule == HighLatitudeRule.MIDDLE_OF_NIGHT) {
                val before = date.minusDays(1); val after = date.plusDays(1)
                val lastSunset = midOf(before) + horizonEvent(before, midOf(before), p, profile, rising = false) - mid
                val nextSunrise = midOf(after) + horizonEvent(after, midOf(after), p, profile, rising = true) - mid
                // (Where the day before had no sunset or the next no sunrise (the edge of the midnight sun), this day's.)
                nightBefore = (shuruq - lastSunset).takeIf { it > 0 && it < 86400.0 } ?: night
                nightAfter = (nextSunrise - sunset).takeIf { it > 0 && it < 86400.0 } ?: night
            } else {
                nightBefore = night; nightAfter = night
            }
            fun portion(angle: Double) = when (user.highLatitudeRule) {
                HighLatitudeRule.ANGLE_BASED -> angle / 60.0
                HighLatitudeRule.MIDDLE_OF_NIGHT -> 0.5
                HighLatitudeRule.ONE_SEVENTH -> 1.0 / 7.0
                HighLatitudeRule.NONE -> 1.0
            }
            // (0.33 bug hunt) Where the Sun never goes as far down as a Maghrib by angle (Tehran 4.5°, Jafari 4°: Helsinki,
            // Oslo, Reykjavik in summer), Maghrib was missing altogether while sunset, Fajr and Isha were given: it is
            // bounded as Fajr and Isha are, as praytimes.org's reference code for these methods does (adjustHighLats).
            // Where it does occur it stays as it is, however late.
            profile.maghribAngle?.let { a -> if (maghrib.isNaN()) maghrib = sunset + portion(a) * nightAfter }
            val fajrLimit = portion(profile.fajrAngle) * nightBefore
            if (fajr.isNaN() || shuruq - fajr > fajrLimit) fajr = shuruq - fajrLimit
            if (ishaMin == null) {
                val ishaLimit = portion(profile.ishaAngle ?: 18.0) * nightAfter
                if (isha.isNaN() || isha - sunset > ishaLimit) isha = sunset + ishaLimit
                // (0.33 bug hunt) Never before Maghrib. With Maghrib by angle, the bound put Isha before a late Maghrib
                // (Tehran and Jafari with a seventh of the night above about 55°): Isha then begins with Maghrib.
                if (!maghrib.isNaN() && isha < maghrib) isha = maghrib
            }
        }

        return linkedMapOf(
            Prayer.FAJR to fajr, Prayer.SHURUQ to shuruq, Prayer.DHUHR to transit,
            Prayer.ASR to asr, Prayer.MAGHRIB to maghrib, Prayer.ISHA to isha,
        )
    }

    /** The altitude of sunrise and sunset for [profile] at [p] on [date] (refraction, the Sun's radius, any dip). */
    private fun horizon(date: LocalDate, p: GeoPoint, profile: CalculationProfile): Double {
        val dip = profile.horizonExtraDeg + if (profile.elevationAffectsHorizon) IAC_DIP_PER_SQRT_M * sqrt(maxOf(p.elevationM, 0.0)) else 0.0
        return -(semidiameter(date) + REFRACTION_DEG + dip)
    }

    /** [t] when it is on the asked side of noon ([before] it, or after it) and inside a sane window; else NaN. */
    private fun sideOfNoon(t: Double, transit: Double, before: Boolean): Double {
        if (t.isNaN()) return Double.NaN
        if (before && t >= transit) return Double.NaN
        if (!before && t <= transit) return Double.NaN
        if (t < -6 * 3600 || t > 30 * 3600) return Double.NaN
        return t
    }

    /**
     * Sunrise ([rising]) or sunset of [date], in seconds after that date's local midnight [mid]: the very value [rawEvents]
     * finds for that date (the same steps from the same numbers), so the night it bounds is the same night on both days.
     */
    private fun horizonEvent(date: LocalDate, mid: Double, p: GeoPoint, profile: CalculationProfile, rising: Boolean): Double {
        val dT = SolarPosition.deltaT(date.year)
        val transit = transitLocal(date, mid, p.longitude, dT)
        val tH = transit / 3600.0
        return sideOfNoon(solveAltitude(mid, if (rising) tH - 5.8 else tH + 5.8, horizon(date, p, profile), p.latitude, p.longitude, dT), transit, rising)
    }

    /** Meridian transit in seconds after local midnight. */
    private fun transitLocal(date: LocalDate, mid: Double, lon: Double, dT: Double): Double {
        var utDay = date.toEpochDay() * 86400.0
        var t = SolarPosition.transit(utDay, lon, dT) - mid
        if (t < 0) { utDay += 86400.0; t = SolarPosition.transit(utDay, lon, dT) - mid }
        else if (t >= 86400) { utDay -= 86400.0; t = SolarPosition.transit(utDay, lon, dT) - mid }
        // (25 December 2026) Near the date line (Fiji, Tuvalu, Gisborne, Chatham, Anadyr, Adak) solar noon comes at about
        // midnight UTC, and on one or two days a year one UTC day holds two of them: its first belongs to the local day
        // before, its second to [date], and the next UTC day's first already to the day after. Neither step above lands in
        // [date] then; until now the noon of the day before was taken, and [date] had no Fajr, sunrise or Asr.
        if (t < 0 || t >= 86400) t = SolarPosition.transit(minOf(utDay, date.toEpochDay() * 86400.0), lon, dT, second = true) - mid
        return t
    }

    /** Newton iteration on the Sun's topocentric geometric altitude (same scheme as the research reference). */
    private fun solveAltitude(mid: Double, guessH: Double, target: Double, lat: Double, lon: Double, dT: Double): Double {
        var t = mid + guessH * 3600.0
        repeat(12) {
            val f = SolarPosition.elevation(t, lat, lon, 0.0, dT) - target
            val d = (SolarPosition.elevation(t + 30, lat, lon, 0.0, dT) - SolarPosition.elevation(t - 30, lat, lon, 0.0, dT)) / 60.0
            if (d == 0.0 || d.isNaN()) return Double.NaN
            val step = (f / d).coerceIn(-3600.0, 3600.0)
            t -= step
            if (abs(step) < 0.01) {
                val err = SolarPosition.elevation(t, lat, lon, 0.0, dT) - target
                return if (abs(err) < 1e-4) t - mid else Double.NaN
            }
        }
        return Double.NaN
    }

    /** Solar semidiameter used by the research reference (959.63"/r with a 3-term distance series). */
    internal fun semidiameter(date: LocalDate): Double {
        val n = (date.toEpochDay() - LocalDate.of(2000, 1, 1).toEpochDay()) - 0.5 + 0.33
        val g = (357.529 + 0.98560028 * n) * PI / 180.0
        val r = 1.00014 - 0.01671 * cos(g) - 0.00014 * cos(2 * g)
        return 959.63 / 3600.0 / r
    }
}
