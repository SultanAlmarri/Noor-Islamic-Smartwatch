package com.noor.app.data

import com.noor.prayer.geo.ZoneCountries
import java.time.ZoneId

/**
 * (25 December 2026) A time zone by its name, also on a phone whose zone data is older than the name. Of the 419 names
 * Minhad uses, the data Android itself came with lacks: "Europe/Kyiv" and "America/Ciudad_Juarez" up to Android 13,
 * "Pacific/Kanton" up to 12, "Asia/Qostanay" up to 9, "America/Coyhaique" up to 16 (Google's updates bring them to most
 * phones from Android 10 on). Greenland's America/Nuuk (America/Godthab until 2020; Android 8 to 10) is not here: a phone
 * that lacks it lacks Greenland's new hours too (UTC-2, in summer UTC-1, since 2023 and 2024), and no zone it has keeps
 * them all year.
 */
internal object KnownZones {
    /**
     * The same zone's old name, or a zone that keeps the same clock, in the old data too (Ciudad Juarez since 30 November
     * 2022, Coyhaique since 2025, Qostanay since 1 March 2024).
     */
    val STAND_INS = mapOf("Europe/Kyiv" to "Europe/Kiev", "Pacific/Kanton" to "Pacific/Enderbury", "America/Ciudad_Juarez" to "America/Denver",
        "America/Coyhaique" to "America/Punta_Arenas", "Asia/Qostanay" to "Asia/Oral")

    /** Whether this phone knows a zone (a test's older phone does not know all). */
    @Volatile var knows: (String) -> Boolean = { runCatching { ZoneId.of(it) }.isSuccess }

    /** [id], or what stands in for it here; null when the phone knows neither. */
    fun of(id: String): String? = id.takeIf { knows(it) } ?: STAND_INS[id]?.takeIf { knows(it) }

    /**
     * The zone of a place chosen by hand and saved with [zoneId]. Until now a place in Ukraine could be saved with the
     * phone's own zone; a zone of another country there is that, and is read as Ukraine's. (Mexico, Chile and Kazakhstan
     * have several zones: which one was meant cannot be told from the record.)
     */
    fun saved(zoneId: String, countryCode: String?): String? =
        of(if (countryCode == "UA" && ZoneCountries.of(zoneId) != "UA") "Europe/Kyiv" else zoneId)
}
