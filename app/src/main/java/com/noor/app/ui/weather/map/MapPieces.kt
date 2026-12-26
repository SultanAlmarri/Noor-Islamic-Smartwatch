package com.noor.app.ui.weather.map

import android.content.Context
import android.util.Log
import com.noor.app.weather.RadarSources
import com.noor.app.weather.WorldTiles
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import org.maplibre.android.MapLibre
import org.maplibre.android.offline.OfflineManager
import java.io.File
import kotlin.coroutines.resume

/**
 * (26 December 2026) What the weather map keeps on the phone so as not to fetch it again: the ground map's pieces, in MapLibre's own
 * store (up to 50 MB, its default; OpenFreeMap lets a piece be kept for years), and the weather's pictures and lists on it
 * ([TileStore], [WorldTiles]). Real weather turned off: all of it goes, as docs/PRIVACY.md says.
 */
internal object MapPieces {
    /** MapLibre's store, in the app's files (the backup rules leave it out by this name). */
    const val STORE = "mbgl-offline.db"

    /** Empties MapLibre's store. (Another one in a test: the library's native part does not run there.) */
    @Volatile internal var emptyStore: suspend (Context) -> Unit = { emptyMapLibre(it) }

    suspend fun forget(context: Context) {
        val app = context.applicationContext
        val drawn = withContext(Dispatchers.IO) {
            // (Kept by an earlier run of the app too, when no map was opened in this one. The folder holds more than the map's lists:
            // Open-Meteo's own "not before", which stays.)
            TileStore.init(app); TileStore.clear()
            WorldTiles.clear(); File(app.cacheDir, "map-lists").listFiles()?.filter { it.name.startsWith("yr-") }?.forEach { it.delete() }
            RadarSources.clear()
            File(app.filesDir, STORE).exists()
        }
        if (drawn) emptyStore(app)
    }

    private suspend fun emptyMapLibre(app: Context) = withContext(Dispatchers.Main) {
        MapLibre.getInstance(app)
        suspendCancellableCoroutine { c ->
            OfflineManager.getInstance(app).clearAmbientCache(object : OfflineManager.FileSourceCallback {
                override fun onSuccess() { if (c.isActive) c.resume(Unit) }
                override fun onError(message: String) { Log.w("NoorMap", "the map's pieces were not deleted: $message"); if (c.isActive) c.resume(Unit) }
            })
        }
    }
}
