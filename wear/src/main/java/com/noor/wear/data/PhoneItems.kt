package com.noor.wear.data

import android.content.Context
import android.util.Log
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.Wearable
import com.noor.prayer.WatchWeather
import com.noor.prayer.face.FaceDesign
import com.noor.wear.studio.StudioStore
import com.noor.wear.weather.WatchWeatherStore
import com.noor.wear.weather.WeatherSurfaces
import kotlinx.coroutines.tasks.await

/**
 * (25 December 2026) What the phone has sent beside its settings: the Studio design and the weather. Each lies in the Data
 * Layer as it was last sent, also where the watch app was not there to receive it ([ConfigListenerService]); "Sync with
 * phone" looks there. (Not the watch face: one can be chosen on the watch as well, and the watch does not keep when.)
 */
internal object PhoneItems {
    suspend fun pull(context: Context) {
        if (!PlayServices.available(context)) return
        runCatching {
            val designs = mutableListOf<Pair<String, Long>>(); val weathers = mutableListOf<String>()
            val items = Wearable.getDataClient(context).dataItems.await()
            try {
                for (i in items) when (i.uri.path) {
                    FaceDesign.PATH -> DataMapItem.fromDataItem(i).dataMap.let { m -> m.getString(FaceDesign.KEY)?.let { designs += it to m.getLong(FaceDesign.KEY_AT) } }
                    WatchWeather.PATH -> DataMapItem.fromDataItem(i).dataMap.getString(WatchWeather.KEY)?.let { weathers += it }
                }
            } finally { items.release() }
            if (keepNewer(context, designs, weathers)) StatusPublisher.publish(context)
        }.onFailure { Log.w("NoorConfig", "nothing more from the phone", it) }
    }

    /**
     * Keeps the latest of the [designs] (each with the time the phone sent it) and of the [weathers], each only when it is
     * later than what the watch has: nothing older comes back, not from a phone used before either. True: something was.
     */
    fun keepNewer(context: Context, designs: List<Pair<String, Long>>, weathers: List<String>): Boolean {
        val weather = weathers.mapNotNull { t -> WatchWeather.decode(t)?.let { t to it.sentAt } }.maxByOrNull { it.second }
        val newWeather = weather != null && WatchWeatherStore.save(context, weather.first, ifLater = true)
        if (newWeather) WeatherSurfaces.refresh(context)
        val design = designs.maxByOrNull { it.second }
        return (design != null && StudioStore.save(context, design.first, design.second, ifLater = true)) || newWeather
    }
}
