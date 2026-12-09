package com.noor.wear.weather

import android.content.ComponentName
import android.content.Context
import androidx.wear.tiles.TileService
import androidx.wear.watchface.complications.datasource.ComplicationDataSourceUpdateRequester
import com.noor.wear.complication.WeatherComplicationService
import com.noor.wear.tile.WeatherTileService

/** (0.36 glance) The weather complication and tile asked to redraw (a new snapshot from the phone). */
object WeatherSurfaces {
    fun refresh(context: Context) {
        runCatching { ComplicationDataSourceUpdateRequester.create(context, ComponentName(context, WeatherComplicationService::class.java)).requestUpdateAll() }
        runCatching { TileService.getUpdater(context).requestUpdate(WeatherTileService::class.java) }
    }
}
