package com.noor.app.ui.adhan

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.alerts.AlertLog
import com.noor.app.NoorApplication
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.util.Formatter
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.PrayerAlarm
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.sync.Mutex
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.math.abs

/**
 * (25 December 2026) Seen in a film of the app's first opening after a start: for about 0.2 s the Adhan tab said "No prayer
 * is on." while Isha was on, then the times came and the rows jumped down. "Not worked out yet" was taken for "none", there
 * and wherever else these pages have a sentence for nothing: the alarms ("Does not ring in the next week"), the history ("No
 * alerts yet."), My sounds. Here every answer is held back as long as the test likes: until it is known the page says nothing
 * of it and keeps its place, so that nothing moves when it comes. One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1600dp-hdpi")
class NotKnownYetTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var page by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var fresh by mutableIntStateOf(0)
    private var arabic by mutableStateOf(false)
    private var large by mutableStateOf(1f)
    private var wide by mutableStateOf(360)
    private val wrong = mutableListOf<String>()

    private fun settle(times: Int = 30) {
        for (i in 0 until times) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
    }
    private fun open(p: @Composable () -> Unit) { page = p; fresh++; settle() }
    private fun said(): List<String> = rule.onAllNodes(SemanticsMatcher("any text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
        .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text.replace(NBSP, ' ') } }
    private fun places(marks: List<String>): List<Float> = marks.map { rule.onAllNodes(hasText(it), useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot().top.value }
    /** Waits (at most 20 s) until something [then] fits is said. */
    private fun until(then: (String) -> Boolean): Boolean { for (i in 0 until 60) { if (said().any(then)) return true; settle(10) }; return false }

    /** While an answer is [held], [untrue] is not said; once it is there [then] is said, and [marks] stand where they stood. */
    private fun check(what: String, untrue: String, then: (String) -> Boolean, marks: List<String>, held: (() -> Unit) -> Unit, p: (() -> Unit)? = null, show: @Composable () -> Unit) {
        var before = emptyList<Float>()
        held {
            open(show); p?.let { it(); settle() }
            val now = said()
            println("not known yet: $what: $now")
            if (now.any { untrue in it }) wrong += "$what: says \"$untrue\" before it is known"
            // (Nor is a time shown, but one known before: on a page just opened there is none.)
            if (p == null) now.filter { Regex("\\d:\\d\\d").containsMatchIn(it) }.let { if (it.isNotEmpty()) wrong += "$what: shows $it before it is known" }
            before = places(marks)
        }
        if (!until(then)) wrong += "$what: never says what it should: ${said()}"
        val after = places(marks)
        if (before.indices.any { abs(before[it] - after[it]) > 0.5f }) wrong += "$what: ${marks.indices.map { "${marks[it]} from ${before[it]} to ${after[it]} dp" }}"
    }

    @Test fun nothingUntrueIsSaidUntilItIsKnownAndNothingJumps() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone()
            repo.updateAlerts { it.copy(enabled = true, device = AlertDevice.PHONE).withAlarm(PrayerAlarm(0, Prayer.FAJR, 25, false, label = "Wake")) }
        }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); fontScale = large; setLayoutDirection(locale) }
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr, LocalActivityResultRegistryOwner provides rule.activity,
                LocalDensity provides Density(LocalDensity.current.density, large)) {
                NoorTheme(ThemeMode.DARK) { NoorBackground { key(fresh) { Box(Modifier.width(wide.dp).fillMaxHeight()) { page?.invoke() } } } }
            }
        }
        // The times are worked out behind this lock, and the last result is kept.
        val times = com.noor.app.data.DailyConfig::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(com.noor.app.data.DailyConfig) as Mutex
        val kept = com.noor.app.data.DailyConfig::class.java.getDeclaredField("kept").apply { isAccessible = true }
        val timesHeld: (() -> Unit) -> Unit = { then -> runBlocking { times.lock() }; kept.set(com.noor.app.data.DailyConfig, emptyMap<Any?, Any?>()); try { then() } finally { times.unlock() } }
        /** A file of the alerts' is read behind [lock] (the test's own thread, the main one, passes it). */
        fun fileHeld(lock: Any): (() -> Unit) -> Unit = { then -> synchronized(lock) { then() } }
        fun model() = AdhanViewModel(app)
        fun names(p: List<Prayer>): List<String> = Formatter(arabic, Numerals.WESTERN, TimeFormat.H12).let { f -> p.map { f.prayerName(it) } }
        fun rows() = names(listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ISHA))
        /** The head card's line: a prayer and its time in one ("Next: Asr 3:22 PM", "Fajr tomorrow 5:39 AM"). */
        val line: (String) -> Boolean = { t -> names(Prayer.entries).any { it in t } && t.any(Char::isDigit) }
        val header: (String) -> Boolean = { "Alarm in " in it }

        // The tab, opened first after a start.
        for ((w, k, ar) in listOf(Triple(360, 1f, false), Triple(320, 1.3f, false), Triple(360, 1f, true))) {
            wide = w; large = k; arabic = ar; settle()
            val vm = model()
            check("the Adhan tab, $w dp, text $k${if (ar) ", Arabic" else ""}", if (ar) "لا صلاة مفعّلة" else "No prayer is on.", line, rows(), timesHeld) { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0, vm = vm) }
        }
        wide = 360; large = 1f; arabic = false; settle()

        // The alerts switched on there: the answer to "off" is not the answer to "on".
        run {
            runBlocking { repo.updateAlerts { it.copy(enabled = false) } }
            val vm = model(); open { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0, vm = vm) }
            until { "All" !in it && it.endsWith("Off") }; settle()
            check("switched on", "No prayer is on.", line, rows(), timesHeld, p = { runBlocking { repo.updateAlerts { it.copy(enabled = true) } } }) { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0, vm = vm) }
        }

        // Once the times are worked out, as they are soon after the app's start, a page has its answers in its first frame: the
        // same as the planner gives a moment later.
        run {
            val vm = model(); val s = runBlocking { repo.current() }
            runBlocking { com.noor.app.data.DailyConfig.get(s, app.container.timetables) }
            for (i in 0 until 60) { if (vm.next.value?.of == s && vm.rings.value.of == s) break; settle(10) }
            assertEquals("the next alert", vm.next.value, vm.nextIfReady(s))
            assertEquals("the times and rings", vm.rings.value, vm.ringsIfReady(s))
            assertEquals("the room of the times", vm.rings.value.today to vm.rings.value.upcoming, vm.roomFor(s).let { it.today to it.upcoming })
            assertEquals("the room is not an answer", null, vm.roomFor(s).of)
        }

        // With every prayer off the line is true at once.
        run {
            runBlocking { repo.updateAlerts { a -> Prayer.entries.fold(a) { x, q -> x.with(q, x.alert(q).copy(enabled = false)) } } }
            val vm = model()
            timesHeld { open { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0, vm = vm) }; if ("No prayer is on." !in said()) wrong += "every prayer off: not said at once: ${said()}" }
            runBlocking { repo.updateAlerts { a -> Prayer.entries.fold(a) { x, q -> x.with(q, x.alert(q).copy(enabled = true)) } } }
        }

        // The alarms, their list and one's page.
        run {
            val vm = model()
            check("the alarms", "Does not ring in the next week", header, listOf("25 min before Fajr"), timesHeld) { AdhanScreen(PaddingValues(), {}, {}, {}, only = 1, vm = vm) }
            val id = runBlocking { repo.current().alerts.alarms.first().id }
            runBlocking { repo.updateAlerts { a -> a.withAlarm(a.alarms.first().copy(enabled = false)) } }
            val vm2 = model(); open { AdhanScreen(PaddingValues(), {}, {}, {}, only = 1, vm = vm2) }; until { "All alarms are off" in it }; settle()
            check("an alarm switched on", "Does not ring in the next week", header, listOf("25 min before Fajr"), timesHeld,
                p = { runBlocking { repo.updateAlerts { a -> a.withAlarm(a.alarms.first().copy(enabled = true)) } } }) { AdhanScreen(PaddingValues(), {}, {}, {}, only = 1, vm = vm2) }
            val vm3 = model()
            check("an alarm's page", "Does not ring in the next week", { "AM" in it }, listOf("Wake"), timesHeld) { AlarmScreen(PaddingValues(), id, {}, vm = vm3) }
            val vm4 = model()
            check("a prayer's page", "No ", { "AM" in it }, listOf("Alert at Fajr"), timesHeld) { PrayerAlertScreen(PaddingValues(), Prayer.FAJR, {}, {}, vm = vm4) }
        }

        // The history and My sounds, read from their files.
        run {
            val log = AlertLog::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(AlertLog)!!
            var vm: AdhanViewModel? = null
            check("the history", "No alerts yet.", { "No alerts yet." in it }, emptyList(), fileHeld(log)) { AlertHistoryScreen(PaddingValues(), {}, vm = androidx.compose.runtime.remember { vm ?: model().also { vm = it } }) }
            val sounds = app.container.customSounds
            val file = sounds.javaClass.getDeclaredField("lock").apply { isAccessible = true }.get(sounds)!!
            AdhanViewModel::class.java.getDeclaredField("lastCustom").apply { isAccessible = true }.set(null, null)
            var vm2: AdhanViewModel? = null
            check("My sounds", "Your own sounds", { "Your own sounds" in it }, emptyList(), fileHeld(file)) { MySoundsScreen(PaddingValues(), {}, vm = androidx.compose.runtime.remember { vm2 ?: model().also { vm2 = it } }) }
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
