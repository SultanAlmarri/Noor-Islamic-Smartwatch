package com.noor.app

import android.app.AlarmManager
import com.noor.app.data.LocationMode
import com.noor.app.notify.StatusNotification
import com.noor.app.notify.StatusRefreshReceiver
import com.noor.app.widget.SpareMinute
import com.noor.app.widget.SpareMinuteReceiver
import kotlinx.coroutines.runBlocking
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
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant

/**
 * (Night hunt, 25 December 2026) The countdown notification's next rebuild under the phone's battery saver, which holds
 * back an app's ordinary alarms, exact ones too, while the app is not in use: counted by Android's own timer, "+30:00" ran
 * on past the half hour, and past a prayer without an alert the notification went on with the old one. As the widgets'
 * ([MinutesUnderBatterySaverTest]). One test method (DataStore allows one instance per process).
 *
 * The time is the test's own: by the machine's clock it failed once, 30 seconds before Asr in Dubai (GitHub run
 * 51775607413), where the alarm is rightly an ordinary one with the spare "while idle" behind it (SpareMinute). Both cases
 * are asked for now, whatever the hour the test runs at.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatusBatterySaverTest {
    @After fun restore() { ShadowAlarmManager.setCanScheduleExactAlarms(true); StatusNotification.clock = Instant::now }

    @Test fun theNextRebuildIsDeliveredUnderBatterySaver() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setManualCity("dxb"); repo.setLocationMode(LocationMode.MANUAL); repo.setOnboardingDone(); repo.setStatusNotification(true)
        var now = Instant.parse("2026-12-25T06:00:10Z")
        StatusNotification.clock = { now }
        fun alarmOf(receiver: Class<*>) = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .singleOrNull { a -> a.operation?.let { shadowOf(it).savedIntent.component?.className } == receiver.name }

        // The next change is far off: its own alarm passes the battery saver.
        StatusNotification.refresh(app)
        val far = alarmOf(StatusRefreshReceiver::class.java)!!
        assertTrue("(the case asked for: ${far.triggerAtTime - now.toEpochMilli()} ms)", far.triggerAtTime - now.toEpochMilli() > SpareMinute.AFTER_MS)
        assertEquals("never waking", AlarmManager.RTC, far.type)
        assertTrue("the notification's next rebuild is held back by the battery saver", far.isAllowWhileIdle)
        assertNull("a spare alarm that nothing needs", alarmOf(SpareMinuteReceiver::class.java))

        // Half a minute before that change: an ordinary alarm, and the spare one that passes the battery saver behind it.
        now = Instant.ofEpochMilli(far.triggerAtTime - 30_000)
        StatusNotification.refresh(app)
        val near = alarmOf(StatusRefreshReceiver::class.java)!!
        assertEquals("the same change", far.triggerAtTime, near.triggerAtTime)
        assertEquals("never waking", AlarmManager.RTC, near.type)
        assertFalse("a minute's own alarm is counted by Android", near.isAllowWhileIdle)
        val spare = alarmOf(SpareMinuteReceiver::class.java)
        assertNotNull("held back by the battery saver, with nothing behind it", spare)
        assertEquals("never waking", AlarmManager.RTC, spare!!.type)
        assertTrue("the spare alarm is held back by the battery saver", spare.isAllowWhileIdle)
        assertEquals("the spare alarm's moment", far.triggerAtTime + SpareMinute.AFTER_MS, spare.triggerAtTime)
    }
}
