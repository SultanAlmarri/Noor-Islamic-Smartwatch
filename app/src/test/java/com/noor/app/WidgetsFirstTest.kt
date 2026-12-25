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

/**
 * The home-screen widgets (0.9.10; countdown 0.9.14; 0.24 drawn in Plex, one full update a minute), placed on a
 * simulated home screen and updated as Android would: each says the next prayer and its time with a live countdown in
 * Noor's digits, as the home screen and the notification do; the Today widget lists the day's six times in order with
 * the next one marked; the next update is armed (non-waking) for the countdown's next minute, built ahead and handed
 * over on the change, so the minute shown is the right one just after it. The seconds are a wheel of Noor's digits
 * turned by Android's AnalogClock: the test draws a widget and reads which second its window shows, against the real
 * clock. The widgets' words are pictures: what they say is read from the model of what was drawn. One test method
 * (DataStore allows one instance per process).
 */
abstract class WidgetsFirst {
    private fun oneLook() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        // The test's moment, moving with the test's clock: the updates Noor makes by itself (on a change of settings)
        // are for the same moment as the test's own.
        val istanbul = ZoneId.of("Europe/Istanbul")
        val at = ZonedDateTime.of(2026, 11, 4, 15, 50, 0, 0, istanbul).toInstant()
        var moment = at; var since = System.currentTimeMillis()
        // (The wall clock: Robolectric's SystemClock stands still between its looper's steps.)
        Widgets.clock = { moment.plusMillis(System.currentTimeMillis() - since) }
        // One layout per widget (the simulated home screen applies one), and the changes stepped by the test.
        Widgets.sizeMaps = { false }
        Widgets.inProcess = false
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("ist")
        val manager = AppWidgetManager.getInstance(app)
        val shadow = shadowOf(manager)
        val next = shadow.createWidget(NextPrayerWidget::class.java, R.layout.widget_v3)
        val today = shadow.createWidget(TodayWidget::class.java, R.layout.widget_v3)
        val sky = shadow.createWidget(SkyWidget::class.java, R.layout.widget_v3)
        // Wednesday 4 November 2026 in Istanbul, 15:50: Asr (15:37) has passed and its "+" time is running.
        Widgets.refresh(app, at)

        fun drawn(id: Int) = Widgets.builtFor(id)!!.design.drawn
        fun said(id: Int, role: String) = drawn(id).first { it.role == role }.text
        fun visible(v: View, id: Int) = v.findViewById<View>(id).visibility == View.VISIBLE
        fun main(v: View) = (v.findViewById<ImageView>(R.id.widget_count_main).drawable as BitmapDrawable).bitmap
        fun content(now: Instant) = runBlocking {
            val s = repo.current()
            StatusNotification.content(WearSync.configFor(s, now.toEpochMilli(), app.container.timetables)!!, s, now, false)
        }
        /** The countdown's picture as built, checked to be the one on the widget, and its words. */
        fun count(id: Int): String {
            val spec = Widgets.builtFor(id)!!.countSpec!!
            assertTrue(main(shadow.getViewFor(id)).sameAs(CountPicture.draw(app, spec)))
            return spec.leading
        }
        val names = listOf("Fajr", "Shuruq", "Dhuhr", "Asr", "Maghrib", "Isha")
        for (id in listOf(next, today, sky)) {
            val v = shadow.getViewFor(id)
            val title = said(id, "name")
            assertTrue("prayer: $title", names.any { title.startsWith(it) })
            // (0.24) AM/PM a thin space (U+2009) from the digits.
            assertTrue(title, title.matches(Regex("\\w+ \\d{1,2}:\\d{2} [AP]M")))
            // The countdown: Noor's picture of "+13" and ":", then the seconds wheel; nothing in the phone's font.
            assertTrue(visible(v, R.id.widget_count_row))
            assertEquals("+13", count(id))
            assertEquals(Widgets.wheelFor(content(at), false).zone, v.findViewById<AnalogClock>(R.id.widget_count_wheel).timeZone)
            assertNotNull((v.findViewById<ImageView>(R.id.widget_bg).drawable))
        }
        // At 15:50 the widgets count the time since Asr, as the home screen does.
        assertTrue(said(next, "name").startsWith("Asr "))
        // Today: the six times in order, Asr marked: in its capsule, in white over the sky (0.24: gold on the capsule
        // there would read under 3:1; the gold is in its sign), in the design's gold over dark.
        val cols = drawn(today).filter { it.role.startsWith("col_name") }
        assertEquals(names, cols.map { it.text })
        assertEquals("col_name_marked", cols[3].role)
        assertEquals(0xFFFFFFFF.toInt(), cols[3].color)
        val onDark = Widgets.previewBuilt(app, com.noor.app.widget.WidgetKind.TODAY, com.noor.app.widget.WidgetOptions(background = com.noor.app.widget.WidgetBackground.DARK, opacity = 100), 340, 190, at) { b ->
            assertEquals(0xFFFFD36B.toInt(), b.design.drawn.first { it.role == "col_name_marked" }.color)
        }
        assertNotNull(onDark)
        assertTrue(cols.filterIndexed { i, _ -> i != 3 }.all { it.role == "col_name" })

        // The next update: non-waking, ahead of the moment the countdown's minute turns (to "+14"), bringing that moment.
        fun alarm() = shadowOf(app.getSystemService(AlarmManager::class.java)).scheduledAlarms
            .single { shadowOf(it.operation).savedIntent.component?.className == WidgetRefreshReceiver::class.java.name }
        fun alarmFor() = shadowOf(alarm().operation).savedIntent.getLongExtra(Widgets.EXTRA_AT, 0L)
        assertEquals(AlarmManager.RTC, alarm().type)
        val change = StatusTicker.nextChange(content(at), at.toEpochMilli(), false)
        assertEquals(change, alarmFor())
        assertEquals(change - Widgets.ALARM_AHEAD_MS, alarm().triggerAtTime)

        // Pictures (and the previews in the widget picker).
        val d = app.resources.displayMetrics.density
        fun lay(v: View, size: Pair<Int, Int>) {
            val w = (size.first * d).toInt(); val h = (size.second * d).toInt()
            v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
            v.layout(0, 0, w, h)
        }
        fun shot(v: View) = Bitmap.createBitmap(v.width, v.height, Bitmap.Config.ARGB_8888).also { v.draw(Canvas(it)) }
        fun picture(name: String, id: Int, size: Pair<Int, Int>) {
            val v = shadow.getViewFor(id)
            lay(v, size)
            File(File("build/screenshots").apply { mkdirs() }, "90_$name.png").outputStream().use { shot(v).compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        picture("widget_next", next, com.noor.app.widget.WidgetKind.NEXT.previewDp); picture("widget_today", today, com.noor.app.widget.WidgetKind.TODAY.previewDp); picture("widget_sky", sky, com.noor.app.widget.WidgetKind.SKY.previewDp)

        /**
         * The second the widget's window shows: the widget is drawn with and without its wheel, and each of the 60
         * labels, laid over the second picture where the window is, is compared with the first. The closest is shown.
         */
        fun secondShown(id: Int, arabicDigits: Boolean): Int {
            val v = shadow.getViewFor(id)
            lay(v, com.noor.app.widget.WidgetKind.TODAY.previewDp)
            val wheel = v.findViewById<AnalogClock>(R.id.widget_count_wheel)
            val window = v.findViewById<View>(R.id.widget_count_window)
            val r = Rect(0, 0, window.width, window.height)
            (v as android.view.ViewGroup).offsetDescendantRectToMyCoords(window, r)
            val full = shot(v)
            wheel.visibility = View.INVISIBLE
            val bare = shot(v)
            wheel.visibility = View.VISIBLE
            val set = if (arabicDigits) "arabic" else "latin"
            fun diff(n: Int): Long {
                val c = bare.copy(Bitmap.Config.ARGB_8888, true)
                val label = app.getDrawable(app.resources.getIdentifier("noor_sec_${set}_%02d".format(n), "drawable", app.packageName))!!.mutate()
                // (0.24) The wheel is tinted the seconds' colour (62 % of the text's) and drawn at the widget's scale:
                // its clock is made smaller or larger, and Android scales the canvas about the clock's centre, the
                // label at its intrinsic size; the same here, about the top.
                label.setTint(0x9EFFFFFF.toInt())
                // (0.35) The labels are made at 1.6 times the 40 dp they are measured at (noor_count_made: the wheel is
                // made at the largest it is shown, and the clock draws it smaller), so a label shows at secondsScale / 1.6.
                val k = Widgets.builtFor(id)!!.secondsScale / app.resources.getFloat(R.dimen.noor_count_made)
                val lw = label.intrinsicWidth; val lh = label.intrinsicHeight
                val canvas = Canvas(c); canvas.clipRect(r)
                canvas.scale(k, k, r.exactCenterX(), r.top.toFloat())
                label.setBounds((r.exactCenterX() - lw / 2f).toInt(), r.top, (r.exactCenterX() - lw / 2f).toInt() + lw, r.top + lh); label.draw(canvas)
                var sum = 0L
                for (y in r.top until r.bottom) for (x in r.left until r.right) {
                    val a = full.getPixel(x, y); val b = c.getPixel(x, y)
                    sum += Math.abs((a shr 16 and 255) - (b shr 16 and 255)) + Math.abs((a shr 8 and 255) - (b shr 8 and 255)) + Math.abs((a and 255) - (b and 255))
                }
                return sum
            }
            val scores = (0 until 60).map { diff(it) }
            val best = scores.indices.minByOrNull { scores[it] }!!
            // The window shows one label clearly: almost exactly (a few levels of 255 on average, from smoothing), and
            // at least twice as close as any other (as 0.23 asked).
            val perChannel = scores[best].toDouble() / (r.width() * r.height() * 3)
            val clear = perChannel < 8 && scores.sorted()[1] > 2.0 * scores[best]
            // (10 December 2026, GitHub run 48616769977: no label matched, the three best within 5 % of one another: the
            // wheel was caught as its clock ticked. Since 22 December its clock stands still while it is looked at:
            // checkSeconds.)
            if (!clear) {
                fun f(n: String): Any? = AnalogClock::class.java.getDeclaredField(n).apply { isAccessible = true }.get(wheel)
                val tag = System.nanoTime() % 1000000; fun save(n: String, b: Bitmap) = File(File("build/design").apply { mkdirs() }, "film_${javaClass.simpleName}_${tag}_$n.png").outputStream().use { b.compress(Bitmap.CompressFormat.PNG, 100, it) }
                val again = shot(v)
                fun differ(a: Bitmap, b: Bitmap): Int { var c = 0; for (y in r.top until r.bottom) for (x in r.left until r.right) if (a.getPixel(x, y) != b.getPixel(x, y)) c++; return c }
                save("full", full); save("bare", bare); save("again", again)
                val hand = f("mSecondHand") as android.graphics.drawable.Drawable?
                bad += "UNCLEAR look $looks: ${scores.sorted().take(3)} best $best; full against bare ${differ(full, bare)} px, again against bare ${differ(again, bare)} px; wheel vis ${wheel.visibility} ${wheel.width}x${wheel.height} at ${wheel.left},${wheel.top} scale ${wheel.scaleX}; window ${window.width}x${window.height} r $r; hand ${hand?.javaClass?.simpleName} bounds ${hand?.bounds} alpha ${hand?.alpha} visible ${hand?.isVisible}; seconds ${f("mSeconds")} changed ${f("mChanged")} fps ${f("mSecondsHandFps")}; same view ${shadow.getViewFor(id) === v}; pushed ${System.currentTimeMillis() - Widgets.pushedAtMs} ms ago; timings ${Widgets.lastTimings}; thread ${Thread.currentThread().name}"
                if (hand is android.graphics.drawable.LayerDrawable) {
                    val kids = (0 until hand.numberOfLayers).map { hand.getDrawable(it) }
                    fun ink(d: android.graphics.drawable.Drawable): Int { val b = Bitmap.createBitmap(300, 300, Bitmap.Config.ARGB_8888); val old = Rect(d.bounds); val cv = Canvas(b); d.setBounds(0, 0, 300, 300); d.draw(cv); d.bounds = old; var n = 0; for (y in 0 until 300) for (x in 0 until 300) if (b.getPixel(x, y) ushr 24 != 0) n++; return n }
                    val lines = kids.mapIndexed { k, d -> val inner = (d as? android.graphics.drawable.DrawableWrapper)?.drawable
                        val rot = d as? android.graphics.drawable.RotateDrawable
                        "$k ${d.javaClass.simpleName} bounds ${d.bounds} level ${d.level} from ${rot?.fromDegrees} to ${rot?.toDegrees} pivot ${rot?.pivotX},${rot?.pivotY} rel ${rot?.isPivotXRelative} visible ${d.isVisible} alpha ${d.alpha}; inner ${inner?.javaClass?.simpleName} bounds ${inner?.bounds} alpha ${inner?.alpha} filter ${inner?.colorFilter} size ${inner?.intrinsicWidth}x${inner?.intrinsicHeight} level ${inner?.level} ink ${inner?.let(::ink)}" }
                    println("KIDS ${kids.size}, level ${hand.level}, tint ${runCatching { f("mSecondHandTintInfo") }.getOrNull()}\n" + lines.joinToString("\n") { "KID $it" })
                    // The whole wheel, small: which labels are there at all.
                    val small = Bitmap.createBitmap(900, 900, Bitmap.Config.ARGB_8888); val sc = Canvas(small); sc.drawColor(0xFF203050.toInt())
                    val hb = hand.bounds; sc.scale(900f / hb.width(), 900f / hb.height()); sc.translate(-hb.left.toFloat(), -hb.top.toFloat()); hand.draw(sc); save("wheel", small)
                    val fresh = app.getDrawable(app.resources.getIdentifier("noor_sec_latin_04", "drawable", app.packageName))!!
                    println("FRESH 04 alpha ${fresh.alpha} size ${fresh.intrinsicWidth}x${fresh.intrinsicHeight} ink ${ink(fresh)}; mutated ink ${ink(fresh.mutate().also { it.setTint(0x9EFFFFFF.toInt()) })}")
                }
                println(bad.last())
            }
            return if (clear) best else -1
        }
        /** What the wheel must show at the time [now] its clock reads. */
        fun expected(now: Instant, countAt: Instant, elapsed: Boolean): Int {
            val tSec = Math.floorMod(now.epochSecond, 60L).toInt(); val p = Math.floorMod(countAt.epochSecond, 60L).toInt()
            // (0.24) Before the prayer the time left is rounded up (Countdowns.timeLeft: the prayer's time less the clock's),
            // so at real second t + ε it has p − t seconds; after it, t − p.
            return if (elapsed) Math.floorMod(tSec - p, 60) else Math.floorMod(p - tSec, 60)
        }
        // (22 December 2026, GitHub run 49713583297, attempt 1: the wheel was caught as its clock ticked, on all three
        // looks.) The wheel's clock is Android's AnalogClock reading the real time whenever it is set, so what it showed
        // depended on when the test looked. It is now stopped at one known instant (its own Clock, java.time's, made
        // fixed: the same zone Noor gave it, the same reading and drawing), and the wheel must show exactly the second
        // due at that instant, in one look, clearly: one right answer instead of every second the looks took.
        val clockField = AnalogClock::class.java.getDeclaredField("mClock").apply { isAccessible = true }
        val readClock = AnalogClock::class.java.getDeclaredMethod("onTimeChanged").apply { isAccessible = true }
        // (25 December 2026, GitHub runs 51695493587, 51696315202 and 51710465102.) Noor's own update, half a second after a change of
        // settings, reached the widget during the look on a slow machine. The simulated home screen applies it on Noor's own
        // thread (a real one on the thread that draws), so the wheel was drawn half changed: with its clock set anew, a second
        // out; or, its 60 labels being made anew for their colour, with nothing in the window at all, the test's clock still in
        // it (made to happen here on purpose: the same three numbers as on GitHub). So the look is taken with Noor's own lock
        // held, which each of its updates takes ([Widgets.refresh]): none is under way, nor can one begin.
        val updates = Widgets::class.java.getDeclaredField("lock").apply { isAccessible = true }.get(Widgets) as kotlinx.coroutines.sync.Mutex
        suspend fun checkSeconds(id: Int, arabicDigits: Boolean, c: StatusNotification.Content) {
            updates.lock()
            try {
                val wheel = shadow.getViewFor(id).findViewById<AnalogClock>(R.id.widget_count_wheel)
                // Set again, as a home screen does on showing it: the clock is made anew in the zone Noor chose.
                wheel.timeZone = wheel.timeZone
                val zone = (clockField.get(wheel) as java.time.Clock).zone
                // Between two ticks, 0.3 s past a second: Android rounds the reading to the nearest second (its hand moves
                // once a second), so the second shown is the one the clock has just passed.
                val now = Instant.now().truncatedTo(java.time.temporal.ChronoUnit.SECONDS).plusMillis(300)
                val still = java.time.Clock.fixed(now, zone)
                clockField.set(wheel, still)
                readClock.invoke(wheel)
                looks++
                val seen = secondShown(id, arabicDigits); val due = expected(now, c.countAt, c.elapsed)
                if (seen != -1 && seen != due) { bad += "WRONG look $looks: $seen instead of $due"; println(bad.last()) }
                assertTrue("the clock looked at is the one set", clockField.get(shadow.getViewFor(id).findViewById<AnalogClock>(R.id.widget_count_wheel)) === still)
            } finally { updates.unlock() }
        }
        // Since Asr, counting up.
        checkSeconds(today, false, content(at))
        println("LOOKS $looks, bad ${bad.size}")
        assertTrue(bad.joinToString("\n"), bad.isEmpty())
    }
    private var looks = 0
    private val bad = ArrayList<String>()

    private val savedZero = StatusNotification.systemZeroDigit

    @After fun restore() {
        Widgets.clock = Instant::now
        Widgets.wheelSupported = { android.os.Build.VERSION.SDK_INT >= 31 }
        Widgets.sizeMaps = { true }
        Widgets.inProcess = true
        StatusNotification.systemZeroDigit = savedZero
    }
    @Test fun look01() = oneLook()
    @Test fun look02() = oneLook()
    @Test fun look03() = oneLook()
    @Test fun look04() = oneLook()
    @Test fun look05() = oneLook()
    @Test fun look06() = oneLook()
    @Test fun look07() = oneLook()
    @Test fun look08() = oneLook()
    @Test fun look09() = oneLook()
    @Test fun look10() = oneLook()
    @Test fun look11() = oneLook()
    @Test fun look12() = oneLook()
}

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst01Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst02Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst03Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst04Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst05Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst06Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst07Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst08Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst09Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst10Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst11Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst12Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst13Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst14Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst15Test : WidgetsFirst()
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsFirst16Test : WidgetsFirst()
