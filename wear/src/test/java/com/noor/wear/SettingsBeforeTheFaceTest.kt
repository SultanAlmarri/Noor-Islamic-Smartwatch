package com.noor.wear

import android.net.Uri
import com.google.android.gms.wearable.DataEvent
import com.google.android.gms.wearable.DataItem
import com.google.android.gms.wearable.DataItemAsset
import com.google.android.gms.wearable.DataMap
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.prayer.WatchFaces
import com.noor.wear.data.ConfigListenerService
import com.noor.wear.data.ConfigRepository
import com.noor.wear.data.PlayServices
import com.noor.wear.facepush.FacePush
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import kotlin.concurrent.thread

/**
 * (26 December 2026) The phone's settings and its choice of a watch face arrive together (the watch was out of reach while
 * both were changed). The settings are kept first: until then the face was put on before them, which may take half a
 * minute, and for so long the watch showed, and would have called, the times of the place before; ended in between, it had
 * not kept them at all until Minhad was next opened on it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class SettingsBeforeTheFaceTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp

    private class Item(private val path: String, private val map: DataMap) : DataItem {
        override fun getUri(): Uri = Uri.parse("wear://phone$path")
        override fun getData(): ByteArray = map.toByteArray()
        override fun setData(d: ByteArray?): DataItem = this
        override fun getAssets(): Map<String, DataItemAsset> = emptyMap()
        override fun freeze(): DataItem = this
        override fun isDataValid() = true
    }
    private class Changed(private val item: DataItem) : DataEvent {
        override fun getType() = DataEvent.TYPE_CHANGED
        override fun getDataItem() = item
        override fun freeze(): DataEvent = this
        override fun isDataValid() = true
    }
    private fun arrived(vararg items: Pair<String, DataMap>) = ArrivedEvents.of(items.map { (path, map) -> Changed(Item(path, map)) })

    @Test fun theSettingsAreKeptWhileTheFaceIsStillPutOn() {
        PlayServices.forget()
        val london = SetupPlace(GeoPoint(51.5074, -0.1278, 11.0), "Europe/London", "London", "لندن", "GB", "GB-LND", fromGps = false)
        val settings = LocalSetup(london, language = "en").toConfig(System.currentTimeMillis(), ZoneId.of("Europe/London"), true) { null }!!.encode()
        val events = arrived(
            WatchFaces.PATH to DataMap().apply { putString(WatchFaces.KEY, WatchFaces.DEFAULT.id); putLong(WatchFaces.KEY_AT, 1L) },
            WatchConfig.PATH to DataMap().apply { putString(ConfigRepository.KEY_CONFIG, settings) },
        )
        assertEquals("both are in it", listOf(WatchFaces.PATH, WatchConfig.PATH), events.map { it.dataItem.uri.path })
        // A face is being put on already (an update of Minhad brings its own): the one that arrives waits for it.
        val installing = FacePush::class.java.getDeclaredField("installing").apply { isAccessible = true }.get(null) as Mutex
        runBlocking { installing.lock() }
        val service = Robolectric.buildService(ConfigListenerService::class.java).get()
        var broke: Throwable? = null
        val listener = thread { try { service.onDataChanged(events) } catch (e: Throwable) { broke = e } }
        try {
            val until = System.nanoTime() + 10_000_000_000L
            var place: String? = null
            while (place == null && broke == null && System.nanoTime() < until) { place = runBlocking { app.config.current()?.placeEn }; Thread.sleep(30) }
            assertNull("taken without an error: ${broke?.stackTraceToString()}", broke)
            assertEquals("the settings are kept while the face waits", "London", place)
            assertTrue("the face still waits (else this shows nothing)", listener.isAlive)
        } finally { installing.unlock(); listener.join(20_000) }
        assertNull("and the rest too: ${broke?.stackTraceToString()}", broke)
        assertEquals("the face is the one asked for", WatchFaces.DEFAULT.id, app.getSharedPreferences("noor_face", 0).getString("chosen", null) ?: WatchFaces.DEFAULT.id)
    }
}
