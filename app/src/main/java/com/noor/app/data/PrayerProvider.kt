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
import com.noor.prayer.geo.KnownZones
import com.noor.prayer.geo.byNewerLaw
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
    /** (26 December 2026) Whose clock the place's is ([byNewerLaw]): what is kept by the place is worked out anew when that changes. */
    val newerLaw: Boolean = zone.byNewerLaw,
) {
    /**
     * (0.35) The place's name in [lang]: its own name in that language when there is one, else (Arabic and the nine)
     * the English one. Every screen asks this (until 0.34 each wrote `if (ar) nameAr ?: nameEn else nameEn`, and the
     * nine always showed the English name).
     */
    fun name(lang: com.noor.prayer.text.Lang): String = label(lang).primary

    /**
     * Where the place is ("Dubai" for Al Barsha), in [lang]. Name and context follow the owner's rule
     * ([com.noor.prayer.geo.PlaceNaming.shown]): the place's own name in [lang] where a source has one, else the
     * English name and context; never two scripts in one line.
     */
    fun context(lang: com.noor.prayer.text.Lang): String? = label(lang).context

    /**
     * (25 December 2026) The place's name for a text that leaves the phone (Send feedback, a shared timetable): null for a
     * place without a name, which the app calls by its coordinates, a home to about a metre.
     */
    fun nameToShare(lang: com.noor.prayer.text.Lang): String? = name(lang).takeIf { com.noor.prayer.geo.Coordinates.parse(it) == null }

    private fun label(lang: com.noor.prayer.text.Lang): com.noor.prayer.geo.PlaceLabel {
        // (Polish hunt) Urdu without a name of its own: the Arabic one, never the English ([PlaceNaming.arabicStandsIn]).
        val ar = lang == com.noor.prayer.text.Langs.AR || (names[lang.tag] == null && com.noor.prayer.geo.PlaceNaming.arabicStandsIn(lang))
        val own = if (ar) nameAr else names[lang.tag]?.name
        val ownContext = if (ar) contextAr else names[lang.tag]?.context
        // (25 December 2026) One spelling on every screen: the English name in plain letters ([PlaceNaming.plain]).
        return com.noor.prayer.geo.PlaceNaming.shown(lang, own, ownContext, com.noor.prayer.geo.PlaceNaming.plain(nameEn, countryCode, lang),
            contextEn?.let { com.noor.prayer.geo.PlaceNaming.plain(it, countryCode, lang) })
    }

    /** Every name known, by language tag (English and Arabic included), as the watch receives them. */
    val allNames: Map<String, String> get() = buildMap {
        put("en", name(com.noor.prayer.text.Langs.EN)); nameAr?.let { put("ar", it) }
        for ((tag, n) in names) put(tag, n.name)
    }
}

/**
 * One day of times and where they come from. [asrCalculated] (0.35): the day is the authority's published one, except
 * its Asr, calculated for the Asr school the user chose (the table follows another): the screens that say the times are
 * published say so of Asr ([com.noor.prayer.authority.Timetable.day]).
 */
data class ResolvedDay(val day: PrayerDay, val official: Boolean, val asrCalculated: Boolean = false)

object PrayerProvider {

    fun place(s: AppSettings): ResolvedPlace? {
        if (s.locationMode == LocationMode.MANUAL) {
            s.manualPlace?.let { m ->
                return ResolvedPlace(m.point, KnownZones.saved(m.zoneId, m.countryCode)?.let { ZoneId.of(it) } ?: ZoneId.systemDefault(),
                    m.placeName ?: "%.3f, %.3f".format(java.util.Locale.ROOT, m.point.latitude, m.point.longitude), m.placeNameAr, false,
                    m.countryCode, m.regionCode, null, m.placeContext, m.placeContextAr,
                    names = Places.namesFor(m.placeName, m.countryCode).mapValues { PlaceName(it.value) } + m.names)
            }
            val city = s.manualCityId?.let { Places.byId(it) } ?: return null
            return ResolvedPlace(city.point, ZoneId.of(city.zoneId), city.nameEn, city.nameAr, false, city.countryCode, city.region, null,
                names = city.names.mapValues { PlaceName(it.value) })
        }
        val last = s.lastLocation ?: return null
        val near = Places.nearest(last.point)
        val closeToCity = Places.distanceKm(near.point, last.point) < 40
        return ResolvedPlace(
            point = last.point,
            // In automatic mode the phone's own zone is authoritative (it follows the network when travelling).
            zone = ZoneId.systemDefault(),
            nameEn = last.placeName ?: if (closeToCity) near.nameEn else "%.3f, %.3f".format(java.util.Locale.ROOT, last.point.latitude, last.point.longitude),
            // The nearby city's Arabic name only where the English name is that city's too (the place has no name of
            // its own). A district with no Arabic name is shown by its English name (the owner, 7 December 2026: never
            // the city in its place).
            nameAr = last.placeNameAr ?: if (last.placeName == null && closeToCity) near.nameAr else null,
            fromGps = true,
            countryCode = last.countryCode,
            regionCode = last.regionCode,
            fixedAtEpochMs = last.fixedAtEpochMs,
            contextEn = last.placeContext,
            contextAr = last.placeContextAr,
            precise = last.precise,
            // (21 December 2026) The bundled city's own names (its Urdu one) where the place is that city: Urdu showed the
            // Arabic «دبي» for Dubai, the geocoder having no Urdu name. The place's own names win ([Places.namesFor]).
            names = (if (last.placeName == null && closeToCity) near.names else Places.namesFor(last.placeName, last.countryCode))
                .mapValues { PlaceName(it.value) } + last.names,
        )
    }

    /** The authority for this place, or the one behind a manually chosen method (null for methods without one). */
    fun authority(s: AppSettings, place: ResolvedPlace): Authority? =
        if (s.profileId != null) Authorities.forProfile(s.profileId) else Authorities.forPlace(place.countryCode ?: Places.nearest(place.point).countryCode, place.regionCode ?: Places.nearest(place.point).region)

    /** [authority] where its own published table is what [place]'s times come from (as [resolve] has it), else null (25 December 2026). */
    fun publishing(s: AppSettings, place: ResolvedPlace): Authority? = profile(s, place).let { profile ->
        authority(s, place)?.takeIf { it.timetableId != null && it.profile.id == profile.id && PrayerEngine.referencePointFor(profile, place.point) != null }
    }

    fun profile(s: AppSettings, place: ResolvedPlace): CalculationProfile =
        s.profileId?.let { Profiles.byId(it) } ?: authority(s, place)?.profile ?: Profiles.MWL

    /**
     * The day's times: the authority's own published times when the app has them for that date and the place is in
     * the authority's area; otherwise calculated. (0.35) With an Asr school chosen other than the table's, that day's Asr
     * is calculated for it, the other times stay published: the watch does the same (WatchConfig).
     */
    fun resolve(date: LocalDate, place: ResolvedPlace, profile: CalculationProfile, s: AppSettings, tables: OfficialTimetables?): ResolvedDay {
        val auth = authority(s, place)?.takeIf { it.profile.id == profile.id }
        val inArea = PrayerEngine.referencePointFor(profile, place.point) != null
        val table = auth?.timetableId?.takeIf { inArea }?.let { tables?.get(it) }
        val user = UserAdjustments(s.asrSchool, s.highLatitudeRule, s.offsets)
        table?.day(date, place.zone, profile, user) { day(date, place, profile, s) }
            ?.let { return ResolvedDay(it, official = true, asrCalculated = com.noor.prayer.authority.Timetable.asrCalculated(profile, user)) }
        return ResolvedDay(day(date, place, profile, s), official = false)
    }

    fun day(date: LocalDate, place: ResolvedPlace, profile: CalculationProfile, s: AppSettings): PrayerDay =
        PrayerEngine.compute(
            date, place.point, place.zone, profile,
            UserAdjustments(s.asrSchool, s.highLatitudeRule, s.offsets),
            isRamadan = HijriDate.of(date, s.hijriAdjust).isRamadan,
        )
}
