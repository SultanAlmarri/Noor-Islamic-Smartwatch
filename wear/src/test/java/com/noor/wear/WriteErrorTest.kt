package com.noor.wear

import android.content.ComponentName
import android.content.Context
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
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
import com.noor.alerts.AdhanService
import com.noor.alerts.AlertScheduler
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.Prayer
import com.noor.prayer.SetupPlace
import com.noor.prayer.dhikr.TasbihState
import com.noor.shared.settingsStoreIn
import com.noor.testing.steadyEmptyComposeRule
import com.noor.wear.complication.TasbihComplicationService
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
import kotlinx.coroutines.launch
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
 * same process with it. Now what was there before stays on the screen, and a line says that it was not saved; only the
 * counter counts on.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class WriteErrorTest {
    @get:Rule val rule = steadyEmptyComposeRule()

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
        // (The test library keeps what nobody caught and fails the NEXT test with it: each case is to fail by its own.)
        val kept = Class.forName("kotlinx.coroutines.test.internal.ExceptionCollector")
        (kept.getDeclaredField("unprocessedExceptions").apply { isAccessible = true }.get(kept.getField("INSTANCE").get(null)) as MutableList<*>).clear()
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

    private fun beads(n: Int) = repeat(n) { rule.onRoot().performClick(); waitFor(1) { false } }
    private val line get() = app.getString(R.string.not_saved)

    /**
     * Beads counted while the disk takes nothing: a bead touched is a bead counted (somebody counting without looking still
     * reaches 33), with the line beside it; the first that is saved saves them all, and the line goes.
     */
    @Test fun aCountGoesOnAndTheNextSavedHoldsItAll() {
        wasSetUp(); val s = counted(23)
        opened(Dest.TASBIH) { vm ->
            assertTrue("the counter: ${words()}", waitFor(10) { "23" in words() })
            beads(1)
            assertTrue("saved: ${words()}", waitFor(10) { "24" in words() && TasbihState.decode(storedCount()).count == 24 } && line !in words())
            counter.full = true
            beads(3)
            assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
            assertNotNull("the Adhan goes on", AdhanService.nowPlaying.value)
            assertTrue("counted: ${words()}", "27" in words())
            assertTrue("and said: ${words()}", waitFor(5) { line in words() })
            assertTrue("aloud too", rule.onAllNodes(hasContentDescription(line, substring = true)).fetchSemanticsNodes().isNotEmpty())
            assertEquals("the last one saved stands", 24, TasbihState.decode(storedCount()).count)
            counter.full = false
            beads(1)
            assertTrue("all of them: ${words()}", waitFor(10) { "28" in words() && line !in words() && TasbihState.decode(storedCount()).count == 28 })
            assertEquals(s.lifetime + 5, TasbihState.decode(storedCount()).lifetime)
            assertEquals(vm.tasbih.value?.encode(), storedCount())
        }
    }

    /** The day changes while nothing can be saved: the new day has its own beads only, and none is missing from all time. */
    @Test fun theDayChangesWhileNothingIsSaved() {
        wasSetUp(); val s = counted(23)
        opened(Dest.TASBIH) { vm ->
            val day = s.day!!
            counter.full = true
            repeat(3) { vm.saveTasbih(vm.tasbih.value!!.increment(day).first) }
            waitFor(1) { false }
            counter.full = false
            vm.saveTasbih(vm.tasbih.value!!.increment(day.plusDays(1)).first)
            assertTrue(waitFor(10) { TasbihState.decode(storedCount()).lifetime == s.lifetime + 4 })
            assertEquals(1, TasbihState.decode(storedCount()).todayOn(day.plusDays(1)))
        }
    }

    /** Ten quick beads, all on their way to the disk, one in the middle not taken: the last write holds them all. */
    @Test fun oneInTheMiddleIsSavedWithTheNext() = tenQuickBeads(refused = 5, stored = 33)

    /** Ten quick beads, only the newest not taken: 33 is reached and shown, 32 are saved, and it says so. */
    @Test fun onlyTheNewestIsNotSaved() = tenQuickBeads(refused = 10, stored = 32)

    private fun tenQuickBeads(refused: Int, stored: Int) {
        wasSetUp(); counted(23)
        opened(Dest.TASBIH) { vm ->
            assertTrue(waitFor(10) { "23" in words() })
            val gate = CompletableDeferred<Unit>()
            counter.refuse = setOf(refused); counter.gate = gate
            beads(10)
            // (After the 33rd the round's next phrase begins, from nought.)
            val counted = vm.tasbih.value!!
            assertEquals(33, counted.today)
            gate.complete(Unit)
            waitFor(10) { crashes.isNotEmpty() || TasbihState.decode(storedCount()).today == stored }
            waitFor(1) { false }
            assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
            assertEquals(stored, TasbihState.decode(storedCount()).today)
            assertEquals("counted", counted, vm.tasbih.value)
            assertEquals("${words()}", stored != 33, line in words())
        }
    }

    /** The counter closed while nothing can be saved: opened again it shows the last count saved. */
    @Test fun closedWhileNothingIsSaved() {
        wasSetUp(); val s = counted(23)
        opened(Dest.TASBIH) {
            assertTrue(waitFor(10) { "23" in words() })
            counter.full = true
            beads(2)
            assertTrue("25: ${words()}", "25" in words())
        }
        assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
        counter.full = false
        opened(Dest.TASBIH) { vm ->
            assertTrue("the last one saved: ${words()}", waitFor(10) { "23" in words() } && line !in words())
            assertEquals(s, vm.tasbih.value)
        }
        assertEquals(s.encode(), storedCount())
    }

    /** How many times the watch face's tasbih was asked to show new data. */
    @Suppress("DEPRECATION")
    private fun faceAsked(): Int = shadowOf(app).broadcastIntents.count {
        it.action == "android.support.wearable.complications.ACTION_REQUEST_UPDATE_ALL" &&
            it.getParcelableExtra<ComponentName>("android.support.wearable.complications.EXTRA_PROVIDER_COMPONENT")?.className == TasbihComplicationService::class.java.name
    }

    /**
     * (26 December 2026) The counter swiped away at once after a bead, the disk still busy with a write before it: the
     * beads are written all the same, and the watch face is told once they are. Until then a write still waiting ended
     * with the screen: the last beads were gone when the counter was next opened, and the face kept the count from before.
     */
    @Test fun closedBeforeTheBeadsAreWritten() {
        wasSetUp(); counted(23)
        val gate = CompletableDeferred<Unit>()
        opened(Dest.TASBIH) {
            assertTrue(waitFor(10) { "23" in words() })
            scope.launch { counter.updateData { gate.await(); it } }
            beads(3)
            assertTrue("26: ${words()}", "26" in words())
        }
        val asked = faceAsked()
        gate.complete(Unit)
        waitFor(5) { TasbihState.decode(storedCount()).count == 26 && faceAsked() > asked }
        assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
        assertEquals("the beads are stored", 26, TasbihState.decode(storedCount()).count)
        assertTrue("the face is told, after that", faceAsked() > asked)
    }

    /** Another phrase on the options page: back at the counter the old phrase and count stand. */
    @Test fun aPhraseThatCannotBeSaved() = aPhraseRefused(unsaved = 0)

    /** The same with beads not saved yet: they are the count from before, and stand. */
    @Test fun aPhraseRefusedAfterBeadsNotSaved() = aPhraseRefused(unsaved = 2)

    private fun aPhraseRefused(unsaved: Int) {
        wasSetUp(); val s = counted(23)
        opened(Dest.TASBIH) { vm ->
            assertTrue(waitFor(10) { "23" in words() })
            counter.full = true
            beads(unsaved)
            val before = vm.tasbih.value!!
            assertEquals(23 + unsaved, before.count)
            rule.onNodeWithContentDescription(app.getString(R.string.tasbih_options)).performClick()
            assertTrue("the options: ${words()}", waitFor(10) { words().any { "33 + 33" in it } })
            refused("a phrase") { rule.onAllNodesWithText("SubhanAllah", useUnmergedTree = true)[0].performClick() }
            assertEquals(before, vm.tasbih.value)
            assertTrue("the counter as it was: ${words()}", waitFor(10) { "${before.count}" in words() })
            assertEquals(unsaved > 0, line in words())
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
