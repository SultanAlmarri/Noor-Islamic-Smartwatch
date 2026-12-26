package com.noor.app.adhan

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
 * (26 December 2026) The rule above every picture: **a picture that is not ready 0.7 s before a ring never delays the ring.** For a
 * ring asked for by hand it is drawn in the few seconds before it, on the thread the ring itself needs. So a drawing that would take
 * a minute is given up before the ring's last 0.7 s, for that ring and for a real one that comes before it; and none is begun
 * so late that it could hardly be ready. One method.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class RingNeverWaitsForItsPictureTest {
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication

    /** The main thread's clock goes on by [ms] (and the settings, read on another thread, have a moment to come). */
    private fun passes(ms: Long) { repeat(10) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms / 10)); Thread.sleep(5) } }
    private fun said(): List<String> = ShadowLog.getLogsForTag("NoorRing").mapNotNull { it.msg?.takeIf { m -> m.startsWith("Ring picture at once") }?.substringAfter(": ") }.also { ShadowLog.clear() }
    private fun asked(inMs: Long, more: Boolean = true, prayer: Prayer = Prayer.DHUHR) =
        RingPicture.planAhead(app, listOf(RingAhead(System.currentTimeMillis() + inMs, prayer, false)), more)

    @Test fun aPictureNotReadyInTimeNeverDelaysTheRing() {
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone(); app.container.settings.setRealWeather(false) }
        val m = app.resources.displayMetrics
        RingPicture.record(app, RingPicture.key("DHUHR", app), RingPicture.Frame(m.widthPixels, m.heightPixels, 0.65f, 0.19f, 1014f, false))
        SlowForTest.pictureMs = 60_000L
        try {
            said()
            asked(5_000L)
            passes(3_500L); assertTrue("1.5 s before the ring its picture is still being drawn (${said()})", RingPicture.drawingAtOnce)
            passes(1_000L); assertFalse("a picture not ready 0.7 s before its ring is given up: the ring never waits for it", RingPicture.drawingAtOnce)
            assertEquals(listOf("given up: its ring comes"), said())

            // A real prayer comes before the ring asked for by hand: the picture is given up for the prayer.
            asked(4_000L, more = false, prayer = Prayer.ASR)
            asked(5_000L)
            passes(2_500L); assertTrue("1.5 s before the prayer (${said()})", RingPicture.drawingAtOnce)
            passes(1_000L); assertFalse("a picture for a test never delays a real prayer before it", RingPicture.drawingAtOnce)
            assertEquals(listOf("given up: its ring comes"), said())

            // Too little time left for one: none is begun at all.
            asked(1_800L, more = false, prayer = Prayer.ASR)
            asked(5_000L)
            passes(600L); assertFalse("no picture is begun that could hardly be ready before the ring", RingPicture.drawingAtOnce)
            assertEquals(listOf("not begun: its ring comes"), said())
        } finally { SlowForTest.pictureMs = 0L }
    }
}
