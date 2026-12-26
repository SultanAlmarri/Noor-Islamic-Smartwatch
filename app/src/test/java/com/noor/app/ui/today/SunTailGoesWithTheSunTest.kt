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
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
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
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun atNightTheGoldLineIsOneLineToItsEnd() {
        val zone = ZoneId.of("Asia/Dubai"); val date = LocalDate.of(2026, 12, 26); val point = GeoPoint(25.2048, 55.2708)
        val s = SkyScene(SunPath.of(date, point, zone), emptyList(), ZonedDateTime.of(date.atTime(21, 30), zone).toInstant(), Prayer.FAJR, 16, false,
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
        // (As the path's layer makes it.)
        fun geometry(w: Float, h: Float) = SkyGeometry(s, w, h * layout.horizon, h * layout.arcTop, h * layout.ground, SunDisc.radius(false, low, false, w, 2.625f))
        /** The most blue on the line at [f] (gold has little, the pale tail much), at the moment [at]. */
        fun blueAt(at: Double, vararg f: Double): List<Int> {
            shown = at
            repeat(3) { androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); rule.mainClock.advanceTimeBy(200); rule.mainClock.advanceTimeByFrame() }
            val r = rule.onNodeWithTag("sky").fetchSemanticsNode().boundsInRoot
            val root = rule.activity.window.decorView; val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
            val g = geometry(r.width, r.height)
            return f.map { t ->
                val x = (r.left + g.x(t)).toInt(); val y = (r.top + g.y(s.elevationAt(t), t)).toInt()
                // (The line's own colour: the brightest pixel across it.)
                (-4..4).map { b.getPixel(x + it, y) }.maxBy { (it shr 16 and 255) + (it shr 8 and 255) + (it and 255) } and 255
            }
        }
        val minute = 1.0 / 1440
        for (simple in listOf(false, true)) {
            low = simple; val name = if (simple) "low" else "medium"
            val g = geometry(412 * 2.625f, 400 * 2.625f)
            val near = g.dayTo - 13 * minute; val far = g.dayTo - 45 * minute
            for (hour in listOf(19.0, 21.5)) {
                val (a, b) = blueAt(hour / 24, near, far)
                assertTrue("$name at $hour: the line's end is pale, blue $a of 255 beside $b before it", abs(a - b) < 30)
            }
            // It goes softly: no more than a sixth of the way in a minute.
            var last = blueAt(g.dayTo, near)[0]
            for (k in 1..14) {
                val now = blueAt(g.dayTo + k * minute, near)[0]
                assertTrue("$name, $k minutes after the Sun: from $last to $now of 255 in a minute", abs(now - last) < 40)
                last = now
            }
        }
    }
}
