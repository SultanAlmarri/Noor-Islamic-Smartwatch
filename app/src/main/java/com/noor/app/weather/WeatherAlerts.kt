package com.noor.app.weather

import com.noor.app.ui.weather.WeatherReading
import com.noor.prayer.Prayer
import com.noor.prayer.geo.clockIn
import com.noor.prayer.geo.dayIn
import java.time.Instant
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.min

/** (0.36, weather alerts) The kinds of Minhad's own weather alerts, in the order they are shown. */
enum class AlertKind { THUNDER, RAIN, DUST, FOG, HEAT, WIND }

/**
 * One of Minhad's own weather alerts, as the weather page shows it and as its notification says it.
 *
 * [from] is when it begins (the hour the forecast has it from; in the past when [ongoing]) and [until] when it ends (the
 * end of its last hour). [value] is its measure: the chance of rain (%) for rain and thunder (-1 if not given), the
 * heaviest dust (µg/m³), the lowest visibility (m) for fog (NaN when only the weather code says fog), the highest
 * feels-like (°C), the strongest gust (km/h). [visibility] is the lowest visibility (m) in dust, NaN if not given.
 * [nearFajr]: fog that lies over Fajr. [interrupts]: strong enough to be worth a notification (the page shows every
 * alert; dust interrupts only when heavy or when it lowers visibility, see [WeatherAlerts]).
 */
data class WxAlert(
    val kind: AlertKind, val from: Instant, val until: Instant, val ongoing: Boolean, val value: Float,
    val visibility: Float = Float.NaN, val nearFajr: Boolean = false, val interrupts: Boolean = true,
)

/**
 * (0.36, weather alerts) Minhad's own weather alerts, worked out from the forecast the weather page reads, so that the
 * page and the notification always say the same thing. No Android: the unit tests check every threshold here.
 *
 * Rain and dust are the page's own urgent notes ([WeatherReading.insights]: a chance of rain of 40% or more in the next
 * 24 hours; CAMS dust of [WeatherReading.DUSTY] µg/m³ or more in the next 14 hours), word for word. Thunder, fog, heat
 * and wind are worked out here, and the page shows them too (ui/weather/WeatherAlertNotes.kt). The thresholds and why
 * they were chosen: docs/WXALERTS_036_NOTES.md.
 */
object WeatherAlerts {
    /** How far ahead thunder, fog, heat and wind are looked for (hours), as the page's rain. */
    const val HORIZON_HOURS = 24
    /** Fog: the WMO's definition (visibility under 1 km). */
    const val FOG_VISIBILITY_M = 1000f
    /** Fog is looked for in the night and the first hours of the morning: until this long after sunrise. */
    const val FOG_AFTER_SUNRISE_S = 3 * 3600L
    /** Heavy dust (µg/m³): the page's own step to its strongest colour in the dust bars. */
    const val DUST_HEAVY = 200f
    /** Dust that brings visibility under 2 km (the "poor visibility" of the NCM's dust bulletins) interrupts too. */
    const val DUST_VISIBILITY_M = 2000f
    /** Extreme heat: feels-like (°C), between the US NWS's "danger" (39 °C) and "extreme danger" (52 °C). */
    const val HEAT_FEELS_C = 50f
    /** Strong wind: a sustained wind of Beaufort 6 ("strong breeze", from 39 km/h; 40 here) ... */
    const val WIND_KMH = 40f
    /** ... or gusts this strong (km/h; near-gale gusts, Beaufort 7 to 8). */
    const val GUST_KMH = 60f
    /** Thunder and rain this close together are one notification (thunder's, which gives the chance of rain). */
    const val FOLD_S = 3 * 3600L

    /** Every alert the forecast holds now, in [AlertKind] order (the page shows them all). */
    fun find(r: WeatherReading): List<WxAlert> {
        val h = r.fc.hourly
        if (h.size == 0) return emptyList()
        val out = mutableListOf<WxAlert>()
        val now = r.now.epochSecond
        val insights = r.insights()
        val dustOf = { t: Long -> r.fc.air?.let { it.at(it.dust, t) }?.takeUnless { it.isNaN() } ?: 0f }
        fun v(a: FloatArray, i: Int) = a.getOrElse(i) { Float.NaN }

        // Thunder: the weather code's thunderstorms (95, 96, 99) in the coming hours. (It, the rain and the gusts are those of
        // the hour that begins at each time: [Forecast.Hourly.over].)
        spell(r) { t, _ -> h.wetDuring(t) in THUNDER_CODES }?.let { (a, b) ->
            val c = h.during(h.rainChance, a)
            out += WxAlert(AlertKind.THUNDER, Instant.ofEpochSecond(a), Instant.ofEpochSecond(b), a <= now, if (c.isNaN()) -1f else roundTen(c))
        }
        // Rain: the page's note, and the hours of its spell (a chance of 40% or more, hour after hour).
        insights.filterIsInstance<WeatherReading.Insight.Rain>().firstOrNull()?.let { ins ->
            // (Bug hunt) Under way: it is the hour holding now. Then it starts at that hour and is ongoing (as thunder's spell
            // is), so its start does not move on with every minute of the spell.
            val under = ins.from.epochSecond <= now
            val start = if (under) r.hourStart else ins.from.epochSecond
            var end = start + 3600
            while (h.during(h.rainChance, end) >= RAIN_CHANCE) end += 3600
            out += WxAlert(AlertKind.RAIN, Instant.ofEpochSecond(start), Instant.ofEpochSecond(end), under, ins.chance.toFloat())
        }
        // Dust: the page's note; it interrupts when heavy or when it lowers visibility under 2 km.
        insights.filterIsInstance<WeatherReading.Insight.Dust>().firstOrNull()?.let { ins ->
            var peak = 0f; var vis = Float.NaN
            var t = if (ins.now) r.hourStart else ins.from.epochSecond
            while (t < ins.until.epochSecond) {
                val d = dustOf(t); peak = max(peak, d)
                if (d >= WeatherReading.DUSTY) v(h.visibility, h.hourOf(t)).takeUnless { it.isNaN() }?.let { vis = if (vis.isNaN()) it else min(vis, it) }
                t += 3600
            }
            val start = if (ins.now) min(ins.from.epochSecond, now) else ins.from.epochSecond
            out += WxAlert(AlertKind.DUST, Instant.ofEpochSecond(start), ins.until, ins.now, peak, vis,
                interrupts = peak >= DUST_HEAVY || (!vis.isNaN() && vis < DUST_VISIBILITY_M))
        }
        // Fog: the weather code's fog (45, 48) or visibility under 1 km that is not dust or rain, in the night and early morning.
        spell(r) { t, i ->
            val code = h.code.getOrElse(i) { -1 }
            val vis = v(h.visibility, i)
            // (The view at a moment: rain in the hour before it or after it.)
            val rain = maxOf(v(h.rain, i).let { if (it.isNaN()) 0f else it }, h.during(h.rain, t).let { if (it.isNaN()) 0f else it })
            (code == 45 || code == 48 || (!vis.isNaN() && vis < FOG_VISIBILITY_M)) && dustOf(t) < WeatherReading.DUSTY && rain < 0.2f && dawnWindow(r, t)
        }?.let { (a, b) ->
            var low = Float.NaN
            var t = a; while (t < b) { v(h.visibility, h.hourOf(t)).takeUnless { it.isNaN() }?.let { low = if (low.isNaN()) it else min(low, it) }; t += 3600 }
            val fajr = r.prayers.any { (p, at) -> p == Prayer.FAJR && at.epochSecond >= a - 3600 && at.epochSecond <= b }
            out += WxAlert(AlertKind.FOG, Instant.ofEpochSecond(a), Instant.ofEpochSecond(b), a <= now, if (!low.isNaN() && low < FOG_VISIBILITY_M) low else Float.NaN, nearFajr = fajr)
        }
        // Extreme heat: feels-like of 50 °C or more.
        spell(r) { _, i -> v(h.feelsLike, i) >= HEAT_FEELS_C }?.let { (a, b) ->
            var peak = Float.NEGATIVE_INFINITY; var t = a
            while (t < b) { peak = max(peak, v(h.feelsLike, h.hourOf(t)).let { if (it.isNaN()) peak else it }); t += 3600 }
            out += WxAlert(AlertKind.HEAT, Instant.ofEpochSecond(a), Instant.ofEpochSecond(b), a <= now, peak)
        }
        // Strong wind: a wind of 40 km/h or gusts of 60 km/h.
        spell(r) { t, i -> v(h.wind, i) >= WIND_KMH || h.during(h.gusts, t) >= GUST_KMH }?.let { (a, b) ->
            var peak = 0f; var t = a
            while (t < b) { val i = h.hourOf(t); peak = max(peak, max(h.during(h.gusts, t).let { if (it.isNaN()) 0f else it }, v(h.wind, i).let { if (it.isNaN()) 0f else it })); t += 3600 }
            out += WxAlert(AlertKind.WIND, Instant.ofEpochSecond(a), Instant.ofEpochSecond(b), a <= now, peak)
        }
        return out.sortedBy { it.kind.ordinal }
    }

    /**
     * What may be notified: the kinds chosen in Settings, only those strong enough to interrupt, and rain left to
     * thunder's notification where both come within [FOLD_S] of each other (one notification, not two).
     */
    fun toNotify(alerts: List<WxAlert>, kinds: Set<AlertKind>): List<WxAlert> {
        val chosen = alerts.filter { it.kind in kinds && it.interrupts }
        val thunder = chosen.firstOrNull { it.kind == AlertKind.THUNDER }
        return chosen.filterNot { a ->
            thunder != null && a.kind == AlertKind.RAIN &&
                a.from.epochSecond <= thunder.until.epochSecond + FOLD_S && thunder.from.epochSecond <= a.until.epochSecond + FOLD_S
        }
    }

    // ---- night ----

    /**
     * The quiet of the night: from 22:00 to 06:00 in [zone], a new alert waits for the morning ... (Bug hunt: the
     * notifier passes the phone's own zone, ZoneId.systemDefault(): the night of the person holding it, not the place's.)
     */
    fun quiet(now: Instant, zone: ZoneId): Boolean = now.clockIn(zone).hour.let { it >= 22 || it < 6 }
    /** ... unless it is under way or begins within this long (the next run of the refresh may be an hour away). */
    const val IMMINENT_S = 90 * 60L
    fun imminent(a: WxAlert, now: Instant): Boolean = a.ongoing || a.from.epochSecond - now.epochSecond <= IMMINENT_S

    // ---- once only ----

    /**
     * What was notified for one kind: the alert as shown ([from], [until], [value]), how far its episode reaches
     * ([end]), and whether its notification is up ([shown]: false once it was taken down because the forecast dropped it).
     */
    data class Record(val kind: AlertKind, val from: Long, val until: Long, val value: Float, val end: Long, val shown: Boolean) {
        fun encode(): String = "$from,$until,$value,$end,${if (shown) 1 else 0}"
        companion object {
            fun decode(kind: AlertKind, s: String?): Record? = runCatching {
                val p = s!!.split(',')
                Record(kind, p[0].toLong(), p[1].toLong(), p[2].toFloat(), p[3].toLong(), p[4] == "1")
            }.getOrNull()
        }
    }

    /** One step for the notifications: show [alert] (a new one, or [quietly] as an update), or take [kind]'s down. */
    sealed interface Step {
        data class Show(val alert: WxAlert, val quietly: Boolean) : Step
        data class TakeDown(val kind: AlertKind) : Step
    }
    data class Plan(val steps: List<Step>, val records: Map<AlertKind, Record>)

    /** A new episode of a kind begins when its alert starts this long after the last one's end. */
    const val EPISODE_GAP_S = 6 * 3600L
    /** A record is forgotten this long after its episode's end. */
    const val FORGET_S = 12 * 3600L

    /**
     * What to do with [alerts] (already [toNotify]'s) at [now], given what was notified before ([records]); [zone] is the
     * clock of the quiet of the night ([quiet]: the phone's own):
     * - a new event is shown once, and waits for the morning while it is the quiet of the night, unless imminent;
     * - the same event again does nothing, unless its time changed (an hour or more; its end two hours or more) or it
     *   worsened ([worse]): then its notification is updated, quietly, never a second one;
     * - an event the forecast no longer has (or that is over) is taken down; should it come back in the same episode
     *   it is put back quietly.
     */
    fun plan(records: Map<AlertKind, Record>, alerts: List<WxAlert>, now: Instant, zone: ZoneId): Plan {
        val steps = mutableListOf<Step>()
        val out = records.filterValues { now.epochSecond <= it.end + FORGET_S }.toMutableMap()
        val n = now.epochSecond
        for (a in alerts) {
            val prev = out[a.kind]
            val from = a.from.epochSecond; val until = a.until.epochSecond
            val record = Record(a.kind, from, until, a.value, max(until, prev?.end ?: 0L), true)
            val sameEpisode = prev != null && from <= prev.end + EPISODE_GAP_S
            when {
                !sameEpisode -> {
                    if (quiet(now, zone) && !imminent(a, now)) continue
                    steps += Step.Show(a, quietly = false); out[a.kind] = record
                }
                !prev!!.shown -> { steps += Step.Show(a, quietly = true); out[a.kind] = record }
                changed(prev, a) || worse(a.kind, prev.value, a.value) -> { steps += Step.Show(a, quietly = true); out[a.kind] = record }
                else -> out[a.kind] = prev.copy(end = max(prev.end, until))
            }
        }
        // what the forecast no longer has, or what is over
        for ((kind, rec) in out.toMap()) {
            if (!rec.shown) continue
            // (Bug hunt, 9 Dec 2026) Until the later of the end it was shown with and the forecast's end now: a
            // notification left as it was (its end moved under the threshold) was taken down at its old end while the
            // forecast still had the event, then posted again an hour later.
            val ends = alerts.filter { it.kind == kind }.maxOfOrNull { it.until.epochSecond }
            val still = ends != null && n < max(rec.until, ends)
            if (!still) { steps += Step.TakeDown(kind); out[kind] = rec.copy(shown = false) }
        }
        return Plan(steps, out)
    }

    private fun changed(prev: Record, a: WxAlert): Boolean {
        // (An alert under way starts "now", which moves every hour: only its end counts then.)
        val fromMoved = !a.ongoing && abs(a.from.epochSecond - prev.from) >= 3600
        val untilMoved = abs(a.until.epochSecond - prev.until) >= 2 * 3600
        return fromMoved || untilMoved
    }

    /** Whether [now] is enough worse than [before] to update the notification. */
    fun worse(kind: AlertKind, before: Float, now: Float): Boolean = when (kind) {
        AlertKind.RAIN, AlertKind.THUNDER -> before >= 0f && now - before >= 20f
        AlertKind.DUST -> now - before >= 100f
        AlertKind.FOG -> !now.isNaN() && (before.isNaN() || before - now >= 300f) && now < FOG_VISIBILITY_M
        AlertKind.HEAT -> now - before >= 2f
        AlertKind.WIND -> now - before >= 15f
    }

    // ---- the hours ----

    private val THUNDER_CODES = setOf(95, 96, 99)
    private const val RAIN_CHANCE = 40f

    /**
     * The first run of hours, from the one holding now to [HORIZON_HOURS] ahead, where [test] holds (given the hour's
     * start and its index): its start and the end of its last hour (epoch seconds), or null.
     */
    private fun spell(r: WeatherReading, test: (Long, Int) -> Boolean): Pair<Long, Long>? {
        val h = r.fc.hourly
        val start = r.hourStart   // (the forecast's own hour, in a half-hour zone too)
        val last = h.time[h.size - 1]
        var a: Long? = null; var b = 0L
        for (k in 0..HORIZON_HOURS) {
            val t = start + k * 3600L
            if (t > last || t < h.time[0]) { if (a != null) break else continue }
            if (test(t, h.hourOf(t))) { if (a == null) a = t; b = t + 3600 } else if (a != null) break
        }
        return a?.let { it to b }
    }

    /** Fog's hours: the night, and the morning until three hours after sunrise. */
    private fun dawnWindow(r: WeatherReading, t: Long): Boolean {
        val i = r.fc.daily.indexOf(Instant.ofEpochSecond(t).dayIn(r.zone))
        if (i < 0) return Instant.ofEpochSecond(t).clockIn(r.zone).hour.let { it >= 19 || it < 10 }
        val rise = r.fc.daily.sunrise[i]; val set = r.fc.daily.sunset[i]
        return t < rise + FOG_AFTER_SUNRISE_S || t > set
    }

    private fun roundTen(c: Float): Float = Math.round(c / 10f) * 10f
}
