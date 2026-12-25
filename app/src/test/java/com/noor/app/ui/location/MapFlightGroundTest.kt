package com.noor.app.ui.location

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.prayer.GeoPoint
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (26 December 2026) There is ground under a far way ([MapFlight]) from its first frame to its last, however slow the
 * network: the whole world, in sixteen small pictures, is asked for once the place on show has all it needs, and kept. The
 * way was bare where its pictures came later than the map.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-xhdpi")
class MapFlightGroundTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val template = MapLayer.STREETS.urls.single()
    private fun url(z: Int, x: Int, y: Int) = template.replace("{z}", "$z").replace("{x}", "$x").replace("{y}", "$y")
    private val world = (0..3).flatMap { y -> (0..3).map { x -> url(2, x, y) } }

    @After fun after() { TileCache.networkAllowed = false; TileCache.paused = false }

    @Test fun groundAllTheWay() {
        TileCache.networkAllowed = true; TileCache.paused = true
        val cache = TileCache.get(RuntimeEnvironment.getApplication()).also { it.release() }
        val dubai = GeoPoint(25.2048, 55.2708)
        val state = MapState(dubai, 14.0); val n = 1 shl 14
        val cx = (Mercator.x(dubai.longitude) * n).toInt(); val cy = (Mercator.y(dubai.latitude) * n).toInt()
        val light = Bitmap.createBitmap(256, 256, Bitmap.Config.RGB_565).apply { eraseColor(0xFFE0D8C0.toInt()) }.asImageBitmap()
        val empty = 0xFF0B1A2A.toInt()
        for (y in cy - 6..cy + 6) for (x in cx - 6..cx + 6) cache.put(url(14, x, y), light)
        var go by mutableStateOf<GeoPoint?>(null)
        rule.setContent {
            TileMap(state, MapLayer.STREETS, cache, Modifier.fillMaxSize())
            LaunchedEffect(go) { go?.let { state.animateTo(it, 12.0) } }
        }
        fun bare(): Double {
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(Canvas(it)) }
            var bare = 0; var all = 0
            for (y in 0 until bmp.height step 16) for (x in 0 until bmp.width step 16) { all++; if (bmp.getPixel(x, y) == empty) bare++ }
            return bare.toDouble() / all
        }
        rule.waitForIdle()
        // At rest: the world, after all that the place on show wants (here it has its own already, but for its layer above).
        assertEquals("the place on show", 0.0, bare(), 0.0)
        val wanted = cache.wantedNow()
        assertEquals("the world is wanted: $wanted", world.toSet(), wanted.takeLast(16).toSet())

        // It has come; nothing else does.
        world.forEach { cache.put(it, light) }
        rule.mainClock.autoAdvance = false
        for (to in listOf(GeoPoint(35.6895, 139.6917), GeoPoint(-33.8688, 151.2093), GeoPoint(51.5074, -0.1278))) {
            rule.runOnUiThread { go = to }
            var worst = 0.0; var frames = 0; var all = 0
            do {
                rule.waitForIdle(); rule.mainClock.advanceTimeByFrame(); rule.waitForIdle()
                if (state.passing != null) { frames++; worst = maxOf(worst, bare()) }
            } while ((state.passing != null || frames == 0) && all++ < 200)
            println("FLIGHT over the world's pictures: $frames frames, bare at most ${"%.3f".format(worst)}")
            assertTrue("$frames frames", frames > 20)
            assertEquals("bare ground on the way to $to", 0.0, worst, 0.001)
        }
    }
}
