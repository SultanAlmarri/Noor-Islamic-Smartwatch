package com.noor.wear.weather

import android.content.Context
import com.noor.prayer.WatchWeather

/**
 * (0.36 glance) The weather snapshot last sent by the phone ([WatchWeather], Data Layer path [WatchWeather.PATH]), kept on
 * the watch so the complication and the tile can show it without the phone. The watch never fetches weather itself.
 */
object WatchWeatherStore {
    private const val PREFS = "noor_weather"
    private const val KEY = "snapshot"
    @Volatile private var cached: WatchWeather? = null
    @Volatile private var read = false

    /** Keeps [text] when it reads as a snapshot, with [ifLater] only one made after the one kept; false (nothing kept) otherwise. */
    @Synchronized fun save(context: Context, text: String, ifLater: Boolean = false): Boolean {
        val w = WatchWeather.decode(text) ?: return false
        if (ifLater && w.sentAt <= (current(context)?.sentAt ?: 0L)) return false
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY, text).commit()
        cached = w; read = true
        return true
    }

    /** The last snapshot, or null before the phone has sent one. */
    fun current(context: Context): WatchWeather? {
        if (read) return cached
        val text = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY, null)
        return WatchWeather.decode(text).also { cached = it; read = true }
    }

    /** (Tests) Forgets what was read. */
    internal fun reset(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().clear().commit()
        cached = null; read = false
    }
}
