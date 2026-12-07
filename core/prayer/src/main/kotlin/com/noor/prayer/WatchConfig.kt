package com.noor.prayer

import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.authority.Timetable
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Lang
import com.noor.prayer.text.LangWire
import com.noor.prayer.text.Langs
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/**
 * Everything the watch needs to calculate exactly the same times as the phone, with no phone or network.
 * The phone resolves every automatic choice (authority, place name) before sending, so the watch never guesses.
 *
 * Wire format: one `key=value` per line, UTF-8. Unknown keys are ignored and missing keys fall back to defaults,
 * so older and newer app versions on phone and watch keep working with each other.
 */
data class WatchConfig(
    val point: GeoPoint,
    val zoneId: String,
    val placeEn: String,
    val placeAr: String?,
    val fromGps: Boolean,
    val profileId: String,
    val asrSchool: AsrSchool?,
    val highLatitudeRule: HighLatitudeRule,
    val offsets: Map<Prayer, Int>,
    val hijriAdjust: Int,
    /**
     * The phone's language: a tag ("en", "ar"; 0.34: any language [com.noor.prayer.text.Langs] knows), or "" for the
     * watch's own language. The watch shows it only if it ships that language (`Langs.of`), else its own.
     */
    val language: String,
    /** Arabic-Indic digits (0.33's choice; still what an older watch reads). The digits shown are [digits]. */
    val arabicDigits: Boolean,
    val use24h: Boolean,
    val updatedAtEpochMs: Long,
    /** ISO country of the place, for the flag (display only). */
    val countryCode: String? = null,
    /** The authority's own published times for the coming weeks, when the phone has them; used as published. */
    val official: Timetable? = null,
    /** The user's Adhan and notification choices; the watch alerts only when they include the watch. */
    val alerts: AlertSettings? = null,
    /**
     * 0.34: digits [arabicDigits] cannot say (Persian/Urdu, Bengali), sent as `digits=`; null when [arabicDigits] says
     * them, which is every 0.33 choice ([LangWire.numerals]).
     */
    val numerals: Digits? = null,
    /** 0.34: the place's name in [language] when that is neither English nor Arabic (`placeLocal=`); null for none. */
    val placeLocal: String? = null,
) {
    /** The digits to show. */
    val digits: Digits get() = numerals ?: LangWire.digits(arabicDigits)

    /**
     * The place's name for text in [lang]: Arabic's or English's as 0.33 chose them, [placeLocal] for the language it
     * was written in, else English.
     */
    fun placeIn(lang: Lang): String = when {
        lang == Langs.AR -> placeAr ?: placeEn
        lang != Langs.EN && placeLocal != null && Langs.byTag(language) == lang -> placeLocal
        else -> placeEn
    }

    val zone: ZoneId get() = ZoneId.of(zoneId)
    val profile: CalculationProfile get() = Profiles.byId(profileId) ?: Profiles.MWL

    /**
     * 0.33: the days already worked out, kept with this (immutable) configuration. [state] works out three days every
     * time it is asked, and the watch asks once a minute (its face, always-on included, and its home screen): the same
     * yesterday, today and tomorrow again and again. A day is a pure function of the configuration and the date, so the
     * kept one is the very same day. A few days only; a new configuration (another place, a copy) starts empty.
     */
    private val kept = java.util.concurrent.ConcurrentHashMap<LocalDate, PrayerDay>()

    fun day(date: LocalDate): PrayerDay {
        kept[date]?.let { return it }
        val d = compute(date)
        if (kept.size >= DAYS_KEPT) kept.clear()
        kept[date] = d
        return d
    }

    private fun compute(date: LocalDate): PrayerDay {
        val user = UserAdjustments(asrSchool, highLatitudeRule, offsets)
        return official?.day(date, zone, profileId, user) ?: PrayerEngine.compute(
            date, point, zone, profile, user, isRamadan = HijriDate.of(date, hijriAdjust).isRamadan,
        )
    }

    fun state(now: Instant): ScheduleState = Schedule.state(now, zone, ::day)

    /** Every event from [from] (inclusive) for [days] days, in order. Used for complication and tile timelines. */
    fun events(from: Instant, days: Int): List<TimedEvent> {
        val start = from.atZone(zone).toLocalDate().minusDays(1)
        return (0..days + 1).flatMap { i ->
            val d = day(start.plusDays(i.toLong()))
            Prayer.entries.mapNotNull { p -> d.instant(p)?.let { TimedEvent(p, d.date, it) } }
        }.sortedBy { it.at }
    }

    fun encode(): String = buildString {
        fun put(k: String, v: Any?) { if (v != null) append(k).append('=').append(v.toString().replace("\n", " ")).append('\n') }
        put("v", VERSION)
        put("lat", point.latitude); put("lon", point.longitude); put("elev", point.elevationM)
        put("zone", zoneId); put("placeEn", placeEn); put("placeAr", placeAr); put("gps", fromGps)
        put("profile", profileId); put("asr", asrSchool?.name); put("highLat", highLatitudeRule.name)
        put("offsets", Prayer.entries.joinToString(",") { (offsets[it] ?: 0).toString() })
        put("hijri", hijriAdjust); put("lang", language); put("arabicDigits", arabicDigits); put("digits", LangWire.key(digits))
        put("h24", use24h)
        put("updated", updatedAtEpochMs)
        put("cc", countryCode)
        if (official != null && official.size > 0) put("official", official.id + "|" + official.encode().replace('\n', ';'))
        put("alerts", alerts?.encode())
        put("placeLocal", placeLocal)
    }

    companion object {
        const val VERSION = 1
        /** How many days one configuration keeps ([day]): yesterday to a few days ahead covers every caller. */
        private const val DAYS_KEPT = 8
        const val PATH = "/noor/config"
        const val CAPABILITY_WATCH = "noor_watch_app"
        const val CAPABILITY_PHONE = "noor_phone_app"
        /** Message the watch sends to ask the phone to publish its settings again ("Sync now" on the watch). */
        const val PATH_SYNC_REQUEST = "/noor/sync-request"

        fun decode(text: String): WatchConfig? = runCatching {
            val m = text.lineSequence().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
            // (0.33 bug hunt: each value keeps its place. Until 0.32 a value that could not be read was dropped, and every
            // prayer after it took its neighbour's offset.)
            val offs = m["offsets"]?.split(',')?.map { it.trim().toIntOrNull() }.orEmpty()
            WatchConfig(
                point = GeoPoint(m.getValue("lat").toDouble(), m.getValue("lon").toDouble(), m["elev"]?.toDoubleOrNull() ?: 0.0),
                zoneId = m["zone"]?.takeIf { runCatching { ZoneId.of(it) }.isSuccess } ?: "UTC",
                placeEn = m["placeEn"] ?: "",
                placeAr = m["placeAr"],
                fromGps = m["gps"] == "true",
                profileId = m["profile"]?.takeIf { Profiles.byId(it) != null } ?: Profiles.MWL.id,
                asrSchool = m["asr"]?.let { n -> AsrSchool.entries.firstOrNull { it.name == n } },
                highLatitudeRule = m["highLat"]?.let { n -> HighLatitudeRule.entries.firstOrNull { it.name == n } } ?: HighLatitudeRule.ANGLE_BASED,
                offsets = Prayer.entries.mapIndexedNotNull { i, p -> offs.getOrNull(i)?.takeIf { it != 0 }?.let { p to it.coerceIn(-30, 30) } }.toMap(),
                hijriAdjust = (m["hijri"]?.toIntOrNull() ?: 0).coerceIn(-2, 2),
                language = LangWire.tag(m["lang"]),
                arabicDigits = m["arabicDigits"] == "true",
                use24h = m["h24"] == "true",
                updatedAtEpochMs = m["updated"]?.toLongOrNull() ?: 0L,
                countryCode = m["cc"]?.takeIf { it.length == 2 },
                official = m["official"]?.let { v ->
                    val id = v.substringBefore('|'); Timetable.parse(id, v.substringAfter('|').replace(';', '\n')).takeIf { it.size > 0 }
                },
                alerts = m["alerts"]?.let(AlertSettings::decode),
                numerals = LangWire.numerals(LangWire.digits(m["digits"]), m["arabicDigits"] == "true"),
                placeLocal = m["placeLocal"]?.takeIf { it.isNotBlank() },
            )
        }.getOrNull()
    }
}
