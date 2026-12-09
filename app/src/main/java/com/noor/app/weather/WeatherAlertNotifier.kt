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
        val place = PrayerProvider.place(s) ?: return
        c.weather.load()
        val fc = c.weather.forecast.value ?: return
        val now = Instant.now()
        if (!fc.covers(now) || fc.ageMinutes(now) > MAX_AGE_MINUTES) return
        val zone = place.zone
        val prayers = runCatching {
            val profile = PrayerProvider.profile(s, place)
            val today = now.atZone(zone).toLocalDate()
            listOf(today, today.plusDays(1)).flatMap { d ->
                val day = PrayerProvider.resolve(d, place, profile, s, c.timetables).day
                Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
            }.sortedBy { it.second }
        }.getOrDefault(emptyList())
        val reading = WeatherReading(fc, now, zone, prayers)
        val alerts = WeatherAlerts.toNotify(WeatherAlerts.find(reading), choices.kinds)
        val plan = WeatherAlerts.plan(WeatherAlertPrefs.records(app), alerts, now, zone)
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

    internal fun build(app: Context, ctx: Context, a: WxAlert, units: WxUnits, zone: java.time.ZoneId, now: Instant, quietly: Boolean): android.app.Notification {
        val title = WeatherAlertWords.title(ctx, a.kind)
        val body = WeatherAlertWords.body(ctx, a, units, zone, now)
        val label = ctx.getString(R.string.wxa_not_official)
        val open = PendingIntent.getActivity(app, id(a.kind),
            Intent(app, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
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

    /** Takes every weather alert down and forgets them (the switch turned off). */
    fun cancelAll(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        AlertKind.entries.forEach { nm?.cancel(id(it)) }
        WeatherAlertPrefs.saveRecords(context, emptyMap())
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
