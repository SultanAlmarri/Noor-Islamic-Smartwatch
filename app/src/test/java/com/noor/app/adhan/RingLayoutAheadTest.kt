package com.noor.app.adhan

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeoutOrNull
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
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

    /**
     * (24 December 2026, the coordinator) The latch against a layout that ends the app: there while the screen is laid
     * out; a latch of this version left behind (the app ended) means no more tries; another version's lets it try again
     * (and is taken away); taken away after a success, a caught failure and a cancellation.
     */
    @Test
    fun theLatchStopsATryThatEndedTheApp() {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        val meta = RingPicture.frameMeta(app)
        meta.edit().clear().commit()
        assertFalse(RingLayoutProbe.latchBlocks(app, 60))

        // Success: on while laying out, gone after.
        val got = runBlocking { RingLayoutProbe.latched(app, "ASR|ur|1.0", 60) { assertTrue(RingLayoutProbe.latchBlocks(app, 60)); 7 } }
        assertEquals(7, got)
        assertNull(meta.getString("trying", null))
        assertFalse(RingLayoutProbe.latchBlocks(app, 60))

        // A failure caught (the app lives on): gone after.
        val failed = runCatching { runBlocking { RingLayoutProbe.latched<Int>(app, "ASR|ru|1.0", 60) { throw IllegalStateException("x") } } }
        assertTrue(failed.isFailure)
        assertNull(meta.getString("trying", null))

        // Cancelled (its time up): gone after.
        runBlocking { withTimeoutOrNull(50L) { RingLayoutProbe.latched(app, "ASR|de|1.0", 60) { delay(10_000L) } } }
        assertNull(meta.getString("trying", null))

        // Left behind by a try that ended the app: this version does not try again; a new version does.
        meta.edit().putString("trying", "ASR|bn|1.0 60").commit()
        assertTrue(RingLayoutProbe.latchBlocks(app, 60))
        assertTrue(RingLayoutProbe.latchBlocks(app, 60))
        assertFalse(RingLayoutProbe.latchBlocks(app, 61))
        assertNull(meta.getString("trying", null))
    }

    /**
     * (24 December 2026, the coordinator) The navigation mode changes the bottom bar without changing the screen's size:
     * bars and layouts measured under another mode are not used; kept without one (an older version's), they are.
     */
    @Test
    fun anotherNavigationModeIsNotUsed() {
        val app = ApplicationProvider.getApplicationContext<android.content.Context>()
        RingPicture.frameMeta(app).edit().clear().commit()
        val cr = app.contentResolver
        android.provider.Settings.Secure.putInt(cr, "navigation_mode", 0)
        val dpi = app.resources.displayMetrics.densityDpi
        val bars = RingPicture.Bars(1080, 2400, dpi, 0, 136, 0, 126)
        val frame = RingPicture.Frame(1080, 2400, 0.65f, 0.19f, 1014.3f, false)
        val asr = RingPicture.key("ASR", app)
        RingPicture.record(app, asr, frame, bars, RingPicture.Shape("sounds/adhan_makkah.ogg", null, named = true, words = true))
        assertEquals(asr to frame, RingPicture.frameFor(app, "ASR"))
        assertEquals(bars, RingPicture.bars(app))

        android.provider.Settings.Secure.putInt(cr, "navigation_mode", 2)
        assertNull(RingPicture.frameFor(app, "ASR"))
        assertNull(RingPicture.frameFor(app, "MAGHRIB"))
        assertNull(RingPicture.bars(app))

        android.provider.Settings.Secure.putInt(cr, "navigation_mode", 0)
        assertEquals(asr to frame, RingPicture.frameFor(app, "ASR"))
        assertEquals(bars, RingPicture.bars(app))

        // Kept by an older version (no mode with them): usable under any mode, as with the density.
        RingPicture.frameMeta(app).edit().remove("nav").remove("nav|$asr").commit()
        android.provider.Settings.Secure.putInt(cr, "navigation_mode", 2)
        assertEquals(asr to frame, RingPicture.frameFor(app, "ASR"))
        assertEquals(bars, RingPicture.bars(app))
    }
}
