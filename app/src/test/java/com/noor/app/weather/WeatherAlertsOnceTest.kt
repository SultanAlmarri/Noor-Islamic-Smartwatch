package com.noor.app.weather

import com.noor.app.weather.WeatherAlerts.Step
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant

/**
 * (0.36, weather alerts) Each event notifies once: the same forecast again and again says nothing more; a changed time
 * or a worsening updates the same notification quietly; an event the forecast drops is taken down; a new one waits
 * for the morning in the quiet of the night unless it is close. Plain JUnit: no Android.
 */
class WeatherAlertsOnceTest {
    private val x = WxFixture()
    private val zone = x.zone
    private fun rain(from: Instant, chance: Float, hours: Long = 3) = WxAlert(AlertKind.RAIN, from, from.plusSeconds(hours * 3600), false, chance)
    private fun plan(records: Map<AlertKind, WeatherAlerts.Record>, alerts: List<WxAlert>, now: Instant) = WeatherAlerts.plan(records, alerts, now, zone)

    @Test fun oneEventOneNotification() {
        val a = rain(x.today(15), 70f)
        val first = plan(emptyMap(), listOf(a), x.today(9))
        assertEquals(listOf(Step.Show(a, quietly = false)), first.steps)
        // the next refreshes: the same, or a little different, say nothing
        var recs = first.records
        for ((h, alert) in listOf(10 to a, 11 to rain(x.today(15), 80f), 12 to rain(x.today(15, 30), 70f))) {
            val p = plan(recs, listOf(alert), x.today(h))
            assertTrue("$h: ${p.steps}", p.steps.isEmpty())
            recs = p.records
        }
    }

    @Test fun aChangedTimeOrAWorseningUpdatesQuietly() {
        val a = rain(x.today(15), 60f)
        val recs = plan(emptyMap(), listOf(a), x.today(9)).records
        // an hour earlier
        val earlier = rain(x.today(14), 60f)
        assertEquals(listOf(Step.Show(earlier, quietly = true)), plan(recs, listOf(earlier), x.today(10)).steps)
        // the chance up by 20 points
        val worse = rain(x.today(15), 80f)
        assertEquals(listOf(Step.Show(worse, quietly = true)), plan(recs, listOf(worse), x.today(10)).steps)
        // the end two hours later
        val longer = rain(x.today(15), 60f, hours = 5)
        assertEquals(listOf(Step.Show(longer, quietly = true)), plan(recs, listOf(longer), x.today(10)).steps)
        // better is no reason to speak again
        assertTrue(plan(recs, listOf(rain(x.today(15), 40f)), x.today(10)).steps.isEmpty())
    }

    @Test fun underWayItsStartMovingWithNowIsNoChange() {
        val a = WxAlert(AlertKind.HEAT, x.today(12), x.today(16), true, 51f)
        val recs = plan(emptyMap(), listOf(a), x.today(12, 10)).records
        val later = WxAlert(AlertKind.HEAT, x.today(13), x.today(16), true, 51.5f)
        assertTrue(plan(recs, listOf(later), x.today(13, 10)).steps.isEmpty())
    }

    @Test fun droppedByTheForecastTakenDownAndPutBackQuietly() {
        val a = rain(x.today(15), 70f)
        val recs = plan(emptyMap(), listOf(a), x.today(9)).records
        val gone = plan(recs, emptyList(), x.today(10))
        assertEquals(listOf(Step.TakeDown(AlertKind.RAIN)), gone.steps)
        assertFalse(gone.records.getValue(AlertKind.RAIN).shown)
        // nothing more while it stays away
        assertTrue(plan(gone.records, emptyList(), x.today(11)).steps.isEmpty())
        // back in the same episode: put back, quietly (not a second new alert)
        assertEquals(listOf(Step.Show(a, quietly = true)), plan(gone.records, listOf(a), x.today(11)).steps)
    }

    @Test fun overIsTakenDownAndANewEpisodeIsNew() {
        val a = rain(x.today(15), 70f)          // until 18:00
        val recs = plan(emptyMap(), listOf(a), x.today(9)).records
        // still forecast an hour later than its end (the forecast had not moved on): taken down
        val over = plan(recs, listOf(a), x.today(18, 30))
        assertEquals(listOf(Step.TakeDown(AlertKind.RAIN)), over.steps)
        // rain again the next afternoon, long after: a new event, a new notification
        val b = rain(x.tomorrow(14), 60f)
        assertEquals(listOf(Step.Show(b, quietly = false)), plan(over.records, listOf(b), x.tomorrow(9)).steps)
        // and the old record is forgotten 12 hours after its episode
        assertTrue(plan(recs, emptyList(), x.tomorrow(7)).records.isEmpty())
    }

    @Test fun theNightWaitsUnlessItIsClose() {
        val morning = rain(x.tomorrow(8), 70f)
        val held = plan(emptyMap(), listOf(morning), x.today(23))
        assertTrue(held.steps.isEmpty()); assertTrue(held.records.isEmpty())
        // still held at 04:00, then said at 06:10
        assertTrue(plan(held.records, listOf(morning), x.tomorrow(4)).steps.isEmpty())
        assertEquals(listOf(Step.Show(morning, quietly = false)), plan(held.records, listOf(morning), x.tomorrow(6, 10)).steps)
        // close (within 90 minutes) or under way: said at night
        val soon = rain(x.tomorrow(1), 70f)
        assertEquals(listOf(Step.Show(soon, quietly = false)), plan(emptyMap(), listOf(soon), x.tomorrow(0)).steps)
        val fog = WxAlert(AlertKind.FOG, x.tomorrow(3), x.tomorrow(7), true, 400f, nearFajr = true)
        assertEquals(listOf(Step.Show(fog, quietly = false)), plan(emptyMap(), listOf(fog), x.tomorrow(3, 20)).steps)
        // fog forecast for dawn is said in the evening, before the quiet begins
        val dawnFog = WxAlert(AlertKind.FOG, x.tomorrow(4), x.tomorrow(8), false, 600f, nearFajr = true)
        assertEquals(1, plan(emptyMap(), listOf(dawnFog), x.today(21)).steps.size)
    }

    @Test fun eachKindOnItsOwn() {
        val r = rain(x.today(15), 70f)
        val w = WxAlert(AlertKind.WIND, x.today(14), x.today(16), false, 65f)
        val p = plan(emptyMap(), listOf(r, w), x.today(9))
        assertEquals(2, p.steps.size)
        // the wind dropped by the forecast, the rain kept: only the wind's comes down
        assertEquals(listOf(Step.TakeDown(AlertKind.WIND)), plan(p.records, listOf(r), x.today(10)).steps)
    }

    /**
     * (Bug hunt) Rain under way: the page's note moves on to the next hour each hour, and the alert's start moved with it,
     * so the notification was posted again every hour with a later start. Now it is ongoing from the hour holding now,
     * and the hours of one spell say nothing more after the first.
     */
    @Test fun rainUnderWayIsNotPostedAgainEachHour() {
        val y = WxFixture()
        // 15:00 to 19:00: written at 16:00 to 19:00, each for the hour before it (Open-Meteo's documentation, hourly table,
        // "Valid time": "Preceding hour"; 25 December 2026, it was read as the hour that begins).
        y.set(y.rainChance, y.today(16), 4, 70f)
        val before = WeatherAlerts.find(y.reading(y.today(14, 10))).single()
        assertFalse(before.ongoing); assertEquals(y.today(15), before.from); assertEquals(y.today(19), before.until)
        var recs = plan(emptyMap(), listOf(before), y.today(14, 10)).let { p -> assertEquals(listOf(Step.Show(before, quietly = false)), p.steps); p.records }
        for (h in 15..17) {
            val now = y.today(h, 10)
            val a = WeatherAlerts.find(y.reading(now)).single()
            assertTrue("$h", a.ongoing); assertEquals(y.today(h), a.from); assertEquals(y.today(19), a.until)
            val p = plan(recs, listOf(a), now)
            assertTrue("$h: ${p.steps}", p.steps.isEmpty())
            recs = p.records
        }
    }

    /**
     * (Bug hunt, 9 Dec 2026) Rain 14:00 to 16:00 told at 10:00; at 15:00 the forecast keeps it until 17:00, an hour
     * later: under the threshold, so the notification is left as it was. It used to be taken down at 16:00, its old
     * end, while the forecast still had the rain, and posted again quietly the next hour.
     */
    @Test fun anEndMovedALittleLaterIsNotTakenDownEarly() {
        val a = rain(x.today(14), 70f, hours = 2)
        var recs = plan(emptyMap(), listOf(a), x.today(10)).records
        val longer = WxAlert(AlertKind.RAIN, x.today(15), x.today(17), true, 70f)
        for (h in listOf(15, 16)) {
            val p = plan(recs, listOf(longer), x.today(h, 10))
            assertTrue("$h: ${p.steps}", p.steps.isEmpty())
            recs = p.records
        }
        // over at 17:00 by the forecast: taken down then
        assertEquals(listOf(Step.TakeDown(AlertKind.RAIN)), plan(recs, listOf(longer), x.today(17, 10)).steps)
    }

    @Test fun recordsSurviveTheirFile() {
        val rec = WeatherAlerts.Record(AlertKind.FOG, 100L, 200L, Float.NaN, 300L, true)
        assertEquals(rec.toString(), WeatherAlerts.Record.decode(AlertKind.FOG, rec.encode()).toString())
        val rec2 = WeatherAlerts.Record(AlertKind.DUST, 100L, 200L, 250f, 300L, false)
        assertEquals(rec2, WeatherAlerts.Record.decode(AlertKind.DUST, rec2.encode()))
    }

    @Test fun worseningSteps() {
        assertTrue(WeatherAlerts.worse(AlertKind.DUST, 200f, 300f)); assertFalse(WeatherAlerts.worse(AlertKind.DUST, 200f, 290f))
        assertTrue(WeatherAlerts.worse(AlertKind.HEAT, 50f, 52f)); assertFalse(WeatherAlerts.worse(AlertKind.HEAT, 50f, 51.5f))
        assertTrue(WeatherAlerts.worse(AlertKind.WIND, 60f, 75f)); assertFalse(WeatherAlerts.worse(AlertKind.WIND, 60f, 70f))
        assertTrue(WeatherAlerts.worse(AlertKind.FOG, Float.NaN, 400f)); assertTrue(WeatherAlerts.worse(AlertKind.FOG, 800f, 400f))
        assertFalse(WeatherAlerts.worse(AlertKind.FOG, 600f, 500f))
        // thunder with no chance given at first: never "worse" by its chance
        assertFalse(WeatherAlerts.worse(AlertKind.THUNDER, -1f, 60f))
    }
}
