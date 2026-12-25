package com.noor.app.data

import android.app.Application
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import com.noor.prayer.PrayerEngine
import com.noor.prayer.Profiles
import com.noor.prayer.authority.Authorities
import com.noor.shared.geo.OfficialTimetables
import java.time.LocalDate
import java.time.ZoneId
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (25 December 2026) Singapore's table ends with the year, and the next one is put into the same feed. It was looked for
 * once a week, and a look without a connection counted as done: the published times could stay away for a week with the
 * table there. While the table is about to end, or has ended, it is looked for once a day; a look that failed is made
 * again at the next opening, not within 15 minutes. A day of the feed that cannot be right is left out, and calculated;
 * a year with more than five of them is not taken. And the table is joined to the one the app has: it was taken only with
 * more days than that one, so a feed that dropped its oldest year for the new one would have been refused all year.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = Application::class)
class TimetableUpdaterRetryTest {
    private val order = listOf(Prayer.FAJR, Prayer.SHURUQ, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)
    private val names = listOf("Subuh", "Syuruk", "Zohor", "Asar", "Maghrib", "Isyak")
    private val tables = OfficialTimetables(RuntimeEnvironment.getApplication())
    private val muis = Authorities.forPlace("SG", null)
    private var now = 0L
    private var asked = 0
    private var stored = 0
    /** The feed's answer (null: no connection). */
    private var feed: String? = null
    private val updater = TimetableUpdater(RuntimeEnvironment.getApplication(), tables, onUpdated = { stored++ }).also { u ->
        u.nowForTest = { now }
        u.bodyForTest = { asked++; feed ?: throw java.io.IOException("no connection") }
    }
    private val minute = 60_000L
    private val day = 86_400_000L

    private fun at(d: LocalDate) { now = d.atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
    private fun open() = runBlocking { updater.refreshIfDue(muis) }
    private fun has2027() = tables.get(TimetableUpdater.MUIS)!!.minutes(LocalDate.of(2027, 1, 1)) != null

    /** The feed with the bundled years, and 2027 too (its times: the app's own for the year), [change]d day by day (null: left out). */
    private fun feed(with2027: Boolean, total: Int? = null, change: (LocalDate, IntArray) -> IntArray? = { _, m -> m }): String {
        val old = tables.get(TimetableUpdater.MUIS)!!
        val days = generateSequence(LocalDate.of(2024, 1, 1)) { it.plusDays(1) }.takeWhile { it.year < if (with2027) 2028 else 2027 }
        val records = JSONArray()
        for (d in days) {
            val m = (if (d.year < 2027) old.minutes(d)!! else PrayerEngine.compute(d, GeoPoint(1.3521, 103.8198), ZoneId.of("Asia/Singapore"), Profiles.SINGAPORE)
                .let { x -> IntArray(6) { i -> x.minutes[order[i]]!! } }).let { change(d, it.clone()) } ?: continue
            records.put(JSONObject().put("Date", d.toString()).also { o -> names.forEachIndexed { i, n -> o.put(n, "%02d:%02d".format(java.util.Locale.ROOT, m[i] / 60, m[i] % 60)) } })
        }
        return JSONObject().put("success", true).put("result", JSONObject().put("records", records).put("total", total ?: records.length())).toString()
    }

    @Test fun aLookThatFailedIsMadeAgainAtTheNextOpening() {
        at(LocalDate.of(2027, 1, 1)); feed = null
        open(); assertEquals(1, asked)
        feed = feed(with2027 = true)
        now += 14 * minute; open()
        assertEquals("not within a quarter of an hour", 1, asked)
        now += 2 * minute; open()
        assertEquals("the next opening after that", 2, asked)
        assertEquals("and the table is there", 1, stored)
        assertNotNull(tables.get(TimetableUpdater.MUIS)!!.minutes(LocalDate.of(2027, 12, 31)))
    }

    @Test fun onceADayWhileTheTableEnds() {
        feed = feed(with2027 = false)
        // Sixteen days left: once a week.
        at(LocalDate.of(2026, 12, 15)); open(); assertEquals(1, asked)
        now += day; open(); assertEquals("sixteen and fifteen days left: once a week", 1, asked)
        // Under fourteen: once a day.
        at(LocalDate.of(2026, 12, 18)); open(); assertEquals("thirteen days left", 2, asked)
        now += 60 * minute; open(); assertEquals("once a day", 2, asked)
        now += day; open(); assertEquals(3, asked)
        // Over: still once a day, until the new one is there.
        at(LocalDate.of(2027, 1, 3)); open(); assertEquals(4, asked)
        assertEquals("nothing new", 0, stored)
        feed = feed(with2027 = true)
        now += day; open(); assertEquals(5, asked)
        assertEquals(1, stored)
        // With the year ahead of it, seldom again.
        now += day; open(); assertEquals(5, asked)
        at(LocalDate.of(2027, 6, 1)); open(); assertEquals(6, asked)
        now += day; open(); assertEquals("once a week again", 6, asked)
        now += 7 * day; open(); assertEquals(7, asked)
    }

    /** The feed as [with2027], looked at on 2 January 2027 by an app that has 2024 to 2026: whether 2027 has its times, and each of [days]. */
    private fun taken(body: String, vararg days: LocalDate): List<Boolean> {
        at(LocalDate.of(2027, 1, 2)); feed = body
        open(); assertEquals(1, asked)
        return (listOf(LocalDate.of(2027, 7, 1)) + days).map { tables.get(TimetableUpdater.MUIS)!!.minutes(it) != null }
    }
    private val spring = LocalDate.of(2027, 3, 3)

    @Test fun aDayMissingIsCalculated() = assertEquals(listOf(true, false, true), taken(feed(true) { d, m -> m.takeIf { d != spring } }, spring, spring.plusDays(1)))

    @Test fun aDayFarFromTheCalculationIsCalculated() =
        assertEquals(listOf(true, false, true), taken(feed(true) { d, m -> if (d == spring) m.also { it[0] -= 11 } else m }, spring, spring.plusDays(1)))

    @Test fun aDayWithinTenMinutesIsTaken() =
        assertEquals(listOf(true, true), taken(feed(true) { d, m -> if (d == spring) m.also { it[0] -= 8 } else m }, spring))

    @Test fun aDayOutOfOrderIsCalculated() =
        assertEquals(listOf(true, false, true), taken(feed(true) { d, m -> if (d == spring) m.also { it[3] = it[2] - 1 } else m }, spring, spring.plusDays(1)))

    @Test fun aDayThatCannotBeReadIsCalculated() =
        assertEquals(listOf(true, false, true), taken(feed(true).replace("\"Date\":\"$spring\",\"Subuh\":\"", "\"Date\":\"$spring\",\"Subuh\":\"n/a"), spring, spring.plusDays(1)))

    @Test fun aGarbledDateIsOneBadDay() =
        assertEquals(listOf(true, false, false), taken(feed(true).replace("$spring", "2072-03-03"), spring, LocalDate.of(2072, 3, 3)))

    @Test fun fiveBadDaysAreLeftOut() =
        assertEquals(listOf(true, false, false), taken(feed(true) { d, m -> m.takeIf { d < spring || d >= spring.plusDays(5) } }, spring, spring.plusDays(4)))

    @Test fun moreThanFiveAndTheYearIsNotTaken() {
        assertEquals(listOf(false, false), taken(feed(true) { d, m -> if (d >= spring && d < spring.plusDays(6)) m.also { it[5] += 30 } else m }, LocalDate.of(2027, 1, 2)))
        assertEquals("nothing is told", 0, stored)
        assertNotNull("what was there stays", tables.get(TimetableUpdater.MUIS)!!.minutes(LocalDate.of(2026, 7, 1)))
    }

    private fun same(d: LocalDate, m: IntArray) = assertEquals("$d", m.toList(), tables.get(TimetableUpdater.MUIS)!!.minutes(d)?.toList())

    @Test fun theNewYearIsTakenThoughTheOldestIsGone() {
        val before = tables.get(TimetableUpdater.MUIS)!!.minutes(LocalDate.of(2024, 2, 29))!!
        assertEquals("2025 to 2027: a day fewer than 2024 to 2026", listOf(true), taken(feed(true) { d, m -> m.takeIf { d.year > 2024 } }))
        same(LocalDate.of(2024, 2, 29), before)
        assertEquals("the pages and the alarms are told once", 1, stored)
    }

    @Test fun theNewYearAlone() {
        val before = tables.get(TimetableUpdater.MUIS)!!.minutes(LocalDate.of(2026, 12, 31))!!
        assertEquals(listOf(true), taken(feed(true) { d, m -> m.takeIf { d.year == 2027 } }))
        same(LocalDate.of(2026, 12, 31), before)
    }

    @Test fun anOlderTableAndTheSameAgainChangeNothing() {
        val before = tables.get(TimetableUpdater.MUIS)!!.minutes(LocalDate.of(2025, 6, 1))!!
        assertEquals(listOf(false), taken(feed(false) { d, m -> m.takeIf { d.year < 2026 }?.also { it[1] += 1 } }))
        now += day; feed = feed(false); open()
        same(LocalDate.of(2025, 6, 1), before)
        assertEquals(0, stored)
    }

    /** A table stored by an earlier version ([digits]: as it wrote them on that phone), read with the one in the app. */
    private fun storedBefore(digits: java.util.Locale, years: IntRange, plus: Int) {
        val old = tables.get(TimetableUpdater.MUIS)!!
        val file = java.io.File(RuntimeEnvironment.getApplication().filesDir, "timetables/${TimetableUpdater.MUIS}.csv").also { it.parentFile!!.mkdirs() }
        file.writeText(generateSequence(LocalDate.of(years.first, 1, 1)) { it.plusDays(1) }.takeWhile { it.year <= years.last }.joinToString("\n") { d ->
            val m = old.minutes(d) ?: old.minutes(LocalDate.of(2025, d.monthValue, minOf(d.dayOfMonth, 28)))!!
            "$d," + m.joinToString(",") { "%02d:%02d".format(digits, (it + plus) / 60, (it + plus) % 60) }
        } + "\n")
    }

    @Test fun aStoredTableIsJoinedToTheOneInTheApp() {
        for (digits in listOf(java.util.Locale.ROOT, java.util.Locale.forLanguageTag("ar-EG"))) {
            val app = OfficialTimetables(RuntimeEnvironment.getApplication()).also { java.io.File(RuntimeEnvironment.getApplication().filesDir, "timetables").deleteRecursively() }
                .get(TimetableUpdater.MUIS)!!
            fun read(d: LocalDate) = OfficialTimetables(RuntimeEnvironment.getApplication()).get(TimetableUpdater.MUIS)!!.minutes(d)?.toList()
            val day25 = LocalDate.of(2025, 6, 1); val day24 = LocalDate.of(2024, 6, 1)
            // It reaches further: its days, and the app's where it has none.
            storedBefore(digits, 2025..2027, plus = 1)
            assertEquals("$digits", app.minutes(day25)!!.map { it + 1 }, read(LocalDate.of(2027, 6, 1)))
            assertEquals("$digits: the newer one's where both have the day", app.minutes(day25)!!.map { it + 1 }, read(day25))
            assertEquals("$digits: the app's own", app.minutes(day24)!!.toList(), read(day24))
            // It ends earlier (an update of Minhad brought a newer one): the app's.
            storedBefore(digits, 2022..2025, plus = 1)
            assertEquals("$digits: an older one", app.minutes(day25)!!.toList(), read(day25))
        }
    }

    /**
     * The new times reach the alarms at once, without a setting changed. (Every day of the feed three minutes after the
     * calculation, which no published time is, from the real today on.)
     */
    @Test @Config(application = com.noor.app.NoorApplication::class) fun theAlarmsAreSetAgainForTheNewTimes() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as com.noor.app.NoorApplication
        val settings = app.container.settings
        settings.setManualPlace(KnownLocation(GeoPoint(1.3521, 103.8198), "Asia/Singapore", "Singapore", "SG", null, System.currentTimeMillis()))
        settings.setOnboardingDone(); settings.updateAlerts { it.copy(enabled = true) }
        val own = app.container.timetables
        val updater = app.container.timetableUpdater
        val last = own.get(TimetableUpdater.MUIS)!!.last!!
        val records = JSONArray()
        val until = maxOf(last, LocalDate.now()).plusYears(1).year
        for (d in generateSequence(LocalDate.of(2024, 1, 1)) { it.plusDays(1) }.takeWhile { it.year <= until }) {
            val x = PrayerEngine.compute(d, GeoPoint(1.3521, 103.8198), ZoneId.of("Asia/Singapore"), Profiles.SINGAPORE)
            records.put(JSONObject().put("Date", d.toString()).also { o -> names.forEachIndexed { i, n -> val t = x.minutes[order[i]]!! + 3; o.put(n, "%02d:%02d".format(java.util.Locale.ROOT, t / 60, t % 60)) } })
        }
        updater.nowForTest = { last.plusDays(1).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli() }
        updater.bodyForTest = { JSONObject().put("result", JSONObject().put("records", records)).toString() }
        val before = com.noor.alerts.AlertScheduler.reschedule(app).next!!
        updater.refreshIfDue(PrayerProvider.authority(settings.current(), PrayerProvider.place(settings.current())!!))
        val next = com.noor.alerts.AlertScheduler.lastStatus!!.next!!
        val calculated = PrayerEngine.compute(next.date, GeoPoint(1.3521, 103.8198), ZoneId.of("Asia/Singapore"), Profiles.SINGAPORE).instant(next.prayer)!!
        assertEquals("the next alarm is at the new time (before: ${before.prayer} ${before.at})", calculated.plusSeconds(180), next.at)
        val held = org.robolectric.Shadows.shadowOf(app.getSystemService(android.app.AlarmManager::class.java)).scheduledAlarms
            .filter { a -> a.operation?.let { org.robolectric.Shadows.shadowOf(it).savedIntent.component?.className }?.endsWith("AlertReceiver") == true }.map { it.triggerAtTime }
        assertEquals("Android holds it, and not the time from before", listOf(true, false), listOf(next.at, before.at).map { it.toEpochMilli() in held })
    }
}
