package com.noor.alerts

import android.app.AlarmManager
import android.app.NotificationManager
import android.content.Intent
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlarmSound
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager
import java.io.File
import java.time.LocalDate

/**
 * (0.33 bug hunt, a second pass) The prayer alarms and the user's own, tried against what a phone does to them, step by
 * step on a simulated phone ([SimPhone]: the real scheduler, receiver and dispatcher; Robolectric's AlarmManager; a
 * clock the test steps): restarts (also before the first unlock, and an app update), the clock set forward and back
 * across a prayer, a journey west and one back across midnight, a prayer exactly at midnight and two in one minute,
 * alarms delivered late, twice, or two at once, the exact-alarm and the notification permissions taken away while
 * alarms are armed, the storage full when the history is written.
 *
 * The rules these hold (as the code was written; none is new, except where a defect is named):
 * - a prayer's alarm up to ten minutes late still calls the Adhan; later, up to three hours, it leaves a quiet notice
 *   ("could not sound on time") and no sound; later still, nothing;
 * - a prayer of a day is called once: not again when its alarm comes twice or the clock is put back;
 * - (0.33, a defect) but it is called for the place the phone now is at: a prayer already called further east the same
 *   day is called again when its time comes at the place arrived at;
 * - (0.33, a defect) one of the user's alarms that is due and not yet delivered is not replaced by the next day's when
 *   the alarms are re-armed.
 * Days in March 2027 in Dubai, the times from a table (05:30, 06:40, 12:10, 15:30, 18:20, 19:40) so each step is exact.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlarmAdversityTest {
    @After fun reset() = SimPhone.reset()

    private val day0: LocalDate = LocalDate.of(2027, 3, 1)   // a Monday
    private val dates = (-5L..70L).map { day0.plusDays(it) }
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private val on = AlertSettings(enabled = true)
    private fun dubai(alerts: AlertSettings, minutes: IntArray = times): WatchConfig = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { minutes }, alerts = alerts)
    private fun at(day: Int, h: Int, m: Int, zone: String = "Asia/Dubai") = SimPhone.at(day0.plusDays(day.toLong()), h, m, zone)
    private val minute = 60_000L
    private fun late(n: SimPhone.Note) = n.channel == AlertNotifications.CHANNEL_SILENT && n.text.contains("could not sound on time")
    private fun history(phone: SimPhone, p: Prayer) = AlertLog.all(phone.app).filter { it.prayer == p }

    @Test fun restartsBeforeTheFirstUnlockAndAppUpdatesLoseNoPrayer() {
        val phone = SimPhone(at(0, 10, 0))
        phone.app.config = dubai(on)
        assertEquals(5, phone.arm().count)
        val dhuhr = at(0, 12, 10)
        assertEquals(dhuhr, phone.armedFor(Prayer.DHUHR))

        // A restart: Android's alarms are gone; the restart's broadcast arms the same again.
        phone.nowMs = at(0, 11, 0); phone.restart()
        assertEquals(5, phone.armed.size)
        assertEquals(dhuhr, phone.armedFor(Prayer.DHUHR))

        // A restart before the first unlock (Samsung phones restart themselves at night): the app's settings cannot be
        // read (whatever they would say: here, alerts off), the alarms run from the copy kept with them.
        phone.app.config = dubai(on.copy(enabled = false))
        phone.nowMs = at(0, 11, 30); phone.restart(Intent.ACTION_LOCKED_BOOT_COMPLETED, unlocked = false)
        assertEquals(5, phone.armed.size)
        phone.run(at(0, 12, 15))
        assertEquals(listOf(Prayer.DHUHR to dhuhr), phone.adhans.map { it.prayer to it.nowMs })

        // Unlocked, and the app updated: armed again, and Dhuhr, already called, is not armed for today again.
        phone.app.config = dubai(on)
        phone.nowMs = at(0, 13, 0); phone.restart(Intent.ACTION_MY_PACKAGE_REPLACED)
        assertEquals(at(1, 12, 10), phone.armedFor(Prayer.DHUHR))
        phone.run(at(0, 16, 0))
        assertEquals(listOf(Prayer.DHUHR, Prayer.ASR), phone.adhans.map { it.prayer })

        // Switched off over Maghrib (18:20), on again three minutes after it: the Adhan is called, three minutes late.
        phone.nowMs = at(0, 18, 23); phone.restart(); phone.run(phone.nowMs)
        assertEquals(Prayer.MAGHRIB, phone.adhans.last().prayer)
        assertEquals(3 * minute, phone.adhans.last().nowMs - phone.adhans.last().request.atMs)

        // Off over Isha (19:40), on 25 minutes after it: too late for the Adhan (ten minutes): a quiet notice instead,
        // and the history says so.
        phone.nowMs = at(0, 20, 5); phone.restart(); phone.run(phone.nowMs)
        assertEquals("no Adhan 25 minutes late", 3, phone.adhans.size)
        assertTrue("a quiet notice: ${phone.notes}", phone.notes.any { it.id == AlertNotifications.idFor(Prayer.ISHA) && late(it) })
        assertEquals(AlertOutcome.LATE, history(phone, Prayer.ISHA).single().outcome)
        assertEquals(25 * minute, history(phone, Prayer.ISHA).single().delayMs)

        // Off all night, on at 09:45, more than three hours after Fajr (05:30): nothing is said of it (the rule: a notice
        // hours late is no use), and tomorrow's is armed.
        val before = phone.notes.size
        phone.nowMs = at(1, 9, 45); phone.restart(); phone.run(phone.nowMs)
        assertEquals(3, phone.adhans.size)
        assertEquals(before, phone.notes.size)
        assertEquals(at(2, 5, 30), phone.armedFor(Prayer.FAJR))
        // The day goes on: each of its prayers once.
        phone.run(at(1, 23, 0))
        assertEquals(listOf(Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA), phone.adhans.drop(3).map { it.prayer })
        assertTrue(phone.adhans.drop(3).all { it.nowMs == it.request.atMs })
    }

    /**
     * (Alerts audit, 16 December 2026) The clock ran five days ahead (a wrong date set by hand, a bad network time), the
     * prayers were called there, then it was put right: every prayer of the real days still rings, once, on its time.
     * Until then the days called ahead stayed marked as dealt with: the prayer called now was dropped as soon as it was
     * marked (only four days are kept), armed again at its own past time and delivered again and again (on an emulator,
     * its Adhan began every five seconds without end), and the days the clock had been at were silent when they came.
     */
    @Test fun theClockRunDaysAheadAndPutRightSilencesNoRealPrayer() {
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = dubai(on)
        phone.arm()
        // Five days ahead; four days' prayers called there.
        phone.nowMs = at(5, 4, 0); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(at(8, 23, 0))
        assertEquals(20, phone.adhans.size)
        // Put right.
        phone.nowMs = at(0, 4, 0); phone.system(Intent.ACTION_TIME_CHANGED)
        assertEquals(at(0, 5, 30), phone.armedFor(Prayer.FAJR))
        phone.nowMs = at(0, 5, 30); phone.deliverDue()
        val real = phone.adhans.size - 1
        assertEquals(Prayer.FAJR, phone.adhans.last().prayer)
        assertTrue("Fajr is not armed again at its past time", phone.armedFor(Prayer.FAJR)!! > phone.nowMs)
        // Every prayer of the real days, those the clock had been at too.
        phone.run(at(8, 23, 0))
        val each = { d: Int -> listOf(at(d, 5, 30), at(d, 12, 10), at(d, 15, 30), at(d, 18, 20), at(d, 19, 40)) }
        assertEquals((0..8).flatMap(each), phone.adhans.drop(real).map { it.request.atMs })
        assertTrue(phone.adhans.drop(real).all { it.nowMs == it.request.atMs })

        // Hours ahead on one day: at 12:00 the clock reads 15:35, and Asr is called five minutes "late"; put right, Asr
        // still rings at 15:30. (Put back by less than half an hour, a prayer is not called twice:
        // theClockSetForwardOrBackAcrossAPrayer.)
        phone.run(at(9, 12, 0))
        val ahead = phone.adhans.size
        phone.nowMs = at(9, 15, 35); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(phone.nowMs)
        assertEquals(listOf(Prayer.ASR), phone.adhans.drop(ahead).map { it.prayer })
        phone.nowMs = at(9, 12, 0); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(at(9, 19, 45))
        assertEquals(each(9).drop(1), phone.adhans.drop(ahead + 1).map { it.request.atMs })
        assertTrue(phone.adhans.drop(ahead + 1).all { it.nowMs == it.request.atMs })
    }

    /**
     * (25 December 2026, a defect found here) The same for one of the user's own alarms: the clock ran ahead over its next
     * ring, the ring was delivered there, then the clock was put right. The real ring, the same day and time, was taken
     * for a second delivery of it and never rang.
     */
    @Test fun theClockRunAheadAndPutRightSilencesNoAlarm() {
        val phone = SimPhone(at(0, 4, 0))
        // 05:00, half an hour before Fajr.
        phone.app.config = dubai(AlertSettings(enabled = false, alarms = listOf(PrayerAlarm(1, Prayer.FAJR, 30, after = false))))
        phone.arm()
        assertEquals(at(0, 5, 0), phone.armedForAlarm(1))
        // The clock reads 06:30: the ring is an hour and a half late there (not rung, "missed"); then it is put right.
        phone.nowMs = at(0, 6, 30); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(phone.nowMs)
        assertEquals(0, phone.rang.size)
        phone.nowMs = at(0, 4, 10); phone.system(Intent.ACTION_TIME_CHANGED)
        assertEquals(at(0, 5, 0), phone.armedForAlarm(1))
        phone.run(at(0, 5, 1))
        assertEquals("today's real ring", listOf(at(0, 5, 0)), phone.rang.filter { it.alarmId == 1 }.map { it.nowMs })

        // Rung on its time by a clock a day ahead, then put right: rung again when the real time comes.
        phone.nowMs = at(2, 4, 59); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(at(2, 5, 1))
        assertEquals(2, phone.rang.count { it.alarmId == 1 })
        phone.nowMs = at(1, 4, 0); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(at(2, 5, 1))
        assertEquals(listOf(at(1, 5, 0), at(2, 5, 0)), phone.rang.filter { it.alarmId == 1 }.drop(2).map { it.nowMs })

        // Put back by a few minutes only, just after it rang: not a second time (as the prayers).
        phone.nowMs = at(2, 4, 50); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(at(2, 5, 30))
        assertEquals(4, phone.rang.count { it.alarmId == 1 })
    }

    @Test fun theClockSetForwardOrBackAcrossAPrayer() {
        val phone = SimPhone(at(0, 12, 0))
        phone.app.config = dubai(on)
        phone.arm()

        // Forward from 12:00 to 12:30, across Dhuhr (12:10): its alarm comes at once, 20 minutes late: a notice, no Adhan.
        phone.nowMs = at(0, 12, 30); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(phone.nowMs)
        assertEquals(0, phone.adhans.size)
        assertTrue("${phone.notes}", phone.notes.any { it.id == AlertNotifications.idFor(Prayer.DHUHR) && late(it) })
        assertEquals(AlertOutcome.LATE, history(phone, Prayer.DHUHR).single().outcome)

        // Forward from 15:28 to 15:33, across Asr (15:30): called at once, three minutes late.
        phone.run(at(0, 15, 28))
        phone.nowMs = at(0, 15, 33); phone.system(Intent.ACTION_TIME_CHANGED); phone.run(phone.nowMs)
        assertEquals(listOf(Prayer.ASR), phone.adhans.map { it.prayer })
        assertEquals(3 * minute, phone.adhans.last().nowMs - phone.adhans.last().request.atMs)

        // Maghrib on its time; then the clock put back to 18:00: Maghrib is not called a second time at 18:20.
        val maghrib = Intent(phone.intentOf(phone.armed.first { phone.intentOf(it).getStringExtra(AlertScheduler.EXTRA_PRAYER) == "MAGHRIB" }))
        phone.run(at(0, 18, 25))
        assertEquals(listOf(Prayer.ASR, Prayer.MAGHRIB), phone.adhans.map { it.prayer })
        phone.nowMs = at(0, 18, 0); phone.system(Intent.ACTION_TIME_CHANGED)
        assertEquals("tomorrow's Maghrib is the one armed", at(1, 18, 20), phone.armedFor(Prayer.MAGHRIB))
        phone.run(at(0, 18, 30))
        assertEquals(listOf(Prayer.ASR, Prayer.MAGHRIB), phone.adhans.map { it.prayer })
        // Even if an alarm of today's Maghrib from before the change is delivered all the same.
        phone.deliver(maghrib)
        assertEquals(listOf(Prayer.ASR, Prayer.MAGHRIB), phone.adhans.map { it.prayer })
        // Isha comes as it should.
        phone.run(at(0, 19, 45))
        assertEquals(Prayer.ISHA, phone.adhans.last().prayer)
        assertEquals(at(0, 19, 40), phone.adhans.last().nowMs)
    }

    /**
     * (0.33, a defect found here) Until 0.32 a prayer was "dealt with" by its date alone: after Dubai's Dhuhr, London's
     * Dhuhr of the same date, four hours later, was never called, nor any other prayer already called that day at the
     * place left, though the screen counted down to it.
     */
    @Test fun arrivingFurtherWestThePrayersOfThePlaceAreCalled() {
        val london = SimPhone.LONDON.copy(official = SimPhone.table(dates) { intArrayOf(5 * 60, 6 * 60 + 50, 12 * 60 + 5, 14 * 60 + 50, 17 * 60 + 40, 19 * 60 + 10) }, alerts = on)
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = dubai(on)
        phone.arm()
        phone.run(at(0, 13, 0))
        assertEquals(listOf(Prayer.FAJR, Prayer.DHUHR), phone.adhans.map { it.prayer })

        // Landed in London at 10:00 (14:00 in Dubai) the same day: the place and its zone change.
        phone.app.config = london
        phone.nowMs = at(0, 10, 0, "Europe/London"); phone.system(Intent.ACTION_TIMEZONE_CHANGED)
        assertEquals("London's Dhuhr of today is armed", at(0, 12, 5, "Europe/London"), phone.armedFor(Prayer.DHUHR))
        phone.run(at(0, 23, 0, "Europe/London"))
        val inLondon = phone.adhans.drop(2)
        assertEquals(listOf(Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA), inLondon.map { it.prayer })
        assertEquals(listOf(at(0, 12, 5, "Europe/London"), at(0, 14, 50, "Europe/London"), at(0, 17, 40, "Europe/London"), at(0, 19, 10, "Europe/London")), inLondon.map { it.nowMs })
        // London's Fajr of that day (05:00) was hours past on landing: not called, not noted.
        assertTrue(phone.notes.none { late(it) })

        // Back across midnight: at 00:30 on day 2 in Tokyo (all of day 1 called there), the phone is in Dubai, where it
        // is 19:30 on day 1 and Isha of day 1 (19:40) has not come: it is called for Dubai.
        val tokyo = SimPhone.config(35.68, 139.69, "Asia/Tokyo", com.noor.prayer.Profiles.MWL.id, "Tokyo")
            .copy(official = SimPhone.table(dates) { intArrayOf(5 * 60, 6 * 60 + 10, 11 * 60 + 50, 15 * 60, 17 * 60 + 40, 19 * 60) }, alerts = on)
        val other = SimPhone(at(1, 4, 0, "Asia/Tokyo"))
        other.app.config = tokyo
        other.arm()
        other.run(at(2, 0, 30, "Asia/Tokyo"))
        assertEquals(5, other.adhans.size)
        other.app.config = dubai(on)
        other.system(Intent.ACTION_TIMEZONE_CHANGED)
        assertEquals(at(1, 19, 30), other.nowMs)
        other.run(at(2, 6, 0))
        assertEquals(listOf(Prayer.ISHA to at(1, 19, 40), Prayer.FAJR to at(2, 5, 30)), other.adhans.drop(5).map { it.prayer to it.nowMs })
        // And the other way, east across midnight, nothing is called twice: the next is the new day's Dhuhr in Tokyo.
        other.app.config = tokyo
        other.system(Intent.ACTION_TIMEZONE_CHANGED)
        other.run(at(2, 12, 0, "Asia/Tokyo"))
        assertEquals(Prayer.DHUHR to at(2, 11, 50, "Asia/Tokyo"), other.adhans.last().let { it.prayer to it.nowMs })
        assertEquals(8, other.adhans.size)
    }

    /**
     * (0.33 review, a defect of 0.33's travel fix) A prayer already called, then moved more than half an hour later by a
     * setting at the same place (the Hanafi school for Asr, Isha's own minutes, another method or official table), was
     * called a second time at its new time. It is the same prayer: called once. (Arriving at another place still calls
     * that place's: [arrivingFurtherWestThePrayersOfThePlaceAreCalled].)
     */
    @Test fun aSettingThatMovesAPrayerAlreadyCalledDoesNotCallItAgain() {
        val phone = SimPhone(at(0, 15, 0))
        phone.app.config = dubai(on)
        phone.arm()
        phone.run(at(0, 15, 45))
        assertEquals(listOf(Prayer.ASR to at(0, 15, 30)), phone.adhans.map { it.prayer to it.nowMs })
        // At 15:45 the user chooses the Hanafi school: Asr is now 16:30, an hour after it was called.
        val hanafi = times.copyOf().also { it[3] = 16 * 60 + 30 }
        phone.app.config = dubai(on, hanafi)
        phone.arm()
        phone.run(at(0, 19, 0))
        assertEquals("Asr is not called again at 16:30", listOf(Prayer.ASR, Prayer.MAGHRIB), phone.adhans.map { it.prayer })
        // Isha called at 19:40, then its minutes put 35 later: not called again at 20:15.
        phone.run(at(0, 19, 45))
        phone.app.config = dubai(on, hanafi.copyOf().also { it[5] = 20 * 60 + 15 })
        phone.arm()
        phone.run(at(0, 21, 0))
        assertEquals(listOf(Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA), phone.adhans.map { it.prayer })
        // And the next day's are called as ever (Asr at its Hanafi time, 16:30).
        phone.run(at(1, 16, 45))
        assertEquals(listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR), phone.adhans.drop(3).map { it.prayer })
    }

    /**
     * (0.33 review) The place a prayer was called at is kept with it, and a location that wanders a little (a new GPS fix
     * a few hundred metres off, across the kept key's last figure) is still that place: a setting that then moves the
     * prayer later does not call it again. Only a journey (tens of kilometres and more) makes another place.
     */
    @Test fun aLocationThatWandersALittleIsStillThePlace() {
        assertTrue(AlertStore.samePlace("25.20/55.27", "25.20/55.27"))
        assertTrue("a key's last figure turning over", AlertStore.samePlace("25.20/55.27", "25.21/55.28"))
        assertTrue("Dubai to Sharjah's edge, 15 km", AlertStore.samePlace("25.20/55.27", "25.30/55.37"))
        assertFalse("Dubai to Abu Dhabi", AlertStore.samePlace("25.20/55.27", "24.45/54.38"))
        assertFalse("Dubai to London", AlertStore.samePlace("25.20/55.27", "51.51/-0.13"))
        assertFalse("not a place", AlertStore.samePlace("25.20/55.27", "x"))
        assertEquals("25.20/55.27", AlertStore.placeKey(SimPhone.DUBAI))

        val phone = SimPhone(at(0, 15, 0))
        phone.app.config = dubai(on)
        phone.arm()
        phone.run(at(0, 15, 45))
        assertEquals(listOf(Prayer.ASR), phone.adhans.map { it.prayer })
        // A new fix 700 m away (the key now 25.21/55.27) and the Hanafi school, Asr at 16:30: not called again.
        val moved = dubai(on, times.copyOf().also { it[3] = 16 * 60 + 30 }).let { c -> c.copy(point = c.point.copy(latitude = 25.2110)) }
        assertEquals("25.21/55.27", AlertStore.placeKey(moved))
        phone.app.config = moved
        phone.arm()
        phone.run(at(0, 17, 0))
        assertEquals(listOf(Prayer.ASR), phone.adhans.map { it.prayer })
    }

    @Test fun aPrayerExactlyAtMidnightAndTwoInTheSameMinute() {
        // Isha at 24:00, the very end of its day, and the next day's Fajr at 00:00, the same moment (as far north in
        // summer); sunrise 03:20, Dhuhr 12:00, Asr 16:00, Maghrib 23:00.
        val minutes = intArrayOf(0, 200, 720, 960, 1380, 1440)
        val phone = SimPhone(at(0, 22, 0))
        phone.app.config = dubai(on, minutes)
        phone.arm()
        phone.run(at(1, 0, 30))
        val midnight = at(1, 0, 0)
        assertEquals(listOf(Prayer.MAGHRIB to at(0, 23, 0)), phone.adhans.take(1).map { it.prayer to it.nowMs })
        // Both at midnight, each once, each on the second.
        assertEquals(setOf(Prayer.ISHA, Prayer.FAJR), phone.adhans.drop(1).map { it.prayer }.toSet())
        assertEquals(2, phone.adhans.drop(1).size)
        assertTrue(phone.adhans.drop(1).all { it.nowMs == midnight && it.request.atMs == midnight })
        // Isha's is the day's before (its title and its place in the history are that day's).
        assertEquals(day0, AlertStore.armed(phone.app)[Prayer.ISHA]?.date?.minusDays(1))
        // Three more days: each prayer once a day, the two at midnight together every night.
        phone.run(at(4, 0, 30))
        val byPrayer = phone.adhans.groupingBy { it.prayer }.eachCount()
        assertEquals(mapOf(Prayer.MAGHRIB to 4, Prayer.ISHA to 4, Prayer.FAJR to 4, Prayer.DHUHR to 3, Prayer.ASR to 3), byPrayer)
        assertTrue(phone.adhans.all { it.nowMs == it.request.atMs })
        assertEquals(phone.delivered, phone.rang.size)
    }

    @Test fun anAlarmDeliveredLateIsCalledUpToTenMinutesThenOnlyNoted() {
        // Without the exact-alarm permission Android may deliver an alarm minutes late (and later still in Doze).
        val phone = SimPhone(at(0, 4, 0), exact = false)
        phone.app.config = dubai(on)
        val status = phone.arm()
        assertFalse(status.exact)
        assertTrue("no alarm-clock alarm without the permission", phone.armed.all { it.alarmClockInfo == null })

        // Nine minutes late: the Adhan.
        phone.run(at(0, 5, 45), lateMs = 9 * minute)
        assertEquals(listOf(Prayer.FAJR), phone.adhans.map { it.prayer })
        assertEquals(9 * minute, phone.adhans.last().nowMs - phone.adhans.last().request.atMs)
        // Twenty minutes late: no Adhan; the quiet notice, and the history with how late.
        phone.run(at(0, 12, 40), lateMs = 20 * minute)
        assertEquals(1, phone.adhans.size)
        assertTrue("${phone.notes}", phone.notes.any { it.id == AlertNotifications.idFor(Prayer.DHUHR) && late(it) })
        assertEquals(20 * minute, history(phone, Prayer.DHUHR).single().delayMs)
        assertEquals(AlertOutcome.LATE, history(phone, Prayer.DHUHR).single().outcome)
        // Exactly ten: still the Adhan.
        phone.run(at(0, 15, 50), lateMs = 10 * minute)
        assertEquals(listOf(Prayer.FAJR, Prayer.ASR), phone.adhans.map { it.prayer })
        phone.run(at(0, 18, 30))
        assertEquals(listOf(Prayer.FAJR, Prayer.ASR, Prayer.MAGHRIB), phone.adhans.map { it.prayer })
        // Three hours and five minutes (Isha, 19:40, delivered at 22:45): nothing at all.
        val notes = phone.notes.size
        phone.run(at(0, 22, 50), lateMs = 185 * minute)
        assertEquals(3, phone.adhans.size)
        assertEquals(notes, phone.notes.size)
        assertTrue(history(phone, Prayer.ISHA).isEmpty())
        // None of them is called again later; the next day's Fajr comes on its time.
        phone.run(at(1, 6, 0))
        assertEquals(listOf(Prayer.FAJR, Prayer.ASR, Prayer.MAGHRIB, Prayer.FAJR), phone.adhans.map { it.prayer })
        assertEquals(at(1, 5, 30), phone.adhans.last().nowMs)
    }

    @Test fun anAlarmDeliveredTwiceOrTwiceAtOnceCallsOnce() {
        val phone = SimPhone(at(0, 10, 0))
        phone.app.config = dubai(on)
        phone.arm()
        val dhuhr = Intent(phone.intentOf(phone.armed.first { phone.intentOf(it).getStringExtra(AlertScheduler.EXTRA_PRAYER) == "DHUHR" }))
        phone.run(at(0, 12, 10))
        assertEquals(1, phone.adhans.size)
        phone.deliver(dhuhr)
        phone.nowMs = at(0, 12, 12); phone.deliver(dhuhr)
        assertEquals("the same alarm again calls nothing", 1, phone.adhans.size)
        assertEquals(1, history(phone, Prayer.DHUHR).size)

        // (0.33, a defect found here) Two deliveries of one alarm in the same moment (Android delivering it just as a
        // re-arming put it back at its own time): each used to find the prayer "not dealt with yet" before the other had
        // marked it, and the Adhan began twice. A race: tried on every prayer of sixty days.
        var pairs = 0
        for (d in 1..60) for (p in listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA)) {
            val date = day0.plusDays(d.toLong())
            val due = phone.app.config!!.day(date).instant(p)!!.toEpochMilli()
            phone.nowMs = due
            val i = Intent(phone.app, AlertReceiver::class.java).setAction(AlertScheduler.ACTION_FIRE).putExtra(AlertScheduler.EXTRA_PRAYER, p.name)
                .putExtra(AlertScheduler.EXTRA_DATE, date.toString()).putExtra(AlertScheduler.EXTRA_AT, due)
            phone.deliverTogether(listOf(i, i))
            pairs++
        }
        assertEquals("each of $pairs prayers delivered twice at once is called once", pairs + 1, phone.adhans.size)
    }

    @Test fun theExactAlarmPermissionTakenAwayWhileAlarmsAreArmed() {
        val phone = SimPhone(at(0, 10, 0))
        phone.app.config = dubai(on)
        assertTrue(phone.arm().exact)
        assertTrue("alarm-clock alarms: exact, also in Doze", phone.armed.all { it.alarmClockInfo != null })

        // "Alarms & reminders" turned off for Minhad in Android's settings: Android cancels every alarm of the app and
        // ends its process, and sends it nothing. Until Minhad next runs nothing is armed (Android's rule, not Minhad's).
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        for (a in phone.armed) a.operation?.let { phone.app.getSystemService(AlarmManager::class.java).cancel(it) }
        phone.run(at(0, 12, 20))
        assertEquals("Dhuhr passes in silence while nothing runs", 0, phone.adhans.size)
        // Minhad is opened at 12:25 (or its process comes back): armed again, inexact. Dhuhr, 15 minutes past, gets its
        // quiet notice and no Adhan; Asr rings from an inexact alarm, four minutes late.
        phone.nowMs = at(0, 12, 25)
        val status = phone.arm()
        assertFalse(status.exact)
        assertEquals(5, status.count)
        assertTrue(phone.armed.all { it.alarmClockInfo == null })
        phone.run(at(0, 15, 40), lateMs = 4 * minute)
        assertEquals(listOf(Prayer.ASR), phone.adhans.map { it.prayer })
        assertTrue("${phone.notes}", phone.notes.any { it.id == AlertNotifications.idFor(Prayer.DHUHR) && late(it) })
        // Allowed again: Android tells the app, and the alarms are alarm clocks again.
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        phone.system("android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED")
        assertTrue(phone.armed.all { it.alarmClockInfo != null })
        phone.run(at(0, 18, 20))
        assertEquals(at(0, 18, 20), phone.adhans.last().nowMs)
    }

    @Test fun notificationsTurnedOffWhileAlarmsAreArmed() {
        val phone = SimPhone(at(0, 10, 0))
        val alarm = PrayerAlarm(1, Prayer.ASR, 20, after = false)
        phone.app.config = dubai(on.copy(alarms = listOf(alarm)))
        phone.arm()
        val nm = phone.app.getSystemService(NotificationManager::class.java)
        shadowOf(nm).setNotificationsEnabled(false)
        // Nothing can be shown, so nothing may sound either (a sound must always have its Stop): the history says why.
        phone.run(at(0, 12, 15))
        assertEquals(0, phone.rang.size)
        assertEquals(0, phone.notes.size)
        assertEquals(AlertOutcome.NO_NOTIFICATIONS, history(phone, Prayer.DHUHR).single().outcome)
        // The user's alarm (15:10) too.
        phone.run(at(0, 15, 15))
        assertEquals(0, phone.rang.size)
        // Turned on again: the next prayer is called; the one missed is not called late.
        shadowOf(nm).setNotificationsEnabled(true)
        phone.run(at(0, 15, 35))
        assertEquals(listOf(Prayer.ASR), phone.adhans.map { it.prayer })
        assertEquals(1, history(phone, Prayer.DHUHR).size)
    }

    @Test fun theStorageFullWhenTheHistoryIsWritten() {
        val phone = SimPhone(at(0, 10, 0))
        phone.app.config = dubai(on)
        phone.arm()
        // The history's file cannot be written (as with no room left: the write of its new copy fails).
        val block = File(AlertStore.deviceContext(phone.app).noBackupFilesDir, "alert_history.json.tmp")
        block.mkdirs()
        phone.run(at(0, 12, 15))
        assertEquals("the Adhan is called all the same", listOf(Prayer.DHUHR), phone.adhans.map { it.prayer })
        assertTrue("nothing could be written", AlertLog.all(phone.app).isEmpty())
        // Room again: the history goes on, and what it holds can be read.
        block.deleteRecursively()
        phone.run(at(0, 15, 35))
        assertEquals(listOf(Prayer.DHUHR, Prayer.ASR), phone.adhans.map { it.prayer })
        assertEquals(listOf(Prayer.ASR), AlertLog.all(phone.app).map { it.prayer })
    }

    /**
     * (0.33, a defect found here) One of the user's alarms whose time had come and which Android had not delivered yet
     * (minutes, where only inexact alarms may be set; the phone restarting) was replaced by the next day's ring by
     * anything that re-armed the alarms: opening the app, saving a setting, a prayer's own alarm. It never rang.
     */
    @Test fun aUsersAlarmDueAndNotYetDeliveredIsNotReplacedByTomorrows() {
        val before = PrayerAlarm(1, Prayer.FAJR, 30, after = false)                       // 05:00
        val after = PrayerAlarm(2, Prayer.DHUHR, 20, after = true, sound = AlarmSound.RINGTONE)   // 12:30
        val phone = SimPhone(at(0, 4, 0), exact = false)
        phone.app.config = dubai(on.copy(alarms = listOf(before, after)))
        phone.arm()
        assertEquals(at(0, 5, 0), phone.armedForAlarm(1))

        // 05:02: Android has not delivered it yet (an inexact alarm), and the app is opened: every alarm is re-armed.
        phone.nowMs = at(0, 5, 2)
        phone.arm()
        assertEquals("today's ring is still the one armed", at(0, 5, 0), phone.armedForAlarm(1))
        // Delivered at 05:03: it rings, three minutes late; then tomorrow's is armed.
        val ring = Intent(phone.intentOf(phone.armed.first { phone.intentOf(it).getIntExtra(AlertScheduler.EXTRA_ALARM, 0) == 1 }))
        phone.run(at(0, 5, 3), lateMs = 3 * minute)
        assertEquals(listOf(1), phone.rang.map { it.alarmId })
        assertEquals(3 * minute, phone.rang.last().nowMs - phone.rang.last().request.atMs)
        assertEquals(at(1, 5, 0), phone.armedForAlarm(1))
        // The same ring delivered a second time rings nothing more.
        phone.deliver(ring)
        assertEquals(1, phone.rang.count { it.alarmId == 1 })
        assertEquals(at(1, 5, 0), phone.armedForAlarm(1))

        // The phone restarts four minutes after the other alarm's time (12:30): it rings on the restart, late.
        phone.run(at(0, 12, 20), lateMs = minute)
        phone.nowMs = at(0, 12, 34); phone.restart(); phone.run(phone.nowMs)
        assertEquals(2, phone.rang.last().alarmId)
        assertEquals(4 * minute, phone.rang.last().nowMs - phone.rang.last().request.atMs)
        // A restart a quarter of an hour after tomorrow's first alarm: more than ten minutes late, it does not ring
        // (an alarm long past would wake someone for nothing), and the day after's is armed.
        val rung = phone.rang.count { it.alarmId != 0 }
        phone.run(at(1, 4, 50), lateMs = minute)
        phone.nowMs = at(1, 5, 15); phone.restart(); phone.run(phone.nowMs)
        assertEquals(rung, phone.rang.count { it.alarmId != 0 })
        assertEquals(at(2, 5, 0), phone.armedForAlarm(1))
        // An alarm changed while it was due is planned afresh, not kept at its old time.
        phone.run(at(1, 12, 29), lateMs = 0)
        phone.nowMs = at(1, 12, 31)
        phone.app.config = dubai(on.copy(alarms = listOf(before, after.copy(minutes = 45))))
        phone.arm()
        assertEquals(at(1, 12, 55), phone.armedForAlarm(2))
    }

    @Test fun aSnoozedAlarmComesBackAfterARestart() {
        val alarm = PrayerAlarm(1, Prayer.FAJR, 30, after = false, snoozeMinutes = 10)
        val phone = SimPhone(at(0, 4, 0))
        phone.app.config = dubai(on.copy(alarms = listOf(alarm)))
        phone.arm()
        phone.run(at(0, 5, 0))
        val ringing = phone.rang.single { it.alarmId == 1 }.request
        // Snooze at 05:01: it will ring again at 05:11; the phone restarts at 05:05.
        phone.nowMs = at(0, 5, 1)
        AlertScheduler.snooze(phone.app, ringing)
        phone.settle()
        phone.nowMs = at(0, 5, 5); phone.restart()
        assertTrue("the snooze is armed again", phone.armed.any { phone.intentOf(it).getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) && it.triggerAtTime == at(0, 5, 11) })
        phone.run(at(0, 5, 12))
        assertEquals(listOf(at(0, 5, 0), at(0, 5, 11)), phone.rang.filter { it.alarmId == 1 }.map { it.nowMs })
        // Snoozed again, and the phone off until long after: it does not ring an hour late.
        phone.nowMs = at(0, 5, 13)
        AlertScheduler.snooze(phone.app, ringing)
        phone.settle()
        phone.nowMs = at(0, 6, 30); phone.restart(); phone.run(phone.nowMs)
        assertEquals(2, phone.rang.count { it.alarmId == 1 })
        assertNull(phone.armed.firstOrNull { phone.intentOf(it).getBooleanExtra(AlertScheduler.EXTRA_SNOOZE, false) })
    }
}
