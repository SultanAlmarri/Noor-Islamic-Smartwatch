package com.noor.app

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import com.noor.app.data.LocationMode
import com.noor.app.widget.NextPrayerWidget
import com.noor.app.widget.TodayWidget
import com.noor.app.widget.WidgetRefreshReceiver
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
 * (0.33, battery and bug hunt) The widgets while the phone sleeps and while its screen is off.
 *
 * - Their update alarm never wakes the phone (RTC, not RTC_WAKEUP).
 * - A phone asleep through a change (its alarm, which does not wake the phone, delivered when it wakes): one update, for
 *   the moment it woke, the same as an update made then. Until 0.32 the update was built for the change itself (the
 *   countdown of hours before), and the next from it, a minute at a time: 480 rebuilds of every widget after a night.
 * - With the screen off nothing is built (nothing can be seen); the update comes as the screen comes on.
 *
 * Software (Robolectric), not a phone. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsSleepTest {
    @Test fun aNightAsleepIsOneUpdateAndTheScreenOffNone() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val istanbul = ZoneId.of("Europe/Istanbul")
        val start = ZonedDateTime.of(2026, 11, 4, 22, 0, 0, 0, istanbul).toInstant()
        var moment = start
        Widgets.clock = { moment }
        Widgets.wheelSupported = { true }
        Widgets.sizeMaps = { false }
        Widgets.inProcess = false
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("ist")
        val shadow = shadowOf(AppWidgetManager.getInstance(app))
        val next = shadow.createWidget(NextPrayerWidget::class.java, R.layout.widget_v3)
        val today = shadow.createWidget(TodayWidget::class.java, R.layout.widget_v3)
        Thread.sleep(1500)   // Noor's own update after the settings above is done first

        fun alarm() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .single { shadowOf(it.operation).savedIntent.component?.className == WidgetRefreshReceiver::class.java.name }
        fun change(a: org.robolectric.shadows.ShadowAlarmManager.ScheduledAlarm) = shadowOf(a.operation).savedIntent.getLongExtra(Widgets.EXTRA_AT, 0L)
        /** What the widgets show: every text drawn, by widget. */
        fun shown() = listOf(next, today).map { id -> Widgets.builtFor(id)!!.design.drawn.map { "${it.role}=${it.text}" } }

        Widgets.refresh(app, start)
        val first = alarm()
        // Never waking: an RTC alarm, delivered when the phone is awake anyway.
        assertEquals(AlarmManager.RTC, first.type)
        assertTrue(change(first) > start.toEpochMilli())

        // Eight hours asleep: the alarm of 22:00's next minute is delivered as the phone wakes at 06:00:20.
        val woke = start.plusSeconds(8 * 3600L + 20)
        moment = woke
        var updates = 0
        while (true) {
            val a = alarm()
            val at = change(a)
            if (at > woke.toEpochMilli()) break
            Widgets.ahead(app, at)
            updates++
            assertTrue("caught up one minute at a time ($updates updates)", updates <= 3)
        }
        assertEquals("one update on waking", 1, updates)
        val afterWaking = shown()
        // The same as an update made at that moment.
        Widgets.refresh(app, woke)
        assertEquals(shown(), afterWaking)
        // And the next is the next minute's change after waking, not after 22:00.
        assertTrue(change(alarm()) - woke.toEpochMilli() in 1L..61_000L)
        assertEquals(AlarmManager.RTC, alarm().type)

        // The screen off: a change comes and nothing is built; the alarm (non-waking) is kept for the screen-on.
        Widgets.interactive = { false }
        val before = shown()
        val off = change(alarm())
        moment = Instant.ofEpochMilli(off + 5_000)
        Widgets.ahead(app, off)
        assertEquals(before, shown())
        assertTrue(Widgets.skipped)
        assertEquals(AlarmManager.RTC, alarm().type)
        assertTrue(alarm().triggerAtTime > moment.toEpochMilli())
        // Still off ten minutes later (the phone awake for music): still nothing built.
        moment = moment.plusSeconds(600)
        Widgets.ahead(app, change(alarm()))
        assertEquals(before, shown())
        // The screen on: one update, for now, the same as an update made then.
        Widgets.interactive = { true }
        Widgets.screenOn(app)
        val deadline = System.currentTimeMillis() + 20_000
        while (shown() == before && System.currentTimeMillis() < deadline) Thread.sleep(50)
        assertFalse(Widgets.skipped)
        val onScreen = shown()
        Widgets.refresh(app, moment)
        assertEquals(shown(), onScreen)
        assertTrue(onScreen != before)
    }

    @After fun restore() {
        Widgets.clock = Instant::now
        Widgets.wheelSupported = { android.os.Build.VERSION.SDK_INT >= 31 }
        Widgets.sizeMaps = { true }
        Widgets.inProcess = true
        Widgets.interactive = { c -> c.getSystemService(android.os.PowerManager::class.java)?.isInteractive != false }
        Widgets.skipped = false
    }
}
