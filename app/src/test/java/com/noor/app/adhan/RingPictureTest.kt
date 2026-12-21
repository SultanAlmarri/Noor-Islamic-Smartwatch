package com.noor.app.adhan

import com.noor.app.data.Scenery
import com.noor.app.data.SkyGraphics
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.ZoneId

/**
 * (16 December 2026) The ringing screen's scene drawn ahead ([RingPicture]): the layout kept for a kind of ring reads back
 * as it was written, and a picture is told apart from a scene made from anything else (place, scenery, level, weather).
 */
class RingPictureTest {
    private val place = RingPlace(GeoPoint(25.2048, 55.2708, 5.0), ZoneId.of("Asia/Dubai"), Scenery.DEFAULT, SkyGraphics.AUTO, 0, 12345L)

    @Test
    fun theLayoutKeptReadsBackAndTheSceneIsToldApart() {
        val f = RingPicture.Frame(1080, 2400, 0.72f, 0.21f, 815.5f, true)
        assertEquals(f, RingPicture.Frame.decode(f.encode()))
        assertNull(RingPicture.Frame.decode("1080,2400,oops"))
        assertNull(RingPicture.Frame.decode(null))

        // A prayer's ring keeps its layout under its prayer; every alarm under one kind.
        assertEquals("MAGHRIB", RingPicture.kind(Prayer.MAGHRIB, alarm = false))
        assertEquals("ALARM", RingPicture.kind(Prayer.MAGHRIB, alarm = true))
        assertEquals("ALARM", RingPicture.kind(null, alarm = false))

        // The same scene, the same line; anything it is made from changed, another.
        val look = RingPicture.look(place, "HIGH", 42)
        assertEquals(look, RingPicture.look(place.copy(), "HIGH", 42))
        assertNotEquals(look, RingPicture.look(place, "MEDIUM", 42))
        assertNotEquals(look, RingPicture.look(place, "HIGH", 43))
        assertNotEquals(look, RingPicture.look(place, "HIGH", null))
        assertNotEquals(look, RingPicture.look(place.copy(scenery = Scenery.entries.first { it != place.scenery }), "HIGH", 42))
        assertNotEquals(look, RingPicture.look(place.copy(point = GeoPoint(21.4225, 39.8262, 277.0)), "HIGH", 42))
        assertNotEquals(look, RingPicture.look(place.copy(seasons = true), "HIGH", 42))

        // A picture is the scene of now only if it was made in the last half hour: not one made while the clock stood
        // later (set back since), which would otherwise never grow old.
        val now = 1_800_000_000_000L
        assertTrue(RingPicture.fresh(now - 3 * 60_000L, now))
        assertTrue(RingPicture.fresh(now, now))
        assertFalse(RingPicture.fresh(now - 31 * 60_000L, now))
        assertFalse(RingPicture.fresh(now + 2 * 3_600_000L, now))
    }
}
