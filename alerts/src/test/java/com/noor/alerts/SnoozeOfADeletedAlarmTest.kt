package com.noor.alerts

import com.noor.prayer.Prayer
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import java.time.LocalDate
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * (26 December 2026) A deleted alarm's snooze is kept some seconds longer, for Undo. Should it be due meanwhile it does not ring;
 * nor does the alarm itself, due in the moment before Android is armed anew. With the alarm there, both do.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class SnoozeOfADeletedAlarmTest {
    @After fun reset() = SimPhone.reset()

    private val day0: LocalDate = LocalDate.of(2027, 3, 1)
    private val dates = (-2L..5L).map { day0.plusDays(it) }
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private fun at(h: Int, m: Int) = SimPhone.at(day0, h, m, "Asia/Dubai")
    private val alarm = PrayerAlarm(1, Prayer.FAJR, 30, after = false, snoozeMinutes = 10)
    private fun with(vararg a: PrayerAlarm) = SimPhone.DUBAI.copy(official = SimPhone.table(dates) { times }, alerts = AlertSettings(enabled = true, alarms = a.toList()))

    /** When alarm 1 rang on day 0, deleted (settings alone, nothing armed anew) at [deletedAt], snoozed at 5:01 or not. */
    private fun rings(deletedAt: Long?, snoozed: Boolean): List<Long> {
        val phone = SimPhone(at(4, 0)); phone.app.config = with(alarm); phone.arm()
        if (deletedAt == null || deletedAt > at(5, 0)) phone.run(at(5, 0)) else { phone.nowMs = deletedAt; phone.app.config = with(); phone.run(at(5, 0)) }
        if (snoozed) { phone.nowMs = at(5, 1); AlertScheduler.snooze(phone.app, phone.rang.single { it.alarmId == 1 }.request); phone.settle() }
        if (deletedAt != null) phone.app.config = with()
        phone.run(at(6, 0))
        return phone.rang.filter { it.alarmId == 1 }.map { it.nowMs }.also { SimPhone.reset() }
    }

    @Test fun neitherRings() {
        assertEquals("the alarm rings", listOf(at(5, 0)), rings(null, snoozed = false))
        assertEquals("and again after its snooze", listOf(at(5, 0), at(5, 11)), rings(null, snoozed = true))
        assertEquals("deleted before its time", emptyList<Long>(), rings(at(4, 59), snoozed = false))
        assertEquals("deleted while snoozed", listOf(at(5, 0)), rings(at(5, 2), snoozed = true))
        assertTrue(alarm.enabled)
    }
}
