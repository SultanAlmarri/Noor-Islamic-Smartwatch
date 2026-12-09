package com.noor.app.weather

import android.content.Context
import com.noor.app.NoorApplication
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import java.util.concurrent.atomic.AtomicLong

/**
 * (0.36, weather alerts) Where a new forecast is handed on, whoever fetched it: the background refresh
 * ([WeatherRefreshWorker]) and the home screen alike ([start] follows the repository). Each forecast once (by when it
 * was fetched).
 *
 * Today it looks for Minhad's own weather alerts. The widgets and the watch are to be hooked in here too (marked below).
 */
object WeatherUpdates {
    private val last = AtomicLong(Long.MIN_VALUE)

    fun onNewForecast(context: Context, forecast: Forecast) {
        if (last.getAndSet(forecast.fetchedAt) == forecast.fetchedAt) return
        val app = context.applicationContext as? NoorApplication ?: return
        app.container.scope.launch { WeatherAlertNotifier.check(app) }
        // ---- The widgets and the watch: hook in here (coordinator). ----
    }

    /**
     * Started once with the app (NoorApplication): the background refresh follows the Real weather switch (scheduled
     * while on, cancelled and every weather alert taken down when off), and every forecast the repository receives is
     * handed to [onNewForecast].
     */
    fun start(app: NoorApplication) {
        val c = app.container
        c.scope.launch {
            c.settings.settings.map { it.realWeather }.distinctUntilChanged().collect { on ->
                runCatching { WeatherRefreshWorker.sync(app, on) }
                if (!on) runCatching { WeatherAlertNotifier.cancelAll(app) }
            }
        }
        c.scope.launch { c.weather.forecast.filterNotNull().collect { onNewForecast(app, it) } }
    }
}
