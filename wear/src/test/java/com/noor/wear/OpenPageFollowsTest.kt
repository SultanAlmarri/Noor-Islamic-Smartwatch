package com.noor.wear

import android.content.Intent
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.lifecycle.ViewModelProvider
import androidx.test.core.app.ActivityScenario
import com.noor.prayer.GeoPoint
import com.noor.prayer.LocalSetup
import com.noor.prayer.SetupPlace
import com.noor.wear.data.PlayServices
import com.noor.wear.ui.Dest
import com.noor.wear.ui.MainActivity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (25 December 2026) A page that is open when the settings change (on the phone, or on the watch) shows the new ones. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi")
class OpenPageFollowsTest {
    @get:Rule val rule = createEmptyComposeRule()

    private val app get() = RuntimeEnvironment.getApplication() as NoorWearApp
    private val dubai = SetupPlace(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Dubai", "دبي", "AE", "AE-DU", fromGps = false)

    @Before fun start() {
        PlayServices.forget()
        // (AndroidX keeps the first test's Application for the view models of all, and the settings' store its file.)
        val factory = ViewModelProvider.AndroidViewModelFactory::class.java
        factory.declaredFields.filter { java.lang.reflect.Modifier.isStatic(it.modifiers) && it.type == factory }.forEach { it.isAccessible = true; it.set(null, null) }
        val store = Class.forName("com.noor.wear.data.ConfigRepositoryKt").getDeclaredField("store${'$'}delegate").apply { isAccessible = true }.get(null)!!
        store.javaClass.getDeclaredField("INSTANCE").apply { isAccessible = true }.set(store, null)
    }

    private fun words(): List<String> = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.Text), useUnmergedTree = true).fetchSemanticsNodes()
        .flatMap { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } }.filter { it.isNotBlank() }
    private fun waitFor(what: () -> Boolean): Boolean {
        val until = System.nanoTime() + 8_000_000_000L
        while (System.nanoTime() < until) { shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); if (what()) return true; Thread.sleep(30) }
        return false
    }

    /** Each page four times: whether an old text stayed was a matter of the moment. */
    @Test fun anOpenPageTakesTheNewLanguage() {
        val latin = Regex("[A-Za-z]"); val wrong = mutableListOf<String>(); var looked = 0
        for (page in listOf(Dest.HOME, Dest.QIBLA, Dest.TASBIH, Dest.CALENDAR, Dest.SETTINGS)) repeat(4) { n ->
            runBlocking { app.config.saveSetup(LocalSetup(dubai, language = "en")) }
            ActivityScenario.launch<MainActivity>(Intent(app, MainActivity::class.java).putExtra(MainActivity.EXTRA_DEST, page)).use {
                assertTrue("$page opens in English", waitFor { words().any { latin.containsMatchIn(it) } })
                runBlocking { app.config.updateSetup { it.copy(language = "ar") } }
                if (!waitFor { words().let { w -> w.isNotEmpty() && w.none { latin.containsMatchIn(it) } } }) wrong += "$page, time ${n + 1}: ${words().filter { latin.containsMatchIn(it) }}"
                looked++
            }
        }
        assertEquals("$looked pages\n" + wrong.joinToString("\n") + "\n", 0, wrong.size)
    }
}
