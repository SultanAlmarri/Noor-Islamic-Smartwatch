package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.mutableStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.astro.SunPath
import com.noor.testing.steadyComposeRule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/**
 * (25 December 2026) What [SkyDiscs] says to the words over the sky is where the discs are really drawn: the Sun and the
 * Moon are found in the drawn pictures themselves, the low graphics' and the drawn fallback's, with the sky raised as the
 * weather raises it; and while the sky is dragged what is drawn over it knows the new place in the same frame.
 * (The real and the GPU skies: SkyDiscsRuleTest.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class SkyDiscsTest {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()

    @Test fun theDiscsAreWhereTheyAreDrawn() {
        val zone = ZoneId.of("Asia/Dubai"); val date = LocalDate.of(2026, 12, 25); val here = GeoPoint(25.2048, 55.2708)
        val path = SunPath.of(date, here, zone)
        // (A clear day: the medium sky's clouds would stand before the discs.)
        val clear = (1L..500L).first { com.noor.app.sky.SkyDirector.weather(it, com.noor.app.sky.Biome.DUNES, com.noor.app.sky.Biome.DUNES.signatureYear).type == 0 }
        fun scene(h: Int, m: Int) = SkyScene(path, emptyList(), date.atTime(LocalTime.of(h, m)).atZone(zone).toInstant(), Prayer.FAJR, 16, false, Terrain.DUNES, clear, 77L, latitude = here.latitude, longitude = here.longitude)
        val layout = SceneLayout(cloudTop = 0.55f, arcTop = 0.58f, horizon = 0.78f, ground = 0.98f)
        val scene = mutableStateOf(scene(10, 30)); val low = mutableStateOf(true); val dragged = mutableStateOf<Double?>(null)
        var seen: SkyDiscs.Disc? = null; var draws = 0
        val discs = SkyDiscs()
        SkyCompute.synchronous = true
        MoonFace.load(RuntimeEnvironment.getApplication().assets)
        val lift = 60f
        discs.placed = { SkyDiscs.raised(it, lift, 0f) }
        lateinit var words: LayoutCoordinates
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                Box(Modifier.fillMaxSize()) {
                    Box(Modifier.offset(y = 20.dp).fillMaxWidth().height(430.dp).onPlaced { discs.header = it }) {
                        val s = scene.value
                        LivingSky(s, layout, dragged.value ?: s.nowFraction, scrubbing = dragged.value != null, page = Color(0xFF0E1A33), description = "",
                            modifier = Modifier.fillMaxSize().graphicsLayer { translationY = -lift }, simple = low.value, pathShown = false, discs = discs)
                        Box(Modifier.offset(30.dp, 40.dp).size(200.dp).graphicsLayer { scaleX = 0.8f; scaleY = 0.8f }.onPlaced { words = it }.drawBehind { seen = discs.sun; draws++ })
                    }
                }
            }
        }
        rule.mainClock.autoAdvance = false
        fun <T> now(read: () -> T): T { var r: T? = null; rule.runOnUiThread { r = read() }; @Suppress("UNCHECKED_CAST") return r as T }
        val root = rule.activity.window.decorView
        var shots = 0
        fun picture(): IntArray {
            repeat(6) {
                androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
                rule.mainClock.advanceTimeBy(400); rule.mainClock.advanceTimeByFrame()
                org.robolectric.shadows.ShadowLooper.idleMainLooper()
            }
            val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
            File("build/design").mkdirs(); File("build/design/discs_${shots++}.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
            return IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        }
        /**
         * Where [disc] is told to be, against where a disc of its size stands out most from what is round it, within three radii.
         * (26 December 2026) Measured by what is white, the least of the three colours, and by the disc's own edge: all of the disc
         * against the ring that touches it. The Sun and the Moon are white; what shines round them is coloured. Until then it was the
         * light of all three colours, the inner 0.8 of the disc against a ring away from it: that reads the same anywhere within 0.2
         * radii (2.8 px), and in the Moon's glow on the clouds, whose blue is as bright as the disc's own, small dark clouds beside
         * the Moon pulled it 3 px off a disc that was drawn where it is told. Now the place is found to the pixel, so the limit is 2.
         */
        fun near(what: String, disc: SkyDiscs.Disc?, p: IntArray) {
            assertTrue("$what is told of", disc != null)
            val told = now { words.localToRoot(Offset(disc!!.x, disc.y)) }; val r = now { (words.localToRoot(Offset(disc!!.x + disc.radius, disc.y)) - told).getDistance() }
            fun light(x: Int, y: Int) = p[y.coerceIn(0, root.height - 1) * root.width + x.coerceIn(0, root.width - 1)].let { minOf(it and 255, it shr 8 and 255, it shr 16 and 255) }
            fun standsOut(cx: Float, cy: Float): Float {
                var inner = 0L; var ni = 0; var outer = 0L; var no = 0; val far = (1.4f * r).toInt() + 1
                for (y in -far..far) for (x in -far..far) {
                    val px = (cx + x).toInt(); val py = (cy + y).toInt(); val q = kotlin.math.hypot(px + 0.5f - cx, py + 0.5f - cy) / r
                    if (q < 1f) { inner += light(px, py); ni++ } else if (q <= 1.4f) { outer += light(px, py); no++ }
                }
                return inner.toFloat() / ni - outer.toFloat() / no
            }
            var best = -1e9f; var drawn = Offset.Zero; val reach = (3 * r).toInt()
            for (dy in -reach..reach) for (dx in -reach..reach) { val s = standsOut(told.x + dx, told.y + dy); if (s > best) { best = s; drawn = Offset(told.x + dx, told.y + dy) } }
            println("$what: told $told, radius $r; stands out most, by $best, at $drawn; by ${standsOut(told.x, told.y)} where told")
            assertTrue("$what: told $told (radius $r), drawn $drawn", (told - drawn).getDistance() < 2f)
            assertTrue("$what: no disc stands out there ($best)", best > 25f)
        }

        for (level in listOf("low", "medium, drawn")) {
            low.value = level == "low"
            scene.value = scene(10, 30)
            val day = picture()
            near("$level: the Sun", now { discs.sunIn(words) }, day)
            scene.value = scene(17, 20)
            val evening = picture()
            near("$level: the low Sun", now { discs.sunIn(words) }, evening)
            scene.value = scene(21, 0)
            val night = picture()
            assertNull("$level: the Sun is down", now { discs.sunIn(words) })
            near("$level: the Moon", now { discs.moonIn(words) }, night)
        }

        // A drag, a frame at a time.
        low.value = true; scene.value = scene(12, 0); picture()
        val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        for (step in 0..12) {
            val f = 0.40 + step * 0.02; val before = draws
            rule.runOnUiThread { dragged.value = f }
            androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications()
            rule.mainClock.advanceTimeByFrame()
            rule.runOnUiThread { root.draw(Canvas(b)) }
            val s = scene.value; val d = rule.density.density; val w = root.width.toFloat(); val h = 430 * d
            val look = SkyLook.at(s, SkyView(s, w, h, d, layout, false, SunDisc.radius(false, true, false, w, d)), f)
            val told = SkyDiscs.sun(look, real = false, simple = true, gpu = false, w = w, density = d, golden = 0f)
            assertTrue("step $step: what lies over the sky is drawn again", draws > before)
            assertEquals("step $step: the dragged Sun, across", told.x, seen!!.x, 0.5f); assertEquals("step $step: the dragged Sun, down", told.y, seen!!.y, 0.5f)
        }

        // The real sky's: enlarged from the middle of the screen's foot, as its layer is.
        val m = android.graphics.Matrix().apply { setScale(1.2f, 1.2f, 540f, 2340f) }
        val p = floatArrayOf(300f, 700f).also { m.mapPoints(it) }
        val e = SkyDiscs.enlarged(SkyDiscs.Disc(300f, 700f, 20f, 1f, 50f), 1.2f, 1080f, 2340f, 0f)
        assertEquals(p[0], e.x, 0.01f); assertEquals(p[1], e.y, 0.01f); assertEquals(24f, e.radius, 0.01f); assertEquals(60f, e.glow, 0.01f)
    }
}
