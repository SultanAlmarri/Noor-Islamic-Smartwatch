package com.noor.app

import android.appwidget.AppWidgetManager
import android.os.Bundle
import android.util.SizeF
import android.widget.RemoteViews
import com.noor.app.data.LocationMode
import com.noor.app.widget.TodayWidget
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
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadows.ShadowAppWidgetManager

/**
 * (Night hunt, 25 December 2026) Android refuses a widget's update whose pictures take more than 6 bytes for each pixel of
 * the screen, and it measures the screen once, as the phone starts (AppWidgetServiceImpl): a foldable started folded, or
 * a Samsung whose screen resolution is raised afterwards, has a limit made for the smaller screen. Minhad counted from
 * the screen as it is now, so a large widget there was refused at every update and stood still. Refused, the update is
 * now made again with fewer sizes until it is taken.
 *
 * Software (Robolectric) with Android's own rule put into its widget manager. One test method (DataStore allows one
 * instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w690dp-h840dp-420dpi", shadows = [WidgetsTooLargeTest.StartedFolded::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetsTooLargeTest {
    /** Android's widget service on a foldable started folded: its limit is the cover screen's. */
    @Implements(AppWidgetManager::class)
    class StartedFolded : ShadowAppWidgetManager() {
        @Implementation public override fun updateAppWidget(appWidgetId: Int, views: RemoteViews) {
            val used = (memory.invoke(views) as Number).toLong()
            if (used > LIMIT) { refused += used; throw IllegalArgumentException("RemoteViews for widget update exceeds maximum bitmap memory usage (used: $used, max: $LIMIT)") }
            taken[appWidgetId] = used
            super.updateAppWidget(appWidgetId, views)
        }
    }

    @After fun restore() { Widgets.inProcess = true }

    @Test fun aRefusedUpdateIsMadeAgainWithFewerSizes() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        Widgets.inProcess = false
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val manager = AppWidgetManager.getInstance(app)
        val id = shadowOf(manager).createWidget(TodayWidget::class.java, R.layout.widget_v3)
        // What a foldable's home screen lists: the widget folded and unfolded, upright and on its side.
        manager.updateAppWidgetOptions(id, Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, 340); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, 620)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, 190); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, 400)
            putParcelableArrayList(AppWidgetManager.OPTION_APPWIDGET_SIZES, arrayListOf(SizeF(610f, 400f), SizeF(620f, 330f), SizeF(340f, 390f), SizeF(600f, 190f)))
        })
        Widgets.quiet()
        taken.clear(); refused.clear()
        Widgets.again(intArrayOf(id))
        Widgets.refresh(app)
        assertNotNull("refused (${refused.map { it / 1024 }} KB, Android takes ${LIMIT / 1024} KB) and left at that: the widget stands still", taken[id])
        // And the next update is right at once.
        taken.clear(); refused.clear()
        Widgets.again(intArrayOf(id))
        Widgets.refresh(app)
        assertTrue("the next update was refused again: $refused", refused.isEmpty())
        assertNotNull(taken[id])
    }

    companion object {
        /** A Galaxy Z Fold's cover screen, 904 by 2316 pixels. */
        const val LIMIT = 6L * 904 * 2316
        val memory: java.lang.reflect.Method = RemoteViews::class.java.getDeclaredMethod("estimateMemoryUsage").apply { isAccessible = true }
        val taken = HashMap<Int, Long>()
        val refused = ArrayList<Long>()
    }
}
