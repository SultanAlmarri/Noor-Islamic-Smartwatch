package com.noor.wear

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import androidx.wear.watchface.complications.data.ComplicationType
import androidx.wear.watchface.complications.datasource.ComplicationRequest
import com.noor.alerts.AdhanService
import com.noor.alerts.AlertScheduler
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.WatchConfig
import com.noor.prayer.dhikr.TasbihState
import com.noor.shared.settingsStoreIn
import com.noor.wear.alert.WatchAdhanActivity
import com.noor.wear.complication.NextPrayerComplicationService
import com.noor.wear.complication.TasbihComplicationService
import com.noor.wear.data.PlayServices
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
import com.noor.wear.ui.Progress
import com.noor.wear.ui.WearViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * (25 December 2026) The watch's settings or its counter cannot be read from the disk for a moment (an IOException of
 * DataStore's). Until 0.37 the exception ended the app wherever it was read without a catch: under the Adhan's own screen,
 * the Adhan with it; under Minhad Studio's face; for a complication. Now what is only shown comes from the copy kept with
 * the alarms, and is asked for again; what is written after a reading is not written, and the counter shows no 0 that a tap
 * would write over the day's count.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class ReadErrorTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
    private val keyConfig = stringPreferencesKey("config")
    private val keyCount = stringPreferencesKey("state")
    private lateinit var settings: Unreadable
    private lateinit var counter: Unreadable

    /** A store whose readings fail while [broken]. Its writings do not: one that should not have been made is seen. */
    private class Unreadable(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        @Volatile var broken = false
        val writes = AtomicInteger()
        override val data: Flow<Preferences> = flow { if (broken) throw IOException("the disk does not answer (test)"); emitAll(real.data) }
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences { writes.incrementAndGet(); return real.updateData(transform) }
    }

    private fun instead(holder: String, field: String, name: String): Unreadable {
        val file = File(app.filesDir, "read-error/$name.preferences_pb").apply { parentFile!!.mkdirs() }
        val store = Unreadable(settingsStoreIn(scope = scope) { file })
        val delegate = Class.forName(holder).getDeclaredField(field).apply { isAccessible = true }.get(null)!!
        delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, store)
        return store
    }

    private val playing get() = AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null).let {
        @Suppress("UNCHECKED_CAST") (it as MutableStateFlow<AdhanService.Playing?>)
    }

    @Before fun start() {
        PlayServices.forget()
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == factory }.forEach { it.isAccessible = true; it.set(null, null) }
        settings = instead("com.noor.wear.data.ConfigRepositoryKt", "store${'$'}delegate", "noor_watch")
        counter = instead("com.noor.wear.data.TasbihRepositoryKt", "tasbihStore${'$'}delegate", "noor_tasbih")
    }

    @After fun end() {
        playing.value = null
        scope.cancel()
        for ((holder, field) in listOf("ConfigRepositoryKt" to "store${'$'}delegate", "TasbihRepositoryKt" to "tasbihStore${'$'}delegate")) {
            val delegate = Class.forName("com.noor.wear.data.$holder").getDeclaredField(field).apply { isAccessible = true }.get(null)!!
            delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, null)
        }
        PlayServices.forget()
    }

    private fun config(place: SetupPlace = dubai) = LocalSetup(place, language = "en", alertsOn = true)
        .toConfig(System.currentTimeMillis(), ZoneId.of(place.zoneId), false) { app.timetables.get(it) }!!

    /** The phone's settings are stored, and their copy is with the alarms, as after any arming. */
    private fun wasSetUp(): WatchConfig {
        val c = config()
        runBlocking { settings.edit { it[keyConfig] = c.encode() } }
        val store = Class.forName("com.noor.alerts.AlertStore")
        store.getMethod("saveSnapshot", Context::class.java, WatchConfig::class.java).invoke(store.getField("INSTANCE").get(null), app, c)
        assertNotNull(AlertScheduler.lockedConfig(app))
        settings.writes.set(0)
        return c
    }

    private fun counted(n: Int): TasbihState {
        var s = TasbihState()
        repeat(n) { s = s.increment(LocalDate.now(ZoneId.of("Asia/Dubai"))).first }
        runBlocking { counter.edit { it[keyCount] = s.encode() } }
        counter.writes.set(0)
        return s
    }

    private fun stored(store: Unreadable, key: Preferences.Key<String>): String? { store.broken = false; return runBlocking { store.data.first()[key] } }

    private fun waitFor(seconds: Int, what: () -> Boolean): Boolean {
        val until = System.nanoTime() + seconds * 1_000_000_000L
        while (System.nanoTime() < until) {
            // (The looper's clock goes on with the real one: what waits, waits on it.)
            shadowOf(Looper.getMainLooper()).idleFor(40, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(48)
            if (what()) return true
            Thread.sleep(30)
        }
        return what()
    }

    private fun words(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    /** The Adhan sounds in this process: its screen must stand, with its Stop, in the watch's language. */
    @Test fun theAdhansScreenStands() {
        wasSetUp(); settings.broken = true
        playing.value = AdhanService.Playing("Maghrib", "Dubai", System.currentTimeMillis(), prayer = Prayer.MAGHRIB)
        ActivityScenario.launch<WatchAdhanActivity>(Intent(app, WatchAdhanActivity::class.java)).use { s ->
            assertTrue("Stop is there: ${words()}", waitFor(10) { "Stop" in words() })
            assertTrue("and the prayer: ${words()}", words().any { "Maghrib" in it })
            s.onActivity { assertFalse(it.isFinishing) }
            assertNotNull("the Adhan goes on", AdhanService.nowPlaying.value)
        }
    }

    @Test fun whatIsShownComesFromTheAlarmsCopy() {
        val c = wasSetUp(); settings.broken = true; counter.broken = true
        assertEquals(c.encode(), runBlocking { app.config.current() }?.encode())
        val next = Robolectric.buildService(NextPrayerComplicationService::class.java).create().get()
        assertNotNull(runBlocking { next.onComplicationRequest(ComplicationRequest(7, ComplicationType.SHORT_TEXT, false)) })
        val tasbih = Robolectric.buildService(TasbihComplicationService::class.java).create().get()
        assertNotNull(runBlocking { tasbih.onComplicationRequest(ComplicationRequest(8, ComplicationType.SHORT_TEXT, false)) })
        assertEquals("shown only, nothing written", 0, settings.writes.get() + counter.writes.get())
    }

    /** The tile and the complication show the last count known, not 0. */
    @Test fun theLastCountKnownIsShown() {
        val s = counted(23)
        assertEquals(s, runBlocking { app.tasbih.current() })
        counter.broken = true
        assertEquals(s, runBlocking { app.tasbih.current() })
    }

    /** Who stays (Minhad Studio's face, an open screen) has the settings themselves again once they can be read. */
    @Test fun whoStaysGetsTheSettingsOnceTheyCanBeRead() {
        val c = wasSetUp(); settings.broken = true
        val seen = CopyOnWriteArrayList<WatchConfig?>()
        val reader = scope.launch { app.config.config.collect { seen += it } }
        assertTrue("the copy first", waitFor(5) { seen.isNotEmpty() })
        assertEquals(c.placeEn, seen.first()?.placeEn)
        settings.broken = false
        val london = SetupPlace(GeoPoint(51.5074, -0.1278, 11.0), "Europe/London", "London", "لندن", "GB", "GB-LND", fromGps = false)
        runBlocking { settings.edit { it[keyConfig] = config(london).encode() } }
        assertTrue("then the settings: ${seen.map { it?.placeEn }}", waitFor(10) { seen.last()?.placeEn == "London" })
        reader.cancel()
    }

    /** What reads and then writes: the phone's settings arriving, and the watch's own looked at again. */
    @Test fun nothingIsWrittenAfterAFailedReading() {
        val c = wasSetUp(); settings.broken = true
        assertFalse(runBlocking { app.config.save(c.copy(placeEn = "Elsewhere").encode()) })
        runBlocking { app.config.refreshLocal(force = true) }
        assertEquals(0, settings.writes.get())
        // (The phone is not told of settings that were not read.)
        assertTrue(runCatching { runBlocking { app.config.receivedAt.first() } }.exceptionOrNull() is IOException)
        assertEquals(c.encode(), stored(settings, keyConfig))
        assertTrue("and once they can be read, they are saved", runBlocking { app.config.save(c.copy(placeEn = "Elsewhere").encode()) })
    }

    /** The app opened at the counter with neither to be read: it stands, "Sync now" says it failed, and the count comes when it can. */
    @Test fun theCounterWaitsForTheCount() {
        wasSetUp(); val s = counted(23); settings.broken = true; counter.broken = true
        ActivityScenario.launch<MainActivity>(MainActivity.intent(app, Dest.TASBIH)).use { scenario ->
            lateinit var vm: WearViewModel
            scenario.onActivity { vm = ViewModelProvider(it)[WearViewModel::class.java] }
            waitFor(2) { false }
            assertNull("no count is shown that was not read", vm.tasbih.value)
            repeat(3) { rule.onRoot().performClick() }
            scenario.onActivity { vm.requestSync() }
            assertTrue("Sync now: ${vm.sync.value}", waitFor(10) { vm.sync.value == Progress.FAILED })
            assertEquals("nothing written", 0, counter.writes.get())
            counter.broken = false; settings.broken = false
            assertTrue("the count, once it can be read", waitFor(40) { vm.tasbih.value == s })
        }
        assertEquals(s.encode(), stored(counter, keyCount))
    }

    /**
     * The counter's options open, the app ended by Android meanwhile and opened there again (its saved state), the count not
     * read: a phrase chosen now was written over the day's count, from an empty counter.
     */
    @Test fun theDaysCountIsNotWrittenOver() {
        // (The options' first row; the counter has no such words.)
        fun options() = words().any { "33 + 33" in it }
        wasSetUp(); val s = counted(23)
        val first = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intent(app, Dest.TASBIH)).setup()
        assertTrue("the counter: ${words()}", waitFor(15) { "23" in words() })
        rule.onNodeWithContentDescription(app.getString(R.string.tasbih_options)).performClick()
        assertTrue("the options: ${words()}", waitFor(10) { options() })
        val kept = Bundle()
        first.saveInstanceState(kept).pause().stop().destroy()
        counter.writes.set(0); counter.broken = true
        val again = Robolectric.buildActivity(MainActivity::class.java, MainActivity.intent(app, Dest.TASBIH)).setup(kept)
        waitFor(3) { false }
        // (Whatever is drawn, every phrase on it is tapped.)
        repeat(2) {
            val n = rule.onAllNodesWithText("SubhanAllah", useUnmergedTree = true)
            if (n.fetchSemanticsNodes().isNotEmpty()) n[0].performClick()
            waitFor(1) { false }
        }
        assertEquals("nothing written", 0, counter.writes.get())
        counter.broken = false
        assertTrue("the options, once the count is read: ${words()}", waitFor(40) { options() })
        assertEquals(s.encode(), stored(counter, keyCount))
        again.pause().stop().destroy()
    }
}
