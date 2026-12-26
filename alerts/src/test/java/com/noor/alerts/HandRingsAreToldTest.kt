package com.noor.alerts

import com.noor.prayer.Prayer
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/**
 * (26 December 2026) A ring asked for by hand is told to the app as every ring is ([AlertHost.onRingsArmed]), so that its
 * screen's picture can be drawn before it: an alarm tried from its page was not.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class HandRingsAreToldTest {
    @Test fun aTestOfTheAdhanAndAnAlarmTried() {
        val app = RuntimeEnvironment.getApplication() as TestHostApp
        val now = AlertClock.nowMs()
        assertTrue(AlertScheduler.scheduleTest(app, Prayer.DHUHR, 5))
        assertTrue(AlertScheduler.tryAlarm(app, PrayerAlarm(1, Prayer.FAJR, 30, after = false, label = "Wake up"), 5))
        assertEquals(listOf("DHUHR in 5 s, on its own: true", "an alarm in 5 s, on its own: true"),
            app.told.map { (r, more) -> "${if (r.alarm) "an alarm" else "${r.prayer}"} in ${(r.atMs - now) / 1000} s, on its own: $more" })
    }
}
