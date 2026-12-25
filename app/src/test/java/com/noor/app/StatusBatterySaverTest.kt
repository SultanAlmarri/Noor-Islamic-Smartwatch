package com.noor.app

import android.app.AlarmManager
import com.noor.app.data.LocationMode
import com.noor.app.notify.StatusNotification
import com.noor.app.notify.StatusRefreshReceiver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowAlarmManager

/**
 * (Night hunt, 25 December 2026) The countdown notification's next rebuild under the phone's battery saver, which holds
 * back an app's ordinary alarms, exact ones too, while the app is not in use: counted by Android's own timer, "+30:00" ran
 * on past the half hour, and past a prayer without an alert the notification went on with the old one. As the widgets'
 * (WidgetsBatterySaverTest). One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class StatusBatterySaverTest {
    @After fun restore() { ShadowAlarmManager.setCanScheduleExactAlarms(true) }

    @Test fun theNextRebuildIsDeliveredUnderBatterySaver() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setManualCity("dxb"); repo.setLocationMode(LocationMode.MANUAL); repo.setOnboardingDone(); repo.setStatusNotification(true)
        StatusNotification.refresh(app)
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .single { a -> a.operation?.let { shadowOf(it).savedIntent.component?.className } == StatusRefreshReceiver::class.java.name }
        assertEquals("never waking", AlarmManager.RTC, alarm.type)
        assertTrue("the notification's next rebuild is held back by the battery saver", alarm.isAllowWhileIdle)
    }
}
