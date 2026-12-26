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
 * (26 December 2026) The bright tail behind the Sun belongs to the Sun: when it has set, the tail goes too, softly. It had
 * stayed on the path all night, a pale piece with a blunt beginning on the gold line just before Maghrib's mark.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SunTailGoesWithTheSunTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun atNightTheGoldLineIsOneLineToItsEnd() {
        val zone = ZoneId.of("Asia/Dubai"); val date = LocalDate.of(2026, 12, 26); val point = GeoPoint(25.2048, 55.2708)
        // (A true day with its times: without a sunrise and a sunset the path is not the day's curve.)
        val config = WatchConfig(point = point, zoneId = zone.id, placeEn = "Dubai", placeAr = null, fromGps = false, profileId = Profiles.MWL.id, asrSchool = null,
            highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val events = config.day(date).let { day -> Prayer.entries.mapNotNull { q -> day.instant(q)?.let { q to it } } }
        val s = SkyScene(SunPath.of(date, point, zone), events, ZonedDateTime.of(date.atTime(21, 30), zone).toInstant(), Prayer.FAJR, 16, false,
            Terrain.DUNES, 5L, 77L, latitude = point.latitude, longitude = point.longitude)
        val layout = SceneLayout(cloudTop = 229f / 400f, arcTop = 237f / 400f, horizon = 318f / 400f, ground = 394f / 400f)
        var shown by mutableStateOf(s.nowFraction); var low by mutableStateOf(false)
        SkyCompute.synchronous = true
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.625f), LocalAmbientMotion provides false) {
                Box(Modifier.requiredSize(412.dp, 400.dp).testTag("sky")) {
                    LivingSky(s, layout, shown, scrubbing = false, page = Color(0xFF0E1A33), description = "", modifier = Modifier.fillMaxSize(), stillTime = 0.1f, simple = low, pathShown = true)
                }
            }
        }
        rule.mainClock.autoAdvance = false
        /**
         * The line's own colour a few dp over the horizon at the moment [at], on the evening's side and, at the same heights,
         * on the morning's (the curve is the same on both): the pixels where the path itself crosses each row. (Not the brightest
         * near it: at dusk that is now the line, now the glowing sky beside it.)
         */
        fun ends(at: Double): Pair<List<Int>, List<Int>> {
            shown = at
            repeat(3) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(200); rule.mainClock.advanceTimeByFrame() }
            val r = rule.onNodeWithTag("sky").fetchSemanticsNode().boundsInRoot
            val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
            val d = 2.625f; val g = SkyGeometry(s, 412 * d, 318 * d, 237 * d, 394 * d, SunDisc.radius(false, low, false, 412 * d, d))
            fun row(up: Float, evening: Boolean): Int {
                var f = if (evening) g.dayTo else g.dayFrom
                while (318 * d - g.y(0.0, f) < up * d) f += (if (evening) -0.05 else 0.05) / 1440
                return b.getPixel((r.left + g.x(f)).toInt(), (r.top + g.y(0.0, f)).toInt())
            }
            val ups = (4..9).map { it.toFloat() }
            return ups.map { row(it, true) } to ups.map { row(it, false) }
        }
        fun apart(a: Int, b: Int) = maxOf(abs((a shr 16 and 255) - (b shr 16 and 255)), abs((a shr 8 and 255) - (b shr 8 and 255)), abs((a and 255) - (b and 255)))
        fun hex(l: List<Int>) = l.joinToString(" ") { "%06X".format(it and 0xFFFFFF) }
        /** Gold or paler: more red than blue by far. The check must see the line at all. */
        fun onTheLine(l: List<Int>) = l.all { (it shr 16 and 255) > (it and 255) + 40 }
        val wrong = ArrayList<String>()
        for (simple in listOf(false, true)) {
            low = simple; val name = if (simple) "low" else "medium"
            for (hour in listOf(20.5, 21.5, 23.0)) {
                val (evening, morning) = ends(hour / 24)
                val most = evening.zip(morning).maxOf { (a, b) -> apart(a, b) }
                println("TAIL $name $hour: $most; evening ${hex(evening)}; morning ${hex(morning)}")
                assertTrue("$name at $hour: the line is not where this test looks (${hex(evening)}; ${hex(morning)})", onTheLine(evening) && onTheLine(morning))
                if (most > 40) wrong += "$name at $hour: the evening's end is $most of 255 from the morning's (${hex(evening)} against ${hex(morning)})"
            }
            // It goes softly: from half an hour after the Sun back to the moment it has set, minute by minute.
            val g = SkyGeometry(s, 412 * 2.625f, 318 * 2.625f, 237 * 2.625f, 394 * 2.625f, SunDisc.radius(false, simple, false, 412 * 2.625f, 2.625f))
            var last: List<Int>? = null; var largest = 0
            // (From eleven at night back to the setting: the sky's colours take a moment to follow, and are waited for.)
            repeat(6) { ends(g.dayTo + 3 / 1440.0) }
            for (k in 4..30) {
                val now = ends(g.dayTo + k / 1440.0).first
                last?.let { l -> val step = l.zip(now).maxOf { (a, b) -> apart(a, b) }; largest = maxOf(largest, step); println("TAIL $name, minute $k: step $step, ${hex(now)}"); if (step > 45) wrong += "$name, $k minutes after the Sun: $step of 255 in a minute" }
                last = now
            }
            println("TAIL $name: the largest step in a minute $largest of 255")
        }
        assertTrue(wrong.joinToString("\n"), wrong.isEmpty())
    }
}
