package com.noor.wear

import android.content.Context
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.noor.alerts.AdhanService
import com.noor.alerts.AlertScheduler
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.dhikr.TasbihState
import com.noor.shared.settingsStoreIn
import com.noor.wear.data.ConfigSource
import com.noor.wear.data.PlayServices
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
import com.noor.wear.ui.WearViewModel
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowToast
import java.io.File
import java.io.IOException
import java.time.LocalDate
import java.time.ZoneId
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.atomic.AtomicInteger

/**
 * (25 December 2026) The watch's storage is full, or does not take what is written (an IOException of DataStore's). Until
 * 0.37 every choice and every count was written without a catch: the exception ended the app, and an Adhan sounding in the
 * same process with it. Now what was there before stays on the screen, and a line says that it was not saved.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WriteErrorTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)
    private val london = SetupPlace(GeoPoint(51.5074, -0.1278, 11.0), "Europe/London", "London", "لندن", "GB", "GB-LND", fromGps = false)
    private val keyConfig = stringPreferencesKey("config")
    private val keyCount = stringPreferencesKey("state")
    private val stores = listOf("com.noor.wear.data.ConfigRepositoryKt" to "store", "com.noor.wear.data.TasbihRepositoryKt" to "tasbihStore", "com.noor.wear.ui.WearViewModelKt" to "wearPrefs")
    private lateinit var settings: Disk
    private lateinit var counter: Disk
    private lateinit var choices: Disk

    /** What nobody caught: on a watch each of these ends the process. */
    private val crashes = CopyOnWriteArrayList<Throwable>()
    private var handler: Thread.UncaughtExceptionHandler? = null

    /**
     * A store on a disk that takes nothing while [full], and gives nothing while [broken]. With a [gate] what is written
     * waits before it; of those the ones in [refuse] (the first is 1) are not taken.
     */
    private class Disk(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        @Volatile var full = false
        @Volatile var broken = false
        @Volatile var gate: CompletableDeferred<Unit>? = null
        @Volatile var refuse = emptySet<Int>()
        private val asked = AtomicInteger()
        override val data: Flow<Preferences> = flow { if (broken) throw IOException("the disk does not answer (test)"); emitAll(real.data) }
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            val n = gate?.let { asked.incrementAndGet().also { _ -> it.await() } }
            if (full || n in refuse) throw IOException("write failed: ENOSPC (No space left on device) (test)")
            return real.updateData(transform)
        }
    }

    private fun delegate(holder: String, name: String): Any = Class.forName(holder).getDeclaredField("$name${'$'}delegate").apply { isAccessible = true }.get(null)!!
    private fun put(delegate: Any, store: DataStore<Preferences>?) = delegate.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(delegate, store)

    private val playing get() = AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null).let {
        @Suppress("UNCHECKED_CAST") (it as MutableStateFlow<AdhanService.Playing?>)
    }

    @Before fun start() {
        handler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> crashes += e }
        ShadowToast.reset()
        PlayServices.forget()
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == factory }.forEach { it.isAccessible = true; it.set(null, null) }
        val disks = stores.map { (holder, name) ->
            val file = File(app.filesDir, "write-error/$name.preferences_pb").apply { parentFile!!.mkdirs() }
            Disk(settingsStoreIn(scope = scope) { file }).also { put(delegate(holder, name), it) }
        }
        settings = disks[0]; counter = disks[1]; choices = disks[2]
    }

    @After fun end() {
        playing.value = null
        scope.cancel()
        for ((holder, name) in stores) put(delegate(holder, name), null)
        PlayServices.forget()
        Thread.setDefaultUncaughtExceptionHandler(handler)
    }

    /** The watch set up on its own for Dubai, in [language], its alarms with it; and an Adhan is sounding. */
    private fun wasSetUp(language: String = "en") {
        runBlocking { app.config.saveSetup(LocalSetup(dubai, language = language, alertsOn = true)) }
        assertEquals("Dubai", AlertScheduler.lockedConfig(app)?.placeEn)
        playing.value = AdhanService.Playing("Maghrib", "Dubai", System.currentTimeMillis(), prayer = Prayer.MAGHRIB)
    }

    private fun counted(n: Int): TasbihState {
        var s = TasbihState()
        repeat(n) { s = s.increment(LocalDate.now(ZoneId.of("Asia/Dubai"))).first }
        runBlocking { counter.edit { it[keyCount] = s.encode() } }
        return s
    }

    private fun storedCount(): String? = runBlocking { counter.data.first()[keyCount] }

    private fun waitFor(seconds: Int, what: () -> Boolean): Boolean {
        val until = System.nanoTime() + seconds * 1_000_000_000L
        while (System.nanoTime() < until) {
            shadowOf(Looper.getMainLooper()).idleFor(40, java.util.concurrent.TimeUnit.MILLISECONDS); rule.mainClock.advanceTimeBy(48)
            if (what()) return true
            Thread.sleep(30)
        }
        return what()
    }

    private fun words(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }

    /** Tried on a full disk: the app lives, the Adhan goes on, and one line says it was not saved. */
    private fun refused(what: String, language: String = "en", act: () -> Unit) {
        val before = ShadowToast.shownToastCount()
        act()
        waitFor(10) { crashes.isNotEmpty() || ShadowToast.shownToastCount() > before }
        waitFor(1) { false }
        assertEquals("$what: nothing ends the app", emptyList<Throwable>(), crashes.toList())
        assertNotNull("$what: the Adhan goes on", AdhanService.nowPlaying.value)
        val locale = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(language)) })
        assertEquals("$what: said once", before + 1, ShadowToast.shownToastCount())
        assertEquals("$what: said in the watch's language", locale.getString(R.string.not_saved), ShadowToast.getTextOfLatestToast())
    }

    private fun opened(dest: String, test: (WearViewModel) -> Unit) = ActivityScenario.launch<MainActivity>(MainActivity.intent(app, dest)).use { scenario ->
        lateinit var vm: WearViewModel
        scenario.onActivity { vm = ViewModelProvider(it)[WearViewModel::class.java] }
        assertTrue("the settings are read", waitFor(10) { vm.state.value?.config != null && vm.tasbih.value != null })
        waitFor(1) { false }
        test(vm)
    }

    /** Another city, another choice, the phone's settings or the watch's own, the counter's vibration: what was there stays. */
    @Test fun aChoiceThatCannotBeSaved() {
        wasSetUp(language = "ar")
        opened(Dest.HOME) { vm ->
            settings.full = true; choices.full = true
            refused("a city", "ar") { vm.pick(london) }
            assertEquals("Dubai", vm.state.value?.config?.placeEn)
            assertEquals("the alarms stay those of the place shown", "Dubai", AlertScheduler.lockedConfig(app)?.placeEn)
            refused("a choice", "ar") { vm.updateSetup { it.copy(alertsOn = false) } }
            assertEquals(true, vm.state.value?.setup?.alertsOn)
            refused("whose settings", "ar") { vm.useWatchSettings(false) }
            assertEquals(ConfigSource.WATCH, vm.state.value?.source)
            refused("the vibration", "ar") { vm.setTasbihVibrate(false) }
            assertEquals(true, vm.tasbihVibrate.value)
            // (There is room again: the same is saved, and nothing is said.)
            settings.full = false
            val said = ShadowToast.shownToastCount()
            vm.pick(london)
            assertTrue("saved once there is room", waitFor(15) { vm.state.value?.config?.placeEn == "London" && AlertScheduler.lockedConfig(app)?.placeEn == "London" })
            assertEquals(said, ShadowToast.shownToastCount())
        }
    }

    /** A bead counted: the count that is saved is the one on the screen, and counting goes on from it. */
    @Test fun aCountThatCannotBeSaved() {
        wasSetUp(); val s = counted(23)
        opened(Dest.TASBIH) { vm ->
            assertTrue("the counter: ${words()}", waitFor(10) { "23" in words() })
            counter.full = true
            refused("a count") { rule.onRoot().performClick() }
            assertEquals(s, vm.tasbih.value)
            assertTrue("the screen shows what is saved: ${words()}", "23" in words() && "24" !in words())
            assertEquals(s.encode(), storedCount())
            counter.full = false
            rule.onRoot().performClick()
            assertTrue("counted on from it: ${words()}", waitFor(10) { "24" in words() })
            assertEquals(24, TasbihState.decode(storedCount()).count)
        }
    }

    /** Four quick beads, the second not taken: the last write holds them all, and nothing is said. */
    @Test fun aCountThatIsSavedWithTheNextOne() = fourQuickBeads(refused = 2, count = 27, said = 0)

    /** Four quick beads, the last not taken: three are saved, three are shown. */
    @Test fun theLastOfSeveralCounts() = fourQuickBeads(refused = 4, count = 26, said = 1)

    private fun fourQuickBeads(refused: Int, count: Int, said: Int) {
        wasSetUp(); counted(23)
        opened(Dest.TASBIH) { vm ->
            assertTrue(waitFor(10) { "23" in words() })
            val before = ShadowToast.shownToastCount()
            val gate = CompletableDeferred<Unit>()
            counter.refuse = setOf(refused); counter.gate = gate
            repeat(4) { rule.onRoot().performClick(); waitFor(1) { false } }
            assertTrue("counted at once, before it is written: ${words()}", "27" in words())
            gate.complete(Unit)
            waitFor(10) { crashes.isNotEmpty() || TasbihState.decode(storedCount()).count == count }
            waitFor(1) { false }
            assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
            assertEquals(count, TasbihState.decode(storedCount()).count)
            assertEquals(count, vm.tasbih.value?.count)
            assertTrue("$count: ${words()}", "$count" in words())
            assertEquals(before + said, ShadowToast.shownToastCount())
        }
    }

    /** Another phrase, or "Start again", on the options page: back at the counter the old phrase and count stand. */
    @Test fun aPhraseThatCannotBeSaved() {
        wasSetUp(); val s = counted(23)
        opened(Dest.TASBIH) { vm ->
            assertTrue(waitFor(10) { "23" in words() })
            counter.full = true
            rule.onNodeWithContentDescription(app.getString(R.string.tasbih_options)).performClick()
            assertTrue("the options: ${words()}", waitFor(10) { words().any { "33 + 33" in it } })
            refused("a phrase") { rule.onNodeWithText("33 + 33 + 33 + 1", substring = true, useUnmergedTree = true).performClick() }
            assertEquals(s, vm.tasbih.value)
            assertTrue("the counter as it was: ${words()}", waitFor(10) { "23" in words() })
            assertEquals(s.encode(), storedCount())
        }
    }

    /** The counter's vibration is read when the app opens: that it cannot be read ends nothing. */
    @Test fun theVibrationThatCannotBeRead() {
        wasSetUp(); choices.broken = true
        opened(Dest.HOME) { vm ->
            assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
            assertEquals(true, vm.tasbihVibrate.value)
        }
        assertNotNull(AdhanService.nowPlaying.value)
    }

    /** "Sync with phone": the phone has answered, and what it sent cannot be stored. That is not "Can't reach phone". */
    @Test fun thePhonesAnswerThatCannotBeStored() {
        wasSetUp()
        val sent = LocalSetup(london, language = "en").toConfig(System.currentTimeMillis(), ZoneId.of(london.zoneId), false) { null }!!.encode()
        settings.full = true
        assertFalse("found, not stored", runBlocking { app.config.taken { sent } })
        assertTrue("nothing there: nothing refused", runBlocking { app.config.taken { null } })
        assertTrue("the connection failed: another matter", runBlocking { app.config.taken { throw IllegalStateException("no phone (test)") } })
        settings.full = false
        assertTrue(runBlocking { app.config.taken { sent } })
        assertEquals(sent, runBlocking { settings.data.first()[keyConfig] })
    }
}
