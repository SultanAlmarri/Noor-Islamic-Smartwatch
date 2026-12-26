package com.noor.alerts

import com.noor.prayer.GeoPoint
import com.noor.prayer.HighLatitudeRule
import com.noor.prayer.Prayer
import com.noor.prayer.Profiles
import com.noor.prayer.WatchConfig
import com.noor.prayer.alerts.AlarmPlanner
import com.noor.prayer.alerts.AlertSettings
import com.noor.prayer.alerts.PrayerAlarm
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * (26 December 2026) The first alarm of all opened on a bare sky: its ringing screen could not be laid out before it had been seen
 * once. What it will say is told ahead ([AlertScheduler.alarmAhead]), word for word as the ring then says it, in every language
 * tried; for one that is only being tried another stands in.
 */
@RunWith(RobolectricTestRunner::class)
@Config(application = TestHostApp::class, sdk = [34])
class AlarmAheadTest {
    @Test fun wordForWordAsItRings() {
        val app = RuntimeEnvironment.getApplication() as TestHostApp
        app.rings = true
        val now = Instant.now()
        for (lang in listOf("en", "ar", "ur", "de")) for (alarm in listOf(PrayerAlarm(3, Prayer.FAJR, 25, after = false, snoozeMinutes = 10), PrayerAlarm(4, Prayer.ISHA, 90, after = true, label = "Read", snoozeMinutes = 0))) {
            val alerts = AlertSettings(alarms = listOf(alarm))
            val config = WatchConfig(point = GeoPoint(25.2048, 55.2708, 5.0), zoneId = "Asia/Dubai", placeEn = "Dubai", placeAr = "دبي", fromGps = false,
                profileId = Profiles.DUBAI_IACAD.id, asrSchool = null, highLatitudeRule = HighLatitudeRule.ANGLE_BASED, offsets = emptyMap(), hijriAdjust = 0,
                language = lang, arabicDigits = lang == "ar", use24h = false, updatedAtEpochMs = 0L, alerts = alerts)
            val planned = AlarmPlanner.plan(config, alerts, now).single()
            val ahead = AlertScheduler.alarmAhead(app, config, planned.at.toEpochMilli())
            while (shadowOf(app).nextStartedService != null) Unit
            AlarmDispatcher.ring(app, config, alerts, planned)
            val rings = PlayRequest.from(generateSequence { shadowOf(app).nextStartedService }.last())
            assertNotNull("$lang: it rings", rings)
            assertEquals("$lang, ${alarm.minutes} min from ${alarm.prayer}", listOf(rings!!.title, rings.body, rings.snoozeLabel, rings.alarmId), ahead?.run { listOf(title, body, snoozeLabel, alarmId) })
            // One being tried rings at a moment of its own: the next that is on stands for it; with none, one as they are usually set.
            assertEquals("$lang: another stands in", rings.title, AlertScheduler.alarmAhead(app, config, now.toEpochMilli() + 5_000L)?.title)
            assertNotNull("$lang: no alarm yet", AlertScheduler.alarmAhead(app, config.copy(alerts = null), now.toEpochMilli() + 5_000L)?.snoozeLabel)
        }
    }
}
