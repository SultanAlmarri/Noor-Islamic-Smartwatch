package com.noor.prayer

import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * 0.35 bug hunt: the times of high-latitude summers come in their order, whatever the method and the high-latitude rule.
 * Until 0.34, with the middle of the night rule, Fajr came a minute before the Isha of the night before on about one day
 * in five (Oslo, Edinburgh, Reykjavik, Tromsø), and with a fixed interval after Maghrib (Umm al-Qura, Qatar, Portugal)
 * Isha came after the next Fajr, or the next sunrise, in Tromsø's last nights before the midnight sun.
 */
class HighLatitudeOrderTest {

    private val places = listOf(
        Triple("Oslo", GeoPoint(59.91, 10.75), "Europe/Oslo"), Triple("Tromsø", GeoPoint(69.65, 18.96), "Europe/Oslo"),
        Triple("Reykjavik", GeoPoint(64.15, -21.94), "Atlantic/Reykjavik"), Triple("Edinburgh", GeoPoint(55.95, -3.19), "Europe/London"),
        Triple("Helsinki", GeoPoint(60.17, 24.94), "Europe/Helsinki"), Triple("Ushuaia", GeoPoint(-54.8, -68.3), "America/Argentina/Ushuaia"),
    )

    /**
     * Two times may be the same minute only where a rule has them begin together: Asr with Dhuhr (0.33, the Arctic winter),
     * Isha with Maghrib (0.33, a Maghrib by angle), and the night's Isha with the Fajr that ends it (the middle of the night).
     */
    private fun mayMeet(a: Prayer, b: Prayer) = (a == Prayer.DHUHR && b == Prayer.ASR) || (a == Prayer.MAGHRIB && b == Prayer.ISHA) ||
        (a == Prayer.ISHA && b == Prayer.FAJR)

    /** Every event of every day from [start] for [days] days, in the order of the day (Fajr to Isha, day after day). */
    private fun inDayOrder(start: LocalDate, days: Int, day: (LocalDate) -> PrayerDay) = (0 until days).flatMap { k ->
        val d = day(start.plusDays(k.toLong()))
        Prayer.entries.mapNotNull { p -> d.instant(p)?.let { TimedEvent(p, d.date, it) } }
    }

    private fun assertInOrder(what: String, events: List<TimedEvent>) {
        for ((a, b) in events.zipWithNext()) {
            val ok = b.at.isAfter(a.at) || (b.at == a.at && mayMeet(a.prayer, b.prayer))
            assertTrue(ok, "$what: ${a.prayer} ${a.date} ${a.at} then ${b.prayer} ${b.date} ${b.at}")
        }
    }

    /** A whole summer (April to September; October to March south of the equator), every method, every rule. */
    @Test fun everySummerDayIsInOrderForEveryMethodAndRule() {
        var days = 0
        for ((name, p, zid) in places) {
            val zone = ZoneId.of(zid)
            val start = if (p.latitude > 0) LocalDate.of(2026, 4, 1) else LocalDate.of(2026, 10, 1)
            for (profile in Profiles.ALL) for (rule in HighLatitudeRule.entries) {
                val user = UserAdjustments(highLatitudeRule = rule)
                val events = inDayOrder(start, 183) { PrayerEngine.compute(it, p, zone, profile, user) }
                assertInOrder("$name ${profile.id} $rule", events)
                days += 183
            }
        }
        assertTrue(days > 50_000)
    }

    /** The user's own minutes cannot put Fajr before the night's Isha either. */
    @Test fun theUsersMinutesKeepTheOrder() {
        val oslo = GeoPoint(59.91, 10.75); val zone = ZoneId.of("Europe/Oslo")
        for (rule in HighLatitudeRule.entries) for (offsets in listOf(mapOf(Prayer.ISHA to 10, Prayer.FAJR to -10), mapOf(Prayer.ISHA to 30), mapOf(Prayer.FAJR to -30))) {
            val user = UserAdjustments(highLatitudeRule = rule, minuteOffsets = offsets)
            for (profile in listOf(Profiles.MWL, Profiles.DUBAI_IACAD, Profiles.UMM_AL_QURA, Profiles.ISNA)) {
                assertInOrder("Oslo ${profile.id} $rule $offsets", inDayOrder(LocalDate.of(2026, 5, 1), 120) { PrayerEngine.compute(it, oslo, zone, profile, user) })
            }
        }
    }

    /**
     * The middle of the night is the middle of the real night: the Isha of a night and the Fajr that ends it are the same
     * moment, halfway between that evening's sunset and the next morning's sunrise. Oslo in August, the Muslim World League.
     */
    @Test fun theMiddleOfTheNightIsTheMiddleOfTheRealNight() {
        val oslo = GeoPoint(59.91, 10.75); val zone = ZoneId.of("Europe/Oslo")
        val user = UserAdjustments(highLatitudeRule = HighLatitudeRule.MIDDLE_OF_NIGHT)
        fun at(d: PrayerDay, p: Prayer) = d.date.atStartOfDay(zone).toEpochSecond() + d.seconds.getValue(p)
        var clamped = 0
        for (k in 0 until 31) {
            val day = PrayerEngine.compute(LocalDate.of(2026, 8, 1).plusDays(k.toLong()), oslo, zone, Profiles.MWL, user)
            val next = PrayerEngine.compute(day.date.plusDays(1), oslo, zone, Profiles.MWL, user)
            val middle = (at(day, Prayer.MAGHRIB) + at(next, Prayer.SHURUQ)) / 2
            // Neither 17° nor 18° is reached in Oslo's August nights until about the 20th: both are bounded, at the middle.
            if (abs(at(day, Prayer.ISHA) - middle) < 1e-3) {
                clamped++
                assertEquals(middle, at(next, Prayer.FAJR), 1e-3, "${day.date}")
                assertEquals(day.instant(Prayer.ISHA), next.instant(Prayer.FAJR), "${day.date}")
            }
            assertTrue(!next.instant(Prayer.FAJR)!!.isBefore(day.instant(Prayer.ISHA)!!), "${day.date}")
        }
        assertTrue(clamped >= 15, "$clamped")
    }

    /** The same through the watch's timelines (tile, complications, alerts) and the countdown: never Fajr before Isha. */
    @Test fun theWatchsEventsAndTheCountdownKeepTheOrder() {
        for (rule in HighLatitudeRule.entries) {
            val c = WatchConfig(GeoPoint(59.91, 10.75), "Europe/Oslo", "Oslo", null, false, Profiles.MWL.id, null, rule, emptyMap(), 0,
                "en", false, true, 0L)
            val from = Instant.parse("2026-08-01T00:00:00Z")
            val events = c.events(from, 30)
            // events() sorts by time: the order of the day must be the same order.
            val byDay = events.sortedWith(compareBy({ it.date }, { it.prayer.ordinal }))
            assertEquals(byDay.map { it.prayer to it.date }, events.map { it.prayer to it.date }, "$rule")
            var now = from
            repeat(30 * 24) {
                val s = c.state(now)
                assertTrue(s.next.at.isAfter(now))
                // What has begun comes before what is next in the order of the day too.
                s.current?.let { cur -> assertTrue(!cur.at.isAfter(now) && (cur.date to cur.prayer.ordinal).let { (d, o) -> d < s.next.date || (d == s.next.date && o < s.next.prayer.ordinal) }, "$rule $now $cur ${s.next}") }
                now = now.plusSeconds(3600)
            }
        }
    }
}
