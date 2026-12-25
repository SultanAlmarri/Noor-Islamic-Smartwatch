package com.noor.app

import android.app.LocaleManager
import android.content.Context
import android.os.LocaleList
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.Language
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements

/** Android's own record of each app's language (13 and newer): already "ar" when Minhad's process begins, as after a move to a new phone. */
@Implements(value = LocaleManager::class, minSdk = 33)
class ArabicFromTheStart {
    @Implementation fun getApplicationLocales(packageName: String): LocaleList = held
    @Implementation fun setApplicationLocales(packageName: String, locales: LocaleList) { held = locales }
    @Implementation(minSdk = 34) fun setApplicationLocales(packageName: String, locales: LocaleList, fromDelegate: Boolean) { held = locales }
    companion object { @Volatile var held: LocaleList = LocaleList.forLanguageTags("ar") }
}

/** The same record, with nothing in it: a phone that has just gone from Android 12 to 13. */
@Implements(value = LocaleManager::class, minSdk = 33)
class NothingYet {
    @Implementation fun getApplicationLocales(packageName: String): LocaleList = held
    @Implementation fun setApplicationLocales(packageName: String, locales: LocaleList) { held = locales }
    @Implementation(minSdk = 34) fun setApplicationLocales(packageName: String, locales: LocaleList, fromDelegate: Boolean) { held = locales }
    companion object { @Volatile var held: LocaleList = LocaleList.getEmptyLocaleList() }
}

private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
private fun chosen(): Language = runBlocking { app.container.settings.current().language }
private fun choose(l: Language) = runBlocking { app.container.settings.setLanguage(l) }

/**
 * AppCompat's own first step on Android 13 and newer. On a phone a worker runs it while the first window is still being
 * made; here the two could meet in either order, so it is run before the window.
 */
private fun appCompatsFirstStep() {
    AppCompatDelegate::class.java.getDeclaredMethod("syncLocalesToFramework", Context::class.java).apply { isAccessible = true }.invoke(null, app)
}

/** Minhad opened, and what it does on coming to the front done. */
private fun openOnce() {
    ActivityScenario.launch(MainActivity::class.java).use { s ->
        s.moveToState(Lifecycle.State.RESUMED)
        repeat(60) { shadowOf(Looper.getMainLooper()).idle(); Thread.sleep(10) }
    }
}

/** What AppCompat keeps itself up to Android 12 (its own file, its own names). */
private fun storedByAppCompat(tag: String) {
    app.openFileOutput("androidx.appcompat.app.AppCompatDelegate.application_locales_record_file", Context.MODE_PRIVATE).use {
        it.write("<?xml version='1.0' encoding='UTF-8' standalone='yes' ?><locales application_locales=\"$tag\" />".toByteArray())
    }
}

/**
 * (Journeys, 25 December 2026, seen on the emulator) The app's language was lost at the first start after an install:
 * Android held "ar" for Minhad, AppCompat (1.7.0) wrote its own empty list over it, and Minhad then stored "the phone's
 * language" as the user's choice. On a new phone Android brings both along before Minhad is first opened.
 * One test method in each class: DataStore is one instance per process.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [ArabicFromTheStart::class])
class FirstStartLanguageTest {
    @Test fun theLanguageAndroidHoldsIsKept() {
        choose(Language.ARABIC)
        appCompatsFirstStep(); openOnce()
        assertEquals("the first start: what Android holds, and the user's choice", "ar" to Language.ARABIC, ArabicFromTheStart.held.toLanguageTags() to chosen())
        // An update: Android keeps what it holds and which parts of the app are on; the process begins anew.
        appCompatsFirstStep(); openOnce()
        assertEquals("after an update", "ar" to Language.ARABIC, ArabicFromTheStart.held.toLanguageTags() to chosen())
    }
}

/** From Android 12 to 13: what AppCompat kept itself is handed to Android, as before. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], shadows = [NothingYet::class])
class LanguageToAndroid13Test {
    @Test fun theStoredLanguageIsHandedOver() {
        choose(Language.ARABIC); storedByAppCompat("ar")
        appCompatsFirstStep(); openOnce()
        assertEquals("ar" to Language.ARABIC, NothingYet.held.toLanguageTags() to chosen())
    }
}

/** Android 12: AppCompat's own file is all there is, and it is read before the first window. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [31])
class LanguageOnAndroid12Test {
    @Test fun theStoredLanguageIsKept() {
        choose(Language.ARABIC); storedByAppCompat("ar")
        openOnce()
        assertEquals("ar" to Language.ARABIC, AppCompatDelegate.getApplicationLocales().toLanguageTags() to chosen())
    }
}
