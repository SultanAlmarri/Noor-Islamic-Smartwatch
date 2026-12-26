package com.noor.app

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.SizeF
import android.view.View
import android.widget.FrameLayout
import com.noor.app.data.LocationMode
import com.noor.app.widget.DateWidget
import com.noor.app.widget.NextPrayerWidget
import com.noor.app.widget.WidgetAccent
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetOptionsStore
import com.noor.app.widget.WidgetTap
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
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33) A widget whose views would be the very same as it was last handed is not handed to the home screen again: the
 * Date widget beside a countdown each minute, every other widget when one widget's options change, an update asked for
 * twice. What decides is a fingerprint of everything the views hold (each picture's pixels and place, the countdown,
 * the tap, what a screen reader says), so the home screen shows exactly what an update would have shown: checked here by
 * drawing the widget the home screen kept beside the one a fresh update makes. What the system itself asks for is
 * always handed over.
 *
 * Also (0.33 bug hunt): what a screen reader says of the Date widget (the date, not the next prayer's countdown) and of
 * the invitation to choose a place (which is a picture, and said nothing); and a home screen that reports a list of
 * sizes with nothing of use in it. One test method (DataStore allows one instance per process). Robolectric, not a
 * launcher.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsHandOverTest {
    @Test fun theSameViewsAreNotHandedOverAgain() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val dubai = ZoneId.of("Asia/Dubai")
        fun at(d: Int, h: Int, m: Int, s: Int = 0) = ZonedDateTime.of(2026, 11, d, h, m, s, 0, dubai).toInstant()
        var moment = at(4, 14, 10)
        Widgets.clock = { moment }
        Widgets.wheelSupported = { true }
        Widgets.sizeMaps = { false }
        Widgets.inProcess = false
        val repo = app.container.settings
        val d = app.resources.displayMetrics.density
        fun said(views: android.widget.RemoteViews): String? = FrameLayout(app).let { f -> views.apply(app, f).findViewById<View>(android.R.id.background).contentDescription?.toString() }

        // No place chosen yet: the invitation, which a screen reader can now say.
        val invitation = Widgets.previewBuilt(app, WidgetKind.NEXT, WidgetKind.NEXT.defaults, 176, 84, moment)!!
        assertEquals("Open Minhad to choose your place", said(invitation))

        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val manager = AppWidgetManager.getInstance(app)
        val shadow = shadowOf(manager)
        val next = shadow.createWidget(NextPrayerWidget::class.java, R.layout.widget_v3)
        val date = shadow.createWidget(DateWidget::class.java, R.layout.widget_v3)
        Thread.sleep(1500)   // (the app's own update after the settings above is done first)

        // The Date widget says its date: Wednesday, 24 Jumada al-Ula 1448, 4 November 2026.
        val dateSaid = said(Widgets.previewBuilt(app, WidgetKind.DATE, WidgetKind.DATE.defaults, 176, 84, moment)!!)!!
        assertTrue(dateSaid, dateSaid.startsWith("Wednesday, ") && dateSaid.contains("1448") && dateSaid.endsWith("4 November 2026"))
        assertTrue(dateSaid, !dateSaid.contains(" in ") && !dateSaid.contains(" at "))

        /** The picture the home screen shows for [id]: its kept views laid out at the kind's size. */
        fun shown(id: Int, kind: WidgetKind): android.graphics.Bitmap {
            val (w, h) = kind.previewDp
            val v = shadow.getViewFor(id)
            (v.parent as? android.view.ViewGroup)?.removeView(v)
            val frame = FrameLayout(app)
            frame.addView(v, FrameLayout.LayoutParams((w * d).toInt(), (h * d).toInt()))
            frame.findViewById<View>(R.id.widget_count_wheel)?.visibility = View.INVISIBLE
            frame.measure(View.MeasureSpec.makeMeasureSpec((w * d).toInt(), View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec((h * d).toInt(), View.MeasureSpec.EXACTLY))
            frame.layout(0, 0, (w * d).toInt(), (h * d).toInt())
            return android.graphics.Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), android.graphics.Bitmap.Config.ARGB_8888).also { frame.draw(android.graphics.Canvas(it)) }.also { frame.removeView(v) }
        }
        /** The picture a fresh update at [now] would hand over for the Date widget with its saved options. */
        suspend fun fresh(now: Instant): android.graphics.Bitmap = com.noor.app.widget.draw(app,
            Widgets.previewBuilt(app, WidgetKind.DATE, WidgetOptionsStore.load(app, date, WidgetKind.DATE), WidgetKind.DATE.previewDp.first, WidgetKind.DATE.previewDp.second, now)!!, WidgetKind.DATE.previewDp)

        // A plain background for the Date widget (the sky of the moment changes with the Sun, and is redrawn for it).
        WidgetOptionsStore.save(app, date, WidgetKind.DATE.defaults.copy(background = WidgetBackground.DARK, layout = com.noor.app.widget.WidgetLayout.COMPACT))
        Thread.sleep(600)

        // (The simulated home screen applies an update to the views it holds. A mark put on them, where a screen reader's
        // words are, is still there after an update only if nothing was handed over.)
        fun mark(id: Int) { shadow.getViewFor(id).contentDescription = "as handed before" }
        fun kept(id: Int) = shadow.getViewFor(id).contentDescription?.toString() == "as handed before"

        // The first update hands both over. (Once the app's own updates after the settings above are done: they came
        // late on a loaded PC and took the hand-over first.)
        Widgets.quiet()
        Widgets.again(intArrayOf(next, date))
        Widgets.refresh(app, moment)
        assertEquals(2, Widgets.lastHanded); assertEquals(0, Widgets.lastKept)
        mark(next); mark(date)

        // The same moment again (an update asked for twice): neither is handed over; the home screen keeps its views.
        Widgets.refresh(app, moment)
        assertEquals(0, Widgets.lastHanded); assertEquals(2, Widgets.lastKept)
        assertTrue(kept(next)); assertTrue(kept(date))

        // A minute on: the countdown's minute has changed, the date has not. One handed over, one kept, three minutes
        // running; and what the home screen kept for the Date widget is, pixel for pixel, what a fresh update makes.
        for (k in 1..3) {
            moment = at(4, 14, 10 + k, 1)
            Widgets.refresh(app, moment)
            assertEquals("minute $k: the countdown is handed over", 1, Widgets.lastHanded)
            assertEquals("minute $k: the date is kept", 1, Widgets.lastKept)
            assertTrue("minute $k: the home screen was handed the countdown", !kept(next))
            assertTrue("minute $k: and nothing for the date", kept(date))
            mark(next)
        }
        assertTrue("the date kept is the date a fresh update draws", shown(date, WidgetKind.DATE).sameAs(fresh(moment)))

        // One widget's options change (its accent, as the editor saves it): that one is handed over, the other kept.
        WidgetOptionsStore.save(app, date, WidgetOptionsStore.load(app, date, WidgetKind.DATE).copy(background = WidgetBackground.LIGHT))
        Widgets.refresh(app, moment)
        assertEquals(1, Widgets.lastHanded); assertEquals(1, Widgets.lastKept)
        assertTrue(shown(date, WidgetKind.DATE).sameAs(fresh(moment)))
        // A change that no pixel shows (where a tap leads) is handed over all the same.
        WidgetOptionsStore.save(app, date, WidgetOptionsStore.load(app, date, WidgetKind.DATE).copy(tap = WidgetTap.QIBLA))
        Widgets.refresh(app, moment)
        assertEquals(1, Widgets.lastHanded)
        // The system asks for the widget (its own update, a new size): handed over whatever it holds.
        Widgets.refresh(app, moment)
        assertEquals(0, Widgets.lastHanded)
        Widgets.again(intArrayOf(date))
        Widgets.refresh(app, moment)
        assertEquals(1, Widgets.lastHanded); assertEquals(1, Widgets.lastKept)

        // Midnight: the new day's date is handed over.
        moment = at(4, 23, 59, 1); Widgets.refresh(app, moment)
        moment = at(5, 0, 0, 1); Widgets.refresh(app, moment)
        assertEquals(2, Widgets.lastHanded)
        assertTrue(shown(date, WidgetKind.DATE).sameAs(fresh(moment)))

        // As until 0.32 (every update handed over), for comparison: the same pictures.
        Widgets.keepSame = false
        Widgets.refresh(app, moment)
        assertEquals(2, Widgets.lastHanded)
        assertTrue(shown(date, WidgetKind.DATE).sameAs(fresh(moment)))
        Widgets.keepSame = true

        // A removed widget is forgotten: one with its id is handed over afresh.
        Widgets.forget(intArrayOf(date))
        Widgets.refresh(app, moment)
        assertEquals(1, Widgets.lastHanded)

        // A home screen whose list of sizes holds nothing of use (noughts): the sizes it reports otherwise are used.
        manager.updateAppWidgetOptions(next, Bundle().apply {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(0f, 0f)))
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 180); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 110)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 300); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 90)
        })
        assertEquals(listOf(180 to 110, 300 to 90), Widgets.sizesDp(manager, next, WidgetKind.NEXT))
        // (Android adds a widget's new options to those it has: the four sizes are put back to nought.)
        manager.updateAppWidgetOptions(next, Bundle().apply {
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(0f, 0f)))
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 0); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 0)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 0); putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 0)
        })
        assertEquals(listOf(WidgetKind.NEXT.previewDp), Widgets.sizesDp(manager, next, WidgetKind.NEXT))
        Thread.sleep(600)
    }

    @After fun restore() {
        Widgets.clock = Instant::now
        Widgets.wheelSupported = { android.os.Build.VERSION.SDK_INT >= 31 }
        Widgets.sizeMaps = { true }
        Widgets.inProcess = true
        Widgets.keepSame = true
    }
}
