package com.noor.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.noor.prayer.AsrSchool
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertSettings
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.retryWhen
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.update

// (0.32 bug hunt) A settings file that cannot be read (damaged on the disk) is replaced; without a handler DataStore's
// CorruptionException escaped the app's scope and Minhad closed at every start until its data was cleared.
// (25 December 2026) By its exact copy ([SettingsCopy]); by an empty one, the settings back to their defaults, only where
// there is none: until 0.37 always, and every alarm went with the place.
private val Context.dataStore: DataStore<Preferences> by com.noor.shared.settingsStore("noor_settings", noBytesIsDamage = true) { SettingsCopy.orEmpty(it) }

/** All user settings, persisted on the device with DataStore. */
class SettingsRepository(
    private val context: Context,
    /** (0.18.2) Where the decoded settings are shared from (the app's own scope; tests may leave the default). */
    scope: kotlinx.coroutines.CoroutineScope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.SupervisorJob() + kotlinx.coroutines.Dispatchers.Default),
) {
    /** 0.18: whether Noor's library has a sound (old recordings were replaced by the owner's five voices and five effects). */
    private val known: (String) -> Boolean = { id -> runCatching { com.noor.alerts.SoundLibrary.get(context).byId(id) != null }.getOrDefault(true) }


    private object K {
        /** Never taken back once true: so settings that have a copy are never empty on purpose ([SettingsCopy]). */
        val onboarding = booleanPreferencesKey("onboarding_done")
        val locationMode = stringPreferencesKey("location_mode")
        val manualCity = stringPreferencesKey("manual_city")
        val manualPlace = stringPreferencesKey("manual_place")
        val lastFull = stringPreferencesKey("last_location_v2")
        val background = booleanPreferencesKey("background_updates")
        val lat = doublePreferencesKey("last_lat")
        val lon = doublePreferencesKey("last_lon")
        val elev = doublePreferencesKey("last_elev")
        val zone = stringPreferencesKey("last_zone")
        val place = stringPreferencesKey("last_place")
        val country = stringPreferencesKey("last_country")
        val region = stringPreferencesKey("last_region")
        val fixedAt = longPreferencesKey("last_fixed_at")
        val profile = stringPreferencesKey("profile_id")
        val asr = stringPreferencesKey("asr_school")
        val highLat = stringPreferencesKey("high_latitude")
        val language = stringPreferencesKey("language")
        val numerals = stringPreferencesKey("numerals")
        val timeFormat = stringPreferencesKey("time_format")
        val theme = stringPreferencesKey("theme")
        val hijri = intPreferencesKey("hijri_adjust")
        val alerts = stringPreferencesKey("alerts_v1")
        val status = booleanPreferencesKey("status_notification")
        val statusChip = booleanPreferencesKey("status_bar_chip")
        val scrubHint = booleanPreferencesKey("hint_scrub_done")
        val newsSeen = androidx.datastore.preferences.core.intPreferencesKey("news_seen")
        val scenery = stringPreferencesKey("scenery")
        val skyGraphics = stringPreferencesKey("sky_graphics")
        /** (0.19) The graphics level (SkyGraphics); "sky_graphics" is only read to carry an older choice over. */
        val skyLevel = stringPreferencesKey("sky_level")
        val seasons = booleanPreferencesKey("scenery_seasons")
        val trueStars = booleanPreferencesKey("scenery_true_stars")
        val realWeather = booleanPreferencesKey("real_weather")
        val fahrenheit = booleanPreferencesKey("fahrenheit")
        /** (0.35) The prayer of Dawud counted from Isha (AppSettings.dawudFromIsha). */
        val dawudFromIsha = booleanPreferencesKey("dawud_from_isha")
        /** (0.27) The Sun's path drawn on the home screen (a key of its own: earlier versions never read it). */
        val sunPathShown = booleanPreferencesKey("sun_path_shown")
        val vibration = booleanPreferencesKey("vibration")
        fun offset(p: Prayer) = intPreferencesKey("offset_${p.name.lowercase()}")
    }

    companion object {
        /** How far a prayer's time can be moved by hand, in minutes, and the Hijri date, in days. */
        val OFFSET_RANGE = -15..15
        val HIJRI_RANGE = -2..2

        /** A stepper's step from the value stored, kept within [range] (a stored value out of it is brought back in). */
        fun stepped(stored: Int, delta: Int, range: IntRange): Int = (stored + delta).coerceIn(range)

        /** The clock a user who has not chosen sees (0.34): the language's own ([Lang.default24h]; English and Arabic 12-hour, as 0.33). */
        fun defaultClock(language: Language, device: java.util.Locale): TimeFormat =
            if (com.noor.prayer.text.Langs.of(language.tag, device).default24h) TimeFormat.H24 else TimeFormat.H12
    }

    private inline fun <reified T : Enum<T>> Preferences.enum(key: Preferences.Key<String>, default: T): T =
        this[key]?.let { v -> enumValues<T>().firstOrNull { it.name == v } } ?: default

    /**
     * (0.35 bug hunt) The phone's language, for the clock of someone who has not chosen one ([defaultClock]): it can
     * change while Minhad runs (Android's settings), and the clock followed it only at the next change of a setting.
     */
    private val deviceLocale = kotlinx.coroutines.flow.MutableStateFlow(java.util.Locale.getDefault())
    /** The phone's configuration changed (NoorApplication): its language is read again. */
    fun deviceLocaleChanged() { deviceLocale.value = java.util.Locale.getDefault() }

    private val decoded: Flow<AppSettings> = kotlinx.coroutines.flow.combine(context.dataStore.data, deviceLocale) { p, device ->
        val last = p[K.lastFull]?.let(KnownLocation::decode) ?: if (p[K.lat] != null && p[K.lon] != null) KnownLocation(
            point = GeoPoint(p[K.lat]!!, p[K.lon]!!, p[K.elev] ?: 0.0),
            zoneId = p[K.zone] ?: java.time.ZoneId.systemDefault().id,
            placeName = p[K.place], countryCode = p[K.country], regionCode = p[K.region],
            fixedAtEpochMs = p[K.fixedAt] ?: 0L,
        ) else null
        AppSettings(
            onboardingDone = p[K.onboarding] ?: false,
            locationMode = p.enum(K.locationMode, LocationMode.AUTO),
            manualCityId = p[K.manualCity],
            manualPlace = p[K.manualPlace]?.let(KnownLocation::decode),
            backgroundUpdates = p[K.background] ?: false,
            lastLocation = last,
            profileId = p[K.profile],
            asrSchool = p[K.asr]?.let { v -> AsrSchool.entries.firstOrNull { it.name == v } },
            highLatitudeRule = p.enum(K.highLat, HighLatitudeRule.ANGLE_BASED),
            offsets = Prayer.entries.associateWith { p[K.offset(it)] ?: 0 }.filterValues { it != 0 },
            language = p.enum(K.language, Language.SYSTEM),
            numerals = p.enum(K.numerals, Numerals.WESTERN),
            // (0.34) Until the user chooses, the clock of the language in effect: the 24-hour clock where it is the
            // norm (German, French, Spanish, Russian, Turkish, Indonesian), the 12-hour clock otherwise, as before.
            timeFormat = p.enum(K.timeFormat, defaultClock(p.enum(K.language, Language.SYSTEM), device)),
            // (0.27: "SUN", Follow the sun, is gone: as an unknown name it reads as the default, the phone's own.)
            theme = p.enum(K.theme, ThemeMode.SYSTEM),
            hijriAdjust = p[K.hijri] ?: 0,
            alerts = phoneAlerts(AlertSettings.decode(p[K.alerts]), known),
            statusNotification = p[K.status] ?: true,
            statusBarChip = p[K.statusChip] ?: true,
            scrubHintDone = p[K.scrubHint] ?: false,
            newsSeen = p[K.newsSeen] ?: 0,
            // (0.30) "AUTO" (Automatic, until 0.29) is not a name any more: it reads as the dunes, the new default.
            scenery = Scenery.fromStored(p[K.scenery]),
            skyGraphics = p[K.skyLevel]?.let { v -> SkyGraphics.entries.firstOrNull { it.name == v } } ?: SkyGraphics.fromOld(p[K.skyGraphics]),
            seasons = p[K.seasons] ?: false,
            trueStars = p[K.trueStars] ?: false,
            realWeather = p[K.realWeather] ?: false,
            fahrenheit = p[K.fahrenheit] ?: false,
            dawudFromIsha = p[K.dawudFromIsha] ?: false,
            sunPathShown = p[K.sunPathShown] ?: true,
            vibration = p[K.vibration] ?: true,
        )
    }

    /**
     * (0.18.2) The settings as they change, decoded once, off the main thread, and shared by everyone who watches them.
     * Until 0.18.1 each watcher (the whole app's screen, every page's view model) decoded every change itself, on the
     * main thread, the alerts and the sound library's list among it.
     */
    val settings: Flow<AppSettings> = decoded.distinctUntilChanged().flowOn(kotlinx.coroutines.Dispatchers.Default)
        .shareIn(scope, kotlinx.coroutines.flow.SharingStarted.WhileSubscribed(5_000, replayExpirationMillis = 0), replay = 1)

    /** The settings now, read from the store itself (so a change just written is always seen). */
    suspend fun current(): AppSettings = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.Default) { decoded.first() }

    /**
     * (25 December 2026) Follows the settings and keeps their copy ([SettingsCopy]) as they are, [settleMs] after the last
     * change; for as long as the app runs. A copy that cannot be written now is written at the next change or start.
     */
    @OptIn(kotlinx.coroutines.FlowPreview::class)
    suspend fun keepCopy(settleMs: Long = SettingsCopy.SETTLE_MS) {
        val store = context.dataStore
        store.data.debounce(settleMs)
            .retryWhen { e, _ -> (e is java.io.IOException).also { if (it) kotlinx.coroutines.delay(60_000L) } }
            .collect { copyNow(store) }
    }

    /** (Within the store's own write, which changes nothing: read from the file itself, and no change is written meanwhile.) */
    internal suspend fun copyNow(store: DataStore<Preferences> = context.dataStore) = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        try { store.updateData { now -> SettingsCopy.keep(context, now); now } } catch (e: java.io.IOException) {
            android.util.Log.w("NoorSettings", "the settings' copy could not be written", e)
        }
        Unit
    }

    /**
     * (25 December 2026) Every write of a choice goes through here ([choose]), and those of other files too. Storage that
     * does not take it (full): until 0.37 the exception ended the app, and an Adhan sounding in it, or was only logged. Now
     * one line says so (not with [tell] false: what the app writes by itself) and the writer ends there ([NotSaved]).
     */
    suspend fun <T> saving(tell: Boolean = true, write: suspend () -> T): T {
        // (The control that was touched shows the choice already, and waits here for what became of it.)
        val writing = Writing.begin()
        return try { write().also { writing.end(true) } } catch (e: java.io.IOException) {
            writing.end(false)
            android.util.Log.w("NoorSettings", "not saved", e)
            if (tell) sayNotSaved()
            throw NotSaved(e)
        } finally { writing.end(false) }
    }
    /** A choice of the person's. */
    private suspend fun choose(change: suspend (MutablePreferences) -> Unit) = saving { context.dataStore.edit(change) }
    /** Written by the app itself. */
    private suspend fun keep(change: suspend (MutablePreferences) -> Unit) = saving(tell = false) { context.dataStore.edit(change) }

    /** "This could not be saved.", in Minhad's language: one line, the newest in the place of the one before. */
    suspend fun sayNotSaved() {
        NotSaved.said.update { it + 1 }
        val tag = runCatching { current().language.tag }.getOrDefault("")
        val words = if (tag.isEmpty()) context else context.createConfigurationContext(
            android.content.res.Configuration(context.resources.configuration).also { it.setLocale(java.util.Locale.forLanguageTag(tag)) })
        android.os.Handler(android.os.Looper.getMainLooper()).post {
            line?.cancel()
            line = android.widget.Toast.makeText(context, words.getString(com.noor.app.R.string.not_saved), android.widget.Toast.LENGTH_LONG).also { it.show() }
        }
    }
    /** (The main thread's alone.) */
    private var line: android.widget.Toast? = null

    // (0.25: someone who has just been welcomed is not then told what is new.)
    suspend fun setOnboardingDone() = choose { it[K.onboarding] = true; it[K.newsSeen] = com.noor.app.ui.components.WhatsNew.EDITION }
    suspend fun setNewsSeen(edition: Int) = keep { it[K.newsSeen] = edition }
    suspend fun setLocationMode(mode: LocationMode) = choose { it[K.locationMode] = mode.name }
    suspend fun setManualCity(id: String) = choose {
        it[K.manualCity] = id; it.remove(K.manualPlace); it[K.locationMode] = LocationMode.MANUAL.name
    }
    suspend fun setManualPlace(place: KnownLocation) = choose {
        it[K.manualPlace] = place.encode(); it[K.locationMode] = LocationMode.MANUAL.name
    }
    /**
     * (0.35) The place chosen by hand, named again (its name in another language added): written only if it is still the
     * place chosen, and the mode is left as it is. (25 December 2026: compared as it reads, not as it is written. A place
     * saved by 0.34 or before has a field fewer, never equalled its own new encoding, and kept its English name.)
     */
    suspend fun renameManualPlace(old: KnownLocation, new: KnownLocation) = keep {
        if (it[K.manualPlace]?.let(KnownLocation::decode) == old) it[K.manualPlace] = new.encode()
    }
    /** (0.35) The last position, named again: written only if no other position was saved meanwhile. */
    suspend fun renameLocation(old: KnownLocation, new: KnownLocation) = keep {
        if (it[K.lastFull]?.let(KnownLocation::decode) == old) {
            if (new.placeName != null) it[K.place] = new.placeName
            it[K.lastFull] = new.encode()
        }
    }
    suspend fun setBackgroundUpdates(on: Boolean) = choose { it[K.background] = on }
    suspend fun setProfile(id: String?) = choose { if (id == null) it.remove(K.profile) else it[K.profile] = id }
    suspend fun setAsrSchool(s: AsrSchool?) = choose { if (s == null) it.remove(K.asr) else it[K.asr] = s.name }
    suspend fun setHighLatitudeRule(r: HighLatitudeRule) = choose { it[K.highLat] = r.name }
    suspend fun setOffset(p: Prayer, minutes: Int) = choose { it[K.offset(p)] = minutes.coerceIn(-15, 15) }
    /**
     * (0.35 bug hunt) One step of a stepper, worked out from the value stored, in the same write: the screen's copy of
     * the settings lags a moment behind, and two quick taps both wrote "shown + 1" (one step lost).
     */
    suspend fun stepOffset(p: Prayer, delta: Int) = choose { it[K.offset(p)] = stepped(it[K.offset(p)] ?: 0, delta, OFFSET_RANGE) }
    suspend fun resetOffsets() = choose { e -> Prayer.entries.forEach { e.remove(K.offset(it)) } }
    /** [chosen]: by the person, here (false: followed from Android's own page, by itself). */
    suspend fun setLanguage(l: Language, chosen: Boolean = true) = saving(tell = chosen) { context.dataStore.edit { it[K.language] = l.name } }
    suspend fun setNumerals(n: Numerals) = choose { it[K.numerals] = n.name }
    suspend fun setTimeFormat(f: TimeFormat) = choose { it[K.timeFormat] = f.name }
    suspend fun setTheme(t: ThemeMode) = choose { it[K.theme] = t.name }
    suspend fun setStatusNotification(on: Boolean) = choose { it[K.status] = on }
    suspend fun setStatusBarChip(on: Boolean) = choose { it[K.statusChip] = on }
    /** [done] false only from the device-test hook, to show the hint again. */
    suspend fun setScrubHintDone(done: Boolean = true) = keep { it[K.scrubHint] = done }
    suspend fun setScenery(v: Scenery) = choose { it[K.scenery] = v.name }
    suspend fun setSkyGraphics(v: SkyGraphics) = choose { it[K.skyLevel] = v.name }
    suspend fun setSeasons(on: Boolean) = choose { it[K.seasons] = on }
    suspend fun setTrueStars(on: Boolean) = choose { it[K.trueStars] = on }
    suspend fun setRealWeather(on: Boolean) = choose { it[K.realWeather] = on }
    suspend fun setFahrenheit(on: Boolean) = choose { it[K.fahrenheit] = on }
    suspend fun setDawudFromIsha(on: Boolean) = choose { it[K.dawudFromIsha] = on }
    suspend fun setSunPathShown(on: Boolean) = choose { it[K.sunPathShown] = on }
    suspend fun setVibration(on: Boolean) = choose { it[K.vibration] = on }
    suspend fun setHijriAdjust(d: Int) = choose { it[K.hijri] = d.coerceIn(-2, 2) }
    /** (0.35 bug hunt) As [stepOffset], for the Hijri date's adjustment. */
    suspend fun stepHijriAdjust(delta: Int) = choose { it[K.hijri] = stepped(it[K.hijri] ?: 0, delta, HIJRI_RANGE) }

    /** Read-modify-write in one transaction, so quick successive changes never overwrite each other. */
    suspend fun updateAlerts(change: (AlertSettings) -> AlertSettings) = updateAlerts(tell = true, change)

    /** [tell] false: a change the app makes by itself, or one whose asker says itself that it was not saved (an alarm's notice). */
    suspend fun updateAlerts(tell: Boolean, change: (AlertSettings) -> AlertSettings) = saving(tell) {
        context.dataStore.edit { it[K.alerts] = change(phoneAlerts(AlertSettings.decode(it[K.alerts]), known)).encode() }
    }

    /**
     * [automatic] (0.34, the home screen's locate button): the location made automatic in the same write, so that nothing
     * following the settings ever sees the automatic mode with the position from before.
     */
    suspend fun saveLocation(l: KnownLocation, automatic: Boolean = false) = saving(tell = automatic) { context.dataStore.edit {
        if (automatic) it[K.locationMode] = LocationMode.AUTO.name
        it[K.lat] = l.point.latitude
        it[K.lon] = l.point.longitude
        it[K.elev] = l.point.elevationM
        it[K.zone] = l.zoneId
        it[K.fixedAt] = l.fixedAtEpochMs
        if (l.placeName != null) it[K.place] = l.placeName else it.remove(K.place)
        if (l.countryCode != null) it[K.country] = l.countryCode else it.remove(K.country)
        if (l.regionCode != null) it[K.region] = l.regionCode else it.remove(K.region)
        it[K.lastFull] = l.encode()
    } }
}

/**
 * (25 December 2026) What was to be written is not (the phone's storage is full); what was there before stands. As a
 * cancellation it ends the coroutine that wrote, and nothing else: what follows a choice is not done as if it held, and the
 * app goes on, whatever scope it was written in, with the Adhan that may be sounding in it.
 */
class NotSaved(cause: java.io.IOException) : kotlinx.coroutines.CancellationException("not saved: ${cause.message}") {
    init { initCause(cause) }

    companion object {
        internal val said = kotlinx.coroutines.flow.MutableStateFlow(0)
        /** Counts the choices not saved: a control that shows its own value while it is moved goes back to the one that stands. */
        val times: kotlinx.coroutines.flow.StateFlow<Int> = said
    }
}

/**
 * (26 December 2026) A choice on its way to the phone's storage, for the control that was touched
 * ([com.noor.app.ui.components.Choice]): it shows what the finger chose at once, and learns here whether that was [kept].
 */
internal class Writing {
    private val done = kotlinx.coroutines.CompletableDeferred<Boolean>()

    /** Waits until it is written (true), or could not be, or was given up (false). */
    suspend fun kept(): Boolean = done.await()
    /** The first word counts. */
    fun end(kept: Boolean) { done.complete(kept) }

    companion object {
        private val asked = ThreadLocal<MutableList<Writing>>()

        /** What [act] has begun to write when it returns. (A page's view model begins in place: its scope is the main thread's own.) */
        fun begunBy(act: () -> Unit): List<Writing> {
            val before = asked.get(); val mine = ArrayList<Writing>(1)
            asked.set(mine)
            try { act() } finally { if (before == null) asked.remove() else asked.set(before) }
            return mine
        }

        fun begin(): Writing = Writing().also { asked.get()?.add(it) }
    }
}

/**
 * The phone's alert settings as read: 0.17, reminders before and after a prayer are alarms now
 * ([AlertSettings.remindersAsAlarms]); 0.18, sounds no longer in the library become their kind's default (a prayer set
 * to a sound, which 0.16 turned into a notification, plays the sound effects again).
 */
internal fun phoneAlerts(a: AlertSettings, known: (String) -> Boolean = { true }): AlertSettings {
    val ids = com.noor.prayer.alerts.SoundIds
    // 0.18: a sound no longer in the library (the recordings before 0.18, the tones before 0.16) becomes the default
    // of its kind: the Adhan's default voice, Fajr's own when there is one, the birds for a sound.
    // (0.27: either Random, the voices' or the alert sounds', is kept: it names no recording.)
    fun keep(id: String?) = id == null || ids.isCustom(id) || ids.isRandom(id) || known(id)
    val adhan = ids.DEFAULT_ADHAN
    val fajr = ids.DEFAULT_FAJR_ADHAN.takeIf(known) ?: adhan
    var s = com.noor.prayer.Prayer.entries.fold(a.remindersAsAlarms()) { acc, p ->
        val x = acc.alert(p)
        if (keep(x.soundId)) acc else acc.with(p, x.copy(soundId = when {
            x.mode == com.noor.prayer.alerts.AlertMode.SOUND || p == com.noor.prayer.Prayer.SHURUQ -> ids.DEFAULT_SOUND
            p == com.noor.prayer.Prayer.FAJR -> fajr
            else -> adhan
        }))
    }
    if (s.favourites.any { !known(it) }) s = s.copy(favourites = s.favourites.filter(known))
    s.alarms.filter { it.sound == com.noor.prayer.alerts.AlarmSound.LIBRARY && !keep(it.customId) }.forEach { al ->
        s = s.withAlarm(al.copy(sound = com.noor.prayer.alerts.AlarmSound.PHONE_ALARM, customId = null))
    }
    return s
}
