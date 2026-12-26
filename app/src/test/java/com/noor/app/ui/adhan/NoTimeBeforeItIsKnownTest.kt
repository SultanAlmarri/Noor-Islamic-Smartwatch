package com.noor.app.ui.adhan

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.unit.LayoutDirection
import com.noor.app.NoorApplication
import com.noor.app.data.DailyConfig
import com.noor.app.data.Numerals
import com.noor.app.data.ThemeMode
import com.noor.app.data.TimeFormat
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertDevice
import com.noor.prayer.alerts.PlannedAlert
import com.noor.prayer.alerts.PrayerAlarm
import com.noor.testing.steadyComposeRule
import kotlinx.coroutines.flow.MutableStateFlow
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
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale

/**
 * (26 December 2026) Until the prayer times are worked out, the pages hold their room with hours that are no prayer times
 * ([AdhanViewModel.roomFor]: 6:00, 12:00). None of them may ever be seen or heard. Every page that holds this room is opened
 * twice while the answer is held back, each time with other hours in the room: not one pixel may differ, and no time is in what
 * TalkBack reads. (Once the times are there both must: the pictures differ and a time is read, or this test sees nothing.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1400dp-hdpi")
class NoTimeBeforeItIsKnownTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private var page by mutableStateOf<(@Composable () -> Unit)?>(null)
    private var fresh by mutableIntStateOf(0)
    private var arabic by mutableStateOf(false)

    @Test fun theRoomsHoursAreNeitherSeenNorHeard() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        val zone = ZoneId.of("Asia/Dubai")
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone()
            repo.updateAlerts { s -> Prayer.entries.fold(s.copy(enabled = true, device = AlertDevice.PHONE)) { x, q -> x.with(q, x.alert(q).copy(enabled = true)) }.withAlarm(PrayerAlarm(0, Prayer.FAJR, 25, false, label = "Wake")) }
        }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale) }
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalContext provides base.createConfigurationContext(config), LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr, LocalActivityResultRegistryOwner provides rule.activity) {
                NoorTheme(ThemeMode.DARK) { key(fresh) { page?.invoke() } }
            }
        }
        val answer = DailyConfig::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(DailyConfig) as Mutex
        val kept = DailyConfig::class.java.getDeclaredField("kept").apply { isAccessible = true }
        /** What Android is armed with, as the alerts' store has it: of this the room is made. */
        val store = Class.forName("com.noor.alerts.AlertStore"); val arm = store.declaredMethods.first { it.name == "setArmed" }.apply { isAccessible = true }
        fun armed(hour: ((Prayer) -> Pair<Int, Int>)?) {
            val day = LocalDate.now(zone).plusDays(1); val s = runBlocking { repo.current() }.alerts
            arm.invoke(store.getField("INSTANCE").get(null), app, if (hour == null) emptyList<PlannedAlert>() else Prayer.entries.map { p -> hour(p).let { (h, m) -> PlannedAlert(p, day, day.atTime(h, m).atZone(zone).toInstant(), s.alert(p)) } })
        }
        var vm: AdhanViewModel? = null
        fun settle(times: Int = 25) {
            for (i in 0 until times) {
                // (Nothing is in the way of the alerts: with something to fix the head says that.)
                @Suppress("UNCHECKED_CAST")
                vm?.let { (AdhanViewModel::class.java.getDeclaredField("_readiness").apply { isAccessible = true }.get(it) as MutableStateFlow<Readiness>).value = Readiness() }
                Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8)
            }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun picture(): IntArray { val v = rule.activity.window.decorView; val b = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888); v.draw(Canvas(b)); return IntArray(v.width * v.height).also { b.getPixels(it, 0, v.width, 0, 0, v.width, v.height) } }
        /** Where two pictures differ, in bands of 24 px: from x to x, and the first two colours. */
        fun where(a: IntArray, b: IntArray): String { val w = rule.activity.window.decorView.width; return a.indices.filter { a[it] != b[it] }.groupBy { it / w / 24 }.entries.joinToString("; ") { (k, v) -> "y ${k * 24}: x ${v.minOf { it % w }}..${v.maxOf { it % w }}, ${v.size} px, %08x and %08x".format(a[v[0]], b[v[0]]) } }
        /** Whatever words are in the tree TalkBack reads, of every kind (a text, a name, a state, what a touch does). */
        fun heard(): List<String> = rule.onAllNodes(SemanticsMatcher("any") { true }).fetchSemanticsNodes().flatMap { n: SemanticsNode -> n.config.map { (_, v) -> v.toString() } }
        val time = Regex("\\p{Nd}{1,2}[:.٫]\\p{Nd}{2}")
        val wrong = mutableListOf<String>()

        for ((ar, numerals, format) in listOf(Triple(false, Numerals.WESTERN, TimeFormat.H12), Triple(false, Numerals.WESTERN, TimeFormat.H24),
            Triple(true, Numerals.ARABIC_INDIC, TimeFormat.H12), Triple(true, Numerals.WESTERN, TimeFormat.H24))) {
            runBlocking { repo.setNumerals(numerals); repo.setTimeFormat(format) }
            val s = runBlocking { repo.current() }; val id = s.alerts.alarms.first().id
            for ((name, show) in listOf<Pair<String, @Composable (AdhanViewModel) -> Unit>>(
                "the Adhan page" to { AdhanScreen(PaddingValues(), {}, {}, {}, only = 0, vm = it) }, "the alarms" to { AdhanScreen(PaddingValues(), {}, {}, {}, only = 1, vm = it) },
                "an alarm's page" to { AlarmScreen(PaddingValues(), id, {}, vm = it) }, "a prayer's page" to { PrayerAlertScreen(PaddingValues(), Prayer.DHUHR, {}, {}, vm = it) })) {
                val what = "$name, ${if (ar) "Arabic" else "English"}, $numerals, $format"
                var opens = 0
                fun open(): IntArray { if (opens++ == 1) { val d = LocalDate.now(zone); arm.invoke(store.getField("INSTANCE").get(null), app, Prayer.entries.map { q -> val at = if (q == Prayer.SHURUQ) java.time.Instant.now().plusSeconds(2400) else d.plusDays(1).atTime(12, 22).atZone(zone).toInstant(); PlannedAlert(q, d, at, s.alerts.alert(q)) }) }; val m = AdhanViewModel(app); vm = m; rule.runOnUiThread { arabic = ar; page = { show(m) }; fresh++ }; settle(); return picture() }
                val hours = mutableListOf<List<Any>>(); val pictures = mutableListOf<IntArray>()
                runBlocking { answer.lock() }; kept.set(DailyConfig, emptyMap<Any?, Any?>())
                try {
                    // (As many digits in both, or their room would not be the same.)
                    for (hour in listOf<((Prayer) -> Pair<Int, Int>)?>(null, { p -> if (p == Prayer.DHUHR) 11 to 11 else 3 to 33 })) {
                        // (The app arms its real alerts 400 ms after a setting changed: should it do so in between, the room has their hours,
                        // and from Fajr to Shuruq the head's bell is Shuruq's, a notification's. That picture is not the one asked for.)
                        fun room() = vm!!.roomFor(s).today.mapValues { (_, at) -> at.atZone(zone).toLocalTime() }
                        val mine = Prayer.entries.associateWith { p -> (hour?.invoke(p) ?: if (p == Prayer.DHUHR) 12 to 0 else 6 to 0).let { (h, m) -> java.time.LocalTime.of(h, m) } }
                        var seen: IntArray; var tries = 0
                        do { armed(hour); seen = open() } while (room() != mine && ++tries < 5)
                        if (room() != mine) wrong += "$what: the room has other hours than it was given: ${room()}"
                        pictures += seen; val m = vm!!; hours += room().values.toList()
                        if (m.rings.value.of != null || m.next.value != null) wrong += "$what: the answer was not held back"
                        heard().filter { time.containsMatchIn(it) }.let { if (it.isNotEmpty()) wrong += "$what: heard before it is known: $it" }
                    }
                } finally { answer.unlock() }
                if (hours[0] == hours[1]) wrong += "$what: the room's hours were the same twice: ${hours[0]}"
                val differ = pictures[0].indices.count { pictures[0][it] != pictures[1][it] }
                println("before it is known: $what: hours ${hours[0].distinct()} and ${hours[1].distinct()}, $differ pixels differ")
                if (differ != 0) wrong += "$what: the room's hours are seen: $differ pixels differ, ${where(pictures[0], pictures[1])}, with ${hours[0].distinct()} and ${hours[1].distinct()}"
                // The counter-check: known, a time is heard and seen.
                var known = false; for (i in 0 until 60) { if (heard().any { time.containsMatchIn(it) }) { known = true; break }; settle(8) }
                if (!known) wrong += "$what: no time is heard once it is known: ${heard().take(12)}"
                if (picture().contentEquals(pictures[1])) wrong += "$what: no time is seen once it is known"
            }
        }
        assertEquals("", wrong.joinToString("\n"))
    }
}
