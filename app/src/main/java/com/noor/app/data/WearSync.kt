package com.noor.app.data

import com.noor.shared.geo.OfficialTimetables
import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.CapabilityClient
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.noor.prayer.PrayerEngine
import com.noor.prayer.WatchConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.tasks.await

/** What the phone knows about the watch side. */
data class WatchStatus(
    /** Watches currently connected to this phone (Bluetooth or cloud), by display name. */
    val connected: List<String>,
    /** Watches (connected or not) that have the Noor watch app installed. */
    val withNoor: List<String>,
    /** Play services' Wear OS layer is unavailable on this phone (no Wear OS app / companion). */
    val unavailable: Boolean = false,
)

/**
 * Publishes the phone's resolved settings to the Wear OS Data Layer. The system delivers the item to the watch
 * whenever it connects, also when Noor is closed on both devices, and keeps it for watches paired later.
 */
class WearSync(private val context: Context, private val settings: SettingsRepository, private val tables: OfficialTimetables? = null) {

    private val _lastSent = MutableStateFlow<Long?>(null)
    val lastSent: StateFlow<Long?> = _lastSent.asStateFlow()

    fun start(scope: CoroutineScope) = scope.launch {
        configs(settings.settings, tables).collect { c -> if (c != null) push(c) }
    }

    /** Sends the current settings now (the "Sync now" button). */
    // (Bug hunt, 10 December 2026) One send at a time, and "Sync now" reads the settings inside that turn: it could finish
    // with the settings read before a change and land on the watch after the automatic send of the new ones.
    suspend fun syncNow(): Boolean = sendLock.withLock {
        DailyConfig.get(settings.current(), tables)?.copy(updatedAtEpochMs = System.currentTimeMillis())?.let { send(it) } ?: false
    }

    private val sendLock = kotlinx.coroutines.sync.Mutex()
    private suspend fun push(c: WatchConfig): Boolean = sendLock.withLock { send(c) }

    private suspend fun send(c: WatchConfig): Boolean = runCatching {
        // (0.33) A phone without Google Play services has no Wear OS watch to send to (PlayServices says why it is asked).
        if (!PlayServices.available(context)) return false
        val req = PutDataMapRequest.create(WatchConfig.PATH).apply {
            dataMap.putString(KEY_CONFIG, c.encode())
        }.asPutDataRequest().setUrgent()
        Wearable.getDataClient(context).putDataItem(req).await()
        _lastSent.value = System.currentTimeMillis()
        true
    }.getOrElse { Log.w(TAG, "Could not publish to the Data Layer", it); false }

    suspend fun status(): WatchStatus = runCatching {
        if (!PlayServices.available(context)) return WatchStatus(emptyList(), emptyList(), unavailable = true)
        val nodes = Wearable.getNodeClient(context).connectedNodes.await()
        val noor = Wearable.getCapabilityClient(context)
            .getCapability(WatchConfig.CAPABILITY_WATCH, CapabilityClient.FILTER_ALL).await().nodes
        WatchStatus(nodes.map { it.displayName }, noor.map { it.displayName })
    }.getOrElse { WatchStatus(emptyList(), emptyList(), unavailable = true) }

    companion object {
        const val KEY_CONFIG = "config"
        private const val TAG = "NoorWearSync"

        /**
         * (0.21) What the watch is sent: the configuration for each settings value, and again whenever the date at the
         * place or its time zone changes (checked every [every] ms while the app runs). Until 0.20 it was sent only
         * when a setting changed (and once a day at a prayer, only while the phone's alerts were on): a phone left
         * alone let the watch's eight weeks of times run out, and a phone in automatic mode carried to another time
         * zone left the watch writing the times in the old zone's hours until a new fix of the location came in.
         */
        @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
        internal fun configs(
            settings: kotlinx.coroutines.flow.Flow<AppSettings>, tables: OfficialTimetables?, every: Long = 60_000L,
            dateAt: (java.time.ZoneId) -> java.time.LocalDate = { java.time.LocalDate.now(it) },
        ): kotlinx.coroutines.flow.Flow<WatchConfig?> = settings
            .flatMapLatest { s ->
                kotlinx.coroutines.flow.flow {
                    while (true) { val z = PrayerProvider.place(s)?.zone; emit(Triple(s, z, z?.let(dateAt))); kotlinx.coroutines.delay(every) }
                }
            }
            .distinctUntilChanged()
            .map { (s, _, _) -> configFor(s, System.currentTimeMillis(), tables, dateAt) }
            .distinctUntilChanged { a, b -> a?.copy(updatedAtEpochMs = 0) == b?.copy(updatedAtEpochMs = 0) }

        /** Resolves every automatic choice on the phone so the watch calculates exactly the same times. */
        fun configFor(
            s: AppSettings, now: Long, tables: OfficialTimetables? = null,
            dateAt: (java.time.ZoneId) -> java.time.LocalDate = { java.time.LocalDate.now(it) },
        ): WatchConfig? {
            val place = PrayerProvider.place(s) ?: return null
            val profile = PrayerProvider.profile(s, place)
            // When the authority's own times are available, the watch gets the next eight weeks of them as published.
            val today = dateAt(place.zone)
            val official = weeksFor(s, place, today, tables) { weeks(s, place, profile, today, tables) }
            return WatchConfig(
                point = place.point,
                zoneId = com.noor.prayer.geo.ZoneLaw.plain(place.zone),
                placeEn = place.nameEn,
                placeAr = place.nameAr,
                placeNames = place.allNames,
                fromGps = place.fromGps,
                profileId = profile.id,
                asrSchool = s.asrSchool,
                highLatitudeRule = s.highLatitudeRule,
                offsets = s.offsets,
                hijriAdjust = s.hijriAdjust,
                language = s.language.tag,
                arabicDigits = s.numerals == Numerals.ARABIC_INDIC,
                use24h = s.timeFormat == TimeFormat.H24,
                updatedAtEpochMs = now,
                countryCode = place.countryCode,
                official = official,
                alerts = s.alerts,
            )
        }

        /**
         * (0.33) The weeks of times last worked out, and what they were worked out from: the settings (without the minute
         * offsets, which the weeks leave out), the place as resolved (its time zone may be the phone's), the date at the place and the official tables (the object and its version).
         * [configFor] runs at every rebuild of the notification and of the widgets (each minute while the screen is on),
         * at every alarm and at every change of a setting, and the weeks (58 days of the engine's times) were worked out
         * afresh each time though they change at most once a day. The same inputs give the same weeks: a pure function's
         * result kept (WeeksCacheTest compares it with a fresh calculation).
         */
        private class Weeks(val key: List<Any?>, val table: com.noor.prayer.authority.Timetable?)
        @Volatile private var lastWeeks: Weeks? = null
        /** (Tests) Off: every call works the weeks out afresh, as before 0.33. */
        @Volatile internal var cacheWeeks = true
        /** (Tests) How many times the weeks were worked out. */
        @Volatile internal var weeksWorkedOut = 0

        private fun weeksFor(s: AppSettings, place: ResolvedPlace, today: java.time.LocalDate, tables: OfficialTimetables?,
                             work: () -> com.noor.prayer.authority.Timetable?): com.noor.prayer.authority.Timetable? {
            if (!cacheWeeks) { weeksWorkedOut++; return work() }
            val key = listOf(s.copy(offsets = emptyMap()), place, today, tables, tables?.version)
            lastWeeks?.let { w -> if (w.key == key) return w.table }
            weeksWorkedOut++
            return work().also { lastWeeks = Weeks(key, it) }
        }

        private fun weeks(s: AppSettings, place: ResolvedPlace, profile: com.noor.prayer.CalculationProfile, today: java.time.LocalDate,
                          tables: OfficialTimetables?): com.noor.prayer.authority.Timetable? {
            val published = PrayerProvider.authority(s, place)?.takeIf { it.profile.id == profile.id && PrayerEngine.referencePointFor(profile, place.point) != null }
                ?.timetableId?.let { tables?.get(it) }?.window(today.minusDays(1), today.plusDays(56))?.takeIf { it.size > 0 }
                // (0.35) With an Asr school chosen other than the table's, the weeks carry the Asr the phone shows (the
                // table's day with that day's Asr calculated for the school, without the minute offsets): a watch app
                // from 0.35 on works the same Asr out itself; an older one would otherwise show the table's.
                ?.let { w ->
                    if (!com.noor.prayer.authority.Timetable.asrCalculated(profile, com.noor.prayer.UserAdjustments(s.asrSchool))) w
                    else { val plain = s.copy(offsets = emptyMap()); w.withAsr { d -> PrayerProvider.resolve(d, place, profile, plain, tables).day.minutes[com.noor.prayer.Prayer.ASR] } }
                }
            // 0.18: otherwise the phone's own calculated minutes for the same weeks, so a watch on an older version (which
            // may not know a new authority, or knows an older form of one: it would fall back to another method)
            // shows exactly the phone's times. The user's minute offsets are left out: the watch adds them, as to a
            // published table. Days the engine cannot give in full (polar) are left to the watch's own calculation.
            val official = published ?: runCatching {
                val plain = s.copy(offsets = emptyMap())
                val days = (-1L..56L).mapNotNull { k ->
                    val d = today.plusDays(k)
                    val m = PrayerProvider.resolve(d, place, profile, plain, tables).day.minutes
                    val all = com.noor.prayer.Prayer.entries.map { m[it] }
                    if (all.any { it == null }) null else d to all.map { it!! }.toIntArray()
                }.toMap()
                com.noor.prayer.authority.Timetable("calc_" + profile.id, days).takeIf { it.size > 0 }
            }.getOrNull()
            return official
        }
    }
}
