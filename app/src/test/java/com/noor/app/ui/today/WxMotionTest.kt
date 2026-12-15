package com.noor.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (11 December 2026, the owner: between the prayers and the weather "the prayer time indicator is very choppy and it's
 * bouncing".) The change's one progress never goes past either end and never turns back on itself, and each side follows
 * it the same way both ways: no bounce anywhere in it.
 */
class WxMotionTest {
    private val n = 1000

    @Test fun theCurveNeverOvershootsOrTurnsBack() {
        var last = 0f
        for (i in 0..n) {
            val t = i / n.toFloat()
            val e = WxMotion.Ease.transform(t)
            assertTrue("eased $t -> $e out of 0..1", e in -1e-4f..1.0001f)
            assertTrue("eased turns back at $t: $last -> $e", e >= last - 1e-5f)
            last = e
        }
        assertEquals(0f, WxMotion.Ease.transform(0f), 1e-4f)
        assertEquals(1f, WxMotion.Ease.transform(1f), 1e-4f)
        // No step anywhere: the largest change between two of a thousand moments is small (a 60 fps frame of 440 ms is 1/26).
        var worst = 0f
        for (i in 1..n) worst = maxOf(worst, WxMotion.Ease.transform(i / n.toFloat()) - WxMotion.Ease.transform((i - 1) / n.toFloat()))
        assertTrue("largest step $worst", worst < 0.005f)
    }

    @Test fun eachSideFollowsTheProgressSmoothly() {
        var lastGone = 0f; var lastIn = 0f
        for (i in 0..n) {
            val o = i / n.toFloat()
            val gone = WxMotion.prayersGone(o); val come = WxMotion.weatherIn(o)
            assertTrue(gone in 0f..1f && come in 0f..1f)
            assertTrue("prayers turn back at $o", gone >= lastGone - 1e-6f)
            assertTrue("weather turns back at $o", come >= lastIn - 1e-6f)
            lastGone = gone; lastIn = come
        }
        assertEquals(0f, WxMotion.prayersGone(0f), 0f); assertEquals(1f, WxMotion.prayersGone(1f), 0f)
        assertEquals(0f, WxMotion.weatherIn(0f), 0f); assertEquals(1f, WxMotion.weatherIn(1f), 0f)
        // The two are never both half seen over each other: when the weather is half in, the times are mostly gone.
        for (i in 0..n) { val o = i / n.toFloat(); if (WxMotion.weatherIn(o) >= 0.5f) assertTrue(WxMotion.prayersGone(o) >= 0.8f) }
    }
}
