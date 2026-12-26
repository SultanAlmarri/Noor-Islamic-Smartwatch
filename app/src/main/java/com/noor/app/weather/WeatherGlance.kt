package com.noor.app.weather

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.PutDataMapRequest
import com.google.android.gms.wearable.Wearable
import com.noor.app.NoorApplication
import com.noor.app.data.PlayServices
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.weather.WeatherReading
import com.noor.prayer.WatchWeather
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Instant

/**
 * (0.36 glance) The weather at a glance outside the app: the phone's Weather widget ([com.noor.app.widget.WeatherWidgets])
 * and the watch's weather complication and tile ([WeatherToWatch]). Neither fetches anything: both show the forecast
 * the phone already holds ([WeatherRepository], `filesDir/weather/forecast.json`).
 *
 * The coordinator calls [refreshed] after each refresh of the forecast (the hourly background refresh's
 * `WeatherUpdates.onNewForecast`, and the app's own refreshes), and [switched] when the Real weather switch changes
 * (SettingsViewModel does).
 */
object WeatherGlance {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    /** A new forecast is on hand: the widgets redrawn from it, the watch sent its snapshot. Returns at once. */
    fun refreshed(context: Context) {
        val app = context.applicationContext
        com.noor.app.widget.WeatherWidgets.update(app)
        scope.launch { WeatherToWatch.send(app) }
    }

    /**
     * (Bug hunt, 9 Dec 2026) The Real weather switch set to [on], with all that follows (off: everything kept is deleted;
     * either way the widgets and the watch are told), in the app's own scope: run in the settings page's, leaving the
     * page at once cut it short while a fetch held the forecast's lock, so the kept weather was not deleted. The
     * Weather tab's "Turn on" uses it too (it set the switch alone: the widgets and the watch were not told).
     */
    fun setRealWeather(context: Context, on: Boolean): kotlinx.coroutines.Job = scope.launch {
        val app = context.applicationContext as com.noor.app.NoorApplication
        app.container.settings.setRealWeather(on)
        if (!on) {
            runCatching { app.container.weather.clear() }
            // (0.36 official warnings) The warnings and official forecasts kept go too.
            runCatching { OfficialWarnings.clear(app) }; runCatching { OfficialForecasts.clear(app) }
            runCatching { FogRepository.of(app).clear() }   // (0.36 fog: the station forecast and the airports' reports)
            runCatching { PlaceForecasts.of(app).clear() }  // (Plan 036 places) the added places' weather and the ensembles
            runCatching { WeatherGrids.of(app).clear() }    // (Bug hunt) the map's grids, and the map card's picture
            runCatching { kotlinx.coroutines.withContext(Dispatchers.IO) { java.io.File(app.cacheDir, "wx-card").deleteRecursively() } }
        }
        switched(app, on)
        // (26 December 2026) What the map kept goes too, after the widgets and the watch are told: up to 50 MB may take a moment.
        if (!on) runCatching { com.noor.app.ui.weather.map.MapPieces.forget(app) }
    }

    /** (Bug hunt, 9 Dec 2026) °C or °F changed: the widgets and the watch show the new unit at once, not at the next forecast. */
    fun setFahrenheit(context: Context, on: Boolean): kotlinx.coroutines.Job = scope.launch {
        val app = context.applicationContext as com.noor.app.NoorApplication
        app.container.settings.setFahrenheit(on)
        refreshed(app)
    }

    /** The Real weather switch changed: the widgets say so, the watch is told (off: nothing but "off" is sent). */
    fun switched(context: Context, on: Boolean) {
        val app = context.applicationContext
        if (on) com.noor.app.widget.WeatherWidgets.reveal(app)
        com.noor.app.widget.Widgets.refreshAsync(app)
        scope.launch { WeatherToWatch.send(app) }
    }
}

/**
 * (0.36 glance) The weather snapshot the watch shows ([WatchWeather]: now, today's high and low, the next 13 hours), made
 * from the forecast the phone holds and published on the Data Layer at [WatchWeather.PATH], its own item: a watch app
 * of 0.35 or earlier listens to `/noor/` but reads only the paths it knows, so it ignores this one, and the settings the
 * watch is sent ([com.noor.prayer.WatchConfig]) do not change.
 */
object WeatherToWatch {
    private const val TAG = "NoorWeatherWatch"
    /** The last snapshot published (without its time): the same one is not sent twice. */
    @Volatile private var last: String? = null

    /**
     * What the watch is sent at [now]: nothing but "off" with the switch off; "on, no forecast yet" when the phone has none,
     * or one for another place than the prayer place ([placeLat], [placeLon]: the place has moved and the new place's
     * forecast is not here yet); else the weather.
     */
    fun snapshot(fc: Forecast?, on: Boolean, fahrenheit: Boolean, placeEn: String, placeAr: String?, placeLat: Double, placeLon: Double, now: Instant): WatchWeather {
        val sent = now.toEpochMilli()
        if (!on) return WatchWeather(false, sentAt = sent)
        val bare = WatchWeather(true, sentAt = sent, fahrenheit = fahrenheit, placeEn = placeEn, placeAr = placeAr, lat = placeLat, lon = placeLon)
        if (fc == null || fc.hourly.size == 0 || !WatchWeather.near(fc.latitude, fc.longitude, placeLat, placeLon)) return bare
        val h = fc.hourly
        val r = WeatherReading(fc, now, fc.zone, emptyList())
        fun sky(t: Instant) = r.kindAt(t).name.let { n -> WatchWeather.Sky.entries.firstOrNull { it.name == n } }
        fun pct(v: Float) = if (v.isNaN()) -1 else Math.round(v).coerceIn(0, 100)
        // (Bug hunt, 9 Dec 2026) The forecast's own hour holding now: Open-Meteo's hours are the place's, so in a zone a half
        // or three quarters of an hour off UTC (India, Iran, Nepal...) none falls on a whole UTC hour, and the watch was
        // always sent no hours ("no forecast yet").
        val start = h.time.lastOrNull { it <= now.epochSecond } ?: (now.epochSecond / 3600 * 3600)
        val hours = (0 until WatchWeather.HOURS).mapNotNull { k ->
            val t = start + k * 3600L
            val i = h.time.indexOf(t).takeIf { it >= 0 } ?: return@mapNotNull null
            val at = Instant.ofEpochSecond(t)
            WatchWeather.Hour(t, h.temperature[i], pct(r.rainChanceAt(at)), h.codeDuring(t), sky(at), r.isNight(Instant.ofEpochSecond(t + 1800)))
        }
        return bare.copy(
            fetchedAt = fc.fetchedAt,
            lat = fc.latitude.takeIf { placeLat.isNaN() } ?: placeLat, lon = fc.longitude.takeIf { placeLon.isNaN() } ?: placeLon,
            now = WatchWeather.Hour(now.epochSecond, r.temperature, pct(r.rainChanceAt(now)), h.codeDuring(now.epochSecond), sky(now), r.isNight(now)),
            feelsLike = r.feelsLike, day = r.today, high = r.high, low = r.low, hours = hours,
        )
    }

    /** Makes the snapshot from what the phone holds now and publishes it to the watches. False when nothing was sent. */
    suspend fun send(context: Context): Boolean = runCatching {
        val app = context.applicationContext as? NoorApplication ?: return false
        // A phone without Google Play services has no Wear OS watch to send to.
        if (!PlayServices.available(app)) return false
        val s = app.container.settings.current()
        val place = PrayerProvider.place(s)
        val repo = app.container.weather
        if (s.realWeather) repo.load()
        val w = snapshot(if (s.realWeather) repo.forecast.value else null, s.realWeather, s.fahrenheit, place?.nameEn ?: "", place?.nameAr,
            place?.point?.latitude ?: Double.NaN, place?.point?.longitude ?: Double.NaN, Instant.now())
        val same = w.copy(sentAt = 0L).encode()
        if (same == last) return false
        val req = PutDataMapRequest.create(WatchWeather.PATH).apply { dataMap.putString(WatchWeather.KEY, w.encode()) }.asPutDataRequest().setUrgent()
        withTimeoutOrNull(10_000) { Wearable.getDataClient(app).putDataItem(req).await() } ?: return false
        last = same
        true
    }.getOrElse { Log.w(TAG, "could not send the weather to the watch", it); false }
}
