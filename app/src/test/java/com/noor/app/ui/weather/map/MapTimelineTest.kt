package com.noor.app.ui.weather.map

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * (Map round 14, the owner, 10 December 2026: "it just keeps swapping between satellite view and the whatever other view
 * we have randomly") The map's model of time (MapTimeline): the pictures seen before Now, the forecast after it, the moment
 * kept as a time so that nothing but the user moves it, and Play looping the part it is in.
 */
class MapTimelineTest {
    // 10 December 2026, 10:50 in Dubai (06:50 UTC); the forecast to two days on.
    private val now = 1_796_885_400L
    private val end = (now / 3600) * 3600 + 48 * 3600
    private val seen = (0 until 13).map { now - 20 * 60 - (12 - it) * 15 * 60L }

    @Test fun withoutPicturesSeenNowIsTheForecastAtThisMinute() {
        val t = MapTimeline(emptyList(), now, end)
        assertEquals(0, t.nowIndex)
        assertEquals(now, t.steps[0].time)
        assertTrue(t.steps.none { it.seen })
        // Then every whole hour to the forecast's end.
        assertEquals((now / 3600 + 1) * 3600, t.steps[1].time)
        assertTrue((2..t.last).all { t.steps[it].time - t.steps[it - 1].time == 3600L })
        assertEquals(end, t.steps.last().time)
        assertEquals(0f, t.fraction(t.nowIndex))
    }

    @Test fun withPicturesSeenNowIsTheLatestAndTheForecastFollows() {
        val t = MapTimeline(seen, now, end)
        assertEquals(13, t.seenCount)
        assertEquals(12, t.nowIndex)
        assertEquals(seen.last(), t.steps[t.nowIndex].time)
        assertTrue((0..12).all { t.steps[it].seen })
        assertTrue((13..t.last).none { t.steps[it].seen })
        // The seen part has at least its share of the bar, Now stands at its end, and the bar runs on in time order.
        assertTrue(t.seenShare() >= MapTimeline.MIN_SEEN)
        assertEquals(t.seenShare(), t.fraction(t.nowIndex), 1e-6f)
        assertTrue((1..t.last).all { t.fraction(it) > t.fraction(it - 1) })
        // A picture taken after the map opened is not "seen" yet.
        assertEquals(13, MapTimeline(seen + (now + 600), now, end).seenCount)
    }

    @Test fun playLoopsThePartItIsInAndNeverCrossesNow() {
        val t = MapTimeline(seen, now, end)
        // Through the pictures seen, from the latest (Now) back to the first: never into the forecast.
        assertEquals(0, t.next(t.nowIndex))
        var i = 0
        repeat(40) { i = t.next(i); assertTrue(t.steps[i].seen) }
        // Through the forecast, from its last hour back to its first: never into the pictures seen.
        i = t.nowIndex + 1
        repeat(200) { i = t.next(i); assertFalse(t.steps[i].seen) }
        assertEquals(t.seenCount, t.next(t.last))
        // Without pictures seen, the forecast's loop starts at Now.
        val f = MapTimeline(emptyList(), now, end)
        assertEquals(0, f.next(f.last))
    }

    @Test fun nothingButTheUserMovesTheMoment() {
        val before = MapTimeline(emptyList(), now, end)
        val chosen = before.steps[7].time
        // The pictures seen arriving: the forecast hour chosen stays the same hour.
        val after = MapTimeline(seen, now, end)
        assertEquals(chosen, after.steps[after.indexOf(chosen)].time)
        assertFalse(after.steps[after.indexOf(chosen)].seen)
        // A new grid of the forecast, fetched an hour later and reaching an hour further: the same hour still.
        val later = MapTimeline(seen, now, end + 3600)
        assertEquals(chosen, later.steps[later.indexOf(chosen)].time)
        // Now (null) is the latest picture seen where there are pictures seen, the forecast at this minute where not.
        assertEquals(after.nowIndex, after.indexOf(null))
        assertEquals(0, before.indexOf(null))
    }

    @Test fun anotherLayerKeepsTheMomentWhereItCan() {
        val rain = MapTimeline(seen, now, end)
        val temp = MapTimeline(emptyList(), now, end)
        // A picture seen, on a layer without pictures seen: Now.
        assertEquals(temp.nowIndex, temp.indexOf(seen[4]))
        // A moment between two pictures seen: the one taken before it.
        assertEquals(4, rain.indexOf(seen[4] + 300))
        // Before the first picture: the first.
        assertEquals(0, rain.indexOf(seen[0] - 3600))
        // A time ahead that is not a whole hour: the nearest hour.
        val h = rain.steps[rain.nowIndex + 5].time
        assertEquals(h, rain.steps[rain.indexOf(h + 1000)].time)
        // Past the forecast's end: its last hour.
        assertEquals(rain.last, rain.indexOf(end + 86_400))
    }

    @Test fun aTouchNearNowLandsOnNow() {
        val t = MapTimeline(seen, now, end)
        val nowFr = t.fraction(t.nowIndex)
        assertEquals(t.nowIndex, t.nearest(nowFr + 0.02f, snapNow = 0.03f))
        assertEquals(t.nowIndex + 1, t.nearest(t.fraction(t.nowIndex + 1)))
        assertEquals(0, t.nearest(0f))
        assertEquals(t.last, t.nearest(1f))
    }
}
