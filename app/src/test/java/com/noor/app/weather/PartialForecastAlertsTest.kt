package com.noor.app.weather

import android.Manifest
import android.app.NotificationManager
import com.noor.app.NoorApplication
import com.noor.app.data.PrayerProvider
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.runBlocking
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant

/**
 * (25 December 2026) A forecast shown while its air is still on its way ([WeatherRepository.refresh]) knows no dust. A dust alert already
 * up is not taken down for that, to come back a moment later; once the air is there and clean, it is. Robolectric; one test (DataStore).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PartialForecastAlertsTest {
    private fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
    /** [json] with every time moved by [by] seconds, and its dust set to [dust]. */
    private fun moved(json: String, by: Long, dust: Double? = null): String {
        val o = JSONObject(json)
        for (part in listOf("hourly", "daily")) o.optJSONObject(part)?.let { p ->
            for (k in listOf("time", "sunrise", "sunset")) p.optJSONArray(k)?.let { a -> p.put(k, JSONArray().also { n -> for (i in 0 until a.length()) n.put(a.getLong(i) + by) }) }
            if (dust != null) p.optJSONArray("dust")?.let { a -> p.put("dust", JSONArray().also { n -> repeat(a.length()) { n.put(dust) } }) }
        }
        return o.toString()
    }

    @Test fun aDustAlertStandsWhileTheAirIsOnItsWay() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val c = app.container
        c.settings.setLocationMode(com.noor.app.data.LocationMode.MANUAL); c.settings.setManualCity("dxb"); c.settings.setRealWeather(true)
        WeatherAlertPrefs.write(app, AlertChoices(enabled = true, kinds = setOf(AlertKind.DUST)))
        val place = PrayerProvider.place(c.settings.current())!!
        val now = Instant.now().epochSecond; val by = (now - 1796785632L) / 3600 * 3600
        fun forecast(dust: Double?, partial: Boolean) = Forecast.parse(moved(text("forecast.json"), by), dust?.let { moved(text("air.json"), by, it) }, null, now)
            .askedFor(WeatherRepository.round(place.point.latitude), WeatherRepository.round(place.point.longitude), place.zone.id, partial)
        @Suppress("UNCHECKED_CAST")
        val kept = WeatherRepository::class.java.getDeclaredField("_forecast").apply { isAccessible = true }.get(c.weather) as MutableStateFlow<Forecast?>
        val nm = app.getSystemService(NotificationManager::class.java)
        fun up() = nm.activeNotifications.count { it.id == WeatherAlertNotifier.id(AlertKind.DUST) }

        kept.value = forecast(400.0, partial = false); WeatherAlertNotifier.check(app)
        assertEquals("heavy dust: its alert", 1, up())
        kept.value = forecast(null, partial = true); WeatherAlertNotifier.check(app)
        assertEquals("the air on its way", 1, up())
        kept.value = forecast(10.0, partial = false); WeatherAlertNotifier.check(app)
        assertEquals("clean air", 0, up())
    }
}
