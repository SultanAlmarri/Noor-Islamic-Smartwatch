package com.noor.app.ui.adhan

import androidx.compose.runtime.BroadcastFrameClock
import com.noor.app.adhan.RingPlace
import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.prayer.GeoPoint
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import kotlin.math.abs
import kotlin.math.floor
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
 * (25 December 2026) The alarm's sky follows the time without a jump: the shorter way round the clock, across midnight too,
 * never past its goal, still once it is there; and a new time asked for on the way takes its speed on.
 */
class AlarmSkyTravelTest {
    private val zone = ZoneId.of("Asia/Dubai")
    private val place = RingPlace(GeoPoint(25.2048, 55.2708), zone, Scenery.DUNES, SkyGraphics.AUTO, 0, 7L)
    private fun at(s: String): Instant = LocalDateTime.parse(s).atZone(zone).toInstant()
    private val day = 86400.0

    /** The moments shown (seconds since 1970), a frame (16.7 ms) each, while the goal goes through [stops], [gap] frames apart. */
    private fun shown(from: String, stops: List<String>, gap: Int, motion: Boolean = true, frames: Int = gap * stops.size + 90): List<Double> = runBlocking {
        val travel = SkyTravel(place, at(from)); val clock = BroadcastFrameClock(); val out = ArrayList<Double>()
        var going: Job? = null; var day = at(from).atZone(zone).toLocalDate()
        fun now() = travel.seconds(travel.turn, travel.shift, travel.scene)
        // Until what is under way waits for the next frame, or is done: another day's scene is worked out on another thread,
        // however busy the computer is. (All of it on this one thread, given up by yield: never a sleep that holds it.)
        suspend fun settle() = withTimeout(30_000) {
            while (going?.isCompleted == false && !(travel.scene.path.date == day && clock.hasAwaiters)) yield()
            repeat(4) { yield() }
        }
        out += now()
        for (f in 0 until frames) {
            if (f % gap == 0 && f / gap < stops.size) {
                val goal = at(stops[f / gap]); day = goal.atZone(zone).toLocalDate()
                going?.cancelAndJoin(); going = launch(clock) { travel.go(goal, motion) }; settle()
            }
            clock.sendFrame(f * 16_666_667L); settle(); out += now()
        }
        going?.cancelAndJoin(); out
    }

    @Test fun acrossMidnightItGoesOn() {
        val s = shown("2026-12-26T23:40:00", listOf("2026-12-27T00:25:00"), 1)
        assertEquals("it arrives", at("2026-12-27T00:25:00").epochSecond.toDouble(), s.last(), 5.0)
        s.zipWithNext { a, b -> assertTrue("back by ${a - b} s", b >= a - 1.0); assertTrue("a jump of ${b - a} s", b - a < 45 * 60 * 0.14) }
    }

    @Test fun theShorterWayRound() {
        // From Isha to Fajr of the same date: the hours go on through the night, not back through the day.
        val travel = AlarmSky.shortWay(19.0 / 24, 5.4 / 24)
        assertEquals(1 + 5.4 / 24, travel, 1e-9)
        assertEquals(12.1 / 24, AlarmSky.shortWay(5.4 / 24, 12.1 / 24), 1e-9)
        assertEquals(-0.01, AlarmSky.shortWay(0.01, 0.99), 1e-9)
        // And never by more than half a day from where it stands, however often it went round.
        assertTrue(abs(AlarmSky.shortWay(7.3, 0.9) - 7.3) <= 0.5)
    }

    @Test fun minuteByMinuteItIsEven() {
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

    @Test fun anotherDaysAlarmEndsAtItsTrueDate() {
        val s = shown("2026-12-26T17:50:00", listOf("2026-12-29T05:24:00"), 1, frames = 120)
        assertEquals(at("2026-12-29T05:24:00").epochSecond.toDouble(), s.last(), 30.0)
    }

    @Test fun withoutMotionItIsThereAtOnce() {
        val s = shown("2026-12-26T05:24:00", listOf("2026-12-26T17:50:00"), 5, motion = false, frames = 3)
        assertEquals(at("2026-12-26T17:50:00").epochSecond.toDouble(), s.last(), 5.0)
    }
}
