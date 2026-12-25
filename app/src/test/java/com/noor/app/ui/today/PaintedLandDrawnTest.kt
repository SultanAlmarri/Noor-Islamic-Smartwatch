package com.noor.app.ui.today

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import kotlin.math.abs

/**
 * (25 December 2026) The medium graphics' painted land as it is drawn, not only its sums ([NoonTurnsGentlyTest]): between
 * the morning's side and the evening's it is the mean of the two, and the Ocean's waves stay while the next light is
 * being read (they went out for those frames, each time the Sun came to a new light and as it was dragged through the day).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34])
class PaintedLandDrawnTest {
    private val w = 540; private val h = 640
    private fun draw(p: PaintedLandPainter, el: Double, evening: Float, time: Float, synchronous: Boolean): IntArray {
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        p.draw(Canvas(bmp), w.toFloat(), 330f, el, evening, 0f, false, synchronous, time, 1.3f)
        return IntArray(w * h).also { bmp.getPixels(it, 0, w, 0, 0, w, h) }
    }
    private fun ch(c: Int, s: Int) = (c shr s) and 255

    @Test fun theLandTurnsAndTheWavesStay() {
        val assets = ApplicationProvider.getApplicationContext<android.app.Application>().assets
        val p = PaintedLandPainter(assets, "ocean")
        // (The meta is read on a thread of its own and handed over on the main one.)
        val until = System.currentTimeMillis() + 10_000
        while (p.sea == null && System.currentTimeMillis() < until) { Thread.sleep(20); shadowOf(android.os.Looper.getMainLooper()).idle() }
        assertTrue("the sea is read", p.sea != null)

        // The waves while a light is being read: at 2 degrees the twilight and the low Sun's light are there; at 4 the
        // day's is asked for and not yet read.
        draw(p, 2.0, 1f, 0f, true)
        shadowOf(android.os.Looper.getMainLooper()).idleFor(java.time.Duration.ofSeconds(2))   // (the land has faded in)
        val a = draw(p, 4.0, 1f, 10f, false); val b = draw(p, 4.0, 1f, 13.5f, false)
        var moved = 0
        for (i in a.indices) if (abs(ch(a[i], 8) - ch(b[i], 8)) > 12) moved++
        assertTrue("the waves move while the next light is being read ($moved pixels)", moved > 500)

        // Between the two sides, their mean.
        val land = PaintedLandPainter(assets, "pnw")
        val am = draw(land, 16.0, 0f, 0f, true); val pm = draw(land, 16.0, 1f, 0f, true); val mid = draw(land, 16.0, 0.5f, 0f, true)
        var apart = 0; var off = 0
        for (i in am.indices) for (s in intArrayOf(16, 8, 0)) {
            if (abs(ch(am[i], s) - ch(pm[i], s)) > 12) apart++
            if (abs(ch(mid[i], s) - (ch(am[i], s) + ch(pm[i], s)) / 2f) > 4f) off++
        }
        assertTrue("the two sides differ ($apart)", apart > 5000)
        assertTrue("half way it is their mean ($off samples off it)", off < w * h * 3 / 200)
    }
}
