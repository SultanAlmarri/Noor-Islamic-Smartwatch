package com.noor.app.ui.settings

import android.content.res.Configuration
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performTextReplacement
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.design.RenderHarness
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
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
 * (26 December 2026, the owner: "go through the entire app and make it more intuitive") Settings' first page is understood
 * by its words, in every language, on a small phone with large text: each sign of the theme has its word (for a screen
 * reader, and shown at a touch); nothing there is called the phone's home screen; the vibration's row is not called what the alarms' is; no authority
 * stands there by its letters. And what was called otherwise until then is still found by that word.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h780dp-xhdpi")
class SettingsNamesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** What the scenery's row was called until 0.36, and the theme's three choices. */
    private val before = mapOf(
        "en" to listOf("Home screen", "System", "Day", "Night"), "ar" to listOf("الشاشة الرئيسية", "النظام", "نهاري", "ليلي"),
        "bn" to listOf("হোম স্ক্রিন", "সিস্টেম", "দিন", "রাত"), "de" to listOf("Startbildschirm", "System", "Tag", "Nacht"),
        "es" to listOf("Pantalla de inicio", "Sistema", "Día", "Noche"), "fr" to listOf("Écran d’accueil", "Système", "Jour", "Nuit"),
        "in" to listOf("Layar utama", "Sistem", "Siang", "Malam"), "ms" to listOf("Skrin utama", "Sistem", "Siang", "Malam"),
        "ru" to listOf("Главный экран", "Системная", "День", "Ночь"), "tr" to listOf("Ana ekran", "Sistem", "Gündüz", "Gece"),
        "ur" to listOf("ہوم اسکرین", "سسٹم", "دن", "رات"),
    )
    /** What "Vibration" and "Personal adjustments" were. */
    private val beforeToo = mapOf(
        "en" to listOf("Vibration", "Personal adjustments"), "ar" to listOf("الاهتزاز", "تعديلات شخصية"), "bn" to listOf("ভাইব্রেশন", "ব্যক্তিগত সমন্বয়"),
        "de" to listOf("Vibration", "Eigene Anpassungen"), "es" to listOf("Vibración", "Ajustes personales"), "fr" to listOf("Vibration", "Ajustements personnels"),
        "in" to listOf("Getaran", "Penyesuaian pribadi"), "ms" to listOf("Getaran", "Pelarasan peribadi"), "ru" to listOf("Вибрация", "Личные поправки"),
        "tr" to listOf("Titreşim", "Kişisel düzeltmeler"), "ur" to listOf("وائبریشن", "ذاتی ترمیم"),
    )

    /** Dark mode and night mode, as people call them. */
    private val night = mapOf(
        "en" to listOf("dark mode", "night mode"), "ar" to listOf("الوضع الداكن", "الوضع الليلي"), "bn" to listOf("ডার্ক মোড", "নাইট মোড"),
        "de" to listOf("Dunkelmodus", "Nachtmodus"), "es" to listOf("modo oscuro", "modo noche"), "fr" to listOf("mode sombre", "mode nuit"),
        "in" to listOf("mode gelap", "mode malam"), "ms" to listOf("mod gelap", "mod malam"), "ru" to listOf("тёмный режим", "ночной режим"),
        "tr" to listOf("karanlık mod", "gece modu"), "ur" to listOf("ڈارک موڈ", "نائٹ موڈ"),
    )
    private val wrong = mutableListOf<String>()

    private fun SemanticsNode.says() = config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }
    private fun texts() = rule.onAllNodes(SemanticsMatcher("a text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun settle() {
        repeat(4) { Shadows.shadowOf(Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }
        rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
    }

    @Test fun settingsIsUnderstoodByItsWords() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT; fontScale = 1.3f }
        val turn = mutableIntStateOf(0)
        h.screen = { pad -> key(turn.intValue) { SettingsScreen(pad, {}) } }
        h.start()
        for (tag in before.keys) {
            h.language = tag; turn.intValue++; settle()
            val c = rule.activity.createConfigurationContext(Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
            val home = before.getValue(tag)[0]
            val all = texts().mapNotNull { it.says() }
            if (all.size < 12) wrong += "$tag: only ${all.size} texts on the page"

            // The theme's three signs, each with its word.
            val signs = rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton)).fetchSemanticsNodes()
                .map { it.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString(" ") }
            if (signs != listOf(R.string.theme_system, R.string.theme_light, R.string.theme_dark).map(c::getString)) wrong += "$tag: the theme's signs say $signs"

            // The names on the page.
            if (home in all) wrong += "$tag: a row is called \"$home\", as the phone's own home screen"
            if (c.getString(R.string.alarm_vibration) in all) wrong += "$tag: a row is called \"${c.getString(R.string.alarm_vibration)}\", as the alarms' is"
            all.filter { "IACAD" in it }.forEach { wrong += "$tag: the letters of an authority on the first page: \"$it\"" }

            // By the old words all is found still.
            fun find(query: String, title: Int) {
                rule.onAllNodes(hasSetTextAction()).onFirst().performTextReplacement(query); settle()
                val found = rule.onAllNodes(hasText(c.getString(title)) and !hasSetTextAction(), useUnmergedTree = true).fetchSemanticsNodes()
                if (found.isEmpty()) wrong += "$tag: \"$query\" no longer finds \"${c.getString(title)}\""
            }
            find(home, R.string.scenery_title)
            for (w in before.getValue(tag).drop(1)) find(w, R.string.theme)
            find(beforeToo.getValue(tag)[0], R.string.vibration_setting)
            find(beforeToo.getValue(tag)[1], R.string.adjustments)
            find("IACAD", R.string.settings_calculation)
            for (w in night.getValue(tag)) find(w, R.string.theme)
        }
        assertEquals("Settings' names (${wrong.size}):\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
