package com.noor.app.ui.today

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.Instant

/**
 * (26 December 2026) When the home screen's moment has leapt ([Leaps]): each leap composes the day's rows again, so only
 * what is one may count. RecompositionLocksTest was red now and then while three seconds in one step counted: the main
 * thread held up for two seconds gives its next second that far on.
 */
class LeapsTest {
    private val t = Instant.parse("2026-12-26T10:00:00Z")

    @Test fun secondsAndAPhoneHeldUpAreNoLeap() {
        val l = Leaps(); var now = t
        for (s in listOf(0L, 1, 1, 0, 1, 2, 3, 1, 9, 1)) { now = now.plusSeconds(s); assertEquals("$s s on", 0, l.at(now)) }
    }

    @Test fun outOfSightIsALeapOnce() {
        val l = Leaps(); l.at(t)
        l.away()
        assertEquals("four seconds away", 1, l.at(t.plusSeconds(4)))
        assertEquals("and the next second", 1, l.at(t.plusSeconds(5)))
    }

    @Test fun theClockSetIsALeapEitherWay() {
        val l = Leaps(); l.at(t)
        assertEquals("an hour on", 1, l.at(t.plusSeconds(3600)))
        assertEquals("the next second", 1, l.at(t.plusSeconds(3601)))
        assertEquals("a day back", 2, l.at(t.minusSeconds(86_400)))
    }
}
