package com.noor.app

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import com.noor.app.data.LocationMode
import com.noor.app.data.WearSync
import com.noor.app.weather.Forecast
import com.noor.app.widget.WeatherWidget
import com.noor.app.widget.WeatherWidgets
import com.noor.app.widget.WidgetRefreshReceiver
import com.noor.app.widget.Widgets
import com.noor.prayer.Prayer
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (Bug hunt, 11 December 2026) The Weather widget names the next prayer and its forecast ("Asr 3:21 PM · 31°"). Alone on
 * the home screen (no prayer widget beside it), it was redrawn only each quarter of an hour and at midnight: built at
 * 3:00 PM in Dubai on 9 December it went on naming Asr, as the next prayer, until 3:15 PM, though Asr was at 3:11. Its next update must
 * come no later than that prayer. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class WeatherWidgetTurnTest {
    @After fun restore() { WeatherWidgets.source = null; Widgets.clock = Instant::now; Widgets.inProcess = true; Widgets.sizeMaps = { true } }

    @Test fun aWeatherWidgetAloneTurnsAtTheNextPrayer() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        // The real Dubai forecast of the widget's render test (fetched 9 December 2026, 07:07).
        val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        WeatherWidgets.source = { fc }
        repo.setRealWeather(true)
        val dubai = ZoneId.of("Asia/Dubai")
        val at = ZonedDateTime.of(2026, 12, 9, 15, 0, 0, 0, dubai).toInstant()
        val since = System.currentTimeMillis()
        Widgets.clock = { at.plusMillis(System.currentTimeMillis() - since) }
        Widgets.sizeMaps = { false }
        Widgets.inProcess = false
        val asr = WearSync.configFor(repo.current(), at.toEpochMilli(), app.container.timetables)!!.day(at.atZone(dubai).toLocalDate()).instant(Prayer.ASR)!!
        assertTrue("Asr after the moment: $asr", asr.isAfter(at) && asr.isBefore(at.plusSeconds(15 * 60)))

        shadowOf(AppWidgetManager.getInstance(app)).createWidget(WeatherWidget::class.java, R.layout.widget_v3)
        Widgets.quiet()
        Widgets.refresh(app, at)
        val alarm = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .single { shadowOf(it.operation).savedIntent.component?.className == WidgetRefreshReceiver::class.java.name }
        val change = Instant.ofEpochMilli(shadowOf(alarm.operation).savedIntent.getLongExtra(Widgets.EXTRA_AT, 0L))
        assertTrue("the next update is at $change, after Asr at $asr: the widget names a prayer already past", !change.isAfter(asr))
    }
}
