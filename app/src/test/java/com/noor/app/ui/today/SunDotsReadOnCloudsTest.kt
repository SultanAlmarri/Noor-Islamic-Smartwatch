package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.math.abs

/**
 * (26 December 2026) The way still to go, a string of small gold dots, is read on the brightest clouds too: there gold on
 * white was not to be seen, and the path looked as if it ended at the Sun (the lead, of the phone's film of a morning
 * under bright clouds). Each dot has a soft dark edge now, and by day its gold is full, with no dull middle. The path is
 * drawn by the same code over all three levels' skies; here over Medium's and Low's (Best's needs a phone's graphics). And
 * the way the Sun has come stays one smooth gold line, which the dots ahead never outdo: their dark edge does not show
 * along its sides, and for the same length of the way they change the picture less than it does.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SunDotsReadOnCloudsTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun everyDotStandsOffTheCloudBehindIt() {
        val zone = ZoneId.of("Asia/Dubai"); val date = LocalDate.of(2026, 12, 26); val point = GeoPoint(25.2048, 55.2708)
        val config = WatchConfig(point = point, zoneId = zone.id, placeEn = "Dubai", placeAr = null, fromGps = false, profileId = Profiles.MWL.id, asrSchool = null,
            highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val events = config.day(date).let { day -> Prayer.entries.mapNotNull { q -> day.instant(q)?.let { q to it } } }
        val s = SkyScene(SunPath.of(date, point, zone), events, ZonedDateTime.of(date.atTime(7, 30), zone).toInstant(), Prayer.DHUHR, 16, false,
            Terrain.DUNES, SEED, 77L, latitude = point.latitude, longitude = point.longitude)
        val layout = SceneLayout(cloudTop = 229f / 400f, arcTop = 237f / 400f, horizon = 318f / 400f, ground = 394f / 400f)
        var shown by mutableStateOf(s.nowFraction); var low by mutableStateOf(false); var path by mutableStateOf(true)
        SkyCompute.synchronous = true
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.625f), LocalAmbientMotion provides false) {
                Box(Modifier.requiredSize(412.dp, 400.dp).testTag("sky")) {
                    LivingSky(s, layout, shown, scrubbing = false, page = Color(0xFF0E1A33), description = "", modifier = Modifier.fillMaxSize(), stillTime = 0.1f, simple = low, pathShown = path)
                }
            }
        }
        rule.mainClock.autoAdvance = false
        val d = 2.625f
        fun picture(): Bitmap {
            repeat(3) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(700); rule.mainClock.advanceTimeByFrame() }
            val r = rule.onNodeWithTag("sky").fetchSemanticsNode().boundsInRoot
            val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
            return Bitmap.createBitmap(b, r.left.toInt(), r.top.toInt(), r.width.toInt(), r.height.toInt())
        }
        fun lin(v: Int): Double { val x = v / 255.0; return if (x <= 0.04045) x / 12.92 else Math.pow((x + 0.055) / 1.055, 2.4) }
        fun luminance(c: Int) = 0.2126 * lin(c shr 16 and 255) + 0.7152 * lin(c shr 8 and 255) + 0.0722 * lin(c and 255)
        val wrong = ArrayList<String>(); var bright = 0
        for (simple in listOf(false, true)) for (hour in listOf(7.5, 8.5, 10.0, 11.5, 13.5, 17 + 1 / 3.0)) {
            low = simple; shown = hour / 24; val name = "${if (simple) "low" else "medium"} ${(hour * 100).toInt() / 100.0}"
            path = false; val without = picture(); path = true; val with = picture()
            java.io.File("build/design").mkdirs()
            java.io.File("build/design/sunpath_dots_${name.replace(' ', '_')}.png").outputStream().use { with.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val g = SkyGeometry(s, 412 * d, 318 * d, 237 * d, 394 * d, SunDisc.radius(false, simple, false, 412 * d, d))
            fun at(f: Double) = androidx.compose.ui.geometry.Offset(g.x(f), g.y(s.elevationAt(f), f))
            val sun = at(shown); val marks = s.events.map { (_, t) -> at(s.path.fraction(t)) }
            // The way ahead, in pieces as long as the dots are apart: each has one dot, and somewhere in it the picture with
            // the path stands off the same picture without it.
            var f = shown; var from = sun; var most = 1.0; var behind = 0.0; var length = 0f; var worst = 99.0; var pieces = 0
            var dull = 255; var dullest = 0
            while (f < g.dayTo) {
                f += 0.5 / 1440; val p = at(f); length += (p - from).getDistance(); from = p
                val rr = (2.5f * d).toInt()
                for (y in (p.y.toInt() - rr)..(p.y.toInt() + rr)) for (x in (p.x.toInt() - rr)..(p.x.toInt() + rr)) {
                    if (x !in 0 until with.width || y !in 0 until with.height) continue
                    val a = luminance(with.getPixel(x, y)); val b = luminance(without.getPixel(x, y))
                    most = maxOf(most, (maxOf(a, b) + 0.05) / (minOf(a, b) + 0.05)); behind = maxOf(behind, b)
                    val c = with.getPixel(x, y); dull = minOf(dull, maxOf(abs((c shr 16 and 255) - 255), abs((c shr 8 and 255) - 217), abs((c and 255) - 138)))
                }
                if (length < 5.5f * d) continue
                val clear = (p - sun).getDistance() > 34 * d && marks.all { (p - it).getDistance() > 16 * d } && p.y < 312 * d
                if (clear) {
                    pieces++; worst = minOf(worst, most); if (behind > 0.6) bright++
                    if (most < 1.6) wrong += "$name at x ${(p.x / d).toInt()} dp: %.2f to 1 on a sky of luminance %.2f".format(most, behind)
                    dullest = maxOf(dullest, dull); if (dull > 12) wrong += "$name at x ${(p.x / d).toInt()} dp: a dull middle, $dull of 255 from the gold"
                }
                length = 0f; most = 1.0; behind = 0.0; dull = 255
            }
            // The way the Sun has come, looked at along both its sides: no beads.
            var rough = 1.0
            for (side in listOf(-1.5f, 1.5f)) {
                var before = -1.0; var h = g.dayFrom; from = at(h); length = 0f
                while (h < shown) {
                    h += 0.1 / 1440; val p = at(h); val step = p - from; length += step.getDistance()
                    if (length < 1.1f * d) { from = p; continue }
                    val across = androidx.compose.ui.geometry.Offset(-step.y, step.x) / step.getDistance() * (side * d)
                    val x = (p.x + across.x).toInt(); val y = (p.y + across.y).toInt(); from = p; length = 0f
                    if ((p - sun).getDistance() < 34 * d || marks.any { (p - it).getDistance() < 16 * d } || p.y > 312 * d) { before = -1.0; continue }
                    val now = (luminance(with.getPixel(x, y)) + 0.05) / (luminance(without.getPixel(x, y)) + 0.05)
                    if (before > 0) rough = maxOf(rough, maxOf(now, before) / minOf(now, before))
                    before = now
                }
            }
            // How much the path changes the picture for each dp of its way: the dots ahead against the gold line.
            fun weight(begin: Double, end: Double): Double {
                val seen = HashSet<Int>(); var sum = 0.0; var way = 0f; var q = begin; var was = at(q)
                while (q < end) {
                    q += 0.5 / 1440; val p = at(q); val step = (p - was).getDistance(); was = p
                    if ((p - sun).getDistance() < 34 * d || marks.any { (p - it).getDistance() < 16 * d } || p.y > 312 * d) continue
                    way += step; val rr = (3 * d).toInt()
                    for (y in (p.y.toInt() - rr)..(p.y.toInt() + rr)) for (x in (p.x.toInt() - rr)..(p.x.toInt() + rr))
                        if (x in 0 until with.width && y in 0 until with.height && seen.add(y * with.width + x)) sum += abs(luminance(with.getPixel(x, y)) - luminance(without.getPixel(x, y)))
                }
                return if (way > 20 * d) sum / way / d else -1.0
            }
            val dots = weight(shown, g.dayTo); val line = weight(g.dayFrom, shown)
            println("DOTS $name: $pieces dots, the faintest %.2f to 1; along the way passed %.2f to 1 from place to place; the dullest middle $dullest of 255 from the gold; the dots' weight %.2f, the line's %.2f".format(worst, rough, dots, line))
            if (dots > 0 && line > 0 && dots > line) wrong += "$name: the dots are louder than the gold line, %.2f against %.2f".format(dots, line)
            if (rough > 1.25) wrong += "$name: beads along the gold line, %.2f to 1 from place to place".format(rough)
        }
        println("DOTS on bright cloud: $bright")
        // In the dark their gold is as quiet as it always was; it grows with the light of the day, never at a stroke (a quarter of a degree: about a minute).
        for (e in listOf(-40.0, -12.0, -6.0, -4.0)) assertEquals("the Sun at $e", 0.70f, SunDots.gold(SunDots.bright(e)), 0f)
        var gold = SunDots.gold(SunDots.bright(-12.0)); var e = -12.0
        while (e < 60) { e += 0.25; val now = SunDots.gold(SunDots.bright(e)); assertTrue("the Sun at $e: $gold, then $now", now - gold in -0.0001f..0.02f); gold = now }
        assertEquals(0.97f, gold, 0.001f)
        assertTrue("no bright cloud behind the dots: the test sees nothing ($bright)", bright >= 20)
        assertTrue("${wrong.size} dots are lost:\n" + wrong.take(40).joinToString("\n"), wrong.isEmpty())
    }

    private companion object { const val SEED = 5L }
}
