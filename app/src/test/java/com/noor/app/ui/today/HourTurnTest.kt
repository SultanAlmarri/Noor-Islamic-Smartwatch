package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
import com.noor.app.ui.theme.Backdrop
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.Sky
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * (26 December 2026) The hour turns: at a prayer's own second its name, time and words are there at once, and only the light
 * takes its time: the lit pane glides from the old row to the new one, and the new sky's light passes once down the page.
 * Then the picture is what it is without any of this. Nothing moves without Android's animations, or for a prayer that began
 * while nobody looked.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class HourTurnTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun picture(name: String? = null): Bitmap {
        val root = rule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { b ->
            root.draw(Canvas(b))
            if (name != null) File("build/design").apply { mkdirs() }.let { d -> File(d, "$name.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) } }
        }
    }
    private fun middle(word: String): Int = rule.onAllNodesWithText(word, useUnmergedTree = true).fetchSemanticsNodes().maxOf { it.boundsInRoot.center.y }.toInt()
    private fun Bitmap.grey(x: Int, y: Int): Float { val p = getPixel(x, y); return (0.2126f * ((p shr 16) and 255) + 0.7152f * ((p shr 8) and 255) + 0.0722f * (p and 255)) }
    private fun Bitmap.far(o: Bitmap, from: Int, to: Int): Int {
        var most = 0
        for (y in from until to step 2) for (x in 0 until width step 2) { val a = getPixel(x, y); val b = o.getPixel(x, y); for (s in intArrayOf(0, 8, 16)) most = maxOf(most, abs(((a shr s) and 255) - ((b shr s) and 255))) }
        return most
    }

    @Test fun thePaneGlidesAndTheLightPasses() {
        val h = RenderHarness(rule)
        val tables = (RuntimeEnvironment.getApplication() as NoorApplication).container.timetables
        fun at(hour: Int, minute: Int, second: Int = 0) = ZonedDateTime.of(2026, 12, 25, hour, minute, second, 0, ZoneId.of("Asia/Dubai")).toInstant()
        h.settings = RenderHarness.DUBAI; h.clock = at(17, 39, 59); h.tabRoute = com.noor.app.Routes.PRAYERS
        val place = PrayerProvider.place(h.settings)!!; val profile = PrayerProvider.profile(h.settings, place); val cache = DayCache(tables)
        h.screen = { pad ->
            val state = Schedule.state(h.clock, place.zone) { cache.get(h.settings, place, profile, it) }
            TodayContent(TodayUi(h.settings, place, profile, PrayerProvider.authority(h.settings, place), h.clock, state, h.clock.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null), pad, { cache.resolved(h.settings, place, profile, it) }, {}, {}, {})
        }
        h.ambient = true
        rule.mainClock.autoAdvance = false
        h.start()
        fun settle() { rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle(); rule.mainClock.advanceTimeBy(2500); rule.waitForIdle() }
        for (i in 0 until 400) { rule.mainClock.advanceTimeByFrame(); if (rule.onAllNodesWithText("Isha", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()) break }
        settle()
        fun now(p: String): Boolean { val n = rule.onAllNodesWithText("Now", useUnmergedTree = true).fetchSemanticsNodes().maxOfOrNull { it.boundsInRoot.center.y } ?: return false; return abs(n - middle(p)) < 80f }

        val first = middle("Fajr") - 90; val last = middle("Isha") + 110
        /** Where the pane is: just inside its edge (22 dp in, before the discs) against the bare page just outside it (12 dp in). */
        fun lit(b: Bitmap, y: Int) = abs(b.grey(66, y) - b.grey(36, y))
        fun pane(b: Bitmap): ClosedFloatingPointRange<Float>? {
            // The longest lit stretch: a step of the page's own gradient is lit for a moment too, but it is no row.
            var best: ClosedFloatingPointRange<Float>? = null; var from = -1
            for (y in first..last + 3 step 3) {
                if (y <= last && lit(b, y) > 1.2f) { if (from < 0) from = y } else if (from >= 0) { if (y - from > 90 && y - from > (best?.let { it.endInclusive - it.start } ?: 0f)) best = from.toFloat()..(y - 3).toFloat(); from = -1 }
            }
            return best
        }
        fun mid(b: Bitmap) = pane(b)?.let { (it.start + it.endInclusive) / 2 } ?: -1f

        for ((name, theme) in listOf("dark" to com.noor.app.data.ThemeMode.DARK, "light" to com.noor.app.data.ThemeMode.LIGHT)) {
            h.theme = theme; h.ambient = true; h.clock = at(17, 39, 59); settle()
            assertTrue("$name: Asr is on", now("Asr"))
            val before = picture("hourturn_${name}_before"); val asr = mid(before)
            assertTrue("$name: the pane is Asr's: $asr, ${middle("Asr")}", abs(asr - middle("Asr")) < 40)
            h.clock = at(17, 40)
            val mids = ArrayList<Float>(); val light = Array(2) { ArrayList<Float>() }; val ys = intArrayOf(middle("Shuruq"), middle("Isha"))
            for (i in 0 until 110) {
                rule.mainClock.advanceTimeByFrame()
                assertTrue("$name, frame $i: \"Now\" stands at Maghrib at once", now("Maghrib"))
                val b = picture(if (i in intArrayOf(0, 12, 24, 36, 48, 60, 80)) "hourturn_${name}_%03d".format(i) else null); mids += mid(b); for (k in 0..1) light[k] += b.grey(12, ys[k])
            }
            settle()
            val after = picture("hourturn_${name}_after"); val maghrib = mid(after)
            println("HOUR TURN $name: pane $asr -> $maghrib by ${mids.filterIndexed { i, _ -> i % 8 == 0 }}")
            println("HOUR TURN $name: light at Shuruq's row ${light[0].filterIndexed { i, _ -> i % 8 == 0 }}, at Isha's ${light[1].filterIndexed { i, _ -> i % 8 == 0 }}")
            assertTrue("$name: the pane is Maghrib's in the end: $maghrib, ${middle("Maghrib")}", abs(maghrib - middle("Maghrib")) < 40)
            assertTrue("$name: it begins where it was: ${mids[0]} from $asr", abs(mids[0] - asr) < 12)
            assertTrue("$name: it never jumps", mids.zipWithNext().all { (a, b) -> b - a in -3f..(maghrib - asr) * 0.2f })
            assertTrue("$name: it is seen on its way", mids.count { it > asr + 15 && it < maghrib - 15 } >= 12)
            for (k in 0..1) assertTrue("$name: the light passes and is gone", light[k].max() - light[k].first() > (if (theme == com.noor.app.data.ThemeMode.DARK) 6f else 2f) && abs(light[k].last() - light[k].first()) < 2f)
            assertTrue("$name: from the horizon down", light[0].indexOf(light[0].max()) + 15 < light[1].indexOf(light[1].max()))

            // At rest it is the picture of the app without any movement, and without Android's animations it stands at once.
            h.ambient = false; h.clock = at(17, 39, 59); settle(); h.clock = at(17, 40)
            // (With nothing moving the new time is handed on only when the app is asked whether it is idle.)
            rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame(); val atOnce = mid(picture()); settle()
            assertTrue("$name: no animations, no way: $atOnce", abs(atOnce - maghrib) < 4)
            assertEquals("$name: the resting picture is as ever", 0, picture().far(after, middle("Fajr") - 60, last))
            // Taken up again a minute later: nobody saw it begin.
            h.ambient = true; h.clock = at(17, 39, 50); settle(); h.clock = at(17, 41); rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.mainClock.advanceTimeByFrame()
            assertTrue("$name: a prayer that began before is just there", abs(mid(picture()) - maghrib) < 4)
            // A finger on the page while it runs: it is over in a moment, and nothing else happens.
            h.clock = at(17, 39, 59); settle(); h.clock = at(17, 40); rule.waitForIdle(); repeat(16) { rule.mainClock.advanceTimeByFrame() }
            val onTheWay = mid(picture())
            rule.onRoot().performTouchInput { down(androidx.compose.ui.geometry.Offset(width / 2f, height * 0.2f)) }
            val left = (0 until 12).map { rule.mainClock.advanceTimeByFrame(); mid(picture()) }
            rule.onRoot().performTouchInput { cancel() }
            assertTrue("$name: a touch ends it: $onTheWay, then $left", onTheWay > asr + 15 && onTheWay < maghrib - 15 && abs(left.last() - maghrib) < 4)
            // Fajr: the new day has no lit row before it, and the pane comes up in its place.
            h.clock = at(5, 38, 59); settle(); val none = pane(picture()); h.clock = at(5, 39)
            val rising = (0 until 60).map { rule.mainClock.advanceTimeByFrame(); lit(picture(), middle("Fajr")) }
            assertEquals("$name: no pane before Fajr", null, none)
            assertTrue("$name: Fajr's comes up: $rising", rising[0] < 1f && rising.zipWithNext().all { (a, b) -> b - a < 2.6f } && rising.last() > 1.2f)
        }
    }

    /** The words on the page stay readable while the light passes over them, on the pane too. */
    @Test fun theLightNeverHidesAWord() {
        val worst = mutableMapOf<String, Pair<Double, String>>()
        for ((name, c) in listOf("night" to NightColors, "day" to DayColors)) for (p in Prayer.entries) for (e in -90..90) for (evening in listOf(false, true)) {
            if (!LitRow.runs(p, e, evening)) continue
            val b = Backdrop.of(e.toDouble(), evening, c.isDark)
            for (k in 44..88 step 4) {
                val f = k / 100f; val sky = if (f < 0.55f) Sky.mix(b.top, b.middle, f / 0.55f) else Sky.mix(b.middle, b.bottom, (f - 0.55f) / 0.45f)
                val page = b.glow.copy(alpha = b.glow.alpha * (1f - (1.02f - f) / 0.62f).coerceIn(0f, 1f)).compositeOver(sky)
                for (t in 0..20) {
                    val lit = HourLight.colour(p, c.isDark).copy(alpha = HourLight.alpha(t / 20f, (f - 0.42f) / 0.58f, c.isDark, 0.08f)).compositeOver(page)
                    for ((tn, fg) in mapOf("textPrimary" to c.textPrimary, "textSecondary" to c.textSecondary, "textMuted" to c.textMuted, "goldText" to c.goldText)) {
                        val r = Sky.contrast((fg as Color).compositeOver(lit), lit); if (r < (worst["$name $tn"]?.first ?: 99.0)) worst["$name $tn"] = r to "$p e=$e at=$f t=${t / 20f}"
                    }
                }
            }
        }
        println("HOUR LIGHT: $worst")
        assertTrue("below 4.5:1: ${worst.filterValues { it.first < 4.5 }}", worst.values.all { it.first >= 4.5 })
    }
}
