package com.noor.app.ui.today

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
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
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.astro.SunPath
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.27) Settings → Home screen → Sun's path, off (the owner, 28 November 2026: "add an option to turn off the sun path.
 * Like, just keep everything, just remove the sun path from the home screen"): the home sky drawn with and without it
 * (the medium graphics' Canvas form and the low graphics). Off, the arc and the prayer marks are gone, and nothing else
 * changes: every pixel that differs lies within a few dp of the path or a mark. Software renders (build/design).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class SunPathSwitchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun offDrawsEverythingButThePath() {
        val zone = ZoneId.of("Asia/Dubai"); val date = LocalDate.of(2026, 11, 18); val point = GeoPoint(25.2048, 55.2708)
        val config = WatchConfig(point = point, zoneId = zone.id, placeEn = "Dubai", placeAr = null, fromGps = false,
            profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(),
            hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L)
        val day = config.day(date)
        val events = Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it } }
        val s = SkyScene(SunPath.of(date, point, zone), events, ZonedDateTime.of(date.atTime(15, 10), zone).toInstant(), Prayer.ASR, 8, false,
            Terrain.DUNES, 5L, 77L, latitude = point.latitude, longitude = point.longitude)
        val layout = SceneLayout(cloudTop = 229f / 400f, arcTop = 237f / 400f, horizon = 318f / 400f, ground = 394f / 400f)
        val shown = mutableStateOf(true)
        val simple = mutableStateOf(false)
        SkyCompute.synchronous = true
        rule.setContent {
            CompositionLocalProvider(LocalDensity provides Density(2.625f), LocalAmbientMotion provides false) {
                Box(Modifier.requiredSize(412.dp, 400.dp).testTag("sky")) {
                    LivingSky(s, layout, s.nowFraction, scrubbing = false, page = Color(0xFF0E1A33), description = "", modifier = Modifier.fillMaxSize(),
                        stillTime = 0.1f, simple = simple.value, pathShown = shown.value)
                }
            }
        }
        rule.mainClock.autoAdvance = false
        fun shot(): Bitmap {
            repeat(4) {
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(400)
                rule.mainClock.advanceTimeByFrame()
            }
            val r = rule.onNodeWithTag("sky").fetchSemanticsNode().boundsInRoot
            val root = rule.activity.window.decorView
            val all = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(android.graphics.Canvas(all))
            return Bitmap.createBitmap(all, r.left.toInt(), r.top.toInt(), r.width.toInt(), r.height.toInt())
        }
        val out = File("build/design").apply { mkdirs() }
        for (low in listOf(false, true)) {
            simple.value = low
            shown.value = true; val on = shot()
            shown.value = false; val off = shot()
            val name = if (low) "low" else "medium"
            File(out, "sun_path_on_$name.png").outputStream().use { on.compress(Bitmap.CompressFormat.PNG, 100, it) }
            File(out, "sun_path_off_$name.png").outputStream().use { off.compress(Bitmap.CompressFormat.PNG, 100, it) }
            val w = on.width; val h = on.height
            val a = IntArray(w * h); val b = IntArray(a.size)
            on.getPixels(a, 0, w, 0, 0, w, h); off.getPixels(b, 0, w, 0, 0, w, h)
            // Where the path and the marks are drawn (the geometry the sky uses), with room for the strokes and rings.
            val g = SkyGeometry(s, w.toFloat(), h * layout.horizon, h * layout.arcTop, h * layout.ground)
            val near = BooleanArray(a.size)
            val reach = (14 * 2.625f).toInt()
            fun mark(x: Float, y: Float) {
                for (dy in -reach..reach) for (dx in -reach..reach) {
                    val px = x.toInt() + dx; val py = y.toInt() + dy
                    if (px in 0 until w && py in 0 until h) near[py * w + px] = true
                }
            }
            // (Round 12b, the owner's wave, 9 December 2026) The path runs from the true midnight at one edge of the screen to
            // the next at the other (until then the clock's day, 0..1), and the day the Sun has come through so far is filled
            // with its light down to the horizon (its trail of light, drawn with the path and gone with it): that region is
            // the path's own too. Everything else must still be untouched by the switch.
            assertTrue("a day of the wave", g.wave)
            var f = g.edgeStart
            while (f <= g.edgeEnd) { mark(g.x(f), g.y(s.elevationAt(f), f)); f += 1.0 / 1440 }
            val hy = h * layout.horizon
            f = g.rise
            while (f <= minOf(s.nowFraction, g.set)) {
                val x = g.x(f); var y = g.y(s.elevationAt(f), f)
                while (y <= hy) { mark(x, y); y += reach.toFloat() }
                f += 1.0 / 1440
            }
            var differ = 0; var away = 0
            for (i in a.indices) if (a[i] != b[i]) { differ++; if (!near[i]) away++ }
            assertTrue("$name: the path's pixels change ($differ)", differ > 500)
            assertTrue("$name: $away pixels away from the path changed", away == 0)
        }
        SkyCompute.synchronous = false
    }
}
