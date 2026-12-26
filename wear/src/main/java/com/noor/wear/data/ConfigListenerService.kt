package com.noor.wear.data

import com.google.android.gms.wearable.ChannelClient
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataEventBuffer
import com.google.android.gms.wearable.DataMapItem
import com.google.android.gms.wearable.WearableListenerService
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchFaces
import com.noor.wear.facepush.FacePush
import kotlinx.coroutines.withTimeoutOrNull
import com.noor.wear.NoorWearApp
import kotlinx.coroutines.runBlocking

/** Woken by the system when the phone publishes a new configuration, or a watch face chosen in its editor. */
class ConfigListenerService : WearableListenerService() {
    override fun onDataChanged(events: DataEventBuffer) {
        // (26 December 2026) The settings first, then the rest: a face takes up to half a minute to put on, and for so long
        // the watch kept the place and the alarms from before when both arrived together.
        // Freeze the events before the buffer is released; the work is tiny (a few hundred bytes to DataStore).
        val settings = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WatchConfig.PATH }
            .mapNotNull { DataMapItem.fromDataItem(it.dataItem).dataMap.getString(ConfigRepository.KEY_CONFIG) }.lastOrNull()
        if (settings != null) runBlocking { (application as NoorWearApp).config.save(settings) }
        // 0.9.8: the face chosen in the phone's editor. The watch replaces Noor's face in place, then reports back.
        val face = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == WatchFaces.PATH }
            .mapNotNull { DataMapItem.fromDataItem(it.dataItem).dataMap.getString(WatchFaces.KEY) }.lastOrNull()
        if (face != null && WatchFaces.parse(face) != null) runBlocking {
            withTimeoutOrNull(30_000) { FacePush(this@ConfigListenerService).choose(face) }
            StatusPublisher.publish(this@ConfigListenerService)
        }
        // 0.18: a Minhad Studio design from the phone's editor. The studio face redraws with it at once.
        val studio = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == com.noor.prayer.face.FaceDesign.PATH }
            .mapNotNull { DataMapItem.fromDataItem(it.dataItem).dataMap.let { m -> m.getString(com.noor.prayer.face.FaceDesign.KEY)?.let { d -> d to m.getLong(com.noor.prayer.face.FaceDesign.KEY_AT) } } }
            .lastOrNull()
        if (studio != null && com.noor.wear.studio.StudioStore.save(this, studio.first, studio.second)) runBlocking {
            StatusPublisher.publish(this@ConfigListenerService)
        }
        // (0.36 glance) The weather the phone sends (its own item: WatchWeather.PATH): kept, and its complication and tile redrawn.
        val weather = events.filter { it.type == DataEvent.TYPE_CHANGED && it.dataItem.uri.path == com.noor.prayer.WatchWeather.PATH }
            .mapNotNull { DataMapItem.fromDataItem(it.dataItem).dataMap.getString(com.noor.prayer.WatchWeather.KEY) }.lastOrNull()
        if (weather != null && com.noor.wear.weather.WatchWeatherStore.save(this, weather)) com.noor.wear.weather.WeatherSurfaces.refresh(this)
    }

    /**
     * The phone sends a full Adhan or an imported sound for a prayer that alerts on the watch; or (0.35) a newer watch
     * app, which the watch checks and installs (update/ApkUpdate.kt).
     */
    override fun onChannelOpened(channel: ChannelClient.Channel) {
        if (channel.path.startsWith(com.noor.prayer.WatchUpdate.PATH_PREFIX)) {
            if (com.noor.wear.update.ApkUpdate.receive(this, channel)) runBlocking { StatusPublisher.publish(this@ConfigListenerService) }
            return
        }
        if (!channel.path.startsWith(ReceivedSounds.PATH_PREFIX)) return
        if (ReceivedSounds.receive(this, channel)) runBlocking { StatusPublisher.publish(this@ConfigListenerService) }
    }
}
