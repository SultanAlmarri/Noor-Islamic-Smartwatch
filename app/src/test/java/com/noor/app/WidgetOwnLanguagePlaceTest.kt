package com.noor.app

import android.content.Intent
import android.location.Address
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.KnownLocation
import com.noor.app.data.LocationMode
import com.noor.app.widget.Built
import com.noor.app.widget.WidgetConfigActivity
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetOptionsStore
import com.noor.app.widget.Widgets
import com.noor.app.widget.editor.EditorTab
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

/**
 * (Night hunt, 25 December 2026) A widget given a language of its own names the place in it: the place was named for the
 * app's language (and English and Arabic) only, so its name in the widget's is asked for as the language is chosen, as
 * when the app's own language changes; a name already known is not asked for again. A stand-in for Android's geocoder.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetOwnLanguagePlaceTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun thePlaceIsNamedInTheWidgetsLanguage() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        val asked = java.util.concurrent.ConcurrentLinkedQueue<String>()
        app.container.location.geocoderForTest = { _, l ->
            asked += l.language
            Address(l).apply { subLocality = if (l.language == "ru") "Аль-Барша" else "Al Barsha"; locality = if (l.language == "ru") "Дубай" else "Dubai"; countryCode = "AE" }
        }
        runBlocking {
            repo.setOnboardingDone(); repo.setLocationMode(LocationMode.AUTO)
            repo.saveLocation(KnownLocation(GeoPoint(25.1135, 55.1990), "Asia/Dubai", "Al Barsha", "AE", "AE-DU", System.currentTimeMillis(), "البرشاء", "Dubai", "دبي", precise = true))
        }
        fun settle() { repeat(12) { shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(50)); rule.waitForIdle(); Thread.sleep(20) } }
        val page = Intent(app, WidgetConfigActivity::class.java).putExtra(WidgetConfigActivity.EXTRA_DEFAULTS_KIND, WidgetKind.SKY.name)
        ActivityScenario.launch<WidgetConfigActivity>(page).use {
            settle()
            rule.onAllNodes(hasText(app.getString(EditorTab.MORE.title)) and hasClickAction()).onFirst().performClick(); settle()
            val row = hasAnyAncestor(hasTestTag("wc:LANGUAGE"))
            rule.onAllNodes(row and hasClickAction(), useUnmergedTree = true).onFirst().performClick(); settle()
            fun choose(name: String) { rule.onNode(row and hasText(name) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).performScrollTo().performClick(); settle() }
            choose("Русский")
            assertEquals("RUSSIAN", WidgetOptionsStore.defaults(app, WidgetKind.SKY).language.name)
            val end = System.nanoTime() + 15_000_000_000L
            fun named() = runBlocking { repo.current() }.lastLocation!!.names["ru"]?.name
            while (named() == null && System.nanoTime() < end) settle()
            assertEquals("Аль-Барша", named())
            var built: Built? = null
            runBlocking { Widgets.previewBuilt(app, WidgetKind.SKY, WidgetOptionsStore.defaults(app, WidgetKind.SKY), 360, 176) { built = it } }
            val place = built!!.design.drawn.first { "place" in it.role }.text
            assertTrue(place, place.startsWith("Аль-Барша") && place.none { it in 'A'..'z' })
            // English is known, and so is Russian now: nothing more is asked.
            val before = asked.size
            choose("English"); choose("Русский")
            assertEquals("asked again: $asked", before, asked.size)
        }
    }
}
