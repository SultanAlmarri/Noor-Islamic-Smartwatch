package com.noor.app.adhan

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.prayer.GeoPoint
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.util.concurrent.CountDownLatch
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit

/**
 * (25 December 2026) The ringing screen on the medium graphics without a picture drawn ahead (a test ring): lighting the
 * clouds took over 12 s on a busy phone, and until then only the screen's plain sky stood there, no land, no Sun, no
 * stars. The sky and the land do not wait for the clouds any more, and the clouds come in all together, in one slow fade.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h640dp-mdpi")
class RingCloudsComeTogetherTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val gate = CountDownLatch(1)

    @After fun open() { gate.countDown(); RingDebug.skyAtMs = 0L }

    @Test fun theLandIsThereAtOnceAndTheCloudsFadeInTogether() {
        // The threads that light the clouds, held as a busy phone holds them.
        val pool = Class.forName("com.noor.app.ui.today.SetCloudPainter").getDeclaredField("LIGHT").apply { isAccessible = true }.get(null) as ThreadPoolExecutor
        repeat(pool.corePoolSize) { pool.execute { gate.await(60, TimeUnit.SECONDS) } }
        val zone = ZoneId.of("Asia/Dubai")
        RingDebug.skyAtMs = LocalDate.of(2026, 12, 25).atTime(LocalTime.of(15, 18)).atZone(zone).toInstant().toEpochMilli()
        val place = RingPlace(GeoPoint(25.2048, 55.2708), zone, Scenery.DUNES, SkyGraphics.MEDIUM, 0, 77L)
        var shown = false
        rule.mainClock.autoAdvance = false
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                RingScenery(place, 0.66f, Modifier.fillMaxSize(), onShown = { shown = true }, hidden = { !shown })
            }
        }
        fun step() { rule.mainClock.advanceTimeBy(16); shadowOf(android.os.Looper.getMainLooper()).idleFor(16, TimeUnit.MILLISECONDS) }
        val root = rule.activity.window.decorView
        fun picture(): IntArray {
            val b = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888); root.draw(Canvas(b))
            return IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
        }
        fun keep(name: String, p: IntArray) { File("build/design").mkdirs(); File("build/design/ring_together_$name.png").outputStream().use { Bitmap.createBitmap(p, root.width, root.height, Bitmap.Config.ARGB_8888).compress(Bitmap.CompressFormat.PNG, 100, it) } }
        /** How far the sky (above the land) is from [b], of 255. */
        fun apart(a: IntArray, b: IntArray): Double {
            var s = 0.0; val n = (root.height * 0.6).toInt() * root.width
            for (k in 0 until n) s += kotlin.math.abs((a[k] shr 8 and 255) - (b[k] shr 8 and 255))
            return s / n
        }
        // (Drawn at each step: the sets are asked for while drawing. Up to three seconds of the screen's own time.)
        var steps = 0
        while (!shown && steps < 190) { step(); picture(); Thread.sleep(8); steps++ }
        assertTrue("the sky and the land are shown while the clouds are still being lit (waited ${steps * 16} ms)", shown)
        val first = picture(); keep("first", first)
        gate.countDown()
        val seen = ArrayList<IntArray>()
        var quiet = 0; var k = 0
        while (quiet < 260 && k < 900) { step(); if (k % 3 == 0) seen += picture(); Thread.sleep(6); k++; if (pool.activeCount == 0 && pool.queue.isEmpty()) quiet++ else quiet = 0 }
        val last = picture(); keep("last", last)
        val all = apart(first, last)
        assertTrue("the clouds are there in the end ($all)", all > 3.0)
        // One slow fade: each picture (48 ms on) is a little nearer the end, never a jump, and never back.
        val way = seen.map { apart(it, last) }
        val moving = way.count { it < 0.97 * all && it > 0.03 * all }
        val jump = way.zipWithNext { a, b -> a - b }.maxOrNull()!!
        val back = way.zipWithNext { a, b -> b - a }.maxOrNull()!!
        keep("half", seen[way.indices.minByOrNull { kotlin.math.abs(way[it] - all / 2) }!!])
        assertTrue("it takes its time: $moving pictures 48 ms apart on the way", moving >= 25)
        assertTrue("no jump: at most $jump of $all from one picture to the next", jump < 0.09 * all)
        assertTrue("never back: $back", back < 0.02 * all)
    }
}
