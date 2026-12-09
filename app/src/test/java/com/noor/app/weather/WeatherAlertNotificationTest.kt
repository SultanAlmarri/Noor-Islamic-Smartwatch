package com.noor.app.weather

import android.app.Notification
import android.app.NotificationManager
import android.content.res.Configuration
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.ui.weather.WeatherAlertsNav
import com.noor.app.ui.weather.WeatherNav
import com.noor.app.ui.weather.WxUnits
import com.noor.app.util.Formatter
import com.noor.app.widget.Widgets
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
import java.util.Locale

/**
 * (0.36, weather alerts) A weather alert as Android receives it: its own calm channel, its words in English and Arabic
 * (the page's own for rain), "Minhad forecast, not an official warning" in its header, a tap that asks for the weather
 * page at the rain's detail, and that tap's way into the weather page. Robolectric; one test (the project's rule for
 * Robolectric classes).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], application = android.app.Application::class)
class WeatherAlertNotificationTest {
    @Test fun aWeatherAlertNotification() {
        val app = RuntimeEnvironment.getApplication()
        val x = WxFixture()
        val now = x.today(9, 10)
        val units = WxUnits(Formatter(false, Numerals.WESTERN, TimeFormat.H12), false)

        // the channel: "Weather alerts", calm (no sound, no vibration)
        val nm = app.getSystemService(NotificationManager::class.java)
        WeatherAlertNotifier.ensureChannel(app, nm)
        val ch = nm.getNotificationChannel(WeatherAlertNotifier.CHANNEL)
        assertEquals("Weather alerts", ch.name.toString())
        assertEquals(NotificationManager.IMPORTANCE_DEFAULT, ch.importance)
        assertNull(ch.sound); assertFalse(ch.shouldVibrate())

        // rain, in the page's own words
        val rain = WxAlert(AlertKind.RAIN, x.today(15), x.today(18), false, 70f)
        val n = WeatherAlertNotifier.build(app, app, rain, units, x.zone, now, quietly = false)
        assertEquals(WeatherAlertNotifier.CHANNEL, n.channelId)
        assertEquals("Rain likely", n.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        val text = n.extras.getCharSequence(Notification.EXTRA_TEXT).toString()
        assertTrue(text, text.startsWith("70% chance from 3:00"))
        assertEquals("Minhad forecast, not an official warning", n.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())
        assertTrue(n.timeoutAfter > 0)
        // its tap: the weather page, at the rain's detail
        assertNotNull(n.contentIntent)
        assertEquals("WEATHER:RAIN", shadowOf(n.contentIntent).savedIntent.getStringExtra(Widgets.EXTRA_OPEN))
        // an update is quiet
        val quiet = WeatherAlertNotifier.build(app, app, rain, units, x.zone, now, quietly = true)
        assertTrue((quiet.flags and Notification.FLAG_ONLY_ALERT_ONCE) != 0)

        // a time on the next day says so
        val wind = WxAlert(AlertKind.WIND, x.tomorrow(14), x.tomorrow(16), false, 64f)
        val w = WeatherAlertWords.body(app, wind, units, x.zone, x.today(15))
        assertEquals("Gusts up to 64 km/h from 2:00 PM tomorrow", w.replace(' ', ' '))
        // fog over Fajr, its visibility
        val fog = WxAlert(AlertKind.FOG, x.tomorrow(4), x.tomorrow(8), false, 600f, nearFajr = true)
        assertEquals("Around Fajr, 4:00 AM – 8:00 AM tomorrow · visibility down to 0.6 km",
            WeatherAlertWords.body(app, fog, units, x.zone, x.today(20, 30)).replace(' ', ' '))

        // in Arabic
        val ar = app.createConfigurationContext(Configuration(app.resources.configuration).also { it.setLocale(Locale.forLanguageTag("ar")) })
        val arUnits = WxUnits(Formatter(true, Numerals.WESTERN, TimeFormat.H12), false)
        val nAr = WeatherAlertNotifier.build(app, ar, rain, arUnits, x.zone, now, quietly = false)
        assertEquals("يُرجَّح هطول المطر", nAr.extras.getCharSequence(Notification.EXTRA_TITLE).toString())
        assertEquals("توقعات منهاد، وليست تحذيرًا رسميًا", nAr.extras.getCharSequence(Notification.EXTRA_SUB_TEXT).toString())
        assertTrue(nAr.extras.getCharSequence(Notification.EXTRA_TEXT).toString().startsWith("احتمال"))

        // the tap's way in: the weather page asked for, and its detail
        WeatherNav.pending.value = false
        WeatherAlertsNav.open(WeatherAlertNotifier.openRequest(AlertKind.DUST))
        assertTrue(WeatherNav.pending.value)
        assertEquals("AIR", WeatherAlertsNav.detail.value?.first?.name)
    }
}
