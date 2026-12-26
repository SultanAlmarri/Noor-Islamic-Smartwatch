package com.noor.app.weather

import android.content.Context
import android.util.Log
import com.noor.app.R
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.File
import java.io.StringReader
import java.net.HttpURLConnection
import java.net.URL
import java.security.MessageDigest
import java.time.OffsetDateTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.math.cos
import kotlin.math.hypot

/*
 * (0.36, official warnings) The weather warnings of the national services themselves, in their own words, for the place
 * the prayer times are for, and only where a service publishes them in a documented feed whose terms allow a free app
 * to show them (docs/WARNINGS_036_NOTES.md: every source, its terms and its credit, checked 9 December 2026):
 *
 * - Saudi Arabia: the National Center for Meteorology's CAP feed (CC BY 4.0), English and Arabic.
 * - Kuwait, Qatar, Bahrain, Oman, Jordan: the CAP feeds the WMO Register of Alerting Authorities lists for them ("public domain"
 *   in each feed); Arabic where the feed has it.
 * - The United States: the National Weather Service (api.weather.gov, public domain).
 * - Canada: Environment and Climate Change Canada (api.weather.gc.ca; its licence: "Data Source: Environment and Climate
 *   Change Canada", alerts never altered).
 * - The UAE: no feed exists; the page links to the National Center of Meteorology's warnings instead.
 *
 * Each service's data are shown only in its own country. A warning is kept when its area covers the place (its polygon
 * or circle, worked out on the phone: the national feeds are fetched whole, so no position is sent for them), or, when
 * it has no shape, when its area's words name the place or the country.
 *
 * Honesty rules (the brief): "No warnings in force" only after the feed itself answered, recently; otherwise "No data".
 * A feed that has not been updated for [STALE_DAYS] days says nothing about today, so it is "No data" too.
 */

/** CAP's severity, the standard every feed here uses (Canada's alert types are mapped onto it). */
enum class WarningSeverity {
    EXTREME, SEVERE, MODERATE, MINOR, UNKNOWN;

    companion object {
        fun of(s: String?): WarningSeverity = when (s?.trim()?.lowercase(Locale.ROOT)) {
            "extreme" -> EXTREME; "severe" -> SEVERE; "moderate" -> MODERATE; "minor" -> MINOR; else -> UNKNOWN
        }
    }
}

/** A shape a warning covers: a polygon (its corners), or a circle (one point and [radiusKm]). */
class WarningArea(val lats: DoubleArray, val lons: DoubleArray, val radiusKm: Double = 0.0)

/**
 * One official warning, every text exactly as the agency issued it. Times are epoch seconds; [ends] is when the event
 * itself ends where the feed says so (the US and Canada), else null and [expires] is the end.
 */
data class OfficialWarning(
    val id: String,
    val source: String,
    val event: String,
    val headline: String?,
    val description: String?,
    val instruction: String?,
    val severity: WarningSeverity,
    val areaDesc: String,
    val sent: Long,
    val onset: Long?,
    val expires: Long?,
    val ends: Long?,
    val sender: String?,
    val language: String?,
    val web: String?,
) {
    /** The end the page shows: the event's own, else the message's. */
    val until: Long? get() = ends ?: expires

    /** Whether it is still in force (or still to come) at [now]. */
    fun inForce(now: Long): Boolean = (until ?: Long.MAX_VALUE) > now

    /** Whether its text is Arabic (so the page knows when an English-only feed is shown in Arabic). */
    val arabic: Boolean get() = language?.lowercase(Locale.ROOT)?.startsWith("ar") == true ||
        (headline ?: event).any { it in '؀'..'ۿ' }

    internal fun toJson(): JSONObject = JSONObject().put("id", id).put("source", source).put("event", event)
        .put("headline", headline ?: "").put("description", description ?: "").put("instruction", instruction ?: "")
        .put("severity", severity.name).put("areaDesc", areaDesc).put("sent", sent).put("onset", onset ?: -1L)
        .put("expires", expires ?: -1L).put("ends", ends ?: -1L).put("sender", sender ?: "").put("language", language ?: "").put("web", web ?: "")

    companion object {
        internal fun fromJson(o: JSONObject): OfficialWarning {
            fun s(k: String) = o.optString(k).ifEmpty { null }
            fun t(k: String) = o.optLong(k, -1L).takeIf { it >= 0 }
            return OfficialWarning(o.getString("id"), o.getString("source"), o.getString("event"), s("headline"), s("description"),
                s("instruction"), runCatching { WarningSeverity.valueOf(o.getString("severity")) }.getOrDefault(WarningSeverity.UNKNOWN),
                o.optString("areaDesc"), o.getLong("sent"), t("onset"), t("expires"), t("ends"), s("sender"), s("language"), s("web"))
        }
    }
}

/** A national service whose warnings the page shows, in its country only. */
class WarningSource(
    val id: String,
    val countries: Set<String>,
    val kind: Kind,
    /** The agency's name, as the page credits it. */
    val name: Int,
    /** The credit and licence line. */
    val credit: Int,
    /** The agency's own warnings page, in English and in Arabic (the same where it has one). */
    val pageEn: String,
    val pageAr: String = pageEn,
    /** The CAP feed (RSS of CAP messages), in English and in Arabic where the agency has one. */
    val feedEn: String? = null,
    val feedAr: String? = null,
) {
    enum class Kind { CAP_RSS, NWS, ECCC, LINK_ONLY }

    fun page(arabic: Boolean) = if (arabic) pageAr else pageEn
}

/** What the page knows about the warnings at a place. */
class WarningsReport(
    val sourceId: String,
    /** Which place and language it was made for ([WarningPlace.key]). */
    val key: String,
    /** When the feed last answered (epoch seconds; 0: never). */
    val checkedAt: Long,
    /** The warnings covering the place, as of [checkedAt]. */
    val warnings: List<OfficialWarning>,
    /** Warnings in force elsewhere in the country (the national feeds only). */
    val elsewhere: Int = 0,
    /** The feed answered, but has not been updated for [OfficialWarnings.STALE_DAYS] days: it says nothing about today. */
    val stale: Boolean = false,
    /** Some of the feed's messages could not be fetched: the answer is not whole. */
    val incomplete: Boolean = false,
    /** The last attempt that failed (epoch seconds; 0: none since the last answer). */
    val failedAt: Long = 0,
) {
    fun copy(failedAt: Long) = WarningsReport(sourceId, key, checkedAt, warnings, elsewhere, stale, incomplete, failedAt)
}

/** The place the warnings are for: where the prayer times are, its country, and its names (for areas without a shape). */
class WarningPlace(val point: GeoPoint, val countryCode: String?, val names: List<String>, val arabic: Boolean) {
    val key: String get() = String.format(Locale.ROOT, "%s|%s|%.3f,%.3f", countryCode ?: "", if (arabic) "ar" else "en", point.latitude, point.longitude)
}

/** What the page says, in order of precedence. */
enum class WarningsStatus {
    /** At least one warning in force (or still to come) covers the place. */
    IN_FORCE,
    /** The feed answered recently and nothing covers the place. */
    NONE_IN_FORCE,
    /** A feed exists, but no recent, whole answer: never read as "no warnings". */
    NO_DATA,
    /** No feed may be used (the UAE): a link to the agency. */
    LINK_ONLY,
    /** No source for this country: the page shows nothing. */
    NO_SOURCE,
}

object OfficialWarnings {
    private const val TAG = "NoorWarnings"
    /** How often the page asks again while open (and the shortest gap between two asks). */
    const val REFRESH_MINUTES = 15L
    /** After a failure, the wait before trying again. */
    const val RETRY_MINUTES = 5L
    /** How long a feed's "nothing in force" answer is trusted. */
    const val TRUST_MINUTES = 60L
    /** A feed not updated for this long says nothing about today. */
    const val STALE_DAYS = 45L
    /** RSS items older than this are not fetched (no warning here lasts so long). */
    const val ITEM_DAYS = 14L
    private const val MAX_ITEMS = 40
    /** Within this distance of a warning's shape, the place counts as covered (its point is the town's, not the user's). */
    const val EDGE_KM = 1.0

    val SOURCES: List<WarningSource> = listOf(
        WarningSource("sa-ncm", setOf("SA"), WarningSource.Kind.CAP_RSS, R.string.wxw_src_sa, R.string.wxw_credit_sa,
            "https://www.ncm.gov.sa/en/early-warning", "https://www.ncm.gov.sa/ar/early-warning",
            feedEn = "https://www.ncm.gov.sa/en/cap-alerts", feedAr = "https://www.ncm.gov.sa/ar/cap-alerts"),
        // (Kuwait's one feed carries each message in English and Arabic.)
        WarningSource("kw-met", setOf("KW"), WarningSource.Kind.CAP_RSS, R.string.wxw_src_kw, R.string.wxw_credit_kw,
            "https://www.met.gov.kw/warnings/warning.php?lang=eng", "https://www.met.gov.kw/warnings/warning.php?lang=arb",
            feedEn = "https://www.met.gov.kw/rss_eng/kuwait_cap.xml"),
        WarningSource("qa-caa", setOf("QA"), WarningSource.Kind.CAP_RSS, R.string.wxw_src_qa, R.string.wxw_credit_qa,
            "https://www.caa.gov.qa/ar-qa/Pages/Metrogical.aspx",
            feedEn = "https://cap-sources.s3.amazonaws.com/qa-caa-en/rss.xml", feedAr = "https://cap-sources.s3.amazonaws.com/qa-caa-ar/rss.xml"),
        WarningSource("bh-meteo", setOf("BH"), WarningSource.Kind.CAP_RSS, R.string.wxw_src_bh, R.string.wxw_credit_bh,
            "https://www.bahrainweather.gov.bh",
            feedEn = "https://cap-sources.s3.amazonaws.com/bh-meteo-en/rss.xml", feedAr = "https://cap-sources.s3.amazonaws.com/bh-meteo-ar/rss.xml"),
        WarningSource("om-met", setOf("OM"), WarningSource.Kind.CAP_RSS, R.string.wxw_src_om, R.string.wxw_credit_om,
            "https://met.caa.gov.om",
            feedEn = "https://cap-sources.s3.amazonaws.com/om-met-en/rss.xml", feedAr = "https://cap-sources.s3.amazonaws.com/om-met-ar/rss.xml"),
        WarningSource("jo-meteo", setOf("JO"), WarningSource.Kind.CAP_RSS, R.string.wxw_src_jo, R.string.wxw_credit_jo,
            "https://jmd.gov.jo",
            feedEn = "https://cap-sources.s3.amazonaws.com/jo-meteo-en/rss.xml", feedAr = "https://cap-sources.s3.amazonaws.com/jo-meteo-ar/rss.xml"),
        WarningSource("us-nws", setOf("US", "PR", "VI", "GU", "AS", "MP"), WarningSource.Kind.NWS, R.string.wxw_src_us, R.string.wxw_credit_us,
            "https://www.weather.gov"),
        WarningSource("ca-eccc", setOf("CA"), WarningSource.Kind.ECCC, R.string.wxw_src_ca, R.string.wxw_credit_ca,
            "https://weather.gc.ca/?layers=alert", "https://weather.gc.ca/?layers=alert"),
        // (No feed and no reuse route for the UAE's warnings, 9 December 2026: a link to NCM's own warnings map.)
        WarningSource("ae-ncm", setOf("AE"), WarningSource.Kind.LINK_ONLY, R.string.wxw_src_ae, R.string.wxw_credit_ae,
            "https://www.ncm.gov.ae/maps-warnings?lang=en", "https://www.ncm.gov.ae/maps-warnings?lang=ar"),
    )

    fun sourceFor(countryCode: String?): WarningSource? {
        val cc = countryCode?.trim()?.uppercase(Locale.ROOT) ?: return null
        return SOURCES.firstOrNull { cc in it.countries }
    }

    fun source(id: String): WarningSource? = SOURCES.firstOrNull { it.id == id }

    // ---------------------------------------------------------------------------------------------------------------
    // What the page says

    /** The page's state for [place] at [now] (epoch seconds), from [report] (null: no answer kept). */
    fun status(source: WarningSource?, report: WarningsReport?, place: WarningPlace?, now: Long): WarningsStatus {
        if (source == null) return WarningsStatus.NO_SOURCE
        if (source.kind == WarningSource.Kind.LINK_ONLY) return WarningsStatus.LINK_ONLY
        if (report == null || report.sourceId != source.id || (place != null && report.key != place.key) || report.checkedAt <= 0) return WarningsStatus.NO_DATA
        if (report.warnings.any { it.inForce(now) }) return WarningsStatus.IN_FORCE
        if (report.stale || report.incomplete) return WarningsStatus.NO_DATA
        return if (recent(now, report.checkedAt, TRUST_MINUTES * 60 + 1)) WarningsStatus.NONE_IN_FORCE else WarningsStatus.NO_DATA
    }

    /** The warnings to show at [now]: in force or to come, the most severe first, then the soonest. */
    fun shown(report: WarningsReport?, now: Long): List<OfficialWarning> =
        report?.warnings.orEmpty().filter { it.inForce(now) }.sortedWith(compareBy({ it.severity.ordinal }, { it.onset ?: it.sent }))

    /** Warnings in [report] in force at [now] that are not in [seen] (the ids already told). */
    fun newOnes(report: WarningsReport?, seen: Set<String>, now: Long): List<OfficialWarning> =
        shown(report, now).filter { it.id !in seen }

    /** At most this many official warnings are notified at once; the rest wait for the next check. */
    const val TELL_AT_ONCE = 3

    /**
     * (Bug hunt, 9 Dec 2026) Of the warnings not yet told, the ones to notify now: moderate or worse, the most severe
     * first, at most [TELL_AT_ONCE]. Only these are recorded as told, so a fourth or fifth arriving together is
     * notified at the next check, not dropped for good (every new one used to be recorded as told before the
     * notifier kept three).
     */
    fun toTell(fresh: List<OfficialWarning>): List<OfficialWarning> =
        fresh.filter { it.severity <= WarningSeverity.MODERATE }.sortedBy { it.severity }.take(TELL_AT_ONCE)

    /**
     * Records [told] (warning id to when) after a check at [now]: [fresh] are told now; a warning told and still in
     * force ([inForce]) stays told while it lasts (bug hunt, 9 Dec 2026: it was forgotten a week after it was told, and
     * one in force longer was notified again); the ids of warnings over for a week are forgotten.
     */
    fun remember(told: MutableMap<String, Long>, fresh: List<OfficialWarning>, inForce: Set<String>, now: Long) {
        fresh.forEach { told[it.id] = now }
        for (k in told.keys) if (k in inForce) told[k] = now
        told.entries.removeAll { now - it.value > 7 * 86400L }
    }

    // ---------------------------------------------------------------------------------------------------------------
    // Keeping and fetching

    private val _report = MutableStateFlow<WarningsReport?>(null)
    /** The last report kept (for the page). */
    val report: StateFlow<WarningsReport?> = _report
    private val lock = Mutex()
    private var loaded = false

    private fun dir(context: Context) = File(context.applicationContext.filesDir, "weather/warnings")
    private fun stateFile(context: Context) = File(dir(context), "state.json")

    private fun load(context: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val o = JSONObject(stateFile(context).readText())
            _report.value = readReport(o)
        }
    }

    internal fun readReport(o: JSONObject): WarningsReport? {
        val r = o.optJSONObject("report") ?: return null
        val ws = r.optJSONArray("warnings") ?: JSONArray()
        return WarningsReport(r.getString("sourceId"), r.getString("key"), r.getLong("checkedAt"),
            (0 until ws.length()).map { OfficialWarning.fromJson(ws.getJSONObject(it)) }, r.optInt("elsewhere"),
            r.optBoolean("stale"), r.optBoolean("incomplete"), r.optLong("failedAt"))
    }

    internal fun writeReport(r: WarningsReport): JSONObject = JSONObject().put("sourceId", r.sourceId).put("key", r.key)
        .put("checkedAt", r.checkedAt).put("elsewhere", r.elsewhere).put("stale", r.stale).put("incomplete", r.incomplete)
        .put("failedAt", r.failedAt).put("warnings", JSONArray().apply { r.warnings.forEach { put(it.toJson()) } })

    private fun seen(context: Context): MutableMap<String, Long> = runCatching {
        val a = JSONObject(stateFile(context).readText()).optJSONObject("told") ?: JSONObject()
        a.keys().asSequence().associateWith { a.getLong(it) }.toMutableMap()
    }.getOrDefault(mutableMapOf())

    private fun save(context: Context, r: WarningsReport?, told: Map<String, Long>) {
        val f = stateFile(context)
        f.parentFile?.mkdirs()
        val o = JSONObject().put("told", JSONObject().apply { told.forEach { (k, v) -> put(k, v) } })
        if (r != null) o.put("report", writeReport(r))
        val tmp = File(f.parentFile, "state.tmp")
        tmp.writeText(o.toString())
        tmp.renameTo(f) || run { f.delete(); tmp.renameTo(f) }
    }

    /** Whether the service is asked again at [now]: neither the answer [kept] nor its last failure is recent. */
    internal fun due(kept: WarningsReport, now: Long): Boolean =
        !(kept.failedAt > kept.checkedAt && recent(now, kept.failedAt, RETRY_MINUTES * 60)) && !(kept.checkedAt > 0 && recent(now, kept.checkedAt, REFRESH_MINUTES * 60))

    /**
     * Asks the place's service for its warnings, unless the kept answer is recent ([REFRESH_MINUTES]) or a failure is
     * recent ([RETRY_MINUTES]); [force] asks anyway. Call only while the Real weather switch is on. Returns the report
     * now on hand (null where the place has no feed).
     */
    suspend fun refresh(context: Context, place: WarningPlace, force: Boolean = false): WarningsReport? = lock.withLock {
        withContext(Dispatchers.IO) {
            load(context)
            val source = sourceFor(place.countryCode)
            if (source == null || source.kind == WarningSource.Kind.LINK_ONLY) return@withContext null
            val kept = _report.value?.takeIf { it.sourceId == source.id && it.key == place.key }
            val now = System.currentTimeMillis() / 1000
            if (!force && kept != null && !due(kept, now)) return@withContext kept
            val fresh = runCatching { fetch(context, source, place, now) }.onFailure { Log.i(TAG, "${source.id}: ${it.message}") }.getOrNull()
            val r = fresh ?: (kept ?: WarningsReport(source.id, place.key, 0, emptyList())).copy(failedAt = now)
            _report.value = r
            runCatching { save(context, r, seen(context)) }
            r
        }
    }

    /**
     * (For the background check the coordinator glues onto the weather worker.) Refreshes the warnings for the prayer
     * place, if the Real weather switch is on, and returns those in force there that were not returned before: each
     * warning once. Empty when the switch is off, the place has no feed, or nothing is new.
     */
    suspend fun newSinceLastCheck(context: Context): List<OfficialWarning> = check(context).fresh

    /**
     * (Bug hunt) What [check] found: the warnings not told before ([fresh]), and the ids of every warning in force at the
     * prayer place now ([current]; empty where the place has no feed, null where that is not known).
     */
    class Check(val fresh: List<OfficialWarning>, val current: Set<String>?)

    /** [newSinceLastCheck], with the ids of the warnings in force at the place now (to take the others' notifications down). */
    suspend fun check(context: Context): Check {
        val app = context.applicationContext as? com.noor.app.NoorApplication ?: return Check(emptyList(), null)
        val s = app.container.settings.current()
        if (!s.realWeather) return Check(emptyList(), null)
        val p = com.noor.app.data.PrayerProvider.place(s) ?: return Check(emptyList(), null)
        val arabic = (s.language.lang ?: com.noor.prayer.text.Langs.byTag(Locale.getDefault().language)) == com.noor.prayer.text.Langs.AR
        val r = refresh(context, placeOf(p, arabic)) ?: return Check(emptyList(), emptySet())
        val fresh = lock.withLock {
            withContext(Dispatchers.IO) {
                val now = System.currentTimeMillis() / 1000
                val told = seen(context)
                val fresh = toTell(newOnes(r, told.keys, now))
                remember(told, fresh, shown(r, now).map { it.id }.toSet(), now)
                // (Bug hunt, 9 Dec 2026) Not kept if the switch was turned off meanwhile ([clear] waits for this lock).
                if (app.container.settings.current().realWeather) runCatching { save(context, _report.value, told) }
                fresh
            }
        }
        return Check(fresh, shown(r, System.currentTimeMillis() / 1000).map { it.id }.toSet())
    }

    /** The warning place of a prayer place: its country (or the nearest known city's) and its names. */
    fun placeOf(p: com.noor.app.data.ResolvedPlace, arabic: Boolean): WarningPlace {
        val cc = p.countryCode ?: runCatching { com.noor.prayer.Places.nearest(p.point).countryCode }.getOrNull()
        val names = listOfNotNull(p.nameEn, p.nameAr, p.contextEn, p.contextAr) +
            (cc?.let { listOf(com.noor.app.data.WorldStore.countryName(it, false), com.noor.app.data.WorldStore.countryName(it, true)) } ?: emptyList())
        return WarningPlace(p.point, cc, names.filter { it.isNotBlank() }.distinct(), arabic)
    }

    /** Forgets every warning kept (the switch turned off). */
    suspend fun clear(context: Context) = lock.withLock {
        withContext(Dispatchers.IO) { dir(context).deleteRecursively(); _report.value = null; loaded = true }
    }

    private fun fetch(context: Context, source: WarningSource, place: WarningPlace, now: Long): WarningsReport = when (source.kind) {
        WarningSource.Kind.CAP_RSS -> fetchCapRss(context, source, place, now)
        WarningSource.Kind.NWS -> {
            // (The NWS matches its own zones to the point: the position is sent, rounded to 0.01°, about 1 km.)
            val q = String.format(Locale.ROOT, "%.2f,%.2f", place.point.latitude, place.point.longitude)
            val got = Feeds.nws(get("https://api.weather.gov/alerts/active?point=$q", "application/geo+json"), source.id)
            // (Where a warning has its own shape, the exact place is checked on the phone too.)
            val here = matchedHere(got, place)
            WarningsReport(source.id, place.key, now, here.filter { it.inForce(now) })
        }
        WarningSource.Kind.ECCC -> {
            // (A box about 20 km across around the rounded place: Canada's alerts there, then the exact place on the phone.)
            val lat = WeatherRepository.round(place.point.latitude); val lon = WeatherRepository.round(place.point.longitude)
            val box = String.format(Locale.ROOT, "%.2f,%.2f,%.2f,%.2f", lon - 0.1, lat - 0.1, lon + 0.1, lat + 0.1)
            val got = Feeds.eccc(get("https://api.weather.gc.ca/collections/weather-alerts/items?f=json&limit=100&bbox=$box", "application/json"), source.id, now)
            val here = matchedHere(got, place)
            WarningsReport(source.id, place.key, now, here.filter { it.inForce(now) })
        }
        WarningSource.Kind.LINK_ONLY -> error("no feed")
    }

    /**
     * The warnings a service matched to the place itself (the US and Canada): kept, unless a shape of their own shows
     * the exact place is outside it. One without a shape is the service's own match, and is kept.
     */
    internal fun matchedHere(got: List<Pair<OfficialWarning, List<WarningArea>>>, place: WarningPlace): List<OfficialWarning> =
        got.filter { (_, areas) -> areas.isEmpty() || areas.any { Areas.covers(it, place.point.latitude, place.point.longitude, EDGE_KM) } }.map { it.first }

    /** The warnings of [got] covering [place], and those elsewhere. */
    internal fun split(got: List<Pair<OfficialWarning, List<WarningArea>>>, place: WarningPlace): Pair<List<OfficialWarning>, List<OfficialWarning>> {
        val (here, there) = got.partition { (w, areas) -> Areas.covers(areas, w.areaDesc, place) }
        return here.map { it.first } to there.map { it.first }
    }

    private fun fetchCapRss(context: Context, source: WarningSource, place: WarningPlace, now: Long): WarningsReport {
        val feed = (if (place.arabic) source.feedAr else null) ?: source.feedEn!!
        val rss = Cap.rss(get(feed, "application/rss+xml, application/xml"))
        val capDir = File(dir(context), "cap/${source.id}").apply { mkdirs() }
        val recent = rss.items.filter { it.pubDate == null || now - it.pubDate < ITEM_DAYS * 86400 }.take(MAX_ITEMS)
        val keep = HashSet<String>()
        var failed = 0
        val messages = recent.mapNotNull { item ->
            val name = sha1(item.guid + "|" + item.link) + ".xml"
            keep += name
            val f = File(capDir, name)
            // (A CAP message never changes once issued: each is fetched once, then read from the phone. Bug hunt: it is
            // kept only once it reads, written whole (a file beside it, then renamed); a kept copy that does not read is
            // deleted and fetched again.)
            if (f.exists()) runCatching { Cap.message(f.readText(), source.id, place.arabic) }.getOrNull()?.let { return@mapNotNull it }
            f.delete()
            val xml = runCatching { get(item.link, "application/xml") }.getOrNull() ?: run { failed++; return@mapNotNull null }
            val m = runCatching { Cap.message(xml, source.id, place.arabic) }.getOrNull() ?: run { failed++; return@mapNotNull null }
            runCatching {
                val tmp = File(capDir, "$name.tmp")
                tmp.writeText(xml)
                tmp.renameTo(f) || run { f.delete(); tmp.renameTo(f) }
            }
            m
        }
        capDir.listFiles()?.forEach { if (it.name !in keep) it.delete() }
        return capReport(source.id, rss, messages, failed, place, now)
    }

    /**
     * A national CAP feed's answer for [place] at [now]: the messages in force covering it, how many elsewhere, whether the
     * feed is stale (nothing published for [STALE_DAYS] days) and whether [failed] messages left it incomplete.
     */
    internal fun capReport(sourceId: String, rss: Cap.Rss, messages: List<Cap.Message>, failed: Int, place: WarningPlace, now: Long): WarningsReport {
        val live = Cap.inForce(messages, now)
        val (here, there) = split(live.map { it.warning!! to it.areas }, place)
        val newest = listOfNotNull(rss.built, rss.items.mapNotNull { it.pubDate }.maxOrNull()).maxOrNull()
        val stale = here.isEmpty() && (newest == null || now - newest > STALE_DAYS * 86400)
        return WarningsReport(sourceId, place.key, now, here, there.size, stale = stale, incomplete = failed > 0)
    }

    private fun sha1(s: String): String = MessageDigest.getInstance("SHA-1").digest(s.toByteArray()).joinToString("") { "%02x".format(it) }

    /** At most this many bytes from any one answer (the largest feed here is a few hundred kB). */
    private const val MAX_BYTES = 4 shl 20

    internal fun get(url: String, accept: String): String {
        val c = (URL(url).openConnection() as HttpURLConnection).apply {
            connectTimeout = 12_000; readTimeout = 20_000
            instanceFollowRedirects = true
            setRequestProperty("User-Agent", WeatherRepository.USER_AGENT)
            setRequestProperty("Accept", accept)
            setRequestProperty("Accept-Encoding", "gzip")
        }
        try {
            val code = c.responseCode
            if (code !in 200..299) throw java.io.IOException("HTTP $code")
            val raw = c.inputStream
            val stream = if (c.contentEncoding.equals("gzip", ignoreCase = true)) java.util.zip.GZIPInputStream(raw) else raw
            val bytes = stream.use { s ->
                val out = java.io.ByteArrayOutputStream(); val buf = ByteArray(16 * 1024)
                while (true) { val n = s.read(buf); if (n < 0) break; out.write(buf, 0, n); if (out.size() > MAX_BYTES) throw java.io.IOException("too large") }
                out.toByteArray()
            }
            return String(bytes, Charsets.UTF_8).removePrefix("﻿")
        } finally { c.disconnect() }
    }
}

/** Whether a warning's area covers the place: its shapes, worked out on the phone, or its words. */
internal object Areas {
    fun covers(areas: List<WarningArea>, areaDesc: String, place: WarningPlace): Boolean {
        val lat = place.point.latitude; val lon = place.point.longitude
        if (areas.isNotEmpty()) return areas.any { covers(it, lat, lon, OfficialWarnings.EDGE_KM) }
        // (No shape: the area's words must name the place, its city or its country.)
        val text = fold(areaDesc)
        return place.names.any { n -> fold(n).let { it.length >= 3 && text.contains(it) } }
    }

    fun covers(a: WarningArea, lat: Double, lon: Double, toleranceKm: Double): Boolean {
        val kx = 111.32 * cos(Math.toRadians(lat)); val ky = 110.57
        if (a.radiusKm > 0 || a.lats.size == 1) {
            return hypot((a.lons[0] - lon) * kx, (a.lats[0] - lat) * ky) <= a.radiusKm + toleranceKm
        }
        if (a.lats.size < 3) return false
        if (inside(a.lats, a.lons, lat, lon)) return true
        // (Just outside: the distance to the nearest edge, on a flat map around the place.)
        val n = a.lats.size
        for (i in 0 until n) {
            val j = (i + 1) % n
            val x1 = (a.lons[i] - lon) * kx; val y1 = (a.lats[i] - lat) * ky
            val x2 = (a.lons[j] - lon) * kx; val y2 = (a.lats[j] - lat) * ky
            if (segmentDistance(x1, y1, x2, y2) <= toleranceKm) return true
        }
        return false
    }

    /** Ray casting, longitude as x and latitude as y. */
    fun inside(lats: DoubleArray, lons: DoubleArray, lat: Double, lon: Double): Boolean {
        var c = false; var j = lats.size - 1
        for (i in lats.indices) {
            if ((lats[i] > lat) != (lats[j] > lat) && lon < (lons[j] - lons[i]) * (lat - lats[i]) / (lats[j] - lats[i]) + lons[i]) c = !c
            j = i
        }
        return c
    }

    /** The distance from the origin to the segment (x1,y1)-(x2,y2). */
    private fun segmentDistance(x1: Double, y1: Double, x2: Double, y2: Double): Double {
        val dx = x2 - x1; val dy = y2 - y1; val l2 = dx * dx + dy * dy
        val t = if (l2 == 0.0) 0.0 else (-(x1 * dx + y1 * dy) / l2).coerceIn(0.0, 1.0)
        return hypot(x1 + t * dx, y1 + t * dy)
    }

    /** Lower case, Arabic letter forms and diacritics folded, so "Ar Riyadh" and "الرياض" are found as written. */
    fun fold(s: String): String = buildString(s.length) {
        for (ch in s.lowercase(Locale.ROOT)) when (ch) {
            in 'ً'..'ٟ', 'ٰ', 'ـ' -> {}
            'أ', 'إ', 'آ', 'ٱ' -> append('ا')
            'ة' -> append('ه')
            'ى' -> append('ي')
            else -> append(ch)
        }
    }
}

/** The CAP standard (and the RSS that lists its messages): parsed with the platform's own XML reader. */
internal object Cap {
    class Rss(val built: Long?, val items: List<Item>)
    class Item(val guid: String, val link: String, val title: String?, val pubDate: Long?)

    /** One CAP message: its header, its warning in the language asked for, and the shapes of its area. */
    class Message(
        val identifier: String, val sender: String?, val status: String, val msgType: String, val scope: String?,
        val references: List<String>, val warning: OfficialWarning?, val areas: List<WarningArea>,
    )

    private fun root(xml: String): Element {
        val f = DocumentBuilderFactory.newInstance()
        f.isNamespaceAware = true
        // (No DTDs and no entities from a feed.)
        runCatching { f.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
        runCatching { f.isExpandEntityReferences = false }
        return f.newDocumentBuilder().parse(InputSource(StringReader(xml))).documentElement
    }

    private val org.w3c.dom.Node.bare: String get() = (localName ?: nodeName).substringAfter(':')
    private fun Element.all(n: String): List<Element> {
        val c = childNodes
        return (0 until c.length).map { c.item(it) }.filterIsInstance<Element>().filter { it.bare == n }
    }
    private fun Element.one(n: String): Element? = all(n).firstOrNull()
    private fun Element.text(n: String): String? = one(n)?.textContent?.trim()?.ifEmpty { null }

    fun rss(xml: String): Rss {
        val channel = root(xml).one("channel") ?: error("not an RSS feed")
        val built = (channel.text("lastBuildDate") ?: channel.text("pubDate"))?.let { rfc1123(it) }
        val items = channel.all("item").mapNotNull { i ->
            val link = i.text("link") ?: return@mapNotNull null
            Item(i.text("guid") ?: link, link, i.text("title"), i.text("pubDate")?.let { rfc1123(it) })
        }
        return Rss(built, items)
    }

    fun message(xml: String, source: String, arabic: Boolean): Message {
        val a = root(xml)
        require(a.bare == "alert") { "not a CAP message" }
        val id = a.text("identifier") ?: error("no identifier")
        val sent = a.text("sent")?.let { iso(it) } ?: error("no sent")
        val infos = a.all("info")
        // (The info in the app's language where the message has one: Kuwait's carries English and Arabic.)
        val info = infos.firstOrNull { (it.text("language") ?: "").lowercase(Locale.ROOT).startsWith(if (arabic) "ar" else "en") }
            ?: infos.firstOrNull { it.text("language") == null } ?: infos.firstOrNull()
        val warning = info?.let { i ->
            val areas = i.all("area")
            OfficialWarning(
                id = id, source = source, event = i.text("event") ?: i.text("headline") ?: "",
                headline = i.text("headline"), description = i.text("description"), instruction = i.text("instruction"),
                severity = WarningSeverity.of(i.text("severity")),
                areaDesc = areas.mapNotNull { it.text("areaDesc")?.replace(Regex("\\s+"), " ") }.distinct().joinToString("; "),
                sent = sent, onset = (i.text("onset") ?: i.text("effective"))?.let { iso(it) }, expires = i.text("expires")?.let { iso(it) },
                ends = null, sender = i.text("senderName") ?: a.text("sender"), language = i.text("language"), web = i.text("web"),
            )
        }
        val shapes = info?.all("area").orEmpty().flatMap { ar ->
            ar.all("polygon").mapNotNull { polygon(it.textContent) } + ar.all("circle").mapNotNull { circle(it.textContent) }
        }
        return Message(id, a.text("sender"), a.text("status") ?: "", a.text("msgType") ?: "", a.text("scope"),
            a.text("references")?.split(Regex("\\s+"))?.mapNotNull { r -> r.split(',').getOrNull(1)?.trim()?.ifEmpty { null } }.orEmpty(),
            warning, shapes)
    }

    /**
     * The messages still in force at [now]: actual alerts and updates, not cancelled or replaced by another message here
     * (its references), not past their expiry.
     */
    fun inForce(messages: List<Message>, now: Long): List<Message> {
        val replaced = messages.flatMap { it.references }.toSet()
        return messages.filter { m ->
            m.warning != null && m.status.equals("Actual", true) && !m.msgType.equals("Cancel", true) && m.identifier !in replaced &&
                (m.scope == null || m.scope.equals("Public", true)) && m.warning.inForce(now)
        }.distinctBy { it.identifier }
    }

    /** "lat,lon lat,lon ..." (CAP's pairs; tabs and doubled spaces allowed). */
    fun polygon(s: String): WarningArea? {
        val pts = s.trim().split(Regex("\\s+")).mapNotNull { p ->
            val ab = p.split(','); if (ab.size < 2) null else runCatching { ab[0].toDouble() to ab[1].toDouble() }.getOrNull()
        }
        return if (pts.size < 3) null else WarningArea(pts.map { it.first }.toDoubleArray(), pts.map { it.second }.toDoubleArray())
    }

    /** "lat,lon radius" (radius in km). */
    fun circle(s: String): WarningArea? = runCatching {
        val (c, r) = s.trim().split(Regex("\\s+"))
        val (la, lo) = c.split(',')
        WarningArea(doubleArrayOf(la.toDouble()), doubleArrayOf(lo.toDouble()), r.toDouble())
    }.getOrNull()

    fun iso(s: String): Long? = runCatching { OffsetDateTime.parse(s.trim()).toEpochSecond() }.getOrNull()
        ?: runCatching { java.time.Instant.parse(s.trim()).epochSecond }.getOrNull()

    fun rfc1123(s: String): Long? = runCatching { ZonedDateTime.parse(s.trim(), DateTimeFormatter.RFC_1123_DATE_TIME).toEpochSecond() }.getOrNull()
}

/** The US and Canadian answers (GeoJSON), as warnings with their shapes. */
internal object Feeds {
    /** api.weather.gov's active alerts (GeoJSON). Cancellations are dropped; [OfficialWarning.ends] is the event's end. */
    fun nws(json: String, source: String): List<Pair<OfficialWarning, List<WarningArea>>> {
        val fs = JSONObject(json).optJSONArray("features") ?: throw java.io.IOException("no features")
        return (0 until fs.length()).mapNotNull { k ->
            val f = fs.getJSONObject(k)
            val p = f.getJSONObject("properties")
            fun s(n: String) = p.optString(n).takeIf { p.has(n) && !p.isNull(n) }?.trim()?.ifEmpty { null }
            if (s("status")?.equals("Actual", true) == false || s("messageType").equals("Cancel", true)) return@mapNotNull null
            val w = OfficialWarning(
                id = s("id") ?: return@mapNotNull null, source = source, event = s("event") ?: "", headline = s("headline"),
                description = s("description"), instruction = s("instruction"), severity = WarningSeverity.of(s("severity")),
                areaDesc = s("areaDesc") ?: "", sent = s("sent")?.let { Cap.iso(it) } ?: 0L,
                onset = (s("onset") ?: s("effective"))?.let { Cap.iso(it) }, expires = s("expires")?.let { Cap.iso(it) },
                ends = s("ends")?.let { Cap.iso(it) }, sender = s("senderName"), language = s("language"), web = s("web"),
            )
            w to shapes(f.optJSONObject("geometry"))
        }
    }

    /**
     * Canada's weather-alerts (OGC API features): one feature per alert and area, grouped by alert. Canada gives no CAP
     * severity: warnings are read as severe, watches and advisories as moderate, statements as minor; its own colour,
     * where given, wins. Ended or expired alerts are dropped.
     */
    fun eccc(json: String, source: String, now: Long): List<Pair<OfficialWarning, List<WarningArea>>> {
        val fs = JSONObject(json).optJSONArray("features") ?: throw java.io.IOException("no features")
        class Part(val w: OfficialWarning, val areas: List<WarningArea>, val name: String)
        val parts = (0 until fs.length()).mapNotNull { k ->
            val f = fs.getJSONObject(k)
            val p = f.getJSONObject("properties")
            fun s(n: String) = p.optString(n).takeIf { p.has(n) && !p.isNull(n) }?.trim()?.ifEmpty { null }
            val status = s("status_en")?.lowercase(Locale.ROOT)
            if (status == "ended" || status == "cancelled") return@mapNotNull null
            val expires = s("expiration_datetime")?.let { Cap.iso(it) }
            if (expires != null && expires <= now) return@mapNotNull null
            val type = s("alert_type")?.lowercase(Locale.ROOT)
            val colour = s("risk_colour_en")?.lowercase(Locale.ROOT)
            val severity = when {
                colour == "red" -> WarningSeverity.EXTREME; colour == "orange" -> WarningSeverity.SEVERE; colour == "yellow" -> WarningSeverity.MODERATE
                type == "warning" -> WarningSeverity.SEVERE; type == "watch" || type == "advisory" -> WarningSeverity.MODERATE
                type == "statement" -> WarningSeverity.MINOR; else -> WarningSeverity.UNKNOWN
            }
            val fid = f.optString("id")
            val alertId = s("feature_id")?.let { fid.removeSuffix("_$it") } ?: fid
            val name = s("alert_name_en") ?: ""
            Part(OfficialWarning(
                id = "eccc:$alertId", source = source, event = name.replaceFirstChar { it.titlecase(Locale.ROOT) },
                headline = null, description = s("alert_text_en"), instruction = null, severity = severity,
                areaDesc = s("feature_name_en") ?: "", sent = s("publication_datetime")?.let { Cap.iso(it) } ?: 0L,
                onset = null, expires = expires,
                ends = s("event_end_datetime")?.let { Cap.iso(it) }, sender = null, language = "en-CA", web = null,
            ), shapes(f.optJSONObject("geometry")), s("feature_name_en") ?: "")
        }
        // (One alert over several areas: one warning, its areas named together.)
        return parts.groupBy { it.w.id }.map { (_, ps) ->
            val names = ps.map { it.name }.filter { it.isNotEmpty() }.distinct().joinToString("; ")
            ps.first().w.copy(areaDesc = names) to ps.flatMap { it.areas }
        }
    }

    /** GeoJSON Polygon or MultiPolygon ([lon, lat] pairs) as shapes; their outer rings only. */
    fun shapes(g: JSONObject?): List<WarningArea> {
        if (g == null) return emptyList()
        val c = g.optJSONArray("coordinates") ?: return emptyList()
        fun ring(r: JSONArray): WarningArea? {
            if (r.length() < 3) return null
            val la = DoubleArray(r.length()) { r.getJSONArray(it).getDouble(1) }
            val lo = DoubleArray(r.length()) { r.getJSONArray(it).getDouble(0) }
            return WarningArea(la, lo)
        }
        return when (g.optString("type")) {
            "Polygon" -> listOfNotNull(c.optJSONArray(0)?.let { ring(it) })
            "MultiPolygon" -> (0 until c.length()).mapNotNull { c.optJSONArray(it)?.optJSONArray(0)?.let { r -> ring(r) } }
            else -> emptyList()
        }
    }
}
