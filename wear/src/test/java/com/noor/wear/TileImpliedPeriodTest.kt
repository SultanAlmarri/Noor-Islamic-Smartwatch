package com.noor.wear

import com.noor.prayer.Prayer
import com.noor.wear.tile.PrayerTileService
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (Polish hunt, 16 December 2026) The prayer tile in Arabic and Urdu leaves out the AM/PM ("ص", "صبح") only where the
 * prayer says it: Urdu's "صبح" made the big time's line so tall that the two prayers after it fell off the tile (seen on
 * the 454 px Wear OS emulator). Never where it would leave a time ambiguous.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class TileImpliedPeriodTest {
    @Test fun thePeriodIsLeftOutOnlyWhereThePrayerSaysIt() {
        for (h in 1..11) { assertTrue(PrayerTileService.impliedBy(Prayer.FAJR, h)); assertTrue(PrayerTileService.impliedBy(Prayer.SHURUQ, h)) }
        assertFalse("a Fajr at 12-something is not plainly morning", PrayerTileService.impliedBy(Prayer.FAJR, 0))
        assertTrue(PrayerTileService.impliedBy(Prayer.DHUHR, 11)); assertTrue(PrayerTileService.impliedBy(Prayer.DHUHR, 12))
        for (p in listOf(Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)) {
            for (h in 12..23) assertTrue("$p $h", PrayerTileService.impliedBy(p, h))
            for (h in 0..11) assertFalse("$p $h", PrayerTileService.impliedBy(p, h))
        }
    }
}
