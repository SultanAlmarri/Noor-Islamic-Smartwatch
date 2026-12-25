package com.noor.app

import android.app.AlarmManager
import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.BitmapDrawable
import android.view.View
import android.widget.AnalogClock
import android.widget.ImageView
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.WearSync
import com.noor.app.notify.StatusNotification
import com.noor.app.notify.StatusTicker
import com.noor.app.widget.CountPicture
import com.noor.app.widget.NextPrayerWidget
import com.noor.app.widget.SkyWidget
import com.noor.app.widget.TodayWidget
import com.noor.app.widget.WidgetRefreshReceiver
import com.noor.app.widget.Widgets
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/** Experiment, not to be committed: the seconds' wheel set anew on one thread while another draws it. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WheelTwoThreadsTest {
    private val second = AnalogClock::class.java.getDeclaredField("mSecondHand").apply { isAccessible = true }
    private val changed = AnalogClock::class.java.getDeclaredField("mChanged").apply { isAccessible = true }
    private fun hand(w: AnalogClock) = second.get(w) as android.graphics.drawable.LayerDrawable?
    /** How many of the labels have no size though the wheel has its own: 60 in the failing look. */
    private fun without(w: AnalogClock): Int { val h = hand(w) ?: return 0; return if (h.bounds.isEmpty) 0 else (1 until h.numberOfLayers).count { h.getDrawable(it).bounds.isEmpty } }
    /** A minute hand that draws nothing and waits, [most] ms at the longest, until another thread sets the second hand: it is drawn just before that is read. */
    private inner class Waits(val w: AnalogClock, val most: Long, val longerUs: Long = 0) : android.graphics.drawable.Drawable() {
        var met = 0
        override fun draw(canvas: Canvas) { val was = second.get(w); val end = System.nanoTime() + most * 1_000_000; while (System.nanoTime() < end) if (second.get(w) !== was) { met++; val on = System.nanoTime() + longerUs * 1000; while (System.nanoTime() < on) { }; return } }
        override fun setAlpha(alpha: Int) {}
        override fun setColorFilter(f: android.graphics.ColorFilter?) {}
        @Deprecated("") override fun getOpacity() = android.graphics.PixelFormat.TRANSPARENT
    }
    private val minute = AnalogClock::class.java.getDeclaredField("mMinuteHand").apply { isAccessible = true }
    private fun ink(w: AnalogClock): Int { val b = Bitmap.createBitmap(w.width, 400, Bitmap.Config.ARGB_8888); w.draw(Canvas(b)); val px = IntArray(b.width * b.height); b.getPixels(px, 0, b.width, 0, 0, b.width, b.height); return px.count { it != 0 } }

    @Test fun theWheelAlone() {
        val app = RuntimeEnvironment.getApplication()
        val wheel = AnalogClock(app)
        val clear = android.graphics.drawable.Icon.createWithBitmap(Bitmap.createBitmap(4, 4, Bitmap.Config.ARGB_8888))
        wheel.setDial(clear); wheel.setHourHand(clear); wheel.setMinuteHand(clear)
        wheel.setSecondHandTintList(android.content.res.ColorStateList.valueOf(0x9EFFFFFF.toInt()))
        wheel.measure(View.MeasureSpec.makeMeasureSpec(2318, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2318, View.MeasureSpec.EXACTLY)); wheel.layout(0, 0, 2318, 2318)
        val icon = android.graphics.drawable.Icon.createWithResource(app, R.drawable.noor_wheel_latin_up)
        wheel.setSecondHand(icon); val right = ink(wheel)
        val counts = java.util.TreeMap<Int, Int>(); var met = 0; var after = ""
        repeat(200) { k ->
            wheel.setSecondHand(icon); ink(wheel)
            val hand = Waits(wheel, 3000, (k % 40) * 10L); minute.set(wheel, hand); changed.set(wheel, true)
            val t = Thread { Thread.sleep(5); wheel.setSecondHand(icon) }; t.start()
            val drew = runCatching { ink(wheel) }; t.join(); met += hand.met
            val n = without(wheel); counts.merge(n, 1, Int::plus)
            if (n == 60 && after.isEmpty()) { minute.set(wheel, android.graphics.drawable.ColorDrawable(0)); after = "its ink then, three looks later: " + (1..3).map { ink(wheel) } + " (right: $right), changed again: " + run { changed.set(wheel, true); ink(wheel) } + "; set anew on one thread: " + run { wheel.setSecondHand(icon); ink(wheel) } + "; that look itself: $drew" }
        }
        println("WHEEL alone, met $met of 200: labels without a size -> times $counts; $after")
        var one = 0; repeat(100) { wheel.setSecondHand(icon); ink(wheel); if (without(wheel) > 0) one++ }
        println("WHEEL alone, on one thread: $one of 100")
    }

    @Test fun theWidgetItself() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val at = ZonedDateTime.of(2026, 11, 4, 15, 50, 0, 0, ZoneId.of("Europe/Istanbul")).toInstant()
        Widgets.clock = { at }; Widgets.sizeMaps = { false }; Widgets.inProcess = false; Widgets.keepSame = false
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("ist")
        val shadow = shadowOf(AppWidgetManager.getInstance(app))
        val today = shadow.createWidget(TodayWidget::class.java, R.layout.widget_v3)
        Widgets.refresh(app, at); Thread.sleep(1500)
        val d = app.resources.displayMetrics.density; val size = com.noor.app.widget.WidgetKind.TODAY.previewDp
        fun wheel() = shadow.getViewFor(today).findViewById<AnalogClock>(R.id.widget_count_wheel)
        /** The look WidgetsTest's picture() takes, at the wrong moment. */
        fun picture(longer: Long): Int { val v = shadow.getViewFor(today); val w = (size.first * d).toInt(); val h = (size.second * d).toInt()
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
            val hand = Waits(wheel(), 700, longer); minute.set(wheel(), hand); changed.set(wheel(), true)
            v.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))); return hand.met }
        val updates = Widgets::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(Widgets) as kotlinx.coroutines.sync.Mutex
        suspend fun round(held: Boolean): String {
            var n = 0; var met = 0
            repeat(40) { k ->
                val job = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default).launch { Widgets.refresh(app, at) }
                Thread.sleep(if (held) (k % 8) * 20L else 0L)
                if (held) { updates.lock(); try { met += picture(k % 20 * 20L) } finally { updates.unlock() } } else met += runCatching { picture(k % 20 * 20L) }.getOrDefault(0)
                job.join()
                updates.lock(); try { if (without(wheel()) > 0) n++ } finally { updates.unlock() }
            }
            return "$n of 40 left without their labels (the update met the look $met times)"
        }
        Widgets.keepSame = false
        println("WHEEL widget, pictures at any time: " + round(false)); println("WHEEL widget, pictures with Noor's lock held: " + round(true))
    }
}
