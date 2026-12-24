package com.noor.app

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import com.noor.app.data.LocationMode
import com.noor.app.widget.NextPrayerWidget
import com.noor.app.widget.WidgetRefreshReceiver
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (Night hunt, 25 December 2026) A widget update whose process Android ends while it is being made. The alarm that brought
 * it is spent, and the next was armed only once the pictures had been handed over: ended before that, the widgets stood
 * still until Android's own half-hourly update. Since HeldBroadcast (24 December) lets the update's broadcast go near a
 * ring, nothing holds the process there. So an alarm stands at every moment of the update.
 *
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsCutShortTest {
    @After fun restore() { Widgets.clock = Instant::now; Widgets.inProcess = true; Widgets.sizeMaps = { true } }

    @Test fun anAlarmStandsWhileTheUpdateIsMade() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val start = ZonedDateTime.of(2026, 12, 25, 10, 0, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        var moment = start
        Widgets.clock = { moment }
        Widgets.sizeMaps = { false }
        Widgets.inProcess = false
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        shadowOf(AppWidgetManager.getInstance(app)).createWidget(NextPrayerWidget::class.java, R.layout.widget_v3)
        Widgets.quiet()
        val am = app.getSystemService(AlarmManager::class.java)
        fun alarm() = shadowOf(am).scheduledAlarms.singleOrNull { shadowOf(it.operation).savedIntent.component?.className == WidgetRefreshReceiver::class.java.name }
        Widgets.refresh(app, start)
        val due = alarm()!!
        val at = shadowOf(due.operation).savedIntent.getLongExtra(Widgets.EXTRA_AT, 0L)
        // The alarm is delivered (and so spent) 0.9 s before the change.
        am.cancel(due.operation!!)
        moment = Instant.ofEpochMilli(at - Widgets.ALARM_AHEAD_MS)
        val standing = ArrayList<Long?>()
        // (The update asks the time as it begins and again when the pictures are made, before it hands them over.)
        Widgets.clock = { standing += alarm()?.triggerAtTime; moment }
        Widgets.ahead(app, at)
        Widgets.clock = { moment }
        assertTrue("the update asked the time ${standing.size} times", standing.size >= 2)
        val during = standing.last()
        assertNotNull("ended while its pictures were made, the update leaves no alarm: the widgets stand still", during)
        assertTrue("the alarm that stands comes within the next two minutes", during!! - at in 1L..120_000L)
        // And when the update is done, the next is the next change's own.
        val next = shadowOf(alarm()!!.operation).savedIntent.getLongExtra(Widgets.EXTRA_AT, 0L)
        assertTrue("the next change, a minute on: ${next - at} ms", next - at in 59_000L..61_000L)
    }
}
