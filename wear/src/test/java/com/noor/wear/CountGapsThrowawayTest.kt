package com.noor.wear

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.noor.shared.settingsStoreIn
import java.io.File
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test

@org.junit.runner.RunWith(org.robolectric.RobolectricTestRunner::class)
@org.robolectric.annotation.Config(sdk = [34], application = android.app.Application::class)
class CountGapsThrowawayTest {
    private fun count(name: String, store: DataStore<Preferences>): Int = runBlocking {
        val kept = stringPreferencesKey("config"); val other = longPreferencesKey("other")
        store.edit { it[kept] = "Dubai" }
        val done = AtomicBoolean(false)
        val readers = List(3) { async(Dispatchers.Default) {
            var reads = 0; var empty = 0; var thrown = 0
            while (!done.get()) { reads++; try { if (store.data.first()[kept] == null) empty++ } catch (e: java.io.IOException) { thrown++ } }
            Triple(reads, empty, thrown)
        } }
        var writes = 0; var failed = 0
        launch(Dispatchers.Default) {
            val until = System.nanoTime() + 40_000_000_000L
            while (writes < 6_000 && System.nanoTime() < until) try { store.edit { it[other] = writes.toLong() }; writes++ } catch (e: java.io.IOException) { failed++ }
            done.set(true)
        }
        val seen = readers.awaitAll()
        println("COUNT $name: $writes writes ($failed failed), ${seen.sumOf { it.first }} reads, ${seen.sumOf { it.second }} empty, ${seen.sumOf { it.third }} exceptions; still there: ${store.data.first()[kept]}")
        seen.sumOf { it.second + it.third } + failed
    }
    private fun file(n: String) = File.createTempFile("gaps", "").let { it.delete(); it.mkdirs(); File(it, "$n.preferences_pb") }

    @Test fun oldStorage() { val f = file("old"); assertEquals(0, count("old", PreferenceDataStoreFactory.create { f })) }
    @Test fun newStorage() { val f = file("new"); assertEquals(0, count("new", settingsStoreIn { f })) }
}
