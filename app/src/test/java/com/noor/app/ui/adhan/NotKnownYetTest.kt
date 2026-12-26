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
import com.noor.testing.steadyComposeRule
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
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private var page by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var fresh by mutableIntStateOf(0)
    private var arabic by mutableStateOf(false)
    private var large by mutableStateOf(1f)
    private var wide by mutableStateOf(360)
    private val wrong = mutableListOf<String>()

    /** The page's model; Android has answered it that every alert can sound (Robolectric's own answer refuses the notifications). */
    private var vm: AdhanViewModel? = null
    private fun settle(times: Int = 30) {
        @Suppress("UNCHECKED_CAST")
        vm?.let { (AdhanViewModel::class.java.getDeclaredField("_readiness").apply { isAccessible = true }.get(it) as kotlinx.coroutines.flow.MutableStateFlow<Readiness>).value = Readiness() }
        for (i in 0 until times) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
    }
    private var held0 = ""
    private fun dump() = rule.onAllNodes(SemanticsMatcher("any text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes().joinToString(" | ") { n ->
        val l = mutableListOf<androidx.compose.ui.text.TextLayoutResult>(); n.config.getOrNull(androidx.compose.ui.semantics.SemanticsActions.GetTextLayoutResult)?.action?.invoke(l)
        "'${n.config[SemanticsProperties.Text].first().text.take(24)}' y ${n.positionInRoot.y} h ${n.size.height} w ${n.size.width}" + (l.firstOrNull()?.let { " size ${it.layoutInput.style.fontSize} lh ${it.layoutInput.style.lineHeight} lines ${it.lineCount} max ${it.layoutInput.constraints.maxWidth}" } ?: "") }
    private fun open(p: @Composable () -> Unit) { page = p; fresh++; settle() }
    /** What is said: as TalkBack has it (the merged tree: in the other one, what is cleared of its words still has them). */
    private fun said(): List<String> = rule.onAllNodes(SemanticsMatcher("any text") { it.config.getOrNull(SemanticsProperties.Text) != null })
        .fetchSemanticsNodes().flatMap { n -> n.config[SemanticsProperties.Text].map { it.text.replace(NBSP, ' ') } }
    private fun places(marks: List<String>): List<Float> = marks.map { rule.onAllNodes(hasText(it, substring = true), useUnmergedTree = true).onFirst().getUnclippedBoundsInRoot().top.value }
    /** Waits (at most 20 s) until something [then] fits is said. */
    private fun until(then: (String) -> Boolean): Boolean { for (i in 0 until 60) { if (said().any(then)) return true; settle(10) }; return false }

    /** While an answer is [held], [untrue] is not said; once it is there [then] is said, and [marks] stand where they stood. */
    private fun check(what: String, untrue: String, then: (String) -> Boolean, marks: List<String>, held: (() -> Unit) -> Unit, p: (() -> Unit)? = null, show: @Composable (AdhanViewModel) -> Unit) {
        var before = emptyList<Float>()
        held {
            // (Made only now: it asks as it is made. [p]: a change on the page that is open.)
            if (p == null) { val m = AdhanViewModel(RuntimeEnvironment.getApplication()); vm = m; open { show(m) } } else { p(); settle() }
            settle()
            val now = said()
            println("not known yet: $what: $now")
            if (now.any { untrue in it }) wrong += "$what: says \"$untrue\" before it is known"
            // (Nor is a time shown, but one known before: on a page just opened there is none.)
            if (p == null) now.filter { Regex("\\d:\\d\\d").containsMatchIn(it) }.let { if (it.isNotEmpty()) wrong += "$what: shows $it before it is known" }
            before = places(marks); held0 = dump()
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
        // (Android is armed with the alerts, as it is on a phone where they are on.)
        runBlocking { com.noor.alerts.AlertScheduler.reschedule(app) }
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
        fun model() = AdhanViewModel(app).also { vm = it }
        fun names(p: List<Prayer>): List<String> = Formatter(arabic, Numerals.WESTERN, TimeFormat.H12).let { f -> p.map { f.prayerName(it) } }
        fun rows() = names(listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ISHA))
        /** The head card's line: a prayer and its time in one ("Next: Asr 3:22 PM", "Fajr tomorrow 5:39 AM"). */
        val line: (String) -> Boolean = { t -> names(Prayer.entries).any { it in t } && t.any(Char::isDigit) }
        val header: (String) -> Boolean = { "Alarm in " in it }

        val s0 = runBlocking { repo.current() }; val place = com.noor.app.data.PrayerProvider.place(s0)!!; val profile = com.noor.app.data.PrayerProvider.profile(s0, place)
        val cache = com.noor.app.ui.today.DayCache(app.container.timetables); val now = java.time.Instant.now(); val today = now.atZone(place.zone).toLocalDate()
        val (p, at) = listOf(today, today.plusDays(1)).flatMap { d -> Prayer.entries.mapNotNull { q -> cache.resolved(s0, place, profile, d).day.instant(q)?.let { q to it } } }.filter { java.time.Duration.between(now, it.second).toMinutes() > 60 }.minBy { it.second }
        for (left in listOf(27, 9, 125, 200)) {
            val minutes = (java.time.Duration.between(now, at).toMinutes() - left).toInt()
            if (minutes <= 0) continue
            runBlocking { repo.updateAlerts { a -> a.copy(alarms = emptyList()).withAlarm(PrayerAlarm(0, p, minutes, false, label = "Wake")) } }
            val rel = said().size
            check("the alarms, rings in $left min ($minutes before $p)", "Does not ring in the next week", header, listOf("min before"), timesHeld) { AdhanScreen(PaddingValues(), {}, {}, {}, only = 1, vm = it) }
            wrong += "FIG $left held: $held0"; wrong += "FIG $left known: ${dump()}"
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
