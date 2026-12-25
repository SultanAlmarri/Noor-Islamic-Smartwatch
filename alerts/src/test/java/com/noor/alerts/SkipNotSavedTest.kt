package com.noor.alerts

import android.app.Notification
import android.app.NotificationManager
import android.content.Intent
import android.service.notification.StatusBarNotification
import com.noor.prayer.Prayer
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/**
 * (25 December 2026) Dismiss on an alarm's notice ("Upcoming alarm") when the phone's settings are not there for a moment,
 * or do not take the skip (the storage is full): the notice goes only when the ring will not come, and else says that it
 * will. Until 0.37 it went without a word where the settings were not there, and the alarm rang all the same.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class SkipNotSavedTest {
    @After fun reset() = SimPhone.reset()

    private val app get() = RuntimeEnvironment.getApplication() as TestHostApp
    private val nm get() = app.getSystemService(NotificationManager::class.java)
    private val day0: LocalDate = LocalDate.of(2027, 3, 1)
    private val times = intArrayOf(5 * 60 + 30, 6 * 60 + 40, 12 * 60 + 10, 15 * 60 + 30, 18 * 60 + 20, 19 * 60 + 40)
    private val fajr = PrayerAlarm(1, Prayer.FAJR, 30, after = false, label = "Wake up")     // 05:00 every day

    private fun at(day: Int, h: Int, m: Int) = SimPhone.at(day0.plusDays(day.toLong()), h, m, "Asia/Dubai")

    /** The alarm 30 minutes before Fajr, and the Adhan of every prayer. */
    private fun config(): WatchConfig = SimPhone.DUBAI.copy(official = SimPhone.table((-3L..30L).map { day0.plusDays(it) }) { times },
        alerts = AlertSettings(enabled = true, alarms = listOf(fajr)))

    private fun notice(): StatusBarNotification? = nm.activeNotifications.firstOrNull { it.id == AlertNotifications.upcomingId(1) }
    private fun StatusBarNotification.said(key: String) = notification.extras.getCharSequence(key)?.toString().orEmpty()

    private fun dismiss(phone: SimPhone) {
        val n = notice(); assertNotNull("no notice", n)
        phone.deliver(Intent(shadowOf(n!!.notification.actions.single().actionIntent).savedIntent))
    }

    private fun skipDate(phone: SimPhone) = phone.app.config!!.alerts!!.alarms.single().skipDate
    private fun rings(phone: SimPhone) = phone.rang.filter { it.alarmId == 1 }.map { it.nowMs }
    private fun skips(phone: SimPhone) = AlertLog.all(phone.app).filter { it.outcome == AlertOutcome.ALARM_SKIPPED }

    private fun phone(c: WatchConfig = config()) = SimPhone(at(0, 4, 40)).apply { keepNotifications = true; app.config = c; arm() }

    @Test fun notSavedItSaysSoAndTheAlarmRings() {
        val phone = phone()
        phone.app.canWrite = false
        dismiss(phone)
        assertNull(skipDate(phone))
        val n = notice()
        assertNotNull("the notice stays", n)
        val said = "This could not be saved. Your alarm will still ring."
        assertEquals(said, n!!.said(Notification.EXTRA_TEXT))
        assertEquals("$said\n5:00 AM · Wake up · 30 minutes before Fajr", n.said(Notification.EXTRA_BIG_TEXT))
        assertEquals("Upcoming alarm", n.said(Notification.EXTRA_TITLE))
        assertEquals(listOf("Dismiss"), n.notification.actions.map { it.title.toString() })
        assertTrue("quietly", n.notification.flags and Notification.FLAG_ONLY_ALERT_ONCE != 0)
        // The app opened meanwhile: the same notice.
        phone.arm()
        assertEquals(said, notice()?.said(Notification.EXTRA_TEXT))
        assertTrue(skips(phone).isEmpty())
        // It rings, and its notice goes with it; the Adhan sounds.
        phone.run(at(0, 5, 31))
        assertEquals(listOf(at(0, 5, 0)), rings(phone))
        assertNull(notice())
        assertEquals(listOf(Prayer.FAJR), phone.adhans.map { it.prayer })
    }

    /** Pressed again once there is room: skipped, and the notice goes. The day's Adhan sounds, and tomorrow the alarm rings. */
    @Test fun pressedAgainItIsSkipped() {
        val phone = phone()
        phone.app.canWrite = false
        dismiss(phone)
        phone.app.canWrite = true
        dismiss(phone)
        assertEquals(day0, skipDate(phone))
        assertNull(notice())
        phone.run(at(1, 5, 31))
        assertEquals(listOf(at(1, 5, 0)), rings(phone))
        assertEquals(1, skips(phone).size)
        assertEquals(listOf(Prayer.FAJR, Prayer.DHUHR, Prayer.ASR, Prayer.MAGHRIB, Prayer.ISHA, Prayer.FAJR), phone.adhans.map { it.prayer })
    }

    /** The settings are not there at the first look: the skip is made by the copy kept with the alarms, and holds. */
    @Test fun withoutTheSettingsAtTheFirstLook() {
        val phone = phone()
        phone.app.unread = 1
        dismiss(phone)
        assertEquals("skipped", day0, skipDate(phone))
        assertNull(notice())
        phone.run(at(0, 5, 31))
        assertTrue("it does not ring: ${phone.rang}", rings(phone).isEmpty())
        assertEquals("the Adhan sounds", listOf(Prayer.FAJR), phone.adhans.map { it.prayer })
    }

    /** Neither there nor to be written: the notice must not go, for the alarm rings. */
    @Test fun withoutTheSettingsAndNothingWritten() {
        val phone = phone()
        phone.app.unread = 1; phone.app.canWrite = false
        dismiss(phone)
        assertNull(skipDate(phone))
        assertTrue(notice()?.said(Notification.EXTRA_TEXT).orEmpty().startsWith("This could not be saved."))
        phone.run(at(0, 5, 31))
        assertEquals(listOf(at(0, 5, 0)), rings(phone))
        assertEquals(listOf(Prayer.FAJR), phone.adhans.map { it.prayer })
    }

    @Test fun inArabicWithoutALatinLetter() {
        val c = config()
        val phone = phone(c.copy(language = "ar", arabicDigits = true, alerts = c.alerts!!.copy(alarms = listOf(fajr.copy(label = "")))))
        phone.app.canWrite = false
        dismiss(phone)
        val text = notice()!!.said(Notification.EXTRA_BIG_TEXT)
        assertTrue(text, text.startsWith("تعذّر الحفظ. سيرنّ المنبه.") && "٥:٠٠" in text)
        assertFalse(text, Regex("[A-Za-z0-9]").containsMatchIn(text))
    }
}
