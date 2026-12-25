package com.noor.app.ui.adhan

import androidx.compose.runtime.BroadcastFrameClock
import com.noor.app.adhan.RingPlace
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.prayer.GeoPoint
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (25 December 2026) The alarm's sky follows the time without a jump, across midnight too, never past its goal, still once it
 * is there; a new time asked for on the way takes its speed on. (26 December) A step into another day, or over more than three
 * hours, changes softly from one sky to the other, and nothing runs across between them.
 */
class AlarmSkyTravelTest {
    private val zone = ZoneId.of("Asia/Dubai")
    private val place = RingPlace(GeoPoint(25.2048, 55.2708), zone, Scenery.DUNES, SkyGraphics.AUTO, 0, 7L)
    private fun at(s: String): Instant = LocalDateTime.parse(s).atZone(zone).toInstant()

    /** One frame: each sky's moment (seconds since 1970) and how much of it shows, the lowest first. */
    private class Frame(val skies: List<Pair<Double, Float>>) { val top get() = skies.last().first }

    /** The frames (16.7 ms each) while the goal goes through [stops], [gap] frames apart; a new sky is drawn from frame [ready] on. */
    private fun frames(from: String, stops: List<String>, gap: Int, motion: Boolean = true, frames: Int = gap * stops.size + 90, ready: Int = 0): List<Frame> = runBlocking {
        val skies = AlarmSkies(place, null, at(from)); val clock = BroadcastFrameClock(); val out = ArrayList<Frame>()
        val changes = CoroutineScope(coroutineContext + Job(coroutineContext[Job]) + clock)
        var going: Job? = null
        // (What draws the skies says when each is there; here at once.)
        var now = 0
        fun drawn() { if (now >= ready) skies.panes.forEach { it.drawn = true } }
        fun look() { drawn(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); out += Frame(skies.panes.map { it.travel.seconds to it.shown.value }) }
        // Until what is under way waits for the next frame, or is done: another day's scene is worked out on another thread,
        // however busy the computer is. (All of it on this one thread, given up by yield: never a sleep that holds it.)
        suspend fun settle() = withTimeout(30_000) {
            fun changing() = skies.panes.size > 1
            while ((going?.isCompleted == false || changing()) && !clock.hasAwaiters && now >= ready) { drawn(); androidx.compose.runtime.snapshots.Snapshot.sendApplyNotifications(); yield() }
            repeat(4) { yield() }
        }
        look()
        for (f in 0 until frames) {
            now = f
            if (f % gap == 0 && f / gap < stops.size) {
                val goal = at(stops[f / gap])
                going?.cancelAndJoin(); going = launch(clock) { skies.go(goal, motion, changes) }; settle()
            }
            clock.sendFrame(f * 16_666_667L); settle(); look()
        }
        going?.cancelAndJoin(); changes.coroutineContext[Job]?.cancelAndJoin(); out
    }
    /** The moments shown while one sky travels. */
    private fun shown(from: String, stops: List<String>, gap: Int, motion: Boolean = true, frames: Int = gap * stops.size + 90): List<Double> =
        frames(from, stops, gap, motion, frames).map { f -> assertEquals("one sky, travelling", 1, f.skies.size); f.top }

    @Test fun acrossMidnightItGoesOn() {
        val s = shown("2026-12-26T23:40:00", listOf("2026-12-27T00:25:00"), 1)
        assertEquals("it arrives", at("2026-12-27T00:25:00").epochSecond.toDouble(), s.last(), 5.0)
        s.zipWithNext { a, b -> assertTrue("back by ${a - b} s", b >= a - 1.0); assertTrue("a jump of ${b - a} s", b - a < 45 * 60 * 0.14) }
    }

    @Test fun anHourMoreThatIsAnotherDaysChangesSoftlyAndNoMoonRunsAcross() {
        // The hours' wheel from 5 h after Isha to 6 h: tomorrow's 12:11 AM, for today's has passed, then today's 1:11 AM, still to come.
        val a = at("2026-12-27T00:11:00"); val b = at("2026-12-26T01:11:00")
        val f = frames("2026-12-27T00:11:00", listOf("2026-12-26T01:11:00"), 1)
        val moments = f.flatMap { x -> x.skies.map { it.first } }.distinct()
        assertEquals("only the two skies, each in its own time, never one between them", setOf(a.epochSecond.toDouble(), b.epochSecond.toDouble()), moments.toSet())
        assertEquals("the new sky alone at the end", listOf(b.epochSecond.toDouble() to 1f), f.last().skies)
        val up = f.filter { it.skies.size == 2 }.map { it.skies.last().second }
        assertTrue("softly, over some 350 ms: ${up.size} frames", up.size in 18..26)
        (listOf(0f) + up + 1f).zipWithNext { p, q -> assertTrue("it comes up evenly: $p to $q", q >= p && q - p < 0.12f) }
    }

    @Test fun aSkyThatIsLateCatchesUp() {
        // The time over it has changed at once: the sky is another's for no longer than 350 ms, and where it took so long to be
        // worked out that this cannot be, it comes up in 150.
        for ((ready, there) in listOf(6 to 23, 12 to 23, 30 to 41)) {
            val f = frames("2026-12-26T07:10:00", listOf("2026-12-26T12:34:00"), 1, ready = ready)
            val end = f.indexOfFirst { it.skies.size == 1 && it.top == at("2026-12-26T12:34:00").epochSecond.toDouble() }
            assertTrue("ready at frame $ready, the new sky alone at frame $end", end in ready + 8..there + 1)
            val up = f.filter { it.skies.size == 2 }.map { it.skies.last().second }
            (listOf(0f) + up + 1f).zipWithNext { p, q -> assertTrue("evenly: $p to $q", q >= p && q - p < 0.25f) }
        }
    }

    @Test fun moreThanThreeHoursChangeOneSkyForTheOther() {
        // Dhuhr to Maghrib, and on to Isha while that change is still under way: from there it travels, for it is near.
        val f = frames("2026-12-26T12:34:00", listOf("2026-12-26T17:52:00", "2026-12-26T19:11:00"), 8)
        val noon = at("2026-12-26T12:34:00").epochSecond.toDouble()
        assertTrue("no afternoon is shown", f.flatMap { it.skies }.none { it.first > noon + 1 && it.first < noon + 5 * 3600 })
        assertEquals(at("2026-12-26T19:11:00").epochSecond.toDouble(), f.last().top, 5.0)
        assertEquals(1, f.last().skies.size)
    }

    @Test fun aWheelSpunThroughThePrayersEndsWhereItStands() {
        val f = frames("2026-12-26T05:24:00", listOf("2026-12-26T12:34:00", "2026-12-26T05:24:00", "2026-12-26T17:52:00", "2026-12-27T05:24:00", "2026-12-26T12:34:00"), 3)
        assertTrue("never more than three skies at a time", f.all { it.skies.size <= 3 })
        assertEquals(listOf(at("2026-12-26T12:34:00").epochSecond.toDouble() to 1f), f.last().skies)
    }

    @Test fun theWheelTurnedMinuteByMinuteRunsEvenly() {
        // The minutes' wheel turned slowly: a minute more every 12 frames. Once it runs, no frame stands still or leaps.
        val stops = (1..40).map { m -> "2026-12-26T06:${m.toString().padStart(2, '0')}:00" }
        val s = shown("2026-12-26T06:00:00", stops, 12)
        val run = s.subList(120, 400).zipWithNext { a, b -> b - a }
        // (Five seconds of the day a frame. Its speed forgotten at every new minute, it stood still and ran, 0 to 12.)
        assertTrue("a frame stands nearly still: ${run.min()} s of the day", run.min() > 2.0)
        assertTrue("a frame leaps: ${run.max()} s of the day", run.max() < 8.5)
        assertEquals("it stands where the wheel stands", at("2026-12-26T06:40:00").epochSecond.toDouble(), s.last(), 2.0)
        assertTrue("it stands still", s.takeLast(20).let { it.max() - it.min() } < 1.0)
    }

    @Test fun aLongWaySetsOffGentlyAndIsThereInHalfASecond() {
        // From 12 minutes after Maghrib to 12 minutes after Isha, 79 minutes of the day.
        val s = shown("2026-12-26T17:52:00", listOf("2026-12-26T19:11:00"), 1)
        val steps = s.zipWithNext { a, b -> (b - a) / (79 * 60) }
        assertTrue("never back", steps.min() > -1e-3)
        assertTrue("its largest step: ${steps.max()} of the way", steps.max() < 0.075)
        assertTrue("gently from rest: ${steps[1]} of the way in its second frame", steps[1] < 0.02)
        assertEquals("there in half a second", at("2026-12-26T19:11:00").epochSecond.toDouble(), s[31], 60.0)
    }

    @Test fun hourAfterHourItGoesOnWithoutAHalt() {
        // The hours' wheel turned on, an hour more every 12 frames: once it runs, it never stands.
        val s = shown("2026-12-26T19:00:00", (20..23).map { h -> "2026-12-26T$h:00:00" }, 12)
        val run = s.subList(16, 48).zipWithNext { a, b -> b - a }
        assertTrue("it halts: ${run.min()} s of the day in a frame", run.min() > 60.0)
    }

    @Test fun withoutMotionItIsThereAtOnce() {
        val f = frames("2026-12-26T05:24:00", listOf("2026-12-26T17:50:00"), 5, motion = false, frames = 3)
        assertEquals(listOf(at("2026-12-26T17:50:00").epochSecond.toDouble() to 1f), f.last().skies)
        assertTrue("no change is seen", f.all { it.skies.size == 1 })
    }
}
