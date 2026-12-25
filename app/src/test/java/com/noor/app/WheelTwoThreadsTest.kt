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
    private fun hand(w: AnalogClock) = AnalogClock::class.java.getDeclaredField("mSecondHand").apply { isAccessible = true }.get(w) as android.graphics.drawable.LayerDrawable?
    /** Its own size there, its labels' gone: the state of the failing look. */
    private fun broken(w: AnalogClock): Boolean { val h = hand(w) ?: return false; return !h.bounds.isEmpty && (1 until h.numberOfLayers).all { h.getDrawable(it).bounds.isEmpty } }
    private fun small(v: View) { v.draw(Canvas(Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888))) }

    @Test fun theWheelAlone() {
        val app = RuntimeEnvironment.getApplication()
        val wheel = AnalogClock(app)
        wheel.measure(View.MeasureSpec.makeMeasureSpec(2318, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(2318, View.MeasureSpec.EXACTLY)); wheel.layout(0, 0, 2318, 2318)
        val icon = android.graphics.drawable.Icon.createWithResource(app, R.drawable.noor_wheel_latin_up)
        fun anew(k: Int) { wheel.setSecondHand(icon); wheel.setSecondHandTintList(android.content.res.ColorStateList.valueOf(if (k % 2 == 0) 0x9EFFFFFF.toInt() else 0x9E000000.toInt())) }
        var one = 0; var two = 0
        repeat(400) { k -> anew(k); small(wheel); if (broken(wheel)) one++ }
        repeat(400) { k -> val t = Thread { anew(k) }; t.start(); while (t.isAlive) runCatching { small(wheel) }; t.join(); small(wheel); if (broken(wheel)) two++ }
        println("WHEEL alone: broken after 400 changes: on one thread $one, on two threads $two")
        for (n in listOf("setSecondHand", "setTimeZone", "setSecondHandTintList")) for (m in AnalogClock::class.java.methods.filter { it.name == n })
            println("WHEEL ${m.name}(${m.parameterTypes.joinToString { it.simpleName }}): " + m.annotations.joinToString { a -> a.annotationClass.java.name + " asyncImpl=\"" + runCatching { a.annotationClass.java.getMethod("asyncImpl").invoke(a) }.getOrNull() + "\"" })
    }

    @Test fun theWidgetItself() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val at = ZonedDateTime.of(2026, 11, 4, 15, 50, 0, 0, ZoneId.of("Europe/Istanbul")).toInstant()
        Widgets.clock = { at }; Widgets.sizeMaps = { false }; Widgets.inProcess = false
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("ist")
        val shadow = shadowOf(AppWidgetManager.getInstance(app))
        val today = shadow.createWidget(TodayWidget::class.java, R.layout.widget_v3)
        Widgets.refresh(app, at)
        val d = app.resources.displayMetrics.density; val size = com.noor.app.widget.WidgetKind.TODAY.previewDp
        fun picture() { val v = shadow.getViewFor(today); val w = (size.first * d).toInt(); val h = (size.second * d).toInt()
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY)); v.layout(0, 0, w, h)
            v.draw(Canvas(Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888))) }
        val updates = Widgets::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(Widgets) as kotlinx.coroutines.sync.Mutex
        suspend fun round(held: Boolean): Pair<Int, Int> {
            var n = 0; var drawn = 0
            repeat(150) { k ->
                val scope = kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.Default)
                val job = scope.launch { repo.setNumerals(if (k % 2 == 0) Numerals.ARABIC_INDIC else Numerals.WESTERN); Widgets.refresh(app, at) }
                while (job.isActive) { if (held) { updates.lock(); try { picture() } finally { updates.unlock() } } else runCatching { picture() }; drawn++; kotlinx.coroutines.yield() }
                job.join(); picture()
                if (broken(shadow.getViewFor(today).findViewById(R.id.widget_count_wheel))) n++
            }
            return n to drawn
        }
        val free = round(false); val held = round(true)
        println("WHEEL widget: broken after 150 updates of Noor's: pictures at any time ${free.first} (${free.second} pictures), with Noor's lock held ${held.first} (${held.second} pictures)")
    }
}
