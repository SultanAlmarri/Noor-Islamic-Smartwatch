package com.noor.app

import android.app.LocaleManager
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Intent
import android.os.LocaleList
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.notify.StatusNotification
import com.noor.app.notify.StatusRefreshReceiver
import com.noor.app.widget.TodayWidget
import com.noor.app.widget.WidgetRefreshReceiver
import com.noor.app.widget.Widgets
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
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
import java.time.Instant

/** Android's own record of Minhad's language (13 and newer), as its "App languages" page writes it. */
@Implements(value = LocaleManager::class, minSdk = 33)
class AndroidsRecord {
    @Implementation fun getApplicationLocales(packageName: String): LocaleList = held
    @Implementation fun setApplicationLocales(packageName: String, locales: LocaleList) { held = locales }
    @Implementation(minSdk = 34) fun setApplicationLocales(packageName: String, locales: LocaleList, fromDelegate: Boolean) { held = locales }
    companion object { @Volatile var held: LocaleList = LocaleList.getEmptyLocaleList() }
}

/**
 * (25 December 2026) Minhad's language chosen on Android's own page ("App languages", Android 13 and newer), Minhad not
 * opened since. Android tells the app at once: LOCALE_CHANGED to its package, with the new list (Android 14's
 * LocaleManagerService, notifyAppWhoseLocaleChanged). The widgets and the notification were rebuilt then, but in the
 * language Minhad's settings still held, which followed only when the app was next opened (MainActivity.onResume).
 *
 * And a change of the phone's language alone (the same message, without a list) never touches a language chosen in Minhad.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi", shadows = [AndroidsRecord::class])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LanguageChosenInAndroidTest {
    @After fun restore() {
        Widgets.clock = Instant::now; StatusNotification.clock = Instant::now; AndroidsRecord.held = LocaleList.getEmptyLocaleList()
    }

    @Test fun theWidgetsAndTheNotificationSpeakItAtOnce() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val now = Instant.parse("2026-12-25T06:00:10Z")
        Widgets.clock = { now }; StatusNotification.clock = { now }
        val repo = app.container.settings
        AndroidsRecord.held = LocaleList.forLanguageTags("en")
        repo.setLanguage(Language.ENGLISH)
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb"); repo.setStatusNotification(true)
        val id = shadowOf(AppWidgetManager.getInstance(app)).createWidget(TodayWidget::class.java, R.layout.widget_v3)

        suspend fun told(i: Intent) {
            for (r in listOf<BroadcastReceiver>(WidgetRefreshReceiver(), StatusRefreshReceiver())) r.onReceive(app, i)
            delay(1500); Widgets.quiet(); delay(300); Widgets.quiet()
        }
        fun words() = Widgets.builtFor(id)!!.design.drawn.joinToString(" ") { it.text } to
            StatusNotification.latest!!.extras.getCharSequence(android.app.Notification.EXTRA_TITLE).toString()
        val latin = Regex("[A-Za-z]"); val arabic = Regex("[\\u0621-\\u064A]")

        told(Intent(Intent.ACTION_LOCALE_CHANGED))
        words().let { (w, n) -> assertTrue("(the case asked for) $w | $n", latin.containsMatchIn(w) && latin.containsMatchIn(n)) }

        // Arabic chosen on Android's page: what Android sends then.
        AndroidsRecord.held = LocaleList.forLanguageTags("ar")
        told(Intent(Intent.ACTION_LOCALE_CHANGED).setPackage(app.packageName)
            .putExtra(Intent.EXTRA_PACKAGE_NAME, app.packageName).putExtra(Intent.EXTRA_LOCALE_LIST, LocaleList.forLanguageTags("ar")))
        val (w, n) = words()
        assertTrue("the widget after the language was changed in Android: $w", arabic.containsMatchIn(w) && !latin.containsMatchIn(w))
        assertTrue("the notification after the language was changed in Android: $n", arabic.containsMatchIn(n) && !latin.containsMatchIn(n))

        // The phone's language alone, Android holding none for Minhad (as before the first start on Android 13): Minhad's stays.
        AndroidsRecord.held = LocaleList.getEmptyLocaleList()
        told(Intent(Intent.ACTION_LOCALE_CHANGED))
        words().let { (a, b) -> assertTrue("the language chosen in Minhad was lost: $a | $b", !latin.containsMatchIn(a) && !latin.containsMatchIn(b)) }
    }
}
