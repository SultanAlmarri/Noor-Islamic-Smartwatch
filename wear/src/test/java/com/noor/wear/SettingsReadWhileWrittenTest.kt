package com.noor.wear

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.wear.data.PlayServices
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.util.concurrent.atomic.AtomicBoolean

/**
 * (25 December 2026) The watch's settings are there at every moment, also in that of a write. DataStore 1.1.7 puts the new
 * file in the old one's place by taking the old one away first (Files.move without ATOMIC_MOVE), and gives who reads just then
 * the empty default: the watch seemed not set up, for a tile, a complication, or the Adhan's alarms, which are then all taken
 * away.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class SettingsReadWhileWrittenTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)

    @Before fun start() {
        PlayServices.forget()
        // (The settings' store keeps the first test's file, which Robolectric clears away some time after that test.)
        val delegate = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, null)
    }

    @Suppress("UNCHECKED_CAST")
    private fun store(): DataStore<Preferences> = Class.forName("com.noor.wear.data.ConfigRepositoryKt").declaredMethods
        .first { it.returnType == DataStore::class.java && it.parameterTypes.contentEquals(arrayOf(Context::class.java)) }
        .apply { isAccessible = true }.invoke(null, app) as DataStore<Preferences>

    @Test fun theSettingsAreThereWhileSomethingIsWritten() = runBlocking {
        app.config.saveSetup(LocalSetup(dubai, alertsOn = true))
        assertNotNull("set up", app.config.current())
        val done = AtomicBoolean(false)
        val readers = List(3) {
            async(Dispatchers.Default) {
                var reads = 0; var missing = 0
                while (!done.get()) { reads++; if (app.config.current() == null) missing++ }
                reads to missing
            }
        }
        launch(Dispatchers.Default) {
            val key = longPreferencesKey("something_else")
            val until = System.nanoTime() + 20_000_000_000L; var n = 0L
            while (n < 6_000 && System.nanoTime() < until) store().edit { it[key] = ++n }
            println("SettingsReadWhileWritten: $n writes")
            done.set(true)
        }
        val seen = readers.awaitAll()
        println("SettingsReadWhileWritten: $seen")
        assertEquals("not set up, seen in ${seen.sumOf { it.first }} looks", 0, seen.sumOf { it.second })
    }
}
