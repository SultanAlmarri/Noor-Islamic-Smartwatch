package com.noor.app.data

import com.noor.prayer.AsrSchool
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertSettings

enum class LocationMode { AUTO, MANUAL }
/**
 * The app's language, stored by name (0.33's SYSTEM, ENGLISH, ARABIC keep their meaning). 0.34: the nine of the first
 * wave (docs/LANGUAGES_PLAN.md), each by the tag of its resource folder (Indonesian "in": `values-in`).
 */
enum class Language(val tag: String) {
    SYSTEM(""), ENGLISH("en"), ARABIC("ar"),
    INDONESIAN("in"), MALAY("ms"), TURKISH("tr"), FRENCH("fr"), GERMAN("de"), SPANISH("es"), RUSSIAN("ru"), URDU("ur"), BENGALI("bn");

    /** The language this choice names (null: the phone's own). */
    val lang: com.noor.prayer.text.Lang? get() = com.noor.prayer.text.Langs.byTag(tag)
}
enum class Numerals { WESTERN, ARABIC_INDIC }
enum class TimeFormat { H12, H24 }
/**
 * The pages' theme: as the phone's (default), the day's light one, or the night's dark one. (0.27, the owner: three, on
 * the Theme row itself. 0.14-0.26 had a fourth and default, "Follow the sun", light from sunrise until Maghrib: a stored
 * "SUN" now reads as [SYSTEM]. The pages' sky follows the live Sun whichever is chosen: Backdrop.)
 */
enum class ThemeMode { SYSTEM, LIGHT, DARK }
/**
 * The home screen's scenery, the one the user chose; the sand dunes by default. There are six: [DUNES], [RAINFOREST]
 * (the Pacific Northwest), [ARCTIC], [SEA] (the open ocean), [SAVANNA] (since 0.11 the green hills and oaks that took
 * the savanna's place: the name is what earlier versions stored) and [CANYON]. [HILLS] and [MOUNTAINS] are the 0.9 names, kept so an earlier choice still means
 * something (hills show the Pacific Northwest, mountains the red rock); the 0.9 sky, where it is still used, draws
 * the nearest of its own four. (0.30, the owner, 29 November 2026: "the automatic option, I want you to remove it. The
 * default scenery should be the sand dunes." Until 0.29 AUTO, the default, chose one for the place: a stored "AUTO" is
 * no longer a name here, so it reads as the default, the dunes.)
 */
enum class Scenery {
    DUNES, HILLS, MOUNTAINS, SEA, RAINFOREST, ARCTIC, SAVANNA, CANYON;

    companion object {
        /** The default, and what nothing stored, "AUTO" (0.9.8-0.29's Automatic) or a damaged value reads as. */
        val DEFAULT = DUNES

        /** A stored choice: its own name, or [DEFAULT]. */
        fun fromStored(name: String?): Scenery = entries.firstOrNull { it.name == name } ?: DEFAULT
    }
}

/**
 * How the home sky is drawn (0.19, the owner's three levels): HIGH the real sky (rendered sceneries; its own quality
 * steps are chosen by itself), MEDIUM the 0.9 sky (the layered sky drawn on the phone), LOW the simplest sky
 * ([com.noor.app.ui.today.SimpleSkyLayer]); AUTO chooses one for the phone ([com.noor.app.sky.SkyLevels]).
 * Stored under a new key ("sky_level"): 0.10-0.18's "sky_graphics" (Ultra, High, Medium, Low were steps of the real sky,
 * Classic the 0.9 sky) is read once to carry the choice over.
 */
enum class SkyGraphics {
    AUTO, HIGH, MEDIUM, LOW;

    companion object {
        /** A choice stored by 0.10-0.18 under "sky_graphics". */
        fun fromOld(name: String?): SkyGraphics = when (name) {
            null, "AUTO" -> AUTO
            "CLASSIC" -> MEDIUM
            else -> HIGH   // Ultra, High, Medium and Low were all the real sky
        }
    }
}

// (0.23) SunPathMode (Simple / Real sky) was here; 0.27 removed the choice and the real path (the owner, 28 November 2026:
// "the sun path real sky option, it just should be removed"). Its stored key, sun_path, is no longer read.

/** The last position the app knows about (or the city chosen by hand). Kept so the app works offline and after restarts. */
data class KnownLocation(
    val point: GeoPoint,
    val zoneId: String,
    /** Most specific reliable name: neighbourhood/district with precise location, town/city with approximate. */
    val placeName: String?,
    val countryCode: String?,
    val regionCode: String?,
    val fixedAtEpochMs: Long,
    val placeNameAr: String? = null,
    /** Where the place is: city or province ("Dubai" for Za'abeel). */
    val placeContext: String? = null,
    val placeContextAr: String? = null,
    /** True when the fix came from precise (fine) location. */
    val precise: Boolean = false,
    /**
     * (0.35) The place's name in the languages other than English and Arabic (keyed by [com.noor.prayer.text.Lang.tag]):
     * the geocoder's answer in the language, or the offline list's name; only names in the language's own script.
     */
    val names: Map<String, PlaceName> = emptyMap(),
) {
    /** Compact one-line encoding for storage (tab-separated; tabs never occur in place names from our sources). */
    fun encode(): String = listOf(point.latitude, point.longitude, point.elevationM, zoneId, placeName ?: "", countryCode ?: "",
        regionCode ?: "", fixedAtEpochMs, placeNameAr ?: "", placeContext ?: "", placeContextAr ?: "", precise,
        PlaceName.encode(names)).joinToString("\t")

    /** The name stored for [lang] (English, Arabic or one of the nine), or null when there is none in its script. */
    fun nameIn(lang: com.noor.prayer.text.Lang): String? = when (lang) {
        com.noor.prayer.text.Langs.EN -> placeName
        com.noor.prayer.text.Langs.AR -> placeNameAr
        else -> names[lang.tag]?.name
    }?.takeIf { com.noor.prayer.geo.PlaceScript.fits(it, lang) }

    companion object {
        // (0.35) A 13th field, the names in the nine; a record written by 0.34 (12 fields) reads with none, and 0.34
        // reads a 0.35 record (it reads the first 12 fields only).
        fun decode(s: String): KnownLocation? = runCatching {
            val f = s.split('\t')
            KnownLocation(GeoPoint(f[0].toDouble(), f[1].toDouble(), f[2].toDouble()), f[3], f[4].ifEmpty { null }, f[5].ifEmpty { null },
                f[6].ifEmpty { null }, f[7].toLong(), f[8].ifEmpty { null }, f[9].ifEmpty { null }, f[10].ifEmpty { null }, f[11] == "true",
                PlaceName.decode(f.getOrNull(12)))
        }.getOrNull()
    }
}

/** (0.35) A place's name and where it is ("Al Barsha", "Dubai"), in one language. */
data class PlaceName(val name: String, val context: String? = null) {
    companion object {
        private const val ENTRY = '\u001E'
        private const val PART = '\u001F'

        fun encode(m: Map<String, PlaceName>): String = m.entries.joinToString(ENTRY.toString()) { (tag, n) ->
            listOf(tag, n.name, n.context ?: "").joinToString(PART.toString()) { it.replace('\t', ' ').replace(ENTRY, ' ').replace(PART, ' ') }
        }

        fun decode(s: String?): Map<String, PlaceName> = s?.takeIf { it.isNotEmpty() }?.split(ENTRY)?.mapNotNull { e ->
            val p = e.split(PART)
            if (p.size < 2 || p[0].isEmpty() || p[1].isEmpty()) null else p[0] to PlaceName(p[1], p.getOrNull(2)?.ifEmpty { null })
        }?.toMap().orEmpty()
    }
}

data class AppSettings(
    val onboardingDone: Boolean = false,
    val locationMode: LocationMode = LocationMode.AUTO,
    val manualCityId: String? = null,
    /** City chosen by hand from the worldwide list (supersedes [manualCityId]). */
    val manualPlace: KnownLocation? = null,
    val backgroundUpdates: Boolean = false,
    val lastLocation: KnownLocation? = null,
    /** null = choose the authority automatically from the location. */
    val profileId: String? = null,
    val asrSchool: AsrSchool? = null,
    val highLatitudeRule: HighLatitudeRule = HighLatitudeRule.ANGLE_BASED,
    val offsets: Map<Prayer, Int> = emptyMap(),
    val language: Language = Language.SYSTEM,
    val numerals: Numerals = Numerals.WESTERN,
    val timeFormat: TimeFormat = TimeFormat.H12,
    val theme: ThemeMode = ThemeMode.SYSTEM,
    val hijriAdjust: Int = 0,
    /** Adhan and prayer notifications (shared with the watch through the watch config). */
    val alerts: AlertSettings = AlertSettings(),
    /** The persistent notification with the next prayer and a live countdown (phone only). */
    /** (0.22: on unless turned off, the owner's word) The ongoing notification counting to the next prayer. */
    val statusNotification: Boolean = true,
    /**
     * (0.22) That countdown also as a chip in the status bar, as Samsung's Clock shows its timer (Android 16's Live
     * Updates: a promoted ongoing notification; Android's own look, not Minhad's custom one, which Android does not promote).
     */
    val statusBarChip: Boolean = true,
    // (0.27) 0.24's "Minhad's icon beside the timer" and 0.23.2's "Timer counted by the phone itself" were taken out at the
    // owner's word: the timer always has Minhad's icon and Minhad's countdown (what was stored for them is not read).
    /**
     * After a prayer's time: "+" time since it for a while, or straight to the next prayer's "−" (0.9.8). (0.27) No longer
     * a choice (the owner, 28 November 2026, of the "Countdown" option on the Home screen page: "Remove this option ... It
     * shouldn't be there"): always the default, true; a stored false is not read. (Each widget keeps its own choice.)
     */
    val elapsedAfterPrayer: Boolean = true,
    /** The home screen's sky has been drawn along once: its hint ("Drag the sky...") is not shown again (0.15). */
    val scrubHintDone: Boolean = false,
    /** (0.25) The newest "What's new" page this phone has shown (its number, [com.noor.app.ui.components.WhatsNew.EDITION]); 0: none yet. */
    val newsSeen: Int = 0,
    val scenery: Scenery = Scenery.DEFAULT,
    val skyGraphics: SkyGraphics = SkyGraphics.AUTO,
    /**
     * (0.27) The Sun's path on the home screen is drawn (default), or not: no arc, no prayer marks on it, no ring for a
     * hidden Sun; the Sun, the scenery and dragging the sky stay (the owner, 28 November 2026: "add an option to turn off
     * the sun path ... just remove the sun path from the home screen. But the sun path should be on by default").
     */
    val sunPathShown: Boolean = true,
    /** The scenery follows the real season of the place (snow in winter...). Off: its best look all year (0.11). */
    val seasons: Boolean = false,
    /** The stars and the Milky Way stand where they truly are for the place and time. Off: the finest night sky (0.11). */
    val trueStars: Boolean = false,
    /**
     * (0.36) Real weather: the phone fetches the weather where the prayer times are for (Open-Meteo), the home screen
     * shows the degrees, and tapping them opens Minhad's weather page. Off (default): nothing is fetched or shown.
     */
    val realWeather: Boolean = false,
    /** (0.36) Temperatures in °F instead of °C. */
    val fahrenheit: Boolean = false,
    /**
     * (0.35) The prayer of Dawud counted on the night from Isha to Fajr (another recognised view, al-'Abbad), instead of
     * the default: the night's half and sixths from Maghrib, as Ibn Baz and Ibn 'Uthaymin count them (docs/DUA_TIMES.md 3.4).
     */
    val dawudFromIsha: Boolean = false,
    /**
     * (0.35) Felt touches at the moments that matter (docs/HAPTICS.md; the owner: "professional apps ... have vibrations
     * ... but don't make it so much that it becomes really annoying"). On by default; the phone's own touch-feedback
     * setting is respected as well.
     */
    val vibration: Boolean = true,
)
