package com.noor.app.adhan

import android.os.Looper
import com.noor.alerts.RingAhead
import com.noor.app.NoorApplication
import com.noor.app.data.AppSettings
import com.noor.prayer.Prayer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLog
import java.time.Duration

/**
 * (26 December 2026) "Test in 5 seconds" is what is tried first, and its ringing screen opened on a bare sky, the dunes 1.2 s
 * later (a film of the release): a ring under a minute away had no picture of its scene, for one drawn from a broadcast of ours
 * would make the ring wait. One asked for by hand is drawn at once by the app that is open; the plan told again, perhaps from a
 * broadcast, still draws none so near a ring. And the first ring of all on a phone has its picture too: the window and what will
 * sound are known without a ring before it. (What is drawn needs a phone's graphics: here, that it is asked for.) One method.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-420dpi")
class RingPictureByHandTest {
    private fun passes(seconds: Long) { repeat(10) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(seconds * 100)); Thread.sleep(30) } }
    /** What was drawn at once since the last look, by its kind. */
    private fun atOnce(): List<String> = ShadowLog.getLogsForTag("NoorRing").mapNotNull { it.msg?.takeIf { m -> m.startsWith("Ring picture at once (") }?.substringAfter('(')?.substringBefore(')') }.also { ShadowLog.clear() }

    @Test fun askedForByHandAtOnceAndTheFirstOfAllToo() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val now = System.currentTimeMillis()
        ShadowLog.clear()
        RingPicture.planAhead(app, listOf(RingAhead(now + 5_000L, Prayer.DHUHR, false)), more = true)
        passes(3); assertEquals("a test of the Adhan", listOf("DHUHR"), atOnce())
        RingPicture.planAhead(app, listOf(RingAhead(now + 6_000L, null, true)), more = true)
        passes(3); assertEquals("an alarm tried", listOf("ALARM"), atOnce())
        RingPicture.planAhead(app, listOf(RingAhead(now + 30_000L, Prayer.ASR, false)), more = false)
        passes(3); assertEquals("the plan told again half a minute before a ring", emptyList<String>(), atOnce())
        RingPicture.planAhead(app, listOf(RingAhead(now + 5 * 60_000L, null, true)), more = true)
        passes(3); assertEquals("a snooze of five minutes: three minutes before it, as every ring", emptyList<String>(), atOnce())

        // The first ring of all: no ringing window has been measured, and nothing has rung.
        RingPicture.frameMeta(app).edit().clear().commit(); ShadowLog.clear()
        val at = System.currentTimeMillis() + 10 * 60_000L
        app.container.scope.launch(Dispatchers.Main) { runCatching { RingLayoutProbe.measure(app, app, "DHUHR", AppSettings(), at) } }
        passes(15)
        val why = RingLayoutProbe.lastWhy
        val said = ShadowLog.getLogsForTag("NoorRing").joinToString(" / ") { l -> l.msg + (l.throwable?.let { e -> " $e at " + e.stackTrace.take(6).joinToString(" < ") } ?: "") }
        assertFalse("the first ring's screen is laid out ahead; it says: $why; the window ${RingPicture.wholeWindow(app)}; what sounds ${RingPicture.shapeOf(app, Prayer.DHUHR, AppSettings(), at)}; the log: $said",
            why == "no ringing window measured yet" || why == "no ring of a prayer measured yet" || why == "not tried")
    }
}
