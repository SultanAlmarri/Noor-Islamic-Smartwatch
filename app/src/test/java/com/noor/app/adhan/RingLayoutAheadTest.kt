package com.noor.app.adhan

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * (23 December 2026) What the ringing screen keeps so it can be laid out ahead in a language it has not shown
 * ([RingLayoutProbe]): the window's bars and density and what rang read back as written; a layout measured at another
 * density is not used (a wrong picture is worse than none); and what rang is found for a prayer of the same kind first,
 * else another prayer's, never an alarm's.
 */
@RunWith(AndroidJUnit4::class)
class RingLayoutAheadTest {
    @Test
    fun whatIsKeptReadsBackAndAnotherDensityIsNotUsed() {
        val bars = RingPicture.Bars(1080, 2400, 420, 0, 136, 0, 126)
        assertEquals(bars, RingPicture.Bars.decode(bars.encode()))
        assertNull(RingPicture.Bars.decode("1080,2400"))
        val shape = RingPicture.Shape("sounds/adhan_makkah.ogg", null, named = true, words = true)
        assertEquals(shape, RingPicture.Shape.decode(shape.encode()))
        val own = RingPicture.Shape(null, "/data/user/0/x/files/sounds/mine.m4a", named = false, words = false)
        assertEquals(own, RingPicture.Shape.decode(own.encode()))

        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        val dpi = app.resources.displayMetrics.densityDpi
        val frame = RingPicture.Frame(1080, 2400, 0.65f, 0.19f, 1014.3f, false)
        val asr = RingPicture.key("ASR", app)
        RingPicture.record(app, asr, frame, bars.copy(dpi = dpi), shape)
        assertEquals(asr to frame, RingPicture.frameFor(app, "ASR"))
        assertEquals(bars.copy(dpi = dpi), RingPicture.bars(app))
        // Another prayer: its own shape is not known, so the other prayer's; an alarm's is never taken for a prayer.
        RingPicture.record(app, RingPicture.key("ALARM", app), frame, bars.copy(dpi = dpi), own)
        assertEquals(shape, RingPicture.shapeFor(app, "MAGHRIB"))
        assertEquals(shape, RingPicture.shapeFor(app, "ASR"))

        // Measured at another density (the display's size was changed since): not used, nor any prayer's in its place.
        RingPicture.record(app, asr, frame, bars.copy(dpi = dpi + 60), shape)
        assertNull(RingPicture.frameFor(app, "ASR"))
        assertNull(RingPicture.frameFor(app, "MAGHRIB"))
    }
}
