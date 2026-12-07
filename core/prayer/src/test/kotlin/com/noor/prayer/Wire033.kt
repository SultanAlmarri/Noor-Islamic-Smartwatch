package com.noor.prayer

import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.authority.Timetable
import java.time.ZoneId

/**
 * 0.34: FROZEN copies of 0.33's readers and writers of the phone-to-watch configuration ([WatchConfig]) and of the
 * watch's own settings ([LocalSetup]), from core/prayer/src/main/.../WatchConfig.kt and LocalSetup.kt at a47a2405,
 * kept only so `LangWireCompatTest` can play a 0.33 phone or watch against a 0.34 one. Never change this file.
 */
object Wire033 {
    fun encode(c: WatchConfig): String = with(c) { buildString {
        fun put(k: String, v: Any?) { if (v != null) append(k).append('=').append(v.toString().replace("\n", " ")).append('\n') }
        put("v", WatchConfig.VERSION)
        put("lat", point.latitude); put("lon", point.longitude); put("elev", point.elevationM)
        put("zone", zoneId); put("placeEn", placeEn); put("placeAr", placeAr); put("gps", fromGps)
        put("profile", profileId); put("asr", asrSchool?.name); put("highLat", highLatitudeRule.name)
        put("offsets", Prayer.entries.joinToString(",") { (offsets[it] ?: 0).toString() })
        put("hijri", hijriAdjust); put("lang", language); put("arabicDigits", arabicDigits); put("h24", use24h)
        put("updated", updatedAtEpochMs)
        put("cc", countryCode)
        if (official != null && official.size > 0) put("official", official.id + "|" + official.encode().replace('\n', ';'))
        put("alerts", alerts?.encode())
    } }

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
            language = m["lang"]?.takeIf { it in setOf("", "en", "ar") } ?: "",
            arabicDigits = m["arabicDigits"] == "true",
            use24h = m["h24"] == "true",
            updatedAtEpochMs = m["updated"]?.toLongOrNull() ?: 0L,
            countryCode = m["cc"]?.takeIf { it.length == 2 },
            official = m["official"]?.let { v ->
                val id = v.substringBefore('|'); Timetable.parse(id, v.substringAfter('|').replace(';', '\n')).takeIf { it.size > 0 }
            },
            alerts = m["alerts"]?.let(AlertSettings::decode),
        )
    }.getOrNull()

    fun encode(s: LocalSetup): String = with(s) { buildString {
        fun put(k: String, v: Any?) { if (v != null) append(k).append('=').append(v.toString().replace("\n", " ")).append('\n') }
        put("v", 1)
        place?.let { p ->
            put("lat", p.point.latitude); put("lon", p.point.longitude); put("elev", p.point.elevationM)
            put("zone", p.zoneId); put("nameEn", p.nameEn); put("nameAr", p.nameAr)
            put("cc", p.countryCode); put("region", p.regionCode); put("gps", p.fromGps); put("fixed", p.fixedAtEpochMs)
        }
        put("asr", asrSchool?.name); put("lang", language); put("h24", use24h); put("arabicDigits", arabicDigits)
        put("hijri", hijriAdjust); put("alerts", alertsOn); put("style", alertStyle.name)
        put("prayers", alertPrayers.joinToString(",") { it.name })
    } }

    fun decodeSetup(text: String?): LocalSetup? {
        if (text.isNullOrBlank()) return null
        return runCatching {
            val m = text.lineSequence().mapNotNull { l -> l.indexOf('=').takeIf { it > 0 }?.let { l.substring(0, it) to l.substring(it + 1) } }.toMap()
            val place = if (m["lat"] != null && m["lon"] != null) SetupPlace(
                point = GeoPoint(m.getValue("lat").toDouble(), m.getValue("lon").toDouble(), m["elev"]?.toDoubleOrNull() ?: 0.0),
                zoneId = m["zone"]?.takeIf { runCatching { ZoneId.of(it) }.isSuccess } ?: "UTC",
                nameEn = m["nameEn"] ?: "",
                nameAr = m["nameAr"],
                countryCode = m["cc"]?.takeIf { it.length == 2 },
                regionCode = m["region"],
                fromGps = m["gps"] == "true",
                fixedAtEpochMs = m["fixed"]?.toLongOrNull(),
            ) else null
            LocalSetup(
                place = place,
                asrSchool = m["asr"]?.let { n -> AsrSchool.entries.firstOrNull { it.name == n } },
                language = m["lang"]?.takeIf { it in setOf("", "en", "ar") } ?: "",
                use24h = m["h24"]?.let { it == "true" },
                arabicDigits = m["arabicDigits"] == "true",
                hijriAdjust = (m["hijri"]?.toIntOrNull() ?: 0).coerceIn(-2, 2),
                alertsOn = m["alerts"] == "true",
                alertStyle = m["style"]?.let { n -> WatchAlertStyle.entries.firstOrNull { it.name == n } } ?: WatchAlertStyle.ADHAN_SHORT,
                alertPrayers = m["prayers"]?.split(',')?.mapNotNull { n -> Prayer.entries.firstOrNull { it.name == n } }?.toSet()
                    ?: Prayer.entries.filter { it.isPrayer }.toSet(),
            )
        }.getOrNull()
    }
}
