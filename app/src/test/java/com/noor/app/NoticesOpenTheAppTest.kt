package com.noor.app

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.ComponentName
import android.content.Intent
import android.content.pm.ActivityInfo
import com.noor.app.adhan.AdhanAlertActivity
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.notify.StatusNotification
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.app.watchinstall.WatchUpdateNotifier
import com.noor.app.weather.AlertKind
import com.noor.app.weather.OfficialWarning
import com.noor.app.weather.WarningSeverity
import com.noor.app.weather.WeatherAlertNotifier
import com.noor.app.weather.WxAlert
import com.noor.app.widget.Widgets
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneOffset

/**
 * (26 December 2026) As [WidgetOpensTheAppTest], for the phone's notices: a touch goes back to the home screen that is there and closes
 * what stands on it, also where Android still keeps the touch an older version made (its flags are never renewed). The Adhan's and the
 * alarms' own: `NoticeOpensTheAppTest` in the alerts module.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NoticesOpenTheAppTest {
    private val app = RuntimeEnvironment.getApplication()
    private val old = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
    private val want = old or Intent.FLAG_ACTIVITY_CLEAR_TOP
    private val now = Instant.parse("2026-12-26T09:00:00Z")

    /** The touch the version before left with Android under its [number]; [open]: the page it asks for. */
    private fun kept(number: Int, open: String?) = PendingIntent.getActivity(app, number, Intent(app, MainActivity::class.java).addFlags(old)
        .apply { if (open != null) putExtra(Widgets.EXTRA_OPEN, open) }, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    private fun goesBack(what: String, touch: PendingIntent?, open: String?) {
        val i = shadowOf(touch!!).savedIntent
        assertEquals("$what opens", MainActivity::class.java.name, i.component?.className)
        assertEquals("$what: the page it asks for", open, i.getStringExtra(Widgets.EXTRA_OPEN))
        assertEquals("$what goes back to the home screen that is there", want, i.flags and want)
    }

    /** (The same day) Today itself, not the page of Settings left open yesterday. The prayers' own notices: [NoorApplication.todayIntent]. */
    @Test fun aPrayersNoticeAsksForToday() {
        val i = (app as NoorApplication).todayIntent(app)
        assertEquals(MainActivity::class.java.name, i.component?.className)
        assertEquals("HOME", i.getStringExtra(Widgets.EXTRA_OPEN))
    }

    @Test fun theCountdown() {
        val before = kept(0, null)
        val c = StatusNotification.Content(prayer = "Asr", time = "3:18 PM", line = "", nextAt = now.plusSeconds(8_000), refreshAt = now.plusSeconds(86_400),
            place = null, hijri = "", elapsed = false, countAt = now.plusSeconds(8_000))
        goesBack("the countdown", StatusNotification.build(app, app, c, now).contentIntent, "HOME")
        goesBack("the live countdown", StatusNotification.buildLive(app, app, c, now, Formatter(false, Numerals.WESTERN, TimeFormat.H12)).contentIntent, "HOME")
        assertEquals(old, shadowOf(before).savedIntent.flags and want)
    }

    @Test fun theForecastsWarning() {
        val before = AlertKind.entries.map { kept(WeatherAlertNotifier.id(it), "x") }
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)
        for (k in AlertKind.entries) goesBack("$k", WeatherAlertNotifier.build(app, app, WxAlert(k, now.plusSeconds(7_200), now.plusSeconds(18_000), false, 70f),
            units, ZoneOffset.UTC, now, quietly = false).contentIntent, WeatherAlertNotifier.openRequest(k))
        assertEquals(AlertKind.entries.size, before.size)
    }

    @Test fun anOfficialWarning() {
        val before = kept(3660, "WEATHER:")
        val w = OfficialWarning("x", "us-nws", "Wind Advisory", null, null, null, WarningSeverity.SEVERE, "", 5L, null, null, null, null, null, null)
        goesBack("an official warning", WeatherAlertNotifier.official(app, app, w, now, quietly = false).contentIntent, "WEATHER:")
        assertEquals(old, shadowOf(before).savedIntent.flags and want)
    }

    @Test fun aNewWatchApp() {
        val before = kept(3502, "WATCH")
        shadowOf(app).grantPermissions(android.Manifest.permission.POST_NOTIFICATIONS)
        assertTrue(WatchUpdateNotifier.notify(app, "0.9.11", "0.9.12"))
        goesBack("the watch's update", app.getSystemService(NotificationManager::class.java).activeNotifications.single { it.id == 3502 }.notification.contentIntent, "WATCH")
        assertEquals(old, shadowOf(before).savedIntent.flags and want)
    }

    /** What makes it safe while an Adhan sounds: the ringing screen is alone in a task of its own, so nothing on the home screen's closes it. */
    @Test fun theRingingScreenStandsApart() {
        fun info(c: Class<*>): ActivityInfo = app.packageManager.getActivityInfo(ComponentName(app, c), 0)
        assertNotEquals(info(MainActivity::class.java).taskAffinity, info(AdhanAlertActivity::class.java).taskAffinity)
        assertEquals(ActivityInfo.LAUNCH_SINGLE_TASK, info(AdhanAlertActivity::class.java).launchMode)
        assertEquals(AdhanAlertActivity::class.java.name, (app as NoorApplication).adhanScreen(app).component?.className)
    }
}
