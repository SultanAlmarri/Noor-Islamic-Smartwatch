package com.noor.app.design

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Looper
import android.os.PowerManager
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.NoorApplication
import com.noor.app.Routes
import com.noor.app.ui.adhan.AdhanScreen
import com.noor.app.ui.components.alive.DayLight
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.lang.ref.WeakReference
import kotlin.math.abs
import kotlin.math.pow

private typealias AppRule = AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>

private val NAMES = listOf("Fajr", "Shuruq", "Dhuhr", "Asr", "Maghrib", "Isha")

/** The Adhan tab as it is opened, and its six signs as they are drawn. */
private class AdhanPage(private val rule: AppRule) {
    val app = RuntimeEnvironment.getApplication() as NoorApplication
    private val opened = mutableIntStateOf(0)
    private val h: RenderHarness
    private val d get() = rule.density.density

    init {
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.updateAlerts { it.copy(enabled = true) } }
        // (What Android does not allow here is known, as from the second opening on: "3 things to fix" stands over the signs from the first
        // frame. Coming late it opens within 320 ms, 26 December 2026, and moves the signs by parts of a pixel while they are looked at.)
        com.noor.app.ui.adhan.AdhanViewModel.lastReadiness = com.noor.app.ui.adhan.AdhanViewModel.readinessOf(app)
        h = RenderHarness(rule).apply { ambient = true; tabRoute = Routes.ADHAN }
        // (The foot as the app gives it: what is in view ends where the tab bar begins.)
        val pad = PaddingValues(top = 28.dp, bottom = com.noor.app.TabBarSpace + com.noor.app.TabBarClear)
        h.screen = { key(opened.intValue) { if (opened.intValue > 0) AdhanScreen(pad, {}, {}, {}) } }
        h.start()
        rule.waitForIdle()
        rule.mainClock.autoAdvance = false
    }

    fun step() { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.mainClock.advanceTimeByFrame() }

    fun open(ambient: Boolean = true) {
        h.ambient = ambient
        opened.intValue++
        var n = 0
        do { step(); Thread.sleep(5) } while (rule.onAllNodes(hasText("Fajr") and hasClickAction()).fetchSemanticsNodes().isEmpty() && n++ < 600)
    }

    /** The middle of each sign on the screen, in pixels, and the edge of the tab bar over the page. */
    fun signs(): List<Pair<Int, Int>> = NAMES.map { name ->
        val b = rule.onAllNodes(hasText(name) and hasClickAction()).fetchSemanticsNodes().first().let { it.positionInWindow to it.size }
        (b.first.x + 33 * d).toInt() to (b.first.y + b.second.height / 2f).toInt()
    }

    fun bar(): Float = rule.onAllNodesWithText("Settings", useUnmergedTree = true).fetchSemanticsNodes().maxOf { it.boundsInWindow.top } - 36 * d

    fun picture(): Bitmap {
        val root = rule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
    }

    /** One sign's pixels: the round disc of 38 dp in its square, without what lies behind its corners. */
    fun sign(b: Bitmap, at: Pair<Int, Int>): IntArray {
        val s = (38 * d).toInt(); val out = IntArray(s * s)
        if (at.second + s / 2 < b.height && at.second - s / 2 >= 0) b.getPixels(out, 0, s, at.first - s / 2, at.second - s / 2, s, s)
        val m = (s - 1) / 2f; val r = s / 2f - d
        for (i in out.indices) if ((i % s - m) * (i % s - m) + (i / s - m) * (i / s - m) > r * r) out[i] = 0
        return out
    }
}

private fun red(p: Int) = p shr 16 and 255
private fun green(p: Int) = p shr 8 and 255
private fun blue(p: Int) = p and 255
/** How far two pictures of a sign are apart, per channel, over the disc (what lies outside it is 0 in both). */
private fun apart(a: IntArray, b: IntArray): Double = a.indices.filter { a[it] != 0 || b[it] != 0 }.let { disc ->
    disc.sumOf { abs(red(a[it]) - red(b[it])) + abs(green(a[it]) - green(b[it])) + abs(blue(a[it]) - blue(b[it])) } / (3.0 * disc.size.coerceAtLeast(1))
}
private fun lum(p: Int): Double = listOf(red(p) to 0.2126, green(p) to 0.7152, blue(p) to 0.0722).sumOf { (v, k) -> val x = v / 255.0; k * if (x <= 0.04045) x / 12.92 else ((x + 0.055) / 1.055).pow(2.4) }

/**
 * (The living app, A2) As Adhan is opened, the day's light goes once through the signs that are in view, in their order: it begins
 * when the page has come up, ends on the last sign in view and is over within 550 ms, and the white signs stay plain to see all
 * the while. It does not come again on going to the alarms and back, nor on coming back to the page; and not at all with Battery
 * Saver or "Remove animations". Read from the drawn page, frame by frame.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class DayLightTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theDayGoesThroughTheSignsOnce() {
        val page = AdhanPage(rule)

        /** For each sign in view, how far its picture is from what it is at rest, frame after frame. */
        fun film(): Pair<List<List<Double>>, Double> {
            // (Where the signs stand is read anew in every frame.)
            val all = (1..45).map { page.step(); val at = page.signs(); page.picture().let { b -> at.map { s -> page.sign(b, s) } } }
            val bar = page.bar(); val half = 19 * rule.density.density
            val inView = page.signs().indices.filter { page.signs()[it].second + half / 2 <= bar }
            val frames = all.map { f -> inView.map { f[it] } }
            val rest = frames.last()
            // How plainly the white sign stands out: its own pixels against those of the sky close by it.
            val plain = inView.indices.minOf { i ->
                val s = (38 * rule.density.density).toInt()
                val white = rest[i].indices.filter { lum(rest[i][it]) > 0.9 }
                if (white.size < 20) return@minOf 99.0      // (A sign that is off is not white.)
                val mine = white.toSet()
                val near = white.flatMap { w -> listOf(w - 4, w + 4, w - 4 * s, w + 4 * s) }.distinct().filter { n -> n in rest[i].indices && n !in mine && listOf(n - 1, n + 1, n - s, n + s, n - 2, n + 2).none { it in mine } }
                frames.minOf { f -> (white.map { w -> lum(f[i][w]) }.average() + 0.05) / (near.map { n -> lum(f[i][n]) }.average() + 0.05) }
            }
            return inView.indices.map { i -> frames.map { apart(it[i], rest[i]) } } to plain
        }
        val none = { what: String -> film().first.forEachIndexed { i, f -> assertTrue("$what: ${NAMES[i]} lights up again (${f.max()})", f.max() < 1.0) } }

        page.open()
        val (light, plain) = film()
        assertTrue("signs in view: ${light.size}", light.size >= 4)
        light.forEachIndexed { i, f -> assertTrue("${NAMES[i]} lights up: ${f.max()}", f.max() > 4.0) }
        val peaks = light.map { f -> f.indexOf(f.max()) }
        assertEquals("one after the other", peaks.sorted().distinct(), peaks)
        val first = light.minOf { f -> f.indexOfFirst { it > 1.0 } + 1 } * 16
        val last = light.maxOf { f -> f.indexOfLast { it > 1.0 } + 1 } * 16
        assertTrue("it begins when the page has come up: after $first ms", first in 125..225)
        assertTrue("it is over after $last ms", last in 440..550)
        assertTrue("it ends on the last sign in view", light.last().indexOfLast { it > 1.0 } == light.maxOf { f -> f.indexOfLast { it > 1.0 } })
        assertTrue("the white signs stand out clearly, at the least %.2f to 1".format(plain), plain >= 2.3)

        // To the alarms and back.
        for (to in listOf("Alarms", "Prayers")) {
            rule.onAllNodesWithText(to)[0].performClick()
            var n = 0
            do page.step() while (rule.onAllNodes(hasText("Fajr") and hasClickAction()).fetchSemanticsNodes().isEmpty() != (to == "Alarms") && n++ < 60)
            assertTrue("the page shows $to", n < 60)
        }
        none("back from the alarms")
        // The page made again, as on coming back from a prayer's own page.
        page.open(); none("back from another page")
        // A new opening, but with Battery Saver; then with "Remove animations".
        val power = Shadows.shadowOf(page.app.getSystemService(Context.POWER_SERVICE) as PowerManager)
        DayLight.had = WeakReference(null); power.setIsPowerSaveMode(true)
        page.open(); none("Battery Saver")
        DayLight.had = WeakReference(null); power.setIsPowerSaveMode(false)
        page.open(ambient = false); none("Remove animations")
        // And a new opening without either: there it is again (so the checks above did not pass for want of any light).
        DayLight.had = WeakReference(null)
        page.open()
        assertTrue("a new opening has its light", film().first.all { it.max() > 4.0 })
        rule.mainClock.autoAdvance = true
    }
}

/** (A2) A prayer switched off: the switch says so at once, and its sky goes dim softly, within a quarter of a second. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class SoftSkySwitchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theSkyGoesDownWithTheSwitch() {
        val page = AdhanPage(rule)
        page.open()
        repeat(60) { page.step() }
        val fajr = page.signs().first()
        fun state() = rule.onAllNodes(isToggleable()).fetchSemanticsNodes()
            .first { n -> n.config.getOrNull(SemanticsProperties.ContentDescription)?.any { "Fajr" in it } == true || n.config.getOrNull(SemanticsProperties.Text)?.any { "Fajr" in it.text } == true }
            .config[SemanticsProperties.ToggleableState]
        assertEquals("on at first", ToggleableState.On, state())
        val bright = page.sign(page.picture(), fajr)
        runBlocking { page.app.container.settings.updateAlerts { a -> a.with(com.noor.prayer.Prayer.FAJR, a.alert(com.noor.prayer.Prayer.FAJR).copy(enabled = false)) } }
        var n = 0
        while (state() == ToggleableState.On && n++ < 600) { page.step(); Thread.sleep(5) }
        assertEquals("switched off", ToggleableState.Off, state())
        val way = (0..40).map { if (it > 0) page.step(); page.sign(page.picture(), fajr) }
        val dark = way.last()
        val whole = apart(bright, dark)
        assertTrue("its sky goes dim: $whole", whole > 8.0)
        assertTrue("the switch says off while the sky is still bright", apart(way.first(), bright) < whole * 0.25)
        val part = way.count { apart(it, dark) > whole * 0.1 && apart(it, bright) > whole * 0.1 }
        assertTrue("softly, in $part steps between", part >= 4)
        val there = way.indexOfFirst { apart(it, dark) < whole * 0.02 } * 16
        assertTrue("dim after $there ms", there in 100..256)
        rule.mainClock.autoAdvance = true
    }
}
