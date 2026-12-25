package com.noor.app.data

import android.app.Application
import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.byteArrayPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import com.noor.shared.settingsStoreIn
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.job
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.io.File

/**
 * (25 December 2026) Minhad's settings files stay the ones they were: what every release until 0.37 wrote (androidx's own
 * storage) is read by [settingsStoreIn], what it writes is read by those releases, byte for byte the same.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class SettingsStoreFileTest {
    @get:Rule val dir = TemporaryFolder()

    private val text = stringPreferencesKey("alerts_v1"); private val place = stringPreferencesKey("last_place")
    private val yes = booleanPreferencesKey("onboarding_done"); private val count = intPreferencesKey("hijri_adjust")
    private val at = longPreferencesKey("last_fixed_at"); private val lat = doublePreferencesKey("last_lat")
    private val share = floatPreferencesKey("share"); private val few = stringSetPreferencesKey("few"); private val raw = byteArrayPreferencesKey("raw")

    private fun released(scope: CoroutineScope, file: File) = PreferenceDataStoreFactory.create(scope = scope) { file }
    private fun now(scope: CoroutineScope, file: File) = settingsStoreIn(scope = scope) { file }

    /** Opens [file] with [store], does [work], and closes it (one instance at a time for each file). */
    private fun <T> with(file: File, store: (CoroutineScope, File) -> DataStore<Preferences>, work: suspend (DataStore<Preferences>) -> T): T = runBlocking {
        val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        try { work(store(scope, file)) } finally { scope.coroutineContext.job.cancelAndJoin() }
    }

    private suspend fun fill(s: DataStore<Preferences>) {
        s.edit { it[text] = "{\"enabled\":true,\"أذان\":\"مكة ١٤٤٨\"}"; it[place] = "دبي"; it[yes] = true; it[count] = -1; it[at] = 1_798_187_000_123L
            it[lat] = 25.2048; it[share] = 0.5f; it[few] = setOf("fajr", "isha"); it[raw] = byteArrayOf(0, 1, -1) }
        s.edit { it[count] = 1; it[place] = "Dubai" }
    }
    private fun told(p: Preferences) = listOf(p[text], p[place], p[yes], p[count], p[at], p[lat], p[share], p[few], p[raw]?.toList(), p.asMap().size)
    private val expected = listOf<Any?>("{\"enabled\":true,\"أذان\":\"مكة ١٤٤٨\"}", "Dubai", true, 1, 1_798_187_000_123L, 25.2048, 0.5f, setOf("fajr", "isha"), listOf<Byte>(0, 1, -1), 9)

    @Test fun aReleasedVersionsFileIsReadAndWrittenOn() {
        val f = File(dir.root, "a/noor_settings.preferences_pb")
        with(f, ::released) { fill(it) }
        val before = f.readBytes()
        assertEquals(expected, with(f, ::now) { told(it.data.first()) })
        assertArrayEquals("reading changes nothing", before, f.readBytes())
        with(f, ::now) { s -> s.edit { it[count] = 2 } }
        assertEquals(listOf("noor_settings.preferences_pb"), f.parentFile!!.list()!!.toList())
        // And the released version reads it again (a phone that goes back).
        assertEquals(expected.toMutableList().also { it[3] = 2 }, with(f, ::released) { told(it.data.first()) })
    }

    @Test fun theSameSettingsAreTheSameBytes() {
        val a = File(dir.root, "a/x.preferences_pb"); val b = File(dir.root, "b/x.preferences_pb")
        with(a, ::released) { fill(it) }; with(b, ::now) { fill(it) }
        assertArrayEquals(a.readBytes(), b.readBytes())
    }

    @Test fun noFileIsAnEmptyStoreAndADamagedOneIsReplaced() {
        val none = File(dir.root, "c/x.preferences_pb")
        assertEquals(emptyPreferences(), with(none, ::now) { it.data.first() })
        val damaged = File(dir.root, "d.preferences_pb").apply { writeBytes(ByteArray(64) { -1 }) }
        val handler = ReplaceFileCorruptionHandler { emptyPreferences() }
        assertEquals(emptyPreferences(), with(damaged, { scope, f -> settingsStoreIn(handler, scope) { f } }) { it.data.first() })
        with(damaged, { scope, f -> settingsStoreIn(handler, scope) { f } }) { s -> s.edit { it[yes] = true } }
        assertEquals(true, with(damaged, ::released) { it.data.first()[yes] })
    }

    /** What a write cut short by the phone's end leaves behind ("x.tmp") is neither read nor in the way. */
    @Test fun aWriteCutShortLeavesTheSettingsAsTheyWere() {
        val f = File(dir.root, "e.preferences_pb")
        with(f, ::released) { fill(it) }
        File(dir.root, "e.preferences_pb.tmp").writeBytes(ByteArray(5_000) { 7 })
        assertEquals(expected, with(f, ::now) { told(it.data.first()) })
        with(f, ::now) { s -> s.edit { it[count] = 3 } }
        assertEquals(expected.toMutableList().also { it[3] = 3 }, with(f, ::released) { told(it.data.first()) })
    }
}
