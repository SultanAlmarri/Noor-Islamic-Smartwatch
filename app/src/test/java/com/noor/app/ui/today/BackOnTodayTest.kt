package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import com.noor.app.NoorApplication
import com.noor.app.Routes
import com.noor.app.data.AppSettings
import com.noor.app.data.KnownLocation
import com.noor.app.data.Numerals
import com.noor.app.data.PrayerProvider
import com.noor.app.data.TimeFormat
import com.noor.app.design.RenderHarness
import com.noor.app.util.Formatter
import com.noor.prayer.Countdowns
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.TimeZone
import kotlin.math.abs

/**
 * (26 December 2026; filmed on an Android 14 emulator: back on the home screen after 70 seconds, the countdown read
 * 70 seconds too much for a tenth of a second.) Whoever comes back to the home screen, from another tab or from
 * another app, sees this moment's countdown, prayer and day from the very first frame: after a minute, an hour, days, over a
 * prayer, over midnight, with the clock set back, in another time zone, at another place.
 *
 * The first frames are looked at while every calculation in the background is held up ([frames]): what they show is what
 * was known at once, however fast the machine is.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class BackOnTodayTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val app = RuntimeEnvironment.getApplication() as NoorApplication
    private val phoneZone = TimeZone.getDefault()
    private val dubai = ZoneId.of("Asia/Dubai")
    private var shown by mutableStateOf(true)
    private lateinit var vm: TodayViewModel
    private val wrong = ArrayList<String>()

    @After fun putBack() { HomeClock.clear(); TimeZone.setDefault(phoneZone) }

    private fun at(day: Int, h: Int, m: Int, s: Int): Instant = ZonedDateTime.of(2026, 12, day, h, m, s, 0, dubai).toInstant()
    private fun set(t: Instant) = HomeClock.at(t.toEpochMilli() + 300, 0.0)

    /** Real time for what is worked out in the background, until [done]. */
    private fun until(what: String, done: () -> Boolean) {
        val end = System.nanoTime() + 30_000_000_000L
        while (System.nanoTime() < end) {
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); rule.mainClock.advanceTimeByFrame()
            if (done()) return
            Thread.sleep(10)
        }
        throw AssertionError("never: $what")
    }

    /** The countdown the home screen owes at the clock's moment. */
    private fun due(): String {
        val s = runBlocking { app.container.settings.current() }
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place); val now = HomeClock.now()
        val state = Schedule.state(now, place.zone) { PrayerProvider.resolve(it, place, profile, s, app.container.timetables).day }
        return countdownText(Countdowns.of(state, now, s.elapsedAfterPrayer), Formatter(false, Numerals.WESTERN, TimeFormat.H12))
    }
    /** The ring that turns while the home screen has nothing to show. */
    private fun waits() = rule.onAllNodes(androidx.compose.ui.test.SemanticsMatcher.keyIsDefined(SemanticsProperties.ProgressBarRangeInfo), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
    private fun countdowns() = rule.onAllNodes(hasTestTag("countdown"), useUnmergedTree = true).fetchSemanticsNodes()
    private fun count(): List<String> = countdowns().map { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString() }

    /** All that is written where the eye sees it (the lists of the days either side stand out of sight, and one kept to be used again is not placed). */
    private fun said(): List<String> {
        val out = ArrayList<String>()
        val width = rule.activity.window.decorView.width
        fun walk(n: SemanticsNode) {
            if (!n.layoutInfo.isPlaced) return
            val b = n.boundsInWindow
            if (b.width > 1f && b.left < width - 2 && b.right > 2) {
                n.config.getOrNull(SemanticsProperties.Text)?.forEach { out += it.text }
                n.config.getOrNull(SemanticsProperties.ContentDescription)?.forEach { out += it }
            }
            n.children.forEach(::walk)
        }
        rule.onAllNodes(isRoot(), useUnmergedTree = true).fetchSemanticsNodes().forEach(::walk)
        return out.sorted()
    }
    private fun picture(): Bitmap {
        val root = rule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }
    private fun digits(p: Bitmap): IntArray {
        val b = countdowns().first().boundsInWindow; val w = b.width.toInt(); val h = b.height.toInt()
        return IntArray(w * h).also { p.getPixels(it, 0, w, b.left.toInt(), b.top.toInt(), w, h) }
    }
    /** A first frame that said something wrong, kept to be looked at. */
    private fun save(p: Bitmap, name: String) = File(File("build/design").apply { mkdirs() }, "$name.png").outputStream().use { p.compress(Bitmap.CompressFormat.PNG, 100, it) }
    private fun differ(a: IntArray, b: IntArray) = if (a.size != b.size) maxOf(a.size, b.size) else a.indices.count { i -> listOf(0, 8, 16).any { abs((a[i] shr it and 255) - (b[i] shr it and 255)) > 16 } }

    private class Look(val counts: List<List<String>>, val said: List<String>, val sky: Double, val whole: Bitmap, val digits: IntArray)

    /** Comes back by [back] and looks at the first [n] frames, with every calculation in the background held up meanwhile. */
    private fun frames(n: Int, back: () -> Unit): Look = synchronized(SunPaths) {
        // (The home screen's state is worked out with the day's sun path, which waits for this lock.)
        back()
        val counts = ArrayList<List<String>>(); var first = emptyList<String>(); var sky = Double.NaN; var whole: Bitmap? = null; var digits = IntArray(0)
        // (A page opened anew comes with the frame after the touch: from its first frame on, and never a turning ring before it.)
        androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
        rule.mainClock.advanceTimeByFrame()
        for (k in 1..5) if (countdowns().isEmpty() && !waits()) rule.mainClock.advanceTimeByFrame()
        for (i in 1..n) {
            if (i > 1) rule.mainClock.advanceTimeByFrame()
            counts += if (waits()) listOf("a turning ring") else count()
            if (i == 1 && waits()) return@synchronized Look(counts, first, sky, picture(), digits)
            if (i == 1) { first = said(); whole = picture(); digits = digits(whole); sky = OpeningSky.shownForTests }
        }
        Look(counts, first, sky, whole!!, digits)
    }

    private fun start(ambient: Boolean) {
        com.noor.app.sky.RealSky.forceOff = true
        rule.mainClock.autoAdvance = false
        // (The hint "Drag the sky" comes a frame after the page, once the width it must fit in is measured: it says nothing of the clock.)
        runBlocking { app.container.settings.setScrubHintDone() }
        vm = ViewModelProvider(rule.activity)[TodayViewModel::class.java]
        val h = RenderHarness(rule)
        h.tabRoute = Routes.PRAYERS; h.ambient = ambient
        h.screen = { pad ->
            // (As the app's own pages: what a page keeps for its return is kept.)
            val kept = rememberSaveableStateHolder()
            if (shown) kept.SaveableStateProvider("today") { TodayScreen(pad, {}, {}, vm) }
        }
        h.start()
    }

    private class Case(val name: String, val from: Instant, val to: Instant, val meanwhile: () -> Unit = {})

    private fun check(c: Case, way: String, leave: () -> Unit, back: () -> Unit, digits: Boolean) {
        set(c.from)
        until("${c.name}, $way: ${due()} before leaving, stands ${count()}") { count() == listOf(due()) && vm.ui.value?.now == HomeClock.now() }
        until("the lists either side") { true }
        repeat(60) { rule.mainClock.advanceTimeByFrame() }
        val old = due()
        leave()
        if (!shown) until("${c.name}, $way: gone") { count().isEmpty() }
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7))
        Thread.sleep(150)
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofSeconds(7))
        set(c.to); c.meanwhile()
        val right = due()
        assertTrue("${c.name}: the countdown is another one ($old)", old != right)
        val look = frames(8, back)
        look.counts.forEachIndexed { i, s -> if (s != listOf(right)) wrong += "${c.name}, $way, frame ${i + 1}: $s for $right" }
        until("${c.name}, $way: at rest") { count() == listOf(right) }
        repeat(5) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(200)); Thread.sleep(40); repeat(30) { rule.mainClock.advanceTimeByFrame() } }
        val rest = said()
        if (look.said != rest) save(look.whole, "back_${way.replace(' ', '_')}_${c.name.replace(' ', '_')}")
        if (look.said != rest) wrong += "${c.name}, $way, the first frame says ${look.said - rest.toSet()} for ${rest - look.said.toSet()}"
        if (abs(look.sky - OpeningSky.shownForTests) > 1e-4) wrong += "${c.name}, $way, the first frame's Sun stands at ${look.sky} of the day for ${OpeningSky.shownForTests}"
        if (digits) differ(look.digits, digits(picture())).let { if (it > 40) wrong += "${c.name}, $way, the first frame's digits: $it points differ from those at rest" }
    }

    private fun cases(): List<Case> {
        val s = runBlocking { app.container.settings.current() }
        val place = PrayerProvider.place(s)!!; val profile = PrayerProvider.profile(s, place)
        val maghrib = PrayerProvider.resolve(at(25, 12, 0, 0).atZone(dubai).toLocalDate(), place, profile, s, app.container.timetables).day.instant(Prayer.MAGHRIB)!!
        return listOf(
            Case("four seconds", at(25, 14, 0, 10), at(25, 14, 0, 14)),
            Case("70 seconds", at(25, 14, 0, 10), at(25, 14, 1, 20)),
            Case("an hour", at(25, 13, 20, 5), at(25, 14, 20, 5)),
            Case("over Maghrib", maghrib.minusSeconds(40), maghrib.plusSeconds(30)),
            Case("over midnight", at(25, 23, 59, 30), at(26, 0, 0, 40)),
            Case("a night", at(25, 21, 10, 0), at(26, 8, 31, 12)),
            Case("three days", at(25, 14, 0, 10), at(28, 9, 12, 7)),
            Case("the clock set back", at(25, 14, 0, 10), at(25, 11, 48, 30)),
            Case("another city", at(25, 14, 0, 10), at(25, 14, 3, 0)) { another("mak") },
        )
    }

    /** Another city chosen meanwhile, on another page; and what the app makes of it by itself, in its own time. */
    private fun another(id: String) {
        runBlocking { app.container.settings.setManualCity(id) }
        val end = System.nanoTime() + 1_500_000_000L
        while (System.nanoTime() < end) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(20)); Thread.sleep(10) }
    }

    @Test fun fromAnotherTab() {
        runBlocking { app.container.settings.setManualCity("dxb") }
        val cases = cases(); set(cases[0].from)
        start(ambient = true)
        for (c in cases) check(c, "from another tab", { rule.runOnUiThread { shown = false }; rule.mainClock.advanceTimeByFrame() }, { rule.runOnUiThread { shown = true } }, digits = false)
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }

    private fun fromAnotherApp(ambient: Boolean) {
        runBlocking { app.container.settings.setManualCity("dxb") }
        val cases = cases(); set(cases[0].from)
        start(ambient)
        val scenario = rule.activityRule.scenario
        for (c in cases) check(c, "from another app", { scenario.moveToState(Lifecycle.State.CREATED) }, { scenario.moveToState(Lifecycle.State.RESUMED) }, digits = !ambient)
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
    @Test fun fromAnotherApp() = fromAnotherApp(ambient = true)
    /** With the sky standing still the digits can be compared point by point: none of the old ones is still going. */
    @Test fun fromAnotherAppTheDigitsStand() = fromAnotherApp(ambient = false)

    /** The place is the phone's own and its clock changed zone on the way: the times are those of the new zone's clock. */
    @Test fun inAnotherTimeZone() {
        TimeZone.setDefault(TimeZone.getTimeZone("Asia/Dubai"))
        runBlocking { app.container.settings.saveLocation(KnownLocation(com.noor.prayer.GeoPoint(25.2048, 55.2708), "Asia/Dubai", "Dubai", "AE", null, System.currentTimeMillis()), automatic = true) }
        set(at(25, 14, 0, 10))
        start(ambient = true)
        check(Case("another time zone", at(25, 14, 0, 10), at(25, 14, 5, 0)) { TimeZone.setDefault(TimeZone.getTimeZone("Asia/Riyadh")) },
            "from another app", { rule.activityRule.scenario.moveToState(Lifecycle.State.CREATED) }, { rule.activityRule.scenario.moveToState(Lifecycle.State.RESUMED) }, digits = false)
        assertEquals("Asia/Riyadh", vm.ui.value?.place?.zone?.id)
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}
