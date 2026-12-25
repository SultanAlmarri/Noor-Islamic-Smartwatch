package com.noor.app

import android.app.LocaleManager
import android.content.ComponentName
import android.content.Context
import android.content.pm.PackageManager
import android.os.LocaleList
import android.os.Looper
import androidx.appcompat.app.AppCompatDelegate
import androidx.appcompat.app.AppLocalesMetadataHolderService
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.Lifecycle
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.Language
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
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

/** AppCompat's mark for "handed over to Android", which [com.noor.app.util.keepLanguageAtFirstStart] sets as well. */
private fun marked() = app.packageManager.getComponentEnabledSetting(ComponentName(app, AppLocalesMetadataHolderService::class.java)) ==
    PackageManager.COMPONENT_ENABLED_STATE_ENABLED

/** Minhad opened, and what it does on coming to the front done. ([this] holds the screen's own clock, which else never rests here.) */
private fun ComposeTestRule.openOnce() {
    com.noor.app.sky.RealSky.forceOff = true
    com.noor.app.ui.today.SkyCompute.synchronous = true
    ActivityScenario.launch(MainActivity::class.java).use { s ->
        s.moveToState(Lifecycle.State.RESUMED)
        repeat(40) { shadowOf(Looper.getMainLooper()).idle(); mainClock.advanceTimeBy(100); Thread.sleep(10) }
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
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi", shadows = [ArabicFromTheStart::class])
class FirstStartLanguageTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theLanguageAndroidHoldsIsKept() {
        choose(Language.ARABIC)
        appCompatsFirstStep(); rule.openOnce()
        assertEquals("the first start: what Android holds, and the user's choice", "ar" to Language.ARABIC, ArabicFromTheStart.held.toLanguageTags() to chosen())
        // An update: Android keeps what it holds and which parts of the app are on; the process begins anew.
        appCompatsFirstStep(); rule.openOnce()
        assertEquals("after an update", "ar" to Language.ARABIC, ArabicFromTheStart.held.toLanguageTags() to chosen())
    }
}

/**
 * From Android 12 to 13: what AppCompat kept itself is handed to Android, as before. And the mark is still AppCompat's own:
 * its step sets it (its name), and leaves Android's list alone once it is set (its meaning). An AppCompat that marks this
 * another way fails here, and [com.noor.app.util.keepLanguageAtFirstStart] must follow it.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi", shadows = [NothingYet::class])
class LanguageToAndroid13Test {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theStoredLanguageIsHandedOver() {
        choose(Language.ARABIC); storedByAppCompat("ar")
        assertFalse("Android holds no language: Minhad leaves the mark to AppCompat", marked())
        appCompatsFirstStep()
        assertTrue("AppCompat's step sets the mark Minhad sets", marked())
        rule.openOnce()
        assertEquals("ar" to Language.ARABIC, NothingYet.held.toLanguageTags() to chosen())
        // The mark set: the step does nothing more, whatever Android holds and whatever AppCompat had stored.
        NothingYet.held = LocaleList.getEmptyLocaleList()
        appCompatsFirstStep()
        assertEquals("with the mark set AppCompat writes nothing", "", NothingYet.held.toLanguageTags())
    }
}

/** Android 12: AppCompat's own file is all there is, and it is read before the first window. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [31], qualifiers = "w412dp-h915dp-xxhdpi")
class LanguageOnAndroid12Test {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun theStoredLanguageIsKept() {
        choose(Language.ARABIC); storedByAppCompat("ar")
        rule.openOnce()
        assertEquals("ar" to Language.ARABIC, AppCompatDelegate.getApplicationLocales().toLanguageTags() to chosen())
    }
}
