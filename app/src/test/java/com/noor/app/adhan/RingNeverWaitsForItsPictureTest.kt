package com.noor.app.adhan

import android.content.Context
import android.os.Looper
import com.noor.alerts.RingAhead
import com.noor.app.NoorApplication
import com.noor.app.util.SlowForTest
import com.noor.prayer.Prayer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.time.Duration

/**
 * (26 December 2026) The rule above every picture: **a picture that is not ready never delays the ring.** For a ring asked for by
 * hand it is drawn in the few seconds before it, on the thread the ring itself needs. So a drawing that would take a minute is
 * given up 1.5 s before the ring, and before a real prayer that comes sooner; one that finds the phone busy is given up at once;
 * and none is begun so late that it could hardly be ready. One method.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class RingNeverWaitsForItsPictureTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication

    /** [ms] go by, on the wall and for the main thread. */
    private fun passes(ms: Long) { repeat((ms / 50).toInt()) { Thread.sleep(50); shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)) } }
    private fun said(): List<String> = ShadowLog.getLogsForTag("NoorRing").mapNotNull { it.msg?.takeIf { m -> m.startsWith("Ring picture at once") }?.substringAfter(": ") }.also { ShadowLog.clear() }
    private fun noRings() { listOf("ring_ahead", "ring_ahead_told").forEach { app.getSharedPreferences(it, Context.MODE_PRIVATE).edit().clear().commit() }; ShadowLog.clear() }
    private fun aTest(inMs: Long) = RingPicture.planAhead(app, listOf(RingAhead(System.currentTimeMillis() + inMs, Prayer.DHUHR, false)), more = true)
    private fun aPrayer(inMs: Long) = RingPicture.planAhead(app, listOf(RingAhead(System.currentTimeMillis() + inMs, Prayer.ASR, false)), more = false)

    @Test fun aPictureNotReadyInTimeNeverDelaysTheRing() {
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setRealWeather(false) }
        val m = app.resources.displayMetrics
        RingPicture.record(app, RingPicture.key("DHUHR", app), RingPicture.Frame(m.widthPixels, m.heightPixels, 0.65f, 0.19f, 1014f, false))
        SlowForTest.pictureMs = 60_000L
        try {
            // (Once for nothing: its classes are loaded, which would look like a busy phone.)
            aTest(6_000L); passes(1_500L)

            noRings(); aTest(4_000L)
            passes(1_500L); assertTrue("2.5 s before the ring its picture is still being drawn (it says ${said()})", RingPicture.drawingAtOnce)
            passes(1_050L); assertFalse("a picture not ready 1.5 s before its ring is given up: the ring never waits for it", RingPicture.drawingAtOnce)
            assertEquals(listOf("given up: its ring comes"), said())

            noRings(); aPrayer(3_500L); aTest(5_000L)
            passes(1_000L); assertTrue("2.5 s before the prayer (it says ${said()})", RingPicture.drawingAtOnce)
            passes(1_050L); assertFalse("the picture of a test never delays a real prayer that comes before it", RingPicture.drawingAtOnce)
            assertEquals(listOf("given up: its ring comes"), said())

            noRings(); aPrayer(2_200L); aTest(5_000L)
            passes(500L); assertFalse("no picture is begun that could hardly be ready before the ring", RingPicture.drawingAtOnce)
            assertEquals(listOf("not begun: its ring comes"), said())

            // A slow or busy phone: the drawing holds the main thread for 0.7 s at one go.
            SlowForTest.pictureHoldsMs = 700L
            noRings(); aTest(8_000L)
            passes(1_200L); assertFalse("a picture that keeps a busy phone's main thread is given up at once, long before the ring", RingPicture.drawingAtOnce)
            val why = said().single()
            assertTrue(why, why.startsWith("given up: the phone is busy"))
        } finally { SlowForTest.pictureMs = 0L; SlowForTest.pictureHoldsMs = 0L }
    }
}
