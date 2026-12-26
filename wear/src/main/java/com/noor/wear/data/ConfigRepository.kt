package com.noor.wear.data

import android.content.ComponentName
import android.content.Context
import android.text.format.DateFormat
import android.util.Log
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.preferencesOf
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.noor.alerts.AlertScheduler
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.prayer.geo.KnownZones
import com.noor.prayer.geo.todayIn
import com.noor.shared.geo.OfficialTimetables
import com.noor.shared.settingsStore
import com.noor.wear.NoorWearApp
import com.noor.wear.complication.HijriComplicationService
import com.noor.wear.complication.NextPrayerComplicationService
import com.noor.wear.complication.QiblaComplicationService
import com.noor.wear.complication.TasbihComplicationService
import com.noor.wear.tile.PrayerTileService
import com.noor.wear.tile.ToolsTileService
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await
import java.io.IOException
import java.time.ZoneId

/**
 * (25 December 2026) Damaged, it is replaced by the copy of the times and choices kept with the Adhan's alarms (none: the
 * watch is as new), and the phone's settings are looked for again, as after a first install. An empty file alone would have
 * taken the alarms away. A file of no bytes is damaged too: before the watch is set up there is none, and once it is, every
 * writing leaves something in it. (Only a damaged file with no copy to take from is written empty; found so, it is as new again.)
 */
private val Context.store by settingsStore("noor_watch", noBytesIsDamage = true) { app ->
    Log.w("NoorConfig", "the settings' file was damaged; taken from the alarms' copy")
    (app as? NoorWearApp)?.let { CoroutineScope(Dispatchers.Default).launch { it.config.pullFromDataLayer() } }
    alarmsCopy(app)
}
private val storedConfig = stringPreferencesKey("config")

/** The settings as the alarms' copy has them (none: as on the first day). */
private fun alarmsCopy(context: Context): Preferences =
    AlertScheduler.lockedConfig(context)?.let { preferencesOf(storedConfig to it.encode()) } ?: emptyPreferences()

/** Where the times on the watch come from. */
enum class ConfigSource {
    /** The Noor phone app's settings (the default whenever the phone has sent them). */
    PHONE,
    /** Set up on the watch itself: its own location or a city, chosen on the wrist. */
    WATCH,
    /** Nothing yet. */
    NONE,
}

/** What the watch shows, and where it came from. */
data class WatchState(
    val config: WatchConfig?,
    val source: ConfigSource,
    val setup: LocalSetup?,
    val hasPhoneConfig: Boolean,
    val phoneReceivedAt: Long?,
) {
    /**
     * (25 December 2026) The watch calculates for a place it found itself, and its clock is in another zone since: it has
     * travelled, and the place is the one left behind until it is looked for again ([ConfigRepository.placeDue]).
     */
    val placeLeft: Boolean get() = source == ConfigSource.WATCH && config != null && setup?.place?.let { it.fromGps && !KnownZones.same(it.zoneId, config.zoneId) } == true
}

/**
 * The watch keeps the last configuration it received from the phone, so it keeps working with the phone switched
 * off, out of range or uninstalled. It can also be set up on its own ([LocalSetup]); then it calculates exactly as the
 * phone would for that place. The phone's settings are used whenever it has sent some, unless the user chose the
 * watch's own settings on the watch.
 */
class ConfigRepository(private val context: Context, private val timetables: OfficialTimetables = OfficialTimetables(context)) {
    private val keyConfig = storedConfig
    private val keyReceived = longPreferencesKey("received_at")
    private val keySetup = stringPreferencesKey("setup")
    private val keyLocal = stringPreferencesKey("local_config")
    private val keyPreferWatch = booleanPreferencesKey("prefer_watch")

    /** What is stored. A reading that fails says so (an IOException): for whoever writes after it, or tells the phone. */
    private val stored: Flow<Preferences> = flow { emitAll(context.store.data) }

    /**
     * For whoever shows it. (25 December 2026) When it cannot be read, the alarms' copy stands in and it is asked for again
     * ([readAgain]): until 0.37 the exception ended the app wherever it was not caught, under the Adhan's screen the Adhan
     * with it.
     */
    val state: Flow<WatchState> = stored.readAgain { emit(alarmsCopy(context)) }.map(::toState)

    private fun toState(p: Preferences): WatchState {
        val phone = p[keyConfig]?.let(WatchConfig::decode)
        val local = p[keyLocal]?.let(WatchConfig::decode)
        val preferWatch = p[keyPreferWatch] == true
        val (config, source) = when {
            phone != null && (!preferWatch || local == null) -> phone to ConfigSource.PHONE
            local != null -> local to ConfigSource.WATCH
            else -> null to ConfigSource.NONE
        }
        return WatchState(config, source, LocalSetup.decode(p[keySetup]), phone != null, p[keyReceived])
    }

    /** (0.33: only when it changed: a write of anything else in the store (the time of a sync, the watch's own setup
     *  while the phone's settings are used) no longer redraws the face and the screens with the same configuration.) */
    val config: Flow<WatchConfig?> = state.map { it.config }.distinctUntilChanged()
    /** (Throws when it cannot be read: "never" would be another answer.) */
    val receivedAt: Flow<Long?> = stored.map { it[keyReceived] }

    suspend fun current(): WatchConfig? = config.first()

    /** The stored configuration, or the one waiting in the Data Layer if the watch app was installed after the phone published it. */
    suspend fun currentOrPull(): WatchConfig? = current() ?: run { pullFromDataLayer(); current() }

    /** Stores a configuration from the phone. Returns true when it changed anything the watch shows. */
    suspend fun save(encoded: String): Boolean = try { store(encoded) { true } } catch (e: IOException) {
        // (Not stored; the phone's item stays in the Data Layer, and [pullFromDataLayer] takes it when the app next opens.)
        Log.w(TAG, "the phone's settings could not be stored", e); false
    }

    /** Stores [encoded] if [still] holds of what is stored at the moment of writing. */
    private suspend fun store(encoded: String, still: (stored: String?) -> Boolean): Boolean = seenThrough { storeNow(encoded, still) }

    private suspend fun storeNow(encoded: String, still: (stored: String?) -> Boolean): Boolean {
        val incoming = WatchConfig.decode(encoded) ?: return false
        // 0.22: the item already stored, read again from the Data Layer (each time the app opens, and while "Sync now"
        // waits), is not a new arrival. Until then it stamped "received" with the time of reading: Settings said
        // "Updated just now" and the phone's Watch page "received just now" though the phone had sent nothing for days,
        // and "Sync now" stopped waiting for the phone's answer at its first look.
        // (Both read what is stored, never what stands in for it: nothing is written after a reading that failed.)
        val old = stored.first()
        if (old[keyConfig] == encoded) return false
        val before = toState(old).config
        var written = false
        context.store.edit { p ->
            written = still(p[keyConfig])
            if (written) { p[keyConfig] = encoded; p[keyReceived] = System.currentTimeMillis() }
        }
        if (!written) return false
        val after = current()
        val changed = before?.copy(updatedAtEpochMs = 0) != after?.copy(updatedAtEpochMs = 0)
        if (changed) refreshSurfaces(context)
        // Prayer alerts on the watch follow the phone's choices (when the user chose "Watch" or "Both").
        ReceivedSounds.prune(context, incoming)
        afterChange()
        return changed
    }

    /** Saves the watch's own settings and recalculates from them. */
    suspend fun saveSetup(setup: LocalSetup, useNow: Boolean = true) = updateSetup(useNow) { setup }

    /**
     * (0.36) Changes the watch's own settings as [transform] says, read and written in one edit of the store, so that a
     * change made at the same moment (a second quick tap on another prayer's alert) is never lost. Until 0.35 the
     * settings were read, changed and saved in three steps: two taps close together both read the settings before
     * either was saved, and the second saved over the first.
     */
    suspend fun updateSetup(useNow: Boolean = true, transform: (LocalSetup) -> LocalSetup) = seenThrough {
        context.store.edit { p ->
            val setup = transform(LocalSetup.decode(p[keySetup]) ?: LocalSetup())
            val built = build(setup)
            p[keySetup] = setup.encode()
            if (built != null) p[keyLocal] = built.encode() else p.remove(keyLocal)
            if (useNow) p[keyPreferWatch] = true
        }
        refreshSurfaces(context)
        afterChange()
    }

    /** The watch's own place, when it is time to look for it again ([WatchLocation.due]); null while the phone's settings are used. */
    suspend fun placeDue(now: Long = System.currentTimeMillis()): SetupPlace? =
        state.first().takeIf { it.source == ConfigSource.WATCH }?.setup?.place?.takeIf { WatchLocation.due(it, ZoneId.systemDefault().id, now) }

    /** [found] takes the place of [old], unless another was chosen meanwhile. (Whose settings are used stays as it is.) */
    suspend fun placeFound(old: SetupPlace, found: SetupPlace) = updateSetup(useNow = false) { if (it.place == old) it.copy(place = found) else it }

    /** Switches between the phone's settings and the watch's own (when both exist). */
    suspend fun useWatchSettings(watch: Boolean) = seenThrough {
        context.store.edit { it[keyPreferWatch] = watch }
        refreshSurfaces(context)
        afterChange()
    }

    /**
     * Recalculates the watch's own configuration when something it depends on moved: the watch's time zone (own
     * location follows it), its 12/24-hour setting, or the window of official times running short.
     */
    suspend fun refreshLocal(force: Boolean = false) = seenThrough {
        try { refreshNow(force) } catch (e: IOException) { Log.w(TAG, "the watch's own settings could not be read", e) }
    }

    private suspend fun refreshNow(force: Boolean) {
        val p = stored.first()
        val s = toState(p)
        val setup = s.setup ?: return
        val old = p[keyLocal]?.let(WatchConfig::decode)
        val ageDays = old?.let { (System.currentTimeMillis() - it.updatedAtEpochMs) / 86_400_000L } ?: Long.MAX_VALUE
        val clockMoved = old != null && setup.use24h == null && old.use24h != DateFormat.is24HourFormat(context)
        val built = build(setup) ?: return
        // (The watch's own zone where it found its place itself. 25 December 2026: and a chosen city's, once an update of
        // Minhad or of the watch knows it: the watch had taken its own for it.)
        val zoneMoved = old != null && old.zoneId != built.zoneId
        // 0.22: the app now holds official times further ahead than the stored weeks (a newer table came with an update,
        // or a long table's window moved on). Until then only a week's age counted: a table bundled by an update
        // waited up to seven days, and in the meantime the watch calculated days the authority had published.
        val moreOfficial = moreOfficial(old?.official?.last, built.official?.last, built.zone.let { todayIn(it) })
        if (!force && old != null && ageDays < 7 && !zoneMoved && !clockMoved && !moreOfficial) return
        // 0.35 (bug hunt): written only if the setup it was built from is still the one stored. Until 0.34 a setup the user
        // saved while this was working (the time zone, the 12/24-hour setting or the weekly rebuild) was overwritten by
        // the configuration of the old one: the watch calculated for the old city until the next rebuild, up to a week.
        var written = false
        context.store.edit { p -> if (LocalSetup.decode(p[keySetup]) == setup) { p[keyLocal] = built.encode(); written = true } }
        if (written && s.source == ConfigSource.WATCH) { refreshSurfaces(context); afterChange() }
    }

    private fun build(setup: LocalSetup): WatchConfig? =
        setup.toConfig(System.currentTimeMillis(), ZoneId.systemDefault(), DateFormat.is24HourFormat(context)) { timetables.get(it) }

    /**
     * (25 December 2026) A choice and all that follows from it (the tiles and complications, the Adhan's alarms, the word
     * to the phone) are one piece of work, the application's: seen through whatever becomes of the screen it was made on.
     * Until then it ended with that screen. Left in the moment after the saving, the alarms stayed those of the old city or
     * method until one of them went off (which then rang nothing), and with the alerts just turned on there were none, for
     * days: opening the app set none either.
     */
    private suspend fun <T> seenThrough(work: suspend () -> T): T = withContext(NonCancellable) { work() }

    /** What follows from the settings, once more: a permission was given. */
    suspend fun followAgain() = seenThrough { afterChange() }

    /**
     * (25 December 2026) The Adhan's alarms by the settings of now, whatever became of those armed: when the app is opened,
     * and when the tile or the next prayer's complication is made anew (every six hours at the latest). Until then alarms
     * once lost stayed so until a setting, the clock or the watch's own restart set them again. The same alarms at the same
     * times are simply set once more ([AlertScheduler.reschedule]); away from the screen's thread.
     */
    suspend fun alarmsRight() = seenThrough {
        withContext(Dispatchers.Default) { runCatching { AlertScheduler.reschedule(context) }.onFailure { Log.w(TAG, "alarms not looked at", it) } }
        Unit
    }

    private suspend fun afterChange() {
        AlertScheduler.reschedule(context)
        StatusPublisher.publish(context)
    }

    /**
     * Reads the phone's latest item straight from the Data Layer. Covers the case where the listener service
     * was not running when the item arrived (first install, app update). False: there was something, and it could not be
     * stored ([taken]).
     */
    suspend fun pullFromDataLayer(): Boolean {
        // (0.33) A watch without Google Play services (those sold in China) has no phone link: it works on its own.
        if (!PlayServices.available(context)) return true
        return taken {
            val items = Wearable.getDataClient(context).dataItems.await()
            try {
                items.firstOrNull { it.uri.path == WatchConfig.PATH }?.let { DataMapItem.fromDataItem(it).dataMap.getString(KEY_CONFIG) }
            } finally {
                items.release()
            }
        }
    }

    /** [pull], for whoever waits for what the phone sends: false when the watch's own storage refused it (it is full). */
    internal suspend fun taken(read: suspend () -> String?): Boolean =
        runCatching { pull(read) }.onFailure { Log.w(TAG, "nothing taken from the Data Layer", it) }.exceptionOrNull() !is IOException

    /**
     * Stores what [read] finds waiting in the Data Layer. 0.37 (bug hunt): only if nothing arrived while it was being
     * read. Until 0.36 newer settings the listener saved in that moment were overwritten by the older ones read just
     * before, until the phone sent again or the app was next opened.
     */
    internal suspend fun pull(read: suspend () -> String?) {
        val before = stored.first()[keyConfig]
        val found = read() ?: return
        store(found) { it == before }
    }

    companion object {
        const val KEY_CONFIG = "config"
        private const val TAG = "NoorConfig"

        /**
         * Whether official times the stored weeks lack are now at hand: none were stored and some are now, or the stored
         * ones end within seven weeks of [today] and the new ones go further. 0.35 (bug hunt): until 0.34 only "further"
         * counted, and while a table runs past the weeks' end (eight weeks ahead) the window's end moves on a day every
         * day: the watch rebuilt its own settings, rewrote them, redrew every tile and complication, re-armed its alerts
         * and told the phone, once a day, for nothing. The weekly rebuild takes the window on.
         */
        internal fun moreOfficial(storedLast: java.time.LocalDate?, newLast: java.time.LocalDate?, today: java.time.LocalDate): Boolean = when {
            newLast == null -> false
            storedLast == null -> true
            else -> newLast > storedLast && storedLast < today.plusDays(49)
        }

        /**
         * Every complication the app provides. (0.32: the Qibla's was missing, and it is never refreshed on a schedule,
         * so after the place changed (another city, the phone's new location, travel) the watch face went on showing
         * the old place's bearing until the face itself was changed: seen on a Wear OS 6 emulator, Dubai's 258° in London.)
         */
        internal val COMPLICATIONS: List<Class<*>> = listOf(
            NextPrayerComplicationService::class.java, HijriComplicationService::class.java,
            TasbihComplicationService::class.java, QiblaComplicationService::class.java,
            // (0.36 glance) The weather: its language, digits and place follow the settings too.
            com.noor.wear.complication.WeatherComplicationService::class.java,
        )

        /** Asks the complications and the tiles to redraw with fresh data. */
        fun refreshSurfaces(context: Context) {
            for (c in COMPLICATIONS) {
                runCatching { ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, c)).requestUpdateAll() }
            }
            runCatching { TileService.getUpdater(context).requestUpdate(PrayerTileService::class.java) }
            runCatching { TileService.getUpdater(context).requestUpdate(ToolsTileService::class.java) }
            runCatching { TileService.getUpdater(context).requestUpdate(com.noor.wear.tile.WeatherTileService::class.java) } // (0.36 glance)
        }
    }
}
