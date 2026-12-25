package com.noor.app

import android.appwidget.AppWidgetManager
import com.noor.app.widget.NextPrayerWidget
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/**
 * (Night hunt, 25 December 2026) A home screen restored from a backup on a new phone. Android asks an app to say when a
 * widget of its own is restored (AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED, Android 11 and later); until then a
 * home screen shows a widget with a settings page as unfinished, to be tapped and set up again. Minhad brought each
 * widget's options over to its new number and did not say so.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WidgetsRestoredTest {
    @Test fun aRestoredWidgetIsSaidToBeReady() {
        val app = RuntimeEnvironment.getApplication()
        val manager = AppWidgetManager.getInstance(app)
        val next = shadowOf(manager).createWidget(NextPrayerWidget::class.java, R.layout.widget_v3)
        val other = shadowOf(manager).createWidget(NextPrayerWidget::class.java, R.layout.widget_v3)
        fun ready(id: Int) = manager.getAppWidgetOptions(id).getBoolean(AppWidgetManager.OPTION_APPWIDGET_RESTORE_COMPLETED)
        assertTrue(!ready(next) && !ready(other))
        NextPrayerWidget().onRestored(app, intArrayOf(41, 42), intArrayOf(next, other))
        assertTrue("restored, and the home screen is not told", ready(next) && ready(other))
    }
}
