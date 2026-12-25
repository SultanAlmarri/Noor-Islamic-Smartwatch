package com.noor.app.data

import android.app.Activity
import android.content.Context
import android.content.Intent
import android.os.LocaleList
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.performSemanticsAction
import androidx.datastore.core.DataStore
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import androidx.datastore.preferences.core.Preferences
import com.noor.alerts.AdhanService
import com.noor.alerts.AlertScheduler
import com.noor.app.AndroidsRecord
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.adhanMigrations
import com.noor.app.support.FakeSupportStore
import com.noor.app.support.StoredSupportBook
import com.noor.app.support.SupportMachine
import com.noor.app.support.SupportSettling
import com.noor.app.support.SupportUi
import com.noor.app.ui.adhan.AdhanViewModel
import com.noor.app.ui.adhan.VolumeLine
import com.noor.app.ui.location.LocationViewModel
import com.noor.app.ui.settings.SettingsViewModel
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.TodayViewModel
import com.noor.app.util.Formatter
import com.noor.app.util.followAndroidsLanguage
import com.noor.app.weather.SavedPlace
import com.noor.app.weather.SavedPlacesStore
import com.noor.app.weather.WeatherGlance
import com.noor.app.widget.WidgetConfigActivity
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.LanguageChoice
import com.noor.app.widget.WidgetOptionsStore
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.PrayerAlarm
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.TimeUnit

/**
 * (25 December 2026) The phone's storage is full, or does not take what is written (an IOException of DataStore's). Until
 * 0.37 every choice was written without a catch. From a page's own scope the exception ended the app, and an Adhan sounding
 * in the same process with it; from the app's scope (an alarm saved, skipped or deleted, the home screen's bell) it was only
 * logged, and the person was not told that the alarm they had just saved was not there. Now what was there before stays,
 * one line says so, nothing that follows the choice is done as if it held, and the Adhan goes on. What the app writes by
 * itself only logs.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", shadows = [AndroidsRecord::class])
class NotSavedTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val repo get() = app.container.settings

    /** A store on a disk that takes nothing while [full]. */
    private class Disk(private val real: DataStore<Preferences>) : DataStore<Preferences> {
        @Volatile var full = false
        override val data: Flow<Preferences> = real.data
        override suspend fun updateData(transform: suspend (t: Preferences) -> Preferences): Preferences {
            // (As DataStore: the change is worked out, and then cannot be written.)
            if (full) { real.updateData { transform(it); it }; throw IOException("write failed: ENOSPC (No space left on device) (test)") }
            return real.updateData(transform)
        }
    }

    private fun delegate(holder: String, name: String): Any = Class.forName(holder).getDeclaredField("$name${'$'}delegate").apply { isAccessible = true }.get(null)!!
    private fun Any.instance() = javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }
    private val ofSettings get() = delegate("com.noor.app.data.SettingsRepositoryKt", "dataStore")
    private val ofSupport get() = delegate("com.noor.app.support.SupportBookKt", "supportData")
    private fun disk(delegate: Any): Disk {
        // (The store itself, made by whoever asks first.)
        delegate.javaClass.methods.first { it.name == "getValue" && it.parameterCount == 2 }.apply { isAccessible = true }.invoke(delegate, app, NotSavedTest::rule)
        @Suppress("UNCHECKED_CAST") val real = delegate.instance().get(delegate) as DataStore<Preferences>
        return Disk(real).also { delegate.instance().set(delegate, it) }
    }
    private lateinit var disk: Disk

    /** What nobody caught: on a phone each of these ends the process. */
    private val crashes = CopyOnWriteArrayList<Throwable>()
    private var handler: Thread.UncaughtExceptionHandler? = null
    private val scopes = mutableListOf<CoroutineScope>()

    private val playing get() = AdhanService::class.java.getDeclaredField("playing").apply { isAccessible = true }.get(null).let {
        @Suppress("UNCHECKED_CAST") (it as MutableStateFlow<AdhanService.Playing?>)
    }

    /** Dubai by hand, the alerts on but for Asr's, one alarm on and one off; and an Adhan is sounding. */
    @Before fun start() {
        handler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> crashes += e }
        AndroidsRecord.held = LocaleList.getEmptyLocaleList()
        disk = disk(ofSettings)
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone(); repo.setTheme(ThemeMode.LIGHT)
            repo.updateAlerts { a ->
                a.copy(enabled = true).with(Prayer.ASR, a.alert(Prayer.ASR).copy(enabled = false))
                    .withAlarm(PrayerAlarm(1, Prayer.FAJR, 20, after = false, label = "Suhoor"))
                    .withAlarm(PrayerAlarm(2, Prayer.ISHA, 30, after = true, enabled = false, label = "Witr"))
            }
            AlertScheduler.reschedule(app)
        }
        // (The first start's own changes are done: nothing of it is written later.)
        waitFor(20) { runBlocking { adhanMigrations(app, repo); true } }
        ShadowToast.reset()
        playing.value = AdhanService.Playing("Maghrib", "Dubai", System.currentTimeMillis(), prayer = Prayer.MAGHRIB)
    }

    @After fun end() {
        playing.value = null
        scopes.forEach { it.cancel() }
        for (d in listOf(ofSettings, ofSupport)) d.instance().set(d, null)
        AndroidsRecord.held = LocaleList.getEmptyLocaleList()
        Thread.setDefaultUncaughtExceptionHandler(handler)
        // (The test library keeps what nobody caught and fails the NEXT test with it: each case is to fail by its own.)
        val kept = Class.forName("kotlinx.coroutines.test.internal.ExceptionCollector")
        (kept.getDeclaredField("unprocessedExceptions").apply { isAccessible = true }.get(kept.getField("INSTANCE").get(null)) as MutableList<*>).clear()
    }

    private fun waitFor(seconds: Int, what: () -> Boolean): Boolean {
        val until = System.nanoTime() + seconds * 1_000_000_000L
        while (System.nanoTime() < until) {
            shadowOf(Looper.getMainLooper()).idleFor(40, TimeUnit.MILLISECONDS)
            if (what()) return true
            Thread.sleep(20)
        }
        return what()
    }

    private fun now() = runBlocking { repo.current() }
    private fun inLanguage(tag: String): Context = app.createConfigurationContext(
        android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(tag)) })

    /** Tried on a full disk: the app lives, the Adhan goes on, nothing of the settings has changed, and one line says so. */
    private fun refused(what: String, language: String = "en", act: () -> Unit) {
        val before = now(); val said = ShadowToast.shownToastCount()
        disk.full = true
        act()
        waitFor(8) { crashes.isNotEmpty() || ShadowToast.shownToastCount() > said }
        waitFor(1) { false }
        assertEquals("$what: nothing ends the app", emptyList<Throwable>(), crashes.toList())
        assertNotNull("$what: the Adhan goes on", AdhanService.nowPlaying.value)
        assertEquals("$what: as it was", before, now())
        assertEquals("$what: said once", said + 1, ShadowToast.shownToastCount())
        assertEquals("$what: in the app's language", inLanguage(language).getString(R.string.not_saved), ShadowToast.getTextOfLatestToast())
        disk.full = false
    }

    /** Written by the app itself on a full disk: the app lives, and nothing is said. */
    private fun quietly(what: String, write: suspend () -> Unit) {
        val before = now(); val said = ShadowToast.shownToastCount()
        disk.full = true
        // (A scope without a handler, as an activity's, a page's and the widgets' are.)
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default).also { scopes += it }
        val job = scope.launch { write() }
        assertTrue("$what ends", waitFor(20) { job.isCompleted })
        waitFor(1) { false }
        assertEquals("$what: nothing ends the app", emptyList<Throwable>(), crashes.toList())
        assertEquals("$what: as it was", before, now())
        assertEquals("$what: nothing is said", said, ShadowToast.shownToastCount())
        disk.full = false
    }

    @Test fun aChoiceInSettings() {
        val vm = SettingsViewModel(app)
        refused("the theme") { vm.setTheme(ThemeMode.DARK) }
        refused("a minute's step") { vm.stepOffset(Prayer.FAJR, +1) }
        refused("the method") { vm.setProfile("mwl") }
        // (There is room again: the same is saved, and nothing is said.)
        val said = ShadowToast.shownToastCount()
        vm.setTheme(ThemeMode.DARK)
        assertTrue("saved once there is room", waitFor(10) { now().theme == ThemeMode.DARK })
        assertEquals(said, ShadowToast.shownToastCount())
    }

    @Test fun anotherLanguage() {
        runBlocking { repo.setLanguage(Language.ARABIC) }
        AndroidsRecord.held = LocaleList.forLanguageTags("ar")
        refused("the language", "ar") { SettingsViewModel(app).setLanguage(Language.FRENCH) }
        assertEquals("Android's own record is left as it is", "ar", AndroidsRecord.held.toLanguageTags())
    }

    /** The alerts' switches: none of them looks on when it was not saved, and the alarms with Android stay as they were. */
    @Test fun aPrayersAlert() {
        val vm = AdhanViewModel(app)
        // (All but the moment it was made: the same alarms may be armed anew.)
        fun copy() = AlertScheduler.lockedConfig(app)?.copy(updatedAtEpochMs = 0)?.encode()
        val armed = copy()
        assertNotNull(armed)
        refused("Asr's alert") { vm.setPrayer(Prayer.ASR) { it.copy(enabled = true) } }
        assertFalse(vm.settings.value?.alerts?.alert(Prayer.ASR)?.enabled ?: false)
        refused("the alerts") { vm.setEnabled(false) }
        refused("the home screen's bell") { TodayViewModel(app).setAlert(Prayer.ASR, true) }
        assertEquals("the alarms' own copy", armed, copy())
    }

    /** The alarms: written in the app's scope, where a refusal was logged and nobody was told. */
    @Test fun anAlarm() {
        val vm = AdhanViewModel(app)
        refused("a new alarm") { vm.saveAlarm(PrayerAlarm(0, Prayer.DHUHR, 10, after = false, label = "Lunch")) }
        assertEquals(listOf("Suhoor", "Witr"), now().alerts.alarms.map { it.label })
        refused("an alarm's switch") { vm.setAlarmOn(2, true) }
        assertEquals(listOf(true, false), now().alerts.alarms.map { it.enabled })
        refused("an alarm deleted") { vm.deleteAlarm(1) }
        assertEquals(2, now().alerts.alarms.size)
    }

    /** For every prayer at once: no "changed for every prayer, Undo" for what did not change, and the slider goes back. */
    @Test fun theVolumeOfEveryPrayer() {
        runBlocking { repo.updateAlerts { a -> a.with(Prayer.FAJR, a.alert(Prayer.FAJR).let { it.copy(vibrate = !it.vibrate) }) } }
        val vm = AdhanViewModel(app)
        rule.setContent { NoorTheme(ThemeMode.LIGHT) { VolumeLine(80f, false, "as it was", "Volume", Formatter(false, Numerals.WESTERN, TimeFormat.H12)) { vm.setVolumeAll(it) } } }
        fun words() = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
            .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
        assertTrue("${words()}", "80%" in words())
        refused("the volume") {
            rule.onNode(SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress), useUnmergedTree = true).performSemanticsAction(SemanticsActions.SetProgress) { it(35f) }
        }
        rule.waitForIdle()
        assertTrue("the old value on the screen: ${words()}", "80%" in words())
        refused("vibration for every prayer") { vm.setVibrate(null, false) }
        assertEquals("no Undo for what did not change", null, vm.undo.value)
        // (With room, it is offered.)
        vm.setVibrate(null, false)
        assertTrue("offered once it changed", waitFor(10) { vm.undo.value != null })
    }

    /** A place chosen: the page does not close as if it were saved, and the times and the alarms stay those of the old one. */
    @Test fun aPlace() {
        val vm = LocationViewModel(app)
        var closed = false
        refused("a place") {
            vm.save(PickedPlace(GeoPoint(51.5074, -0.1278, 11.0), "Europe/London", "London", "لندن", "England", null, "GB", "GB-LND")) { closed = true }
        }
        assertFalse("the page stays", closed)
        assertEquals("Dubai", AlertScheduler.lockedConfig(app)?.placeEn)
    }

    /** The locate button: the position was found and could not be kept. It is not "no position found". */
    @Test fun thePositionTheButtonFound() {
        val abuDhabi = KnownLocation(GeoPoint(24.4539, 54.3773), "Asia/Dubai", "Abu Dhabi", "AE", "AE-AZ", 1L)
        val button = Relocator(object : Relocator.Source {
            override fun permitted() = true
            override fun servicesOn() = true
            override suspend fun freshFix(timeoutMs: Long) = Relocator.Fix(abuDhabi.point, true, 1L)
            override suspend fun describe(fix: Relocator.Fix, previous: KnownLocation?) = abuDhabi
        }, object : Relocator.Settings {
            override suspend fun current() = repo.current()
            override suspend fun saveAutomatic(l: KnownLocation) { repo.saveLocation(l, automatic = true) }
        }, app.container.scope)
        refused("the position") { app.container.scope.launch { button.run() } }
        assertFalse("the button rests", button.running.value)
        assertEquals("no answer of its own", null, button.last.value)
    }

    /** A widget's look: kept in Android's own small file, which never throws; the page left says that it is not on the disk. */
    @Test fun aWidgetsLook() {
        val page = ActivityScenario.launch<WidgetConfigActivity>(Intent(app, WidgetConfigActivity::class.java)
            .putExtra(WidgetConfigActivity.EXTRA_DEFAULTS_KIND, WidgetKind.TODAY.name))
        waitFor(2) { false }
        val look = WidgetOptionsStore.defaults(app, WidgetKind.TODAY)
        // (With room nothing is said.)
        WidgetOptionsStore.saveDefaults(app, WidgetKind.TODAY, look.copy(language = LanguageChoice.ARABIC))
        val said = ShadowToast.shownToastCount()
        page.moveToState(Lifecycle.State.CREATED); waitFor(2) { false }
        assertEquals(said, ShadowToast.shownToastCount())
        page.moveToState(Lifecycle.State.RESUMED)
        // (The folder of such files gone, and a file in its place: nothing can be written there.)
        val folder = File(app.dataDir, "shared_prefs"); folder.deleteRecursively(); folder.writeText("")
        WidgetOptionsStore.saveDefaults(app, WidgetKind.TODAY, look)
        refused("a widget's look") { page.moveToState(Lifecycle.State.CREATED) }
        page.close()
    }

    @Test fun realWeather() {
        refused("Real weather") { WeatherGlance.setRealWeather(app, true) }
        refused("Fahrenheit") { WeatherGlance.setFahrenheit(app, true) }
    }

    /** A recording's name: its list is a file of its own, beside the recordings. */
    @Test fun aRecordingsName() {
        val sounds = File(app.filesDir, "sounds/custom").apply { mkdirs() }
        File(sounds, "a.mp3").writeBytes(ByteArray(10))
        File(sounds, "index.json").writeText("""[{"id":"custom.a","name":"Makkah","seconds":60.0,"ext":"mp3","bytes":10,"added":1}]""")
        // (What is written goes to a file beside it first; a folder of that name takes nothing.)
        File(sounds, "index.json.tmp").mkdirs()
        val vm = AdhanViewModel(app)
        refused("a recording's name") { vm.renameSound("custom.a", "Madinah") }
        assertEquals("Makkah", app.container.customSounds.get("custom.a")?.name)
        refused("a recording deleted") { vm.deleteSound("custom.a") }
        assertEquals("Makkah", app.container.customSounds.get("custom.a")?.name)
    }

    /** A place of the weather's: its list is a file too. What could not be written is not in the list on the screen. */
    @Test fun aWeatherPlace() {
        val file = File(app.filesDir, "weather/not-saved.json").apply { parentFile!!.mkdirs() }
        val places = SavedPlacesStore(file)
        fun place(id: String) = SavedPlace(id, 10.0 + id.length, 20.0, "Asia/Dubai", id, null, "AE", null, null, null)
        runBlocking { places.add(place("a")) }
        val tmp = File(file.parentFile, file.name + ".tmp").apply { mkdirs() }
        assertTrue(runBlocking { runCatching { places.add(place("bb")) } }.isFailure)
        assertEquals(listOf("a"), places.places.value.map { it.id })
        assertTrue(runBlocking { runCatching { places.remove("a") } }.isFailure)
        assertEquals(listOf("a"), places.places.value.map { it.id })
        tmp.delete()
        runBlocking { places.add(place("bb")) }
        assertEquals(listOf("a", "bb"), places.places.value.map { it.id })
    }

    /** What the app writes by itself says nothing, and is tried again when its time comes. */
    @Test fun whatTheAppWritesItself() {
        AndroidsRecord.held = LocaleList.forLanguageTags("fr")
        quietly("the language chosen in Android") { followAndroidsLanguage(app) }
        quietly("what is new, seen") { repo.setNewsSeen(1) }
        quietly("the hint, seen") { repo.setScrubHintDone() }
        quietly("a position found in the background") {
            repo.saveLocation(KnownLocation(GeoPoint(24.45, 54.37), "Asia/Dubai", "Abu Dhabi", "AE", "AE-AZ", 1L))
        }
        // (A one-time change not written is not taken as done: it is made at a later start.)
        val done = app.getSharedPreferences("noor_migrations", 0).apply { edit().clear().commit() }
        quietly("a new version's change") { runCatching { adhanMigrations(app, repo) } }
        assertTrue(done.all.isEmpty())
        // (An alarm's notice says itself that its skip was not saved.)
        var skipped = false
        quietly("Skip today") {
            skipped = runCatching { app.setAlarmSkip(1, java.time.LocalDate.now().plusDays(1), null, java.time.LocalDate.now()) }.getOrDefault(false)
        }
        assertFalse(skipped)
        // (Once there is room.)
        runBlocking { followAndroidsLanguage(app) }
        assertEquals(Language.FRENCH, now().language)
    }

    /**
     * Support, its own file: a payment is finished with the store and thanked for though its record cannot be written; and
     * none is begun whose trace could not be kept (left unfinished, no later start would ask the store about it).
     */
    @Test fun support() {
        SupportSettling.forget()
        val book = disk(ofSupport); val store = FakeSupportStore(); val amount = FakeSupportStore.aed()[1]
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main).also { scopes += it }
        val machine = SupportMachine(store, StoredSupportBook(app), resumeGraceMs = 0L, today = { 21_000L })
        scope.launch { machine.run() }
        assertTrue("the amounts", waitFor(10) { machine.ui.value.phase == SupportUi.Phase.READY })
        book.full = true
        scope.launch { machine.buy(Activity(), amount) }
        assertTrue("said on the page", waitFor(10) { crashes.isNotEmpty() || machine.ui.value.let { it.failed && it.buying == null } })
        assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
        assertEquals("no payment begun", 0, store.bought.size)
        book.full = false
        scope.launch { machine.buy(Activity(), amount) }
        assertTrue("with room again, the store's sheet", waitFor(10) { store.bought.size == 1 })
        book.full = true
        store.pays(amount.id, "token-1")
        assertTrue("thanked: ${machine.ui.value} ${crashes.toList()}", waitFor(10) { crashes.isNotEmpty() || machine.ui.value.let { it.thanks == 1 && it.buying == null && store.finished == listOf("token-1") } })
        assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
        assertNotNull("the Adhan goes on", AdhanService.nowPlaying.value)
        // (The page opened again on the full phone.)
        scope.launch { machine.load() }
        assertTrue("the amounts again", waitFor(10) { machine.ui.value.phase == SupportUi.Phase.READY })
        assertEquals("nothing ends the app", emptyList<Throwable>(), crashes.toList())
    }
}
