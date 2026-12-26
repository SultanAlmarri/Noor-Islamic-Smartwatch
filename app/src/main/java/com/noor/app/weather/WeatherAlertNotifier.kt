package com.noor.app.weather

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationCompat
import androidx.core.content.ContextCompat
import com.noor.app.MainActivity
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.AppSettings
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.weather.WeatherReading
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.geo.dayIn
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Instant
import java.util.Locale

/**
 * (0.36, weather alerts) Minhad's own weather alerts as notifications: what [WeatherAlerts] finds in the forecast kept
 * on the phone, for the kinds chosen in Settings, each event once ([WeatherAlerts.plan]). On their own channel, "Weather
 * alerts", calm by default (no sound, no vibration: the user may change that in Android's settings). Each says it is
 * Minhad's forecast, not an official warning; a tap opens the weather page at the matching detail.
 *
 * Nothing is posted without Android's notification permission (asked for by the Settings switch, as the app's other
 * notifications ask), with the Real weather switch off, or from a forecast older than [MAX_AGE_MINUTES].
 */
object WeatherAlertNotifier {
    private const val TAG = "NoorWxAlerts"
    const val CHANNEL = "minhad_weather_alerts"
    /** One notification per kind: a newer event of the kind takes the place of the last. */
    private const val ID_BASE = 3610
    /** A forecast older than this is not alerted from (the refresh runs about hourly). */
    const val MAX_AGE_MINUTES = 180L
    private val lock = Mutex()

    fun id(k: AlertKind) = ID_BASE + k.ordinal

    /** Looks at the forecast now and posts, updates or takes down the alerts. Safe to call often: each event notifies once. */
    suspend fun check(context: Context) = lock.withLock {
        runCatching { checkLocked(context.applicationContext as NoorApplication) }.onFailure { Log.w(TAG, "check failed", it) }
        Unit
    }

    private suspend fun checkLocked(app: NoorApplication) {
        if (!androidx.core.os.UserManagerCompat.isUserUnlocked(app)) return
        val c = app.container
        val s = c.settings.current()
        val choices = WeatherAlertPrefs.read(app)
        if (!s.realWeather || !choices.enabled) { cancelAll(app); return }
        if (!allowed(app)) return
        val now = Instant.now()
        // (Bug hunt) The official warnings first, on their own: they do not need Minhad's forecast.
        checkOfficial(app, s, now)
        val place = PrayerProvider.place(s) ?: return
        c.weather.load()
        val fc = c.weather.forecast.value ?: return
        // (Bug hunt) Only a forecast asked for the prayer place, in its time zone: never the last place's.
        if (!fc.isFor(place.point, place.zone)) return
        if (!fc.covers(now) || fc.ageMinutes(now) > MAX_AGE_MINUTES) return
        // (25 December 2026) Nor one whose air is still on its way (looked at again when it is whole): its dust is not known yet.
        if (fc.partial) return
        val zone = place.zone
        val prayers = runCatching {
            val profile = PrayerProvider.profile(s, place)
            val today = now.dayIn(zone)
            listOf(today, today.plusDays(1)).flatMap { d ->
                val day = PrayerProvider.resolve(d, place, profile, s, c.timetables).day
                Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
            }.sortedBy { it.second }
        }.getOrDefault(emptyList())
        val reading = WeatherReading(fc, now, zone, prayers)
        val found = WeatherAlerts.find(reading).toMutableList()
        // (0.36, glue) Fog: where a weather station's forecast (DWD MOSMIX) is near and says fog is likely (50% or more)
        // for the coming night or morning, and the model alone did not see it, that is the alert too. Only the data the
        // weather page fetched is used: nothing more is downloaded in the background.
        if (found.none { it.kind == AlertKind.FOG }) runCatching {
            // (Bug hunt) Only a station near the prayer place: the one kept may be the last place's.
            val station = FogRepository.of(app).kept()?.takeIf { it.station.km(place.point.latitude, place.point.longitude) <= Stations.MAX_KM }
            if (station != null && now.epochSecond - station.fetchedAt < 12 * 3600L) {
                val dawn = FogOutlook.dawnFog(station.data, null, now, zone, FogOutlook.LIKELY_CHANCE)
                val low = dawn?.lowestVisibility?.takeIf { !it.isNaN() && it < WeatherAlerts.FOG_VISIBILITY_M } ?: Float.NaN
                if (dawn != null && dawn.chance != null && dawn.until.isAfter(now))
                    found += WxAlert(AlertKind.FOG, dawn.from, dawn.until, !dawn.from.isAfter(now), low,
                        nearFajr = prayers.any { it.first == Prayer.FAJR && !it.second.isBefore(dawn.from) && !it.second.isAfter(dawn.until) })
            }
        }
        val alerts = WeatherAlerts.toNotify(found, choices.kinds)
        // (Bug hunt) The quiet of the night is the phone's own night (the clock of the person holding it), not the place's.
        val plan = WeatherAlerts.plan(WeatherAlertPrefs.records(app), alerts, now, java.time.ZoneId.systemDefault())
        if (plan.steps.isNotEmpty()) {
            val ctx = localized(app, s)
            val arabic = ctx.resources.configuration.locales[0].language == "ar"
            val words = com.noor.shared.CoreWords.forLocale(app, ctx.resources.configuration.locales[0])
            val units = WxUnits(Formatter(arabic, s.numerals, s.timeFormat, words), s.fahrenheit)
            val nm = app.getSystemService(NotificationManager::class.java) ?: return
            ensureChannel(ctx, nm)
            for (step in plan.steps) when (step) {
                is WeatherAlerts.Step.Show -> nm.notify(id(step.alert.kind), build(app, ctx, step.alert, units, zone, now, step.quietly))
                is WeatherAlerts.Step.TakeDown -> nm.cancel(id(step.kind))
            }
        }
        WeatherAlertPrefs.saveRecords(app, plan.records)
    }

    /**
     * (0.36, glue) Official warnings for the prayer place, each once, as the agency issued them: marked "Official
     * warning" with the agency's name, and silent in the phone's quiet hours unless severe or extreme. (Bug hunt) A
     * warning no longer in force there (over, cancelled, replaced, or the place changed) has its notification taken down.
     */
    private suspend fun checkOfficial(app: NoorApplication, s: AppSettings, now: Instant) {
        runCatching {
            val check = OfficialWarnings.check(app)
            val nm = app.getSystemService(NotificationManager::class.java) ?: return@runCatching
            val posted = WeatherAlertPrefs.official(app).toMutableMap()
            // what is no longer in force at the place: taken down
            if (check.current != null) for ((wid, nid) in posted.toMap()) if (wid !in check.current) {
                if (posted.none { it.key != wid && it.value == nid && it.key in check.current }) nm.cancel(nid)
                posted.remove(wid)
            }
            // (Already the ones to tell: moderate or worse, the most severe first, at most three; OfficialWarnings.toTell.)
            val fresh = check.fresh
            if (fresh.isNotEmpty()) {
                val ctx = localized(app, s)
                ensureChannel(ctx, nm)
                val quiet = WeatherAlerts.quiet(now, java.time.ZoneId.systemDefault())
                for (w in fresh) {
                    val nid = officialId(w.id)
                    nm.notify(nid, official(app, ctx, w, now, quiet && w.severity > WarningSeverity.SEVERE))
                    posted[w.id] = nid
                }
            }
            WeatherAlertPrefs.saveOfficial(app, posted)
        }.onFailure { Log.w(TAG, "official warnings failed", it) }
    }

    /** Official warnings' notifications: [OFFICIAL_ID] to [OFFICIAL_ID] + [OFFICIAL_SLOTS] - 1. */
    private const val OFFICIAL_ID = 3660
    private const val OFFICIAL_SLOTS = 40
    internal fun officialId(warningId: String) = OFFICIAL_ID + Math.floorMod(warningId.hashCode(), OFFICIAL_SLOTS)

    internal fun official(app: Context, ctx: Context, w: OfficialWarning, now: Instant, quietly: Boolean): android.app.Notification {
        val agency = OfficialWarnings.source(w.source)?.let { ctx.getString(it.name) } ?: w.sender ?: ""
        val title = w.headline?.takeIf { it.isNotBlank() } ?: w.event
        val body = listOfNotNull(w.description?.takeIf { it.isNotBlank() }, w.instruction?.takeIf { it.isNotBlank() }).joinToString("\n\n").ifBlank { w.event }
        // (The flags and the number: see AlertNotifications.contentIntent.)
        val open = PendingIntent.getActivity(app, OFFICIAL_ID + 1000,
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(com.noor.app.widget.Widgets.EXTRA_OPEN, "WEATHER:"),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val b = NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body.lineSequence().first())
            .setSubText(ctx.getString(R.string.wxw_official) + " · " + agency)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(if (w.severity <= WarningSeverity.SEVERE) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setSilent(quietly)
            .setShowWhen(true).setWhen((w.onset ?: w.sent).let { if (it > 0) it * 1000L else now.toEpochMilli() })
        w.until?.let { u -> b.setTimeoutAfter(((u - now.epochSecond).coerceAtLeast(600L)) * 1000L) }
        return b.build()
    }

    internal fun build(app: Context, ctx: Context, a: WxAlert, units: WxUnits, zone: java.time.ZoneId, now: Instant, quietly: Boolean): android.app.Notification {
        val title = WeatherAlertWords.title(ctx, a.kind)
        val body = WeatherAlertWords.body(ctx, a, units, zone, now)
        val label = ctx.getString(R.string.wxa_not_official)
        val open = PendingIntent.getActivity(app, id(a.kind) + 1000,
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                .putExtra(com.noor.app.widget.Widgets.EXTRA_OPEN, openRequest(a.kind)),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        // (It goes once its event is over: an hour after its end.)
        val lasts = (a.until.epochSecond - now.epochSecond + 3600L).coerceAtLeast(3600L) * 1000L
        return NotificationCompat.Builder(app, CHANNEL)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            // (Minhad's forecast, not an official warning: in the header beside the app's name, shown folded and open.)
            .setSubText(label)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open).setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_RECOMMENDATION)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .setOnlyAlertOnce(true)
            .setSilent(quietly)
            .setShowWhen(true).setWhen(now.toEpochMilli())
            .setTimeoutAfter(lasts)
            .build()
    }

    /** What a tap asks MainActivity for (through the widgets' extra): the weather page, at the kind's detail. */
    fun openRequest(k: AlertKind): String = "WEATHER:" + WeatherAlertWords.detail(k)

    fun ensureChannel(ctx: Context, nm: NotificationManager) {
        if (Build.VERSION.SDK_INT < 26) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL, ctx.getString(R.string.wxa_channel), NotificationManager.IMPORTANCE_DEFAULT).apply {
            description = ctx.getString(R.string.wxa_channel_desc)
            setSound(null, null)
            enableVibration(false)
            setShowBadge(false)
        })
    }

    /** Takes every weather alert down, the official warnings' too, and forgets them (the switch turned off). */
    fun cancelAll(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        AlertKind.entries.forEach { nm?.cancel(id(it)) }
        for (k in 0 until OFFICIAL_SLOTS) nm?.cancel(OFFICIAL_ID + k)
        WeatherAlertPrefs.saveRecords(context, emptyMap())
        WeatherAlertPrefs.saveOfficial(context, emptyMap())
    }

    /** A kind turned off in Settings: its notification goes now (the next check would take it down too). */
    fun cancel(context: Context, kinds: Collection<AlertKind>) {
        val nm = context.getSystemService(NotificationManager::class.java)
        kinds.forEach { nm?.cancel(id(it)) }
    }

    private fun allowed(context: Context): Boolean =
        Build.VERSION.SDK_INT < 33 || ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED

    /** The language chosen in Minhad (or the device's), as the countdown notification has it. */
    private fun localized(app: Context, s: AppSettings): Context {
        val tag = s.language.tag.ifEmpty { null } ?: return app
        return app.createConfigurationContext(Configuration(app.resources.configuration).also { it.setLocale(Locale.forLanguageTag(tag)) })
    }
}
