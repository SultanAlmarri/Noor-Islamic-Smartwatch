package com.noor.app

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.notify.StatusCountdownService
import com.noor.app.notify.StatusNotification
import com.noor.app.widget.NextPrayerWidget
import com.noor.app.widget.Widgets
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
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowAlarmManager
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (Night hunt, 25 December 2026) A prayer widget and the countdown notification, both redrawn each minute, under the
 * phone's battery saver. Android then holds back the ordinary alarms of an app that has been idle for a minute, exact ones
 * too: once the chain of minutes was broken (the screen off for a while) the widgets stood still with the screen on. It
 * lets an alarm set "while idle" through, and counts each one it delivers: 72 an hour for the whole app, of which a
 * prayer's reminder, a user's alarm's notice and the ringing screen's picture need theirs.
 *
 * Here Android is played by hand, for an hour, with both on:
 *  1. The minutes' own alarms come: none of the counted kind is ever delivered.
 *  2. They are held back throughout (worse than Android does): both are still redrawn, at least every two minutes or
 *     so, with at most 31 counted ones.
 *  3. The screen off: the same, though the widgets' updates are left out.
 *  4. Without the permission for exact alarms (7 an hour, the Adhan's) none of the counted kind is asked for.
 *
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class MinutesUnderBatterySaverTest {
    private val starter = StatusCountdownService.starter
    private val screen = Widgets.interactive
    @After fun restore() {
        Widgets.clock = Instant::now; Widgets.inProcess = true; Widgets.sizeMaps = { true }
        StatusNotification.clock = Instant::now; StatusCountdownService.starter = starter; Widgets.interactive = screen
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
    }

    @Test fun anHourOfMinutesLeavesTheCountedAlarmsToTheOthers() = runBlocking {
        ShadowAlarmManager.setCanScheduleExactAlarms(true)
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        var now = ZonedDateTime.of(2026, 12, 25, 9, 30, 20, 0, ZoneId.of("Asia/Dubai")).toInstant()
        Widgets.clock = { now }; StatusNotification.clock = { now }
        Widgets.sizeMaps = { false }; Widgets.inProcess = false
        // (Started from the background: Android refuses the countdown's service, and nothing holds the process.)
        StatusCountdownService.starter = { _, _ -> error("not allowed from the background") }
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        repo.setNumerals(Numerals.ARABIC_INDIC); repo.setStatusNotification(true)
        val id = shadowOf(AppWidgetManager.getInstance(app)).createWidget(NextPrayerWidget::class.java, R.layout.widget_v3)
        val am = app.getSystemService(AlarmManager::class.java)
        fun alarms() = shadowOf(am).scheduledAlarms.filter { a -> a.type == AlarmManager.RTC && a.operation != null &&
            shadowOf(a.operation).savedIntent.component?.className.orEmpty().let { it.contains(".widget.") || it.contains(".notify.") } }
        suspend fun settle() { Widgets.quiet(); kotlinx.coroutines.delay(100); Widgets.quiet() }
        kotlinx.coroutines.delay(1500)
        Widgets.refresh(app); StatusNotification.refresh(app); settle()

        /** Delivers what Android would for [minutes]; how many were counted, and the longest either one stood still (ms). */
        suspend fun live(minutes: Long, heldBack: Boolean): Pair<Int, Long> {
            val end = now.plusSeconds(minutes * 60)
            var counted = 0; var still = 0L
            var widget = now; var status = now
            var shown = Widgets.builtFor(id)?.countSpec?.leading; var posted = StatusNotification.latest
            while (true) {
                val a = alarms().filter { !heldBack || it.isAllowWhileIdle }.minByOrNull { it.triggerAtTime }
                val at = a?.let { maxOf(it.triggerAtTime, now.toEpochMilli()) }
                if (a == null || at!! > end.toEpochMilli()) break
                now = Instant.ofEpochMilli(at)
                if (a.isAllowWhileIdle) counted++
                val op = shadowOf(a.operation).savedIntent
                am.cancel(a.operation!!)
                (Class.forName(op.component!!.className).getDeclaredConstructor().newInstance() as BroadcastReceiver).onReceive(app, op)
                settle()
                Widgets.builtFor(id)?.countSpec?.leading?.let { if (it != shown) { shown = it; still = maxOf(still, now.toEpochMilli() - widget.toEpochMilli()); widget = now } }
                StatusNotification.latest.let { if (it !== posted) { posted = it; still = maxOf(still, now.toEpochMilli() - status.toEpochMilli()); status = now } }
            }
            now = end
            return counted to maxOf(still, end.toEpochMilli() - widget.toEpochMilli(), end.toEpochMilli() - status.toEpochMilli())
        }

        val (free, freeStill) = live(12, heldBack = false)
        assertTrue("the minutes come: the longest stood still $freeStill ms", freeStill <= 62_000L)
        assertEquals("counted alarms while the ordinary ones come", 0, free)

        val (held, heldStill) = live(60, heldBack = true)
        assertTrue("held back by the battery saver, the widget or the notification stood still for ${heldStill / 1000} s", heldStill <= 130_000L)
        assertTrue("counted alarms in an hour, the ordinary ones held back: $held", held in 1..31)

        // The screen off, the phone awake (music playing): the widgets' update is left out each minute, and the spare alarm
        // is moved on all the same.
        Widgets.interactive = { false }
        val (dark, _) = live(12, heldBack = false)
        assertTrue("the updates are left out while the screen is off", Widgets.skipped)
        assertEquals("counted alarms with the screen off, the ordinary ones coming", 0, dark)
        val (darkHeld, _) = live(20, heldBack = true)
        assertTrue("counted alarms in 20 minutes with the screen off, the ordinary ones held back: $darkHeld", darkHeld in 1..11)
        Widgets.interactive = screen

        ShadowAlarmManager.setCanScheduleExactAlarms(false)
        Widgets.refresh(app); StatusNotification.refresh(app); settle()
        assertTrue("without the permission they use up the Adhan's few alarms", alarms().none { it.isAllowWhileIdle })
    }
}
