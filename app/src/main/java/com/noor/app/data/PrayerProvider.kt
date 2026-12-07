package com.noor.app.data

import com.noor.shared.geo.OfficialTimetables
import com.noor.prayer.CalculationProfile
import com.noor.prayer.authority.Authorities
import com.noor.prayer.authority.Authority
import com.noor.prayer.GeoPoint
import com.noor.prayer.HijriDate
import com.noor.prayer.Places
import com.noor.prayer.PrayerDay
import com.noor.prayer.PrayerEngine
import com.noor.prayer.Profiles
import com.noor.prayer.UserAdjustments
import java.time.LocalDate
import java.time.ZoneId

/** Where the times are calculated for, and how the app knows it. */
data class ResolvedPlace(
    val point: GeoPoint,
    val zone: ZoneId,
    val nameEn: String,
    val nameAr: String?,
    val fromGps: Boolean,
    val countryCode: String?,
    val regionCode: String?,
    val fixedAtEpochMs: Long?,
    val contextEn: String? = null,
    val contextAr: String? = null,
    val precise: Boolean = false,
    /** (0.35) The names in the languages other than English and Arabic ([KnownLocation.names]). */
    val names: Map<String, PlaceName> = emptyMap(),
) {
    /**
     * (0.35) The place's name in [lang]: its own name in that language when there is one, else (Arabic and the nine)
     * the English one. Every screen asks this (until 0.34 each wrote `if (ar) nameAr ?: nameEn else nameEn`, and the
     * nine always showed the English name).
     */
    fun name(lang: com.noor.prayer.text.Lang): String = when (lang) {
        com.noor.prayer.text.Langs.EN -> nameEn
        com.noor.prayer.text.Langs.AR -> nameAr ?: nameEn
        else -> names[lang.tag]?.name ?: nameEn
    }

    /** Where the place is ("Dubai" for Al Barsha), in [lang]; the English context where [lang] has no name of its own. */
    fun context(lang: com.noor.prayer.text.Lang): String? = when (lang) {
        com.noor.prayer.text.Langs.EN -> contextEn
        com.noor.prayer.text.Langs.AR -> if (nameAr != null) contextAr else contextAr ?: contextEn
        else -> names[lang.tag].let { n -> if (n != null) n.context else contextEn }
    }

    /** Every name known, by language tag (English and Arabic included), as the watch receives them. */
    val allNames: Map<String, String> get() = buildMap {
        put("en", nameEn); nameAr?.let { put("ar", it) }
        for ((tag, n) in names) put(tag, n.name)
    }
}

/** One day of times and where they come from. */
data class ResolvedDay(val day: PrayerDay, val official: Boolean)

object PrayerProvider {

    fun place(s: AppSettings): ResolvedPlace? {
        if (s.locationMode == LocationMode.MANUAL) {
            s.manualPlace?.let { m ->
                return ResolvedPlace(m.point, runCatching { ZoneId.of(m.zoneId) }.getOrDefault(ZoneId.systemDefault()),
                    m.placeName ?: "%.3f, %.3f".format(java.util.Locale.ROOT, m.point.latitude, m.point.longitude), m.placeNameAr, false,
                    m.countryCode, m.regionCode, null, m.placeContext, m.placeContextAr, names = m.names)
            }
            val city = s.manualCityId?.let { Places.byId(it) } ?: return null
            return ResolvedPlace(city.point, ZoneId.of(city.zoneId), city.nameEn, city.nameAr, false, city.countryCode, city.region, null)
        }
        val last = s.lastLocation ?: return null
        val near = Places.nearest(last.point)
        val closeToCity = Places.distanceKm(near.point, last.point) < 40
        return ResolvedPlace(
            point = last.point,
            // In automatic mode the phone's own zone is authoritative (it follows the network when travelling).
            zone = ZoneId.systemDefault(),
            nameEn = last.placeName ?: if (closeToCity) near.nameEn else "%.3f, %.3f".format(java.util.Locale.ROOT, last.point.latitude, last.point.longitude),
            // (0.35) The nearby city's Arabic name whenever the place has none of its own (its parent, in the script the
            // user reads). Until 0.34 only when the place had no English name either, so a district named in English
            // only was shown in English on the Arabic home screen.
            nameAr = last.placeNameAr ?: if (closeToCity) near.nameAr else null,
            fromGps = true,
            countryCode = last.countryCode,
            regionCode = last.regionCode,
            fixedAtEpochMs = last.fixedAtEpochMs,
            contextEn = last.placeContext,
            contextAr = last.placeContextAr,
            precise = last.precise,
            names = last.names,
        )
    }

    /** The authority for this place, or the one behind a manually chosen method (null for methods without one). */
    fun authority(s: AppSettings, place: ResolvedPlace): Authority? =
        if (s.profileId != null) Authorities.forProfile(s.profileId) else Authorities.forPlace(place.countryCode ?: Places.nearest(place.point).countryCode, place.regionCode ?: Places.nearest(place.point).region)

    fun profile(s: AppSettings, place: ResolvedPlace): CalculationProfile =
        s.profileId?.let { Profiles.byId(it) } ?: authority(s, place)?.profile ?: Profiles.MWL

    /**
     * The day's times: the authority's own published times when the app has them for that date and the place is in
     * the authority's area; otherwise calculated.
     */
    fun resolve(date: LocalDate, place: ResolvedPlace, profile: CalculationProfile, s: AppSettings, tables: OfficialTimetables?): ResolvedDay {
        val auth = authority(s, place)?.takeIf { it.profile.id == profile.id }
        val inArea = PrayerEngine.referencePointFor(profile, place.point) != null
        val table = auth?.timetableId?.takeIf { inArea }?.let { tables?.get(it) }
        val user = UserAdjustments(s.asrSchool, s.highLatitudeRule, s.offsets)
        table?.day(date, place.zone, profile.id, user)?.let { return ResolvedDay(it, official = true) }
        return ResolvedDay(day(date, place, profile, s), official = false)
    }

    fun day(date: LocalDate, place: ResolvedPlace, profile: CalculationProfile, s: AppSettings): PrayerDay =
        PrayerEngine.compute(
            date, place.point, place.zone, profile,
            UserAdjustments(s.asrSchool, s.highLatitudeRule, s.offsets),
            isRamadan = HijriDate.of(date, s.hijriAdjust).isRamadan,
        )
}
