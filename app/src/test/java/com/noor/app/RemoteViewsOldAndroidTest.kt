package com.noor.app

import android.app.Notification
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.RemoteViews
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.WearSync
import com.noor.app.notify.StatusNotification
import com.noor.app.util.Formatter
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33 code review) The notification's and the widgets' RemoteViews applied on the Android versions Minhad installs on
 * (minSdk 26) as well as 12. Android applies a RemoteViews action that calls a view's method by name only where that
 * method is marked remotable on that version; otherwise the notification is refused ("Bad notification posted ... can't
 * use method with RemoteViews"), Android removes it and stops the app, or the widget reads "Can't load widget". 0.33's
 * notify work called View.setMinimumWidth, remotable only from Android 12: on Android 8 to 11 every rebuild of the
 * notification would have stopped Minhad. Every other test runs at sdk 34, where it is remotable, so none could see it.
 *
 * Here the notification (Minhad's own collapsed and expanded views, its countdown drawn by Minhad and ticked by Android's
 * Chronometer, the decorated template Android wraps them in) and every widget kind are built and APPLIED to a real parent,
 * then re-applied as the shade and the launcher do on an update, on Android 8.0, 9, 10, 11 and 12. Robolectric runs
 * Android's own RemoteViews code of each version, which makes that check; a canary (setMinimumWidth itself) proves it does.
 * One class per Android version, one test method each (DataStore allows one instance per process; app/build.gradle.kts
 * forks a process per class).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [26])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class RemoteViewsOldAndroidTest : RemoteViewsOnAndroid()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [28])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class RemoteViewsOldAndroid28Test : RemoteViewsOnAndroid()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class RemoteViewsOldAndroid29Test : RemoteViewsOnAndroid()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [30])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class RemoteViewsOldAndroid30Test : RemoteViewsOnAndroid()

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class RemoteViewsOldAndroid31Test : RemoteViewsOnAndroid()

/** The check itself, run by each class above on its Android version. */
abstract class RemoteViewsOnAndroid {
    private fun applyAndReapply(ctx: android.content.Context, label: String, rv: RemoteViews?, again: RemoteViews? = rv) {
        if (rv == null) return
        val parent = FrameLayout(ctx)
        val v = try { rv.apply(ctx, parent) } catch (e: Throwable) { throw AssertionError("$label: Android ${android.os.Build.VERSION.SDK_INT} refused to apply it: $e", e) }
        try { again?.reapply(ctx, v) } catch (e: Throwable) { throw AssertionError("$label: Android ${android.os.Build.VERSION.SDK_INT} refused to re-apply it: $e", e) }
        v.measure(View.MeasureSpec.makeMeasureSpec(1000, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        assertTrue("$label: laid out", v is ViewGroup || v.measuredHeight >= 0)
    }

    @Test fun appliesOnEveryAndroidMinhadInstallsOn() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val sdk = android.os.Build.VERSION.SDK_INT
        // The canary: what 0.33 first did (View.setMinimumWidth through RemoteViews) is refused before Android 12, so this
        // test can see such a call; and the boxes' minimum height is 0, so setting it to 0 (the fix) changes nothing.
        run {
            val bad = RemoteViews(app.packageName, R.layout.notification_status).apply { setInt(R.id.status_prayer_box, "setMinimumWidth", 0) }
            val refused = runCatching { bad.apply(app, FrameLayout(app)) }.exceptionOrNull()
            if (sdk < 31) assertTrue("Android $sdk: setMinimumWidth through RemoteViews must be refused (the canary)", refused != null && "can't use method" in refused.toString())
            else assertTrue("Android $sdk: setMinimumWidth applies from Android 12: $refused", refused == null)
            val plain = RemoteViews(app.packageName, R.layout.notification_status).apply(app, FrameLayout(app))
            for (id in listOf(R.id.status_prayer_box, R.id.status_count_box, R.id.status_line_box)) assertEquals(0, plain.findViewById<View>(id).minimumHeight)
            val big = RemoteViews(app.packageName, R.layout.notification_status_big).apply(app, FrameLayout(app))
            for (id in listOf(R.id.status_prayer_box, R.id.status_count_box)) assertEquals(0, big.findViewById<View>(id).minimumHeight)
        }
        val base = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb", statusNotification = true)
        val config = WearSync.configFor(base, 0L, app.container.timetables)!!
        val dubai = ZoneId.of("Asia/Dubai")
        val now = ZonedDateTime.of(2026, 11, 4, 16, 0, 0, 0, dubai).toInstant()
        var notifications = 0
        for (arabic in listOf(false, true)) {
            val f = Formatter(arabic, base.numerals, base.timeFormat)
            val c = StatusNotification.content(config, base, now, arabic)
            val ctx = StatusNotification.inLanguage(app, if (arabic) "ar" else "en")
            // Drawn by Minhad (the path of the service and the ticker) and ticked by Android's Chronometer; with seconds
            // and to the minute.
            for (drawn in listOf<Formatter?>(f, null)) for (seconds in listOf(true, false)) {
                val n = StatusNotification.build(ctx, app, c, now, drawn, seconds)
                val next = StatusNotification.build(ctx, app, c, now.plusSeconds(1), drawn, seconds)
                val label = "notification ${if (arabic) "ar" else "en"} ${if (drawn == null) "chronometer" else "drawn"} ${if (seconds) "seconds" else "minutes"}"
                applyAndReapply(ctx, "$label collapsed", n.contentView, next.contentView)
                applyAndReapply(ctx, "$label expanded", n.bigContentView, next.bigContentView)
                // The template Android wraps them in, as the shade builds it from the notification.
                val b = Notification.Builder.recoverBuilder(ctx, n)
                applyAndReapply(ctx, "$label decorated collapsed", b.createContentView())
                applyAndReapply(ctx, "$label decorated expanded", b.createBigContentView())
                notifications++
            }
        }
        // Every widget kind with its defaults (the seconds on), at its base size.
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        var widgets = 0
        for (kind in WidgetKind.values()) {
            val views = Widgets.preview(app, kind, kind.defaults, 176, 176, now) ?: continue
            val again = Widgets.preview(app, kind, kind.defaults, 176, 176, now.plusSeconds(60))
            applyAndReapply(app, "widget $kind", views, again)
            // As the home screen asks for it: several sizes (one RemoteViews per size from Android 12, the first alone before).
            applyAndReapply(app, "widget $kind sized", Widgets.previewSized(app, kind, kind.defaults, listOf(176 to 176, 360 to 176), now))
            widgets++
        }
        println("Android $sdk: $notifications notifications (8 views each) and $widgets widgets applied and re-applied")
        assertTrue(widgets > 0)
    }
}
