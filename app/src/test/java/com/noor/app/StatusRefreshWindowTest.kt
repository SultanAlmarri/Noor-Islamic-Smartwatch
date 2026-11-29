package com.noor.app

import android.app.AlarmManager
import com.noor.app.data.LocationMode
import com.noor.app.notify.StatusNotification
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * (0.32 bug hunt) Without "Alarms & reminders" (off for a new install since Android 14) the notification's next rebuild
 * is armed in a short window, never as a plain inexact alarm, which Android may deliver up to three quarters of the
 * wait late: the countdown counted by Android's own timer then ran on past the prayer for an hour. One test method
 * (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatusRefreshWindowTest {
    @Test fun withoutExactAlarmsTheRebuildComesWithinAWindow() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setManualCity("dxb"); repo.setLocationMode(LocationMode.MANUAL); repo.setOnboardingDone(); repo.setStatusNotification(true)
        StatusNotification.refresh(app)
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .single { it.operation?.creatorPackage == app.packageName && it.type == AlarmManager.RTC }
        assertEquals(StatusNotification.REFRESH_WINDOW_MS, alarm.windowLengthMs)
    }
}
