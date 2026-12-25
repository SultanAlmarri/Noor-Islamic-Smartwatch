package com.noor.app

import android.app.LocaleManager
import android.appwidget.AppWidgetManager
import android.content.BroadcastReceiver
import android.content.Intent
import android.location.Address
import android.os.LocaleList
import com.noor.app.data.KnownLocation
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.WearSync
import com.noor.app.notify.StatusNotification
import com.noor.app.notify.StatusRefreshReceiver
import com.noor.app.widget.TodayWidget
import com.noor.app.widget.WidgetRefreshReceiver
import com.noor.app.widget.Widgets
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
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
 * "As the phone", chosen there, is an empty list, and arrives as that. A change of the phone's own language (the same
 * message, without a list) never touches a language chosen in Minhad. Both receivers get each message at the same time: it
 * is followed once.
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
        val asked = java.util.concurrent.ConcurrentLinkedQueue<String>()
        app.container.location.geocoderForTest = { _, l ->
            asked += l.language
            Address(l).apply { subLocality = if (l.language == "ru") "Аль-Барша" else "Al Barsha"; locality = if (l.language == "ru") "Дубай" else "Dubai"; countryCode = "AE" }
        }
        repo.saveLocation(KnownLocation(GeoPoint(25.1135, 55.1990), "Asia/Dubai", "Al Barsha", "AE", "AE-DU", now.toEpochMilli(), "البرشاء", "Dubai", "دبي", precise = true))
        val spoken = java.util.concurrent.CopyOnWriteArrayList<Language>()
        // (The settings are handed out a moment after they are written: listened to at once, the first word was now and then the
        // language before English, "as the phone". The list below begins where the test does.)
        repo.settings.first { it.language == Language.ENGLISH }
        val listening = launch(Dispatchers.Default) { repo.settings.map { it.language }.distinctUntilChanged().collect { spoken += it } }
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

        /** [tags] chosen on Android's page ("": as the phone), and what Android sends then. */
        suspend fun chosen(tags: String) {
            AndroidsRecord.held = LocaleList.forLanguageTags(tags)
            told(Intent(Intent.ACTION_LOCALE_CHANGED).setPackage(app.packageName)
                .putExtra(Intent.EXTRA_PACKAGE_NAME, app.packageName).putExtra(Intent.EXTRA_LOCALE_LIST, LocaleList.forLanguageTags(tags)))
        }
        chosen("ar")
        val (w, n) = words()
        assertTrue("the widget after the language was changed in Android: $w", arabic.containsMatchIn(w) && !latin.containsMatchIn(w))
        assertTrue("the notification after the language was changed in Android: $n", arabic.containsMatchIn(n) && !latin.containsMatchIn(n))

        // The phone's language alone, Android holding none for Minhad (as before the first start on Android 13): Minhad's stays.
        AndroidsRecord.held = LocaleList.getEmptyLocaleList()
        told(Intent(Intent.ACTION_LOCALE_CHANGED))
        words().let { (a, b) -> assertTrue("the language chosen in Minhad was lost: $a | $b", !latin.containsMatchIn(a) && !latin.containsMatchIn(b)) }
        assertEquals(Language.ARABIC, repo.current().language)

        // "As the phone" (which speaks English here): an empty list.
        chosen("")
        assertEquals("as the phone", Language.SYSTEM, repo.current().language)
        words().let { (a, b) -> assertTrue("as the phone: $a | $b", !arabic.containsMatchIn(a) && !arabic.containsMatchIn(b)) }

        // The saved place is named in the new language, asked for once; the watch's own message says the language too.
        asked.clear()
        chosen("ru")
        val end = System.nanoTime() + 15_000_000_000L
        while (repo.current().lastLocation!!.names["ru"] == null && System.nanoTime() < end) delay(50)
        assertEquals("Аль-Барша", repo.current().lastLocation!!.names["ru"]?.name)
        assertEquals("asked for the place's name", listOf("ru"), asked.toList())
        assertEquals("ru", WearSync.configFor(repo.current(), 0L, app.container.timetables)!!.language)
        assertEquals("each followed once, and nothing in between", listOf(Language.ENGLISH, Language.ARABIC, Language.SYSTEM, Language.RUSSIAN), spoken.toList())
        listening.cancel()
    }
}
