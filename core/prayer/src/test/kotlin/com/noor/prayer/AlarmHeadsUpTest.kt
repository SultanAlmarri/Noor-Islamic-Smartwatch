package com.noor.prayer

import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import java.time.Duration
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/**
 * (0.37) An alarm's notice before it rings (the owner: "exactly 30 minutes before the alarm is scheduled to ring"): when
 * it is armed, when it is posted at once, when it is left out; and the ring a notice's Skip today and Undo check.
 */
class AlarmHeadsUpTest {
    private val london = WatchConfig(
        point = GeoPoint(51.5074, -0.1278, 11.0), zoneId = "Europe/London", placeEn = "London", placeAr = null, fromGps = false,
        profileId = Profiles.MWL.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED,
        offsets = emptyMap(), hijriAdjust = 0, language = "en", arabicDigits = false, use24h = false, updatedAtEpochMs = 0L,
    )

    @Test fun thirtyMinutesBeforeEachRingAtOnceInsideThemNoneInTheLastMinute() {
        val alarm = AlertSettings().withAlarm(PrayerAlarm(1, Prayer.FAJR, 30, after = false)).alarms[0]
        val from = ZonedDateTime.of(2027, 3, 26, 12, 0, 0, 0, london.zone).toInstant()
        val ring = AlarmPlanner.next(london, alarm, from)!!
        assertEquals(AlarmPlanner.HeadsUp.At(ring.at.minus(Duration.ofMinutes(30))), AlarmPlanner.headsUp(ring, from))
        // Exactly 30 minutes before: posted now (the notice's own alarm has come).
        assertEquals(AlarmPlanner.HeadsUp.Now, AlarmPlanner.headsUp(ring, ring.at.minus(Duration.ofMinutes(30))))
        assertEquals(AlarmPlanner.HeadsUp.At(ring.at.minus(Duration.ofMinutes(30))), AlarmPlanner.headsUp(ring, ring.at.minus(Duration.ofMinutes(30)).minusMillis(1)))
        assertEquals(AlarmPlanner.HeadsUp.Now, AlarmPlanner.headsUp(ring, ring.at.minus(Duration.ofMinutes(12))))
        assertEquals(AlarmPlanner.HeadsUp.Now, AlarmPlanner.headsUp(ring, ring.at.minus(Duration.ofSeconds(61))))
        assertEquals(AlarmPlanner.HeadsUp.None, AlarmPlanner.headsUp(ring, ring.at.minus(Duration.ofSeconds(60))))
        assertEquals(AlarmPlanner.HeadsUp.None, AlarmPlanner.headsUp(ring, ring.at))
        assertEquals(AlarmPlanner.HeadsUp.None, AlarmPlanner.headsUp(ring, ring.at.plusSeconds(30)))
    }

    /** Across the spring and autumn changes of the clocks in London, each ring's notice is half an hour of real time before it. */
    @Test fun thirtyMinutesOfRealTimeAcrossTheClockChanges() {
        val alarm = AlertSettings().withAlarm(PrayerAlarm(1, Prayer.FAJR, 45, after = false)).alarms[0]
        for (start in listOf(ZonedDateTime.of(2027, 3, 24, 12, 0, 0, 0, london.zone), ZonedDateTime.of(2027, 10, 28, 12, 0, 0, 0, london.zone))) {
            var t = start.toInstant()
            repeat(8) {
                val ring = AlarmPlanner.next(london, alarm, t)!!
                val h = AlarmPlanner.headsUp(ring, t) as AlarmPlanner.HeadsUp.At
                assertEquals(Duration.ofMinutes(30), Duration.between(h.at, ring.at))
                t = ring.at
            }
        }
    }

    @Test fun theRingANoticeNames() {
        val s = AlertSettings().withAlarm(PrayerAlarm(1, Prayer.FAJR, 30, after = false, days = 0b0000001))   // Mondays
        val monday = java.time.LocalDate.of(2027, 3, 29)
        val ring = assertNotNull(AlarmPlanner.ringOf(london, s, 1, monday))
        assertEquals(london.day(monday).instant(Prayer.FAJR)!!.minus(Duration.ofMinutes(30)), ring.at)
        // Skipped, it is still the ring (Undo asks for it); not on that day, off, or deleted: none.
        assertNotNull(AlarmPlanner.ringOf(london, s.withSkip(1, monday, monday), 1, monday))
        assertNull(AlarmPlanner.ringOf(london, s, 1, monday.plusDays(1)))
        assertNull(AlarmPlanner.ringOf(london, s.copy(alarms = s.alarms.map { it.copy(enabled = false) }), 1, monday))
        assertNull(AlarmPlanner.ringOf(london, s.withoutAlarm(1), 1, monday))
        assertTrue(AlarmPlanner.HEADS_UP > AlarmPlanner.HEADS_UP_LAST)
    }
}
