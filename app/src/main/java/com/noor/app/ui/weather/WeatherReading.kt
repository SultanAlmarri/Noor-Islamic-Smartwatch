package com.noor.app.ui.weather

import com.noor.app.weather.Forecast
import com.noor.prayer.Prayer
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * (0.36) What the weather page says, worked out from the forecast and the day's prayer times: no Android, so tests can
 * check it. Temperatures stay in °C here (the page converts); times are instants.
 *
 * [prayers]: today's and tomorrow's five prayers and Shuruq, in order.
 */
class WeatherReading(val fc: Forecast, val now: Instant, val zone: ZoneId, val prayers: List<Pair<Prayer, Instant>>) {
    private val h = fc.hourly
    val today: LocalDate = now.atZone(zone).toLocalDate()

    // ---- the sky at a moment ----

    /**
     * (Round 12) The Sun's own day: its noon, its prayers (Fajr to Isha), its sunrise and its sunset. Not the clock's
     * calendar day: where the clock shown is not the place's own (a place typed in while the phone keeps another time
     * zone), a calendar day holds the end of one solar day and the start of the next, and the Sun card showed sunrise
     * at 7:11 PM, sunset at 4:50 AM and the prayers' names on top of each other (found 9 December 2026).
     */
    class SunDay(val noon: Long, val prayers: List<Pair<Prayer, Instant>>, val rise: Long?, val set: Long?)

    /**
     * The Sun's day for [date] on the clock shown: the solar noon nearest the clock's noon when the clock is the place's
     * own (they are within three hours); otherwise, for today, the solar noon nearest now, and for another date the one
     * nearest its clock noon.
     */
    fun sunDay(date: LocalDate): SunDay {
        // (Every other date counts on from today's solar noon, a day at a time, so the days follow one another on any
        // clock: a clock twelve hours off gave two dates one noon.)
        val noon = todayNoon + java.time.temporal.ChronoUnit.DAYS.between(today, date) * 86_400L
        val ps = prayers.filter { abs(it.second.epochSecond - noon) < 12 * 3600 }
        val rise = fc.daily.sunrise.filter { it in (noon - 12 * 3600)..noon }.maxOrNull()
        val set = fc.daily.sunset.filter { it in noon..(noon + 12 * 3600) }.minOrNull()
        return SunDay(noon, ps, rise, set)
    }

    /** Today's solar noon (epoch seconds): the one nearest the clock's noon where it is within three hours, else nearest now. */
    private val todayNoon: Long by lazy {
        val clockNoon = today.atTime(12, 0).atZone(zone).toEpochSecond()
        val base = today.atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond() + 43_200 - Math.round(fc.longitude * 240.0)
        val noons = (-2..2).map { base + it * 86_400L }
        val byClock = noons.minBy { abs(it - clockNoon) }
        if (abs(byClock - clockNoon) <= 3 * 3600) byClock else noons.minBy { abs(it - now.epochSecond) }
    }

    /** Today's Sun ([sunDay] of [today]). */
    val sun: SunDay by lazy { sunDay(today) }

    /** Night at [t]: the last sunrise before it is older than the last sunset (the forecast's days, whatever clock they are on). */
    fun isNight(t: Instant): Boolean {
        val s = t.epochSecond
        // (A day with no daylight at all, in the polar night.)
        if (fc.daily.daylight.getOrElse(fc.daily.indexOf(t.atZone(zone).toLocalDate())) { Float.NaN } == 0f) return true
        val rise = fc.daily.sunrise.filter { it in 1..s }.maxOrNull(); val set = fc.daily.sunset.filter { it in 1..s }.maxOrNull()
        return if (rise == null && set == null) t.atZone(zone).hour !in 6..17 else rise == null || (set != null && set > rise)
    }

    /**
     * The kind of sky in the hour holding [t]: the weather's code for rain, snow, fog and thunder; the cloud layers and the
     * dust for the rest. The rain is that hour's own ([Forecast.Hourly.over]), the clouds and the fog the nearest hour's.
     */
    fun kindAt(t: Instant): SkyKind = wetKind(h.wetDuring(t.epochSecond)) ?: dryKind(h.hourOf(t.epochSecond))

    /** [kindAt] the start of the hour [i]. */
    fun kindOfHour(i: Int): SkyKind = kindAt(Instant.ofEpochSecond(h.time[i]))

    private fun wetKind(code: Int): SkyKind? = when (code) {
        95, 96, 99 -> SkyKind.THUNDER
        in 71..77, 85, 86 -> SkyKind.SNOW
        in 80..82 -> SkyKind.SHOWERS
        in 61..67 -> SkyKind.RAIN
        in 51..57 -> SkyKind.DRIZZLE
        else -> null
    }

    private fun dryKind(i: Int): SkyKind {
        if (h.code.getOrElse(i) { -1 } in setOf(45, 48)) return SkyKind.FOG
        val cover = coverOfHour(i)
        val dust = fc.air?.at(fc.air.dust, h.time[i]) ?: Float.NaN
        return when {
            cover >= 85f -> SkyKind.CLOUDY
            cover >= 55f -> SkyKind.MOSTLY
            dust >= DUSTY && cover < 30f -> SkyKind.HAZE
            cover >= 20f -> SkyKind.PARTLY
            else -> SkyKind.CLEAR
        }
    }

    /**
     * How much of the sky the cloud covers as it is seen (0–100): low cloud hides the sky, middle cloud nearly as much,
     * thin high cloud much less (Open-Meteo's own total counts high cirrus fully, and called a sunny day "cloudy").
     */
    fun coverOfHour(i: Int): Float {
        val lo = h.cloudLow.getOrElse(i) { Float.NaN }; val mi = h.cloudMid.getOrElse(i) { Float.NaN }; val hi = h.cloudHigh.getOrElse(i) { Float.NaN }
        if (lo.isNaN() || mi.isNaN() || hi.isNaN()) return h.cloud.getOrElse(i) { 0f }.let { if (it.isNaN()) 0f else it }
        return seen(lo, mi, hi)
    }

    /** (0.36) The cloud as seen ([coverOfHour]) at any moment, between the hours a straight line. */
    fun coverAt(t: Long): Float = layerAt(t) { coverOfHour(it) }

    /** (0.36) One cloud layer (h.cloudLow, h.cloudMid or h.cloudHigh) at any moment, between the hours a straight line. */
    fun layerAt(v: FloatArray, t: Long): Float = layerAt(t) { v.getOrElse(it) { Float.NaN } }

    private inline fun layerAt(t: Long, of: (Int) -> Float): Float {
        if (h.size == 0 || t < h.time[0] || t > h.time[h.size - 1]) return Float.NaN
        val x = h.index(t); val i = x.toInt().coerceIn(0, h.size - 1); val j = minOf(i + 1, h.size - 1)
        val a = of(i); val b = of(j)
        return if (a.isNaN()) b else if (b.isNaN()) a else a + (b - a) * (x - i)
    }

    /**
     * The kind that rules the hours from [a] to [b]: rain wins; otherwise the middle of the hours' kinds. The clouds of the
     * whole hours from the one nearest [a] to the one nearest [b]; the rain of the hours that lie between them, from the one
     * holding [a] (not that of the hour beginning at [b]).
     */
    fun ruling(a: Instant, b: Instant): SkyKind {
        val i0 = h.hourOf(a.epochSecond); val i1 = maxOf(i0, h.hourOf(b.epochSecond))
        val w0 = h.over(a.epochSecond); val w1 = h.over(b.epochSecond - 1).let { if (it < 0) h.size - 1 else it }
        val n = maxOf(i1 - i0, if (w0 < 0) 0 else w1 - w0)
        return rule((0..n).map { k -> (if (w0 >= 0 && w0 + k <= w1) wetKind(h.code[w0 + k]) else null) ?: dryKind(minOf(i0 + k, i1)) })
    }

    // ---- now ----

    val temperature: Float get() = h.at(h.temperature, now.epochSecond)
    val feelsLike: Float get() = h.at(h.feelsLike, now.epochSecond)
    val kindNow: SkyKind get() = kindAt(now)
    val todayIndex: Int get() = fc.daily.indexOf(today)
    val high: Float get() = fc.daily.high.getOrElse(todayIndex) { Float.NaN }
    val low: Float get() = fc.daily.low.getOrElse(todayIndex) { Float.NaN }

    // ---- the day in a line ----

    /** The day's sentence, in parts the page puts into words (so the words stay in the string resources). */
    sealed interface Line {
        /** "Partly cloudy, 30° around Dhuhr." (+ a wet or dusty spell after a prayer) */
        data class Day(val kind: SkyKind, val peak: Float, val near: Prayer, val spell: Spell?) : Line
        /** "Clear tonight, 22° by Fajr." */
        data class Night(val kind: SkyKind, val byFajr: Float, val spell: Spell?) : Line
    }
    /** Rain or dust coming: [kind] RAIN or HAZE, [after] the prayer it follows (null: before Fajr). */
    data class Spell(val kind: SkyKind, val after: Prayer?,
                     /** When it begins, where [after] is already over and says nothing of when (at 9 AM, rain from noon came "after Fajr"). */ val from: Instant? = null)

    fun line(): Line {
        val sunset = prayers.firstOrNull { it.first == Prayer.MAGHRIB && it.second.atZone(zone).toLocalDate() == today }?.second
        val fajr = prayers.firstOrNull { it.first == Prayer.FAJR && it.second > now }?.second
        // (Night hunt, 25 December 2026) And from the sky's own sunset, a few minutes before Maghrib: until the prayer the sentence
        // said "Sunny, 22° around Maghrib" while the figure above it said clear and the hours below it had their Moon.
        val sunDown = isNight(now) && prayers.lastOrNull { it.second <= now }?.first == Prayer.ASR
        val nightNow = sunset == null || now >= sunset || sunDown || (fajr != null && fajr.atZone(zone).toLocalDate() == today)
        val until = if (nightNow) (fajr ?: now.plusSeconds(10 * 3600)) else sunset!!
        val spell = spell(now, if (nightNow) until else now.plusSeconds(14 * 3600))
        if (nightNow) return Line.Night(ruling(now, until), h.at(h.temperature, until.epochSecond), spell)
        // the day's warmest hour still to come, and the prayer nearest it
        var peakT = Float.NEGATIVE_INFINITY; var peakAt = now.epochSecond
        // (Night hunt, 25 December 2026) Now, and then the forecast's hours, as the row under it shows them. It looked at now and
        // every hour after it: at 9:30 a warmest hour of 26° at 2 PM was read at 1:30 and 2:30, and said to be cooler.
        var t = startOf(now.epochSecond)
        while (t <= sunset.epochSecond) { val at = maxOf(t, now.epochSecond); val v = h.at(h.temperature, at); if (v > peakT) { peakT = v; peakAt = at }; t += 3600 }
        val near = prayers.filter { it.first.isPrayer }.minBy { abs(it.second.epochSecond - peakAt) }.first
        return Line.Day(ruling(now, sunset), peakT, near, spell)
    }

    /** The first rain (a chance of 40% or more, or rain falling) or dust in the hours from [a] to [b], with the prayer it comes after. */
    fun spell(a: Instant, b: Instant): Spell? {
        // (By the hour's own start: from the minute looked at, the same rain was "after Dhuhr" at 10:05 and "after Asr" at 10:50.)
        fun dustIn(t: Long) = (fc.air?.at(fc.air.dust, t) ?: 0f) >= DUSTY && coverOfHour(h.hourOf(t)) < 50f
        val first = startOf(a.epochSecond) + 3600; val hours = ((b.epochSecond - first + 3599) / 3600).toInt().coerceAtLeast(0)
        val rain = firstLikely(first, hours)
        for (t in (0 until hours).map { first + it * 3600L }) {
            val wet = t == rain
            val dusty = dustIn(t)
            if (wet || dusty) {
                val at = Instant.ofEpochSecond(t); val after = prayerBefore(at)
                val over = after != null && prayers.last { it.first == after && it.second <= at }.second <= now
                // (Not where it is here already: the hour that comes next is not its beginning.)
                val here = t == startOf(a.epochSecond) + 3600 && (if (wet) firstLikely(t - 3600, 1) != null else dustIn(t - 3600))
                return Spell(if (wet) SkyKind.RAIN else SkyKind.HAZE, after, at.takeIf { over && !here })
            }
        }
        return null
    }
    /** The start of the forecast's hour holding [s] (epoch seconds), which in a half-hour zone is no whole hour of UTC. */
    private fun startOf(s: Long): Long = (if (h.size > 0) h.time[0] else 0L).let { it + Math.floorDiv(s - it, 3600L) * 3600L }
    /**
     * (26 December 2026) The first of the [hours] hours from the one starting at [from] in which rain is likely, or null: one rule for the note, the
     * Rain tile and page, the alert and the day's sentence. Likely is a chance of 40% or more. The tile and the sentence took
     * 0.2 mm for it as well, and said "Likely from 1:00 PM" where the service's own chance was 3% (94 of 738 moments in eight
     * cities, 48 of them with another hour than the note's). Only where the service gives no chance do the millimetres decide.
     */
    private fun firstLikely(from: Long, hours: Int): Long? {
        val all = (0 until hours).map { from + it * 3600L }
        return all.firstOrNull { h.during(h.rainChance, it) >= 40f } ?: all.firstOrNull { h.during(h.rainChance, it).isNaN() && h.during(h.rain, it) >= 0.2f }
    }
    fun prayerBefore(t: Instant): Prayer? = prayers.lastOrNull { it.first.isPrayer && it.second <= t && it.second.atZone(zone).toLocalDate() == t.atZone(zone).toLocalDate() }?.first

    // ---- the hours ----

    /** A column of the hourly row: an hour, the moment now, a prayer or a sunrise (its own column, between the hours). */
    data class Column(val at: Instant, val kind: Kind, val prayer: Prayer? = null) { enum class Kind { NOW, HOUR, PRAYER, SUNRISE, SUNSET } }

    /** (Bug hunt, 10 December 2026) The forecast's own hour holding now: in a half-hour zone (India, Iran) the forecast's
     *  hours are local whole hours, half past the UTC hour, and labels cut to the hour would be half an hour out. */
    val hourStart: Long get() = h.time.lastOrNull { it <= now.epochSecond } ?: (now.epochSecond / 3600 * 3600)

    fun columns(hours: Int = 24): List<Column> {
        val start = hourStart
        // (Bug hunt) Not past the forecast's last hour: an old forecast's last hour is not repeated after it.
        val end = Instant.ofEpochSecond(minOf(start + hours * 3600L, if (h.size > 0) h.time[h.size - 1] + 1 else start))
        val out = mutableListOf(Column(now, Column.Kind.NOW))
        for (k in 1..hours) if (start + k * 3600L < end.epochSecond) out += Column(Instant.ofEpochSecond(start + k * 3600L), Column.Kind.HOUR)
        for ((p, t) in prayers) if (t > now.plusSeconds(60) && t < end) out += when (p) {
            Prayer.SHURUQ -> Column(t, Column.Kind.SUNRISE, p)
            else -> Column(t, Column.Kind.PRAYER, p)
        }
        // an hour within ten minutes of a prayer gives way to it (the row is not two columns for one moment)
        val marks = out.filter { it.kind == Column.Kind.PRAYER || it.kind == Column.Kind.SUNRISE }
        return out.filterNot { c -> c.kind == Column.Kind.HOUR && marks.any { abs(it.at.epochSecond - c.at.epochSecond) < 600 } }.sortedBy { it.at }
    }
    fun temperatureAt(t: Instant): Float = h.at(h.temperature, t.epochSecond)
    /** The chance of rain in the hour holding [t]; NaN where the forecast does not say. */
    fun rainChanceAt(t: Instant): Float = h.during(h.rainChance, t.epochSecond)

    /** (Bug hunt) The forecast is more than [Forecast.STALE_MINUTES] old: the page says it is not up to date. */
    val stale: Boolean get() = fc.ageMinutes(now) > Forecast.STALE_MINUTES

    // ---- insights: one line each ----

    sealed interface Insight {
        data class Rain(val from: Instant, val chance: Int) : Insight
        data class Dust(val from: Instant, val until: Instant, val now: Boolean) : Insight
        data class Sunset(val at: Instant, val maghrib: Instant) : Insight
        data class Tomorrow(val warmer: Int, val windy: Boolean) : Insight
    }

    fun insights(): List<Insight> {
        val out = mutableListOf<Insight>()
        // rain in the next 24 hours, from the hour holding now
        run {
            val t = firstLikely(hourStart, 24) ?: return@run; val c = h.during(h.rainChance, t)
            if (!c.isNaN()) out += Insight.Rain(Instant.ofEpochSecond(maxOf(t, now.epochSecond)), (c / 10f).roundToInt() * 10)
        }
        // dust in the next 14 hours
        // (Polish hunt, 15 December 2026) Followed to its end, as far as the forecast goes: dust first seen at the last
        // hour looked at was said to last "1 h" (at 10:39 PM: "12:00 PM – 1:00 PM", the end of the look-ahead).
        fc.air?.let { air ->
            var from: Long? = null; var until: Long? = null
            // (Night hunt, 25 December 2026: the forecast's own hours, here, for the sun, for [dustRises] and in the Clouds page's
            // sentence. In a half-hour zone the UTC's hours gave dust from 4 PM as from 4:30.)
            var t = hourStart
            for (k in 0..14 + DUST_FOLLOW_H) {
                if (from == null && k > 14) break
                val dusty = air.at(air.dust, t) >= DUSTY
                if (dusty) { if (from == null) from = t; until = t + 3600 } else if (from != null) break
                t += 3600
            }
            if (from != null) out += Insight.Dust(Instant.ofEpochSecond(maxOf(from, now.epochSecond)), Instant.ofEpochSecond(until!!), from <= now.epochSecond)
        }
        // sunset beside Maghrib, while the day lasts
        val i = todayIndex
        val maghrib = sun.prayers.firstOrNull { it.first == Prayer.MAGHRIB }?.second
        val sunset = sun.set
        if (maghrib != null && sunset != null && now.epochSecond < sunset) out += Insight.Sunset(Instant.ofEpochSecond(sunset), maghrib)
        // tomorrow against today
        if (i >= 0 && i + 1 < fc.daily.size) {
            // (Bug hunt: a day without its high is NaN, and NaN.roundToInt() throws; then tomorrow is not compared.)
            val diff = fc.daily.high[i + 1] - fc.daily.high[i]
            if (!diff.isNaN()) out += Insight.Tomorrow(diff.roundToInt().let { d -> if (abs(d) < 2) 0 else d }, fc.daily.windMax[i + 1] >= 28f)
        }
        return out
    }

    // ---- the days ----

    data class Day(val date: LocalDate, val low: Float, val high: Float, val rainChance: Float, val dayKind: SkyKind, val nightKind: SkyKind, val yesterday: Boolean, val today: Boolean)

    fun days(): List<Day> = (0 until fc.daily.size).mapNotNull { j ->
        val date = fc.daily.date[j]
        if (date < today.minusDays(1)) return@mapNotNull null
        // (The owner, 10 Dec 2026: "every single app puts 15-day forecast") Today and the 14 after it; a 16th day, its
        // forecast barely begun, is not shown.
        if (date > today.plusDays(DAYS_AHEAD.toLong() - 1)) return@mapNotNull null
        val code = fc.daily.code[j]
        val dk = codeKind(code)
        // its night, the hours after Isha
        val start = date.atStartOfDay(zone).toInstant()
        val day = daySign(j)
        val night = if (hasHours(start)) ruling(start.plusSeconds(20 * 3600), start.plusSeconds(28 * 3600)) else if (dk in DRY) SkyKind.CLEAR else dk
        Day(date, fc.daily.low[j], fc.daily.high[j], fc.daily.rainChance[j], day, night, date == today.minusDays(1), date == today)
    }

    /**
     * The sign of the day [j] of the forecast's days: the day's code; a dry day's, its daytime cloud (the code is the
     * day's worst hour). (Night hunt, 25 December 2026) The same in the list of days, on the day's own page and in the
     * list under it: those two took the bare code, so Mecca's 26 December was a Sun in the list and "Cloudy" when opened.
     */
    fun daySign(j: Int): SkyKind {
        val k = codeKind(fc.daily.code[j]); val start = fc.daily.date[j].atStartOfDay(zone).toInstant()
        return if (k in DRY && hasHours(start)) ruling(start.plusSeconds(9 * 3600), start.plusSeconds(15 * 3600)) else k
    }
    /** Whether the forecast's hours reach from the morning of the day starting at [start] through its night. */
    private fun hasHours(start: Instant) = start.epochSecond + 9 * 3600 >= h.time[0] && start.epochSecond + 28 * 3600 <= h.time[h.size - 1]

    // ---- the details ----

    val aqi: Float get() = fc.air?.let { it.at(it.usAqi, now.epochSecond) } ?: Float.NaN
    val uv: Float get() = h.uvAt(now.epochSecond)
    /**
     * From when to when, of the hours between [from] and [until], the skin wants protecting: from the beginning of the first hour with a UV index of
     * 3 or more to the end of the last; null where there is none. (World Health Organization, "Radiation: The ultraviolet (UV) index",
     * who.int/news-room/questions-and-answers/item/radiation-the-ultraviolet-(uv)-index: shade, clothing, a hat and sunscreen from 3 on.) The index
     * written at an hour is the mean of the hour that ENDS there ([com.noor.app.weather.Forecast.Hourly.uvAt]). (26 December 2026) One place for the
     * tile, the page's sentence and its figures: they said "Strong 10:00 AM – 4:00 PM", "from 9:30 AM to 3:30 PM" of one day.
     */
    fun skinHours(from: Long, until: Long): Pair<Long, Long>? {
        val on = (0 until h.size).filter { h.time[it] > from && h.time[it] - 3600 < until && uvBand(h.uv[it]) >= 1 }
        return if (on.isEmpty()) null else h.time[on.first()] - 3600 to h.time[on.last()]
    }
    val humidity: Float get() = h.at(h.humidity, now.epochSecond)
    val dewPoint: Float get() = h.at(h.dewPoint, now.epochSecond)
    val wind: Float get() = h.at(h.wind, now.epochSecond)
    val gusts: Float get() = h.during(h.gusts, now.epochSecond)
    val windFrom: Float get() = h.windFrom.getOrElse(h.hourOf(now.epochSecond)) { 0f }
    val visibilityKm: Float get() = h.visibility.getOrElse(h.hourOf(now.epochSecond)) { Float.NaN } / 1000f
    val dustNow: Float get() = fc.air?.let { it.at(it.dust, now.epochSecond) } ?: Float.NaN
    val pressure: Float get() = h.at(h.pressure, now.epochSecond)
    /** The pressure's change over the last three hours (hPa). */
    val pressureTrend: Float get() = pressure - h.at(h.pressure, now.epochSecond - 3 * 3600)
    /** When dust picks up in the next 12 hours (not already dusty), or null. */
    val dustRises: Instant? get() {
        val air = fc.air ?: return null
        if (air.at(air.dust, now.epochSecond) >= DUSTY) return null
        var t = hourStart
        repeat(12) { t += 3600; if (air.at(air.dust, t) >= DUSTY) return Instant.ofEpochSecond(t) }
        return null
    }

    /** (Round 8) Rain in the day before now and in the day after (mm), added up from the forecast's hours. */
    val rainLast24: Float get() = rainBetween(now.epochSecond - 86400, now.epochSecond)
    val rainNext24: Float get() = rainBetween(now.epochSecond, now.epochSecond + 86400)
    private fun rainBetween(a: Long, b: Long): Float {
        var sum = 0f
        // (Open-Meteo's rain at an hour fell in the hour before it.)
        for (i in 0 until h.size) if (h.time[i] > a && h.time[i] <= b) h.rain[i].let { if (!it.isNaN()) sum += it }
        return sum
    }
    /** The next hour, within a day, when rain is likely ([firstLikely]), or null. */
    val nextRain: Instant? get() = firstLikely(hourStart, 24)?.let { Instant.ofEpochSecond(maxOf(it, now.epochSecond)) }
    /**
     * (26 December 2026) No rain likely within a day, yet the forecast writes 0.2 mm or more into an hour: the first such hour and its chance
     * (percent). Null also under 10%, a dry day with a few tenths in one model, unless they come to a millimetre and more: that
     * figure stands on the tile and asks for its word.
     */
    val slightRain: Pair<Instant, Int>? get() {
        if (nextRain != null) return null
        val t = (0 until 24).map { hourStart + it * 3600L }.firstOrNull { h.during(h.rain, it) >= 0.2f } ?: return null
        val c = h.during(h.rainChance, t)
        return (Instant.ofEpochSecond(maxOf(t, now.epochSecond)) to c.roundToInt()).takeIf { c >= 10f || rainNext24 >= 1f }
    }
    /**
     * (Night hunt, 25 December 2026) When the rain that begins at [from] ends, by the alerts' rule (WeatherAlerts.find): the
     * first hour after it with a chance under 40%. Null, no end said, where the hours' chances run out first, where the rain
     * goes on after a pause of one hour, and for rain named only by its amount (its chance is under 40% from the start).
     */
    fun rainUntil(from: Instant): Instant? {
        fun chance(t: Long) = h.during(h.rainChance, t)
        var t = startOf(from.epochSecond)
        if (!(chance(t) >= 40f)) return null
        while (chance(t) >= 40f) t += 3600
        return if (chance(t).isNaN() || chance(t + 3600) >= 40f) null else Instant.ofEpochSecond(t)
    }
    /** Today's hours of bright sun and of daylight (seconds), NaN when not given. */
    val sunshineToday: Float get() = fc.daily.sunshine.getOrElse(todayIndex) { Float.NaN }
    val daylightToday: Float get() = fc.daily.daylight.getOrElse(todayIndex) { Float.NaN }

    companion object {
        /** The days the page shows: today and the 14 after it. */
        const val DAYS_AHEAD = 15
        /** Dust near the ground (µg/m³) above which the air is dusty to the eye (CAMS's dust; a fresh breeze in the desert reaches it). */
        const val DUSTY = 60f
        /** (Polish hunt, 15 December 2026) How far past the 14-hour look-ahead dust already found is followed to its end. */
        const val DUST_FOLLOW_H = 48

        /** The kind that rules hours of the kinds [ks] ([ruling]). */
        fun rule(ks: List<SkyKind>): SkyKind {
            for (wet in listOf(SkyKind.THUNDER, SkyKind.SNOW, SkyKind.RAIN, SkyKind.SHOWERS, SkyKind.DRIZZLE, SkyKind.FOG)) if (ks.count { it == wet } * 4 >= ks.size) return wet
            // (Polish hunt, 15 December 2026) Dust only where it is: half the dry hours or more. It stood in the middle of the
            // cloud's order, so hours partly cloudy, then clear, were "Dusty tonight" with no dust in the forecast (seen at
            // 10:39 PM in Dubai). A dusty hour counts as a clear one for the cloud.
            val order = listOf(SkyKind.CLEAR, SkyKind.PARTLY, SkyKind.MOSTLY, SkyKind.CLOUDY)
            val dry = ks.filter { it in order || it == SkyKind.HAZE }.ifEmpty { return ks.first() }
            if (dry.count { it == SkyKind.HAZE } * 2 >= dry.size) return SkyKind.HAZE
            return order[(dry.sumOf { order.indexOf(if (it == SkyKind.HAZE) SkyKind.CLEAR else it) }.toFloat() / dry.size).roundToInt()]
        }
        /** The sky covered as seen, from the low, middle and high cloud (each 0–100). */
        fun seen(low: Float, mid: Float, high: Float): Float = max(low, max(mid * 0.9f, high * 0.4f))
        private val DRY = setOf(SkyKind.CLEAR, SkyKind.PARTLY, SkyKind.MOSTLY, SkyKind.CLOUDY, SkyKind.HAZE)
        fun codeKind(code: Int): SkyKind = when (code) {
            0, 1 -> SkyKind.CLEAR; 2 -> SkyKind.PARTLY; 3 -> SkyKind.CLOUDY; 45, 48 -> SkyKind.FOG
            in 51..57 -> SkyKind.DRIZZLE; in 61..67 -> SkyKind.RAIN; in 71..77, 85, 86 -> SkyKind.SNOW; in 80..82 -> SkyKind.SHOWERS
            95, 96, 99 -> SkyKind.THUNDER; else -> SkyKind.CLOUDY
        }
    }
}
