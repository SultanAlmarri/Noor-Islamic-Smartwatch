package com.noor.prayer

import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.authority.Timetable
import com.noor.prayer.geo.KnownZones
import com.noor.prayer.geo.ZoneLaw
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
    /** "en", "ar", (0.34) the tag of another shipped language ([com.noor.prayer.text.Langs.shipped]), or "" for the watch's own language. */
    val language: String,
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
     * (0.35) The place's name in every language the phone knows one for, by tag ("en", "ar", "fr", ...): the watch shows
     * the one of its language. A watch of 0.34 reads only [placeEn] and [placeAr], which are still sent.
     */
    val placeNames: Map<String, String> = emptyMap(),
) {
    /** (0.35) The place's name in [lang]: its own name in it, else (Arabic) [placeAr], else [placeEn]. */
    fun place(lang: com.noor.prayer.text.Lang): String =
        placeNames[lang.tag]?.takeIf { it.isNotBlank() && lang != com.noor.prayer.text.Langs.EN } ?: (if (lang == com.noor.prayer.text.Langs.AR || com.noor.prayer.geo.PlaceNaming.arabicStandsIn(lang)) placeAr?.takeIf { it.isNotBlank() } else null) ?: com.noor.prayer.geo.PlaceNaming.plain(placeEn, countryCode, lang)

    /** (26 December 2026: by the newest law, also where this device's data is older: [ZoneLaw].) */
    val zone: ZoneId get() = ZoneLaw.of(zoneId)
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
        val calculated = { PrayerEngine.compute(date, point, zone, profile, user, isRamadan = HijriDate.of(date, hijriAdjust).isRamadan) }
        // (0.35: with the user's Asr school where it is not the table's, as on the phone: PrayerProvider.resolve.)
        return official?.day(date, zone, profile, user, calculated) ?: calculated()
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
        put("zone", zoneId)
        // (0.35) The zone's offset now, for a watch whose time-zone data does not know the zone's name ([knownZone]).
        put("zoneOffset", runCatching { zone.rules.getOffset(Instant.ofEpochMilli(updatedAtEpochMs)).id }.getOrNull())
        put("placeEn", placeEn); put("placeAr", placeAr); put("gps", fromGps)
        put("profile", profileId); put("asr", asrSchool?.name); put("highLat", highLatitudeRule.name)
        put("offsets", Prayer.entries.joinToString(",") { (offsets[it] ?: 0).toString() })
        put("hijri", hijriAdjust); put("lang", language); put("arabicDigits", arabicDigits); put("h24", use24h)
        put("updated", updatedAtEpochMs)
        put("cc", countryCode)
        if (official != null && official.size > 0) put("official", official.id + "|" + official.encode().replace('\n', ';'))
        put("alerts", alerts?.encode())
        if (placeNames.isNotEmpty()) put("names", placeNames.entries.joinToString("\u001E") { (k, v) -> k + "\u001F" + v.replace('\u001E', ' ').replace('\u001F', ' ') })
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

        /**
         * 0.35 (bug hunt): the zone [id] when this device knows it; else the [offset] sent alongside it (right until the
         * zone's clocks next change); else the device's own zone. Until 0.34 an unknown name (a zone newer than the
         * watch's time-zone data, "Europe/Kyiv", "America/Ciudad_Juarez") became UTC: every time hours off, with no word.
         *
         * (25 December 2026) Before the offset comes the zone that stands in for it here ([KnownZones]): the offset alone was
         * an hour out from the zone's next clock change on, until the phone sent again. Only where its clock was the
         * phone's at the moment of sending ([at]): a law newer than the watch's data may have parted the two. (26 December: then
         * the zone by Minhad's own law, on the same condition.)
         */
        fun knownZone(id: String?, offset: String? = null, at: Long = 0L): String {
            val sent = offset?.let { o -> runCatching { java.time.ZoneOffset.of(o) }.getOrNull() }
            return id?.let(KnownZones::of)?.takeIf { it == id || sent == null || ZoneId.of(it).rules.getOffset(Instant.ofEpochMilli(at)) == sent }
                ?: id?.takeIf { ZoneLaw.knows(it) && (sent == null || ZoneLaw.of(it).rules.getOffset(Instant.ofEpochMilli(at)) == sent) }
                ?: sent?.id
                ?: ZoneId.systemDefault().id
        }

        fun decode(text: String): WatchConfig? = runCatching {
            val m = text.lineSequence().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
            // (0.33 bug hunt: each value keeps its place. Until 0.32 a value that could not be read was dropped, and every
            // prayer after it took its neighbour's offset.)
            val offs = m["offsets"]?.split(',')?.map { it.trim().toIntOrNull() }.orEmpty()
            WatchConfig(
                point = GeoPoint(m.getValue("lat").toDouble(), m.getValue("lon").toDouble(), m["elev"]?.toDoubleOrNull() ?: 0.0),
                zoneId = knownZone(m["zone"], m["zoneOffset"], m["updated"]?.toLongOrNull() ?: 0L),
                placeEn = m["placeEn"] ?: "",
                placeAr = m["placeAr"],
                fromGps = m["gps"] == "true",
                profileId = m["profile"]?.takeIf { Profiles.byId(it) != null } ?: Profiles.MWL.id,
                asrSchool = m["asr"]?.let { n -> AsrSchool.entries.firstOrNull { it.name == n } },
                highLatitudeRule = m["highLat"]?.let { n -> HighLatitudeRule.entries.firstOrNull { it.name == n } } ?: HighLatitudeRule.ANGLE_BASED,
                offsets = Prayer.entries.mapIndexedNotNull { i, p -> offs.getOrNull(i)?.takeIf { it != 0 }?.let { p to it.coerceIn(-30, 30) } }.toMap(),
                hijriAdjust = (m["hijri"]?.toIntOrNull() ?: 0).coerceIn(-2, 2),
                language = com.noor.prayer.text.Langs.shippedTag(m["lang"]) ?: "",
                arabicDigits = m["arabicDigits"] == "true",
                use24h = m["h24"] == "true",
                updatedAtEpochMs = m["updated"]?.toLongOrNull() ?: 0L,
                countryCode = m["cc"]?.takeIf { it.length == 2 },
                official = m["official"]?.let { v ->
                    val id = v.substringBefore('|'); Timetable.parse(id, v.substringAfter('|').replace(';', '\n')).takeIf { it.size > 0 }
                },
                alerts = m["alerts"]?.let(AlertSettings::decode),
                placeNames = m["names"]?.split('\u001E')?.mapNotNull { e ->
                    val k = e.substringBefore('\u001F', ""); val v = e.substringAfter('\u001F', "")
                    if (k.isEmpty() || v.isBlank()) null else k to v
                }?.toMap().orEmpty(),
            )
        }.getOrNull()
    }
}
