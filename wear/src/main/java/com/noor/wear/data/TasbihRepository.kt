package com.noor.wear.data

import android.content.ComponentName
import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.noor.prayer.dhikr.TasbihState
import com.noor.wear.complication.TasbihComplicationService
import com.noor.wear.tile.ToolsTileService
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withContext
import java.io.IOException

private val Context.tasbihStore by com.noor.shared.settingsStore("noor_tasbih")

/** The dhikr counter, kept on the watch only (it never leaves the device). */
class TasbihRepository(private val context: Context) {
    private val key = stringPreferencesKey("state")

    /** The last count read. */
    @Volatile private var known: TasbihState? = null
    private val stored: Flow<TasbihState> = flow { emitAll(context.tasbihStore.data) }.map { TasbihState.decode(it[key]) }.onEach { known = it }

    /**
     * For the counter. (25 December 2026) A count that cannot be read is asked for again ([readAgain]) and nothing stands in
     * for it: the counter goes on from what it is given, and a tap on a 0 would be written over the day's count.
     */
    val state: Flow<TasbihState> = stored.readAgain()

    /** For the tile and the complication, which only show it: when it cannot be read, the last count known, else none. */
    suspend fun current(): TasbihState = try { stored.first() } catch (e: IOException) { known ?: TasbihState() }

    /**
     * (26 December 2026) Seen through whatever becomes of the screen it was counted on, as the settings are: a count still
     * waiting for the disk when the counter was closed ended with it, and the last beads were gone.
     */
    suspend fun save(s: TasbihState) {
        withContext(NonCancellable) { context.tasbihStore.edit { it[key] = s.encode() } }
    }

    /** Tells the tasbih complication and the tools tile to show the new day total (called when leaving the counter). */
    fun refreshSurfaces() {
        runCatching {
            ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, TasbihComplicationService::class.java)).requestUpdateAll()
        }
        runCatching { TileService.getUpdater(context).requestUpdate(ToolsTileService::class.java) }
    }
}
