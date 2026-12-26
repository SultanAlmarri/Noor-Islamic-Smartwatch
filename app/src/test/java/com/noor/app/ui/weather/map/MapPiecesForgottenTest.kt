package com.noor.app.ui.weather.map

import androidx.test.core.app.ApplicationProvider
import com.noor.app.NoorApplication
import com.noor.app.weather.WeatherGlance
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * (26 December 2026) Real weather turned off deletes what the weather map kept on the phone (docs/PRIVACY.md): the ground map's pieces, which
 * MapLibre keeps for good (up to 50 MB), and the weather's pictures and lists on it. They stayed. One test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = NoorApplication::class)
class MapPiecesForgottenTest {
    @Test fun realWeatherOffDeletesTheMapsPieces() {
        val app = ApplicationProvider.getApplicationContext<NoorApplication>()
        fun put(dir: File, name: String) = File(dir.apply { mkdirs() }, name).apply { writeText("x") }
        val tiles = File(app.cacheDir, "map-tiles"); val lists = File(app.cacheDir, "map-lists")
        var emptied = 0; val real = MapPieces.emptyStore
        MapPieces.emptyStore = { emptied++ }
        fun off() = runBlocking { WeatherGlance.setRealWeather(app, false).join() }
        try {
            runBlocking { app.container.settings.setRealWeather(true) }
            // (Never a map on this phone: the library is not even started.)
            off(); assertEquals("MapLibre's store emptied without one", 0, emptied)

            runBlocking { app.container.settings.setRealWeather(true) }
            val tile = put(tiles, "0a1b").apply { setLastModified(System.currentTimeMillis() + 3_600_000) }
            val list = put(lists, "yr-temperature.json"); val notBefore = put(lists, "refuse"); put(app.filesDir, MapPieces.STORE)
            off()
            assertEquals("kept with Real weather off", emptyList<String>(), listOf(tile, list).filter { it.exists() }.map { it.name } + (if (emptied == 1) emptyList() else listOf("MapLibre's store ($emptied)")))
            assertEquals("Open-Meteo's own \"not before\" stays", true, notBefore.exists())
        } finally { MapPieces.emptyStore = real }
    }
}
