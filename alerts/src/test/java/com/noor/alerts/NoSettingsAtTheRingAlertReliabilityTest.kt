package com.noor.alerts

import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (25 December 2026) The moment of the ring itself, and the settings are not there (their file damaged, or away just then),
 * though the copy kept with the alarms is: the Adhan, the user's alarm and the reminder come from the copy. Until then the
 * prayer passed in silence. Settings that are there decide alone, and with neither it is as it was.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class NoSettingsAtTheRingAlertReliabilityTest {
    @After fun reset() = SimPhone.reset()

    private val day: LocalDate = LocalDate.of(2027, 3, 1)
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private fun dubai(a: AlertSettings): WatchConfig = SimPhone.DUBAI.copy(official = SimPhone.table((-5L..70L).map { day.plusDays(it) }) { times }, alerts = a)
    private fun at(h: Int, m: Int) = SimPhone.at(day, h, m, "Asia/Dubai")
    private val on = AlertSettings(enabled = true)
    private val alarm = PrayerAlarm(1, Prayer.ASR, 15, after = false)

    /** A phone at [h]:[m] with the alarms of [a] armed and their copy kept. */
    private fun phone(h: Int, m: Int, a: AlertSettings) = SimPhone(at(h, m)).also { it.app.config = dubai(a); it.arm(); assertNotNull(AlertStore.snapshot(it.app)?.alerts) }

    @Test fun theAdhanComesFromTheCopy() {
        val phone = phone(12, 0, on)
        phone.app.config = null
        phone.run(at(12, 11))
        assertEquals(listOf(Prayer.DHUHR to at(12, 10)), phone.adhans.map { it.prayer to it.nowMs })
        val r = AlertLog.all(phone.app).single()
        assertEquals(AlertOutcome.STARTING, r.outcome)
        assertTrue("the history says so: ${r.detail}", r.detail.orEmpty().contains("copy kept with the alarms"))
    }

    @Test fun theUsersAlarmComesFromTheCopy() {
        val phone = phone(15, 0, on.copy(alarms = listOf(alarm)))
        phone.app.config = null
        phone.run(at(15, 16))
        assertEquals(listOf(1 to at(15, 15)), phone.rang.map { it.alarmId to it.nowMs })
    }

    @Test fun theReminderComesFromTheCopy() {
        val phone = phone(18, 0, on.withBefore(Prayer.MAGHRIB, 15))
        phone.app.config = null
        phone.run(at(18, 6))
        assertEquals(listOf("Maghrib in 15 minutes"), phone.notes.map { it.title })
    }

    /** What the settings say counts, whatever the copy still says. */
    @Test fun settingsThatSayOffStayOff() {
        var phone = phone(12, 0, on)
        phone.app.config = dubai(on.copy(enabled = false))
        phone.run(at(12, 11))
        assertEquals("off", 0, phone.rang.size)
        phone = phone(15, 0, on.copy(alarms = listOf(alarm)))
        phone.app.config = dubai(on.copy(alarms = listOf(alarm)).withSkip(1, day, day))
        phone.run(at(15, 16))
        assertEquals("skipped", 0, phone.rang.size)
    }

    /** The copy's own skip counts too: the alarm of that day, delivered all the same, does not ring. */
    @Test fun aSkipInTheCopyStaysASkip() {
        val phone = phone(15, 0, on.copy(alarms = listOf(alarm)))
        val sent = phone.intentOf(phone.armed.first { phone.intentOf(it).action == AlertScheduler.ACTION_ALARM })
        phone.app.config = dubai(on.copy(alarms = listOf(alarm)).withSkip(1, day, day)); phone.arm()
        phone.app.config = null
        phone.nowMs = at(15, 15); phone.deliver(sent)
        assertEquals(0, phone.rang.size)
    }

    @Test fun withoutACopyItIsAsItWas() {
        val phone = phone(12, 0, on)
        phone.app.config = null; AlertStore.saveSnapshot(phone.app, null)
        phone.run(at(12, 11))
        assertEquals(0, phone.rang.size)
        assertEquals(AlertOutcome.NO_SETTINGS, AlertLog.all(phone.app).single().outcome)
    }
}
