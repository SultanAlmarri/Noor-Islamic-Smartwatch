package com.noor.app.ui.adhan

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.noor.alerts.SoundLibrary
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (Night hunt, 25 December 2026) The sound library on an Urdu phone read "Licensed recording · Fajr · 4:09" and "A house
 * sparrow, Crimea": the library's own words were in English and Arabic only. No Latin letter stands on the page or on an
 * effect's sheet above its credit (the recordist's name, the licence and the addresses stay as the licences give them).
 * One test method: DataStore allows one instance in a process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "ur-ldrtl-w360dp-h2400dp-hdpi")
class SoundLibraryWordsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val latin = Regex("[A-Za-z]")

    @Test fun theLibrarySpeaksTheScreensLanguage() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        rule.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) { NoorBackground { SoundLibraryScreen(PaddingValues(), {}) } }
            }
        }
        fun settle() {
            for (i in 0 until 40) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun texts() = rule.onAllNodes(SemanticsMatcher("text") { it.config.contains(SemanticsProperties.Text) }, useUnmergedTree = true)
            .fetchSemanticsNodes().flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }
        settle()
        val page = texts()
        assertTrue("the page is there: $page", page.size > 25)
        val wrong = page.filter { latin.containsMatchIn(it) }.toMutableList()

        // An effect's sheet: its description too, down to the credit's heading.
        val sparrow = app.createConfigurationContext(Configuration(app.resources.configuration)).getString(com.noor.alerts.R.string.noor_sound_sparrow)
        rule.onAllNodes(hasText(sparrow)).onFirst().performClick(); settle()
        val sheet = texts().drop(page.size)
        val credit = sheet.indexOf(app.getString(R.string.lib_credit_title))
        assertTrue("the sheet is open: $sheet", credit > 2)
        wrong += sheet.take(credit).filter { latin.containsMatchIn(it) }
        assertEquals("Latin letters on the Urdu library", emptyList<String>(), wrong)

        // Every sound in every language: its own words, never the library's English; in English and Arabic exactly the library's.
        val lib = SoundLibrary.get(app)
        for (tag in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
            for (e in lib.entries) {
                val place = SoundTitles.place(ctx, e, tag == "ar"); val note = SoundTitles.note(ctx, e, tag == "ar")
                when (tag) {
                    "en" -> { assertEquals(e.placeEn, place); assertEquals(e.noteEn, note) }
                    "ar" -> { assertEquals(e.placeAr, place); assertEquals(e.noteAr, note) }
                    // (The reciter's name is the same name in every language written in Latin letters.)
                    else -> {
                        assertEquals("$tag ${e.id}", e.placeEn == null, place == null); assertEquals("$tag ${e.id}", e.noteEn == null, note == null)
                        if (!e.id.startsWith("adhan.dubai")) assertTrue("$tag ${e.id}: \"$place\" is English", place != e.placeEn)
                        if (note != null) assertTrue("$tag ${e.id}: \"$note\" is English", note != e.noteEn)
                    }
                }
            }
        }
    }
}
