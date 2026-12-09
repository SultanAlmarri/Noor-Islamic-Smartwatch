package com.noor.app.weather

import android.content.Context
import android.util.Log
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import java.util.concurrent.TimeUnit

/**
 * (0.36, weather alerts) The weather fetched in the background while the Real weather switch is on, about once an hour
 * (Android may run it up to [FLEX_MINUTES] early, and later when the phone dozes), only with a network and not on a low
 * battery: the forecast for the place of the prayer times, as the home screen fetches it
 * ([WeatherRepository.refresh]: nothing is fetched while the one kept is fresh), then handed on ([WeatherUpdates]) and
 * looked at for alerts ([WeatherAlertNotifier]). Cancelled when the switch goes off.
 */
class WeatherRefreshWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        if (!androidx.core.os.UserManagerCompat.isUserUnlocked(applicationContext)) return Result.success()
        val app = applicationContext as NoorApplication
        val c = app.container
        val s = c.settings.current()
        if (!s.realWeather) { sync(app, false); return Result.success() }
        val place = PrayerProvider.place(s) ?: return Result.success()
        val fc = runCatching { c.weather.refresh(place.point, place.zone) }.onFailure { Log.i(TAG, "refresh: ${it.message}") }.getOrNull()
        if (fc != null) WeatherUpdates.onNewForecast(app, fc)
        // (Every run, also with no new forecast: an alert held for the morning, or one now close, is posted now.)
        WeatherAlertNotifier.check(app)
        return Result.success()
    }

    companion object {
        private const val TAG = "NoorWxRefresh"
        private const val WORK = "minhad-weather-refresh"
        const val EVERY_MINUTES = 60L
        const val FLEX_MINUTES = 20L

        /** Schedules the refresh while Real weather is on ([on]), or cancels it. */
        fun sync(context: Context, on: Boolean) {
            val wm = WorkManager.getInstance(context)
            if (!on) { wm.cancelUniqueWork(WORK); return }
            val req = PeriodicWorkRequestBuilder<WeatherRefreshWorker>(EVERY_MINUTES, TimeUnit.MINUTES, FLEX_MINUTES, TimeUnit.MINUTES)
                .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).setRequiresBatteryNotLow(true).build())
                .build()
            wm.enqueueUniquePeriodicWork(WORK, ExistingPeriodicWorkPolicy.KEEP, req)
        }
    }
}
