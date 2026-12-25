package com.noor.app.ui.dua

import android.content.res.Configuration
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.PrayerProvider
import com.noor.app.design.RenderHarness
import com.noor.app.ui.today.DayCache
import com.noor.app.ui.today.TodayUi
import com.noor.prayer.Prayer
import com.noor.prayer.Schedule
import org.robolectric.Shadows
import java.io.File
import java.time.LocalDate
import java.util.Locale

/** A hunt, not a test: every page in the languages, its words cut short and its unnamed buttons listed in build/design/cut_words.txt. */
internal object CutWordsSweep {
    private val out = mutableListOf<String>()
    private val turn = mutableIntStateOf(0)

    fun run(rule: ComposeTestRule, h: RenderHarness, app: NoorApplication) {
        val file = File("build/design/cut_words.txt").apply { parentFile!!.mkdirs(); writeText("") }
        fun words(id: Int): String = app.createConfigurationContext(
            Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(h.language ?: "en")) }).getString(id)
        fun settle() {
            repeat(8) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(12) }
            rule.mainClock.advanceTimeBy(1200); rule.waitForIdle()
        }
        fun open(p: @Composable (PaddingValues) -> Unit) { h.screen = { pad -> key(turn.intValue) { p(pad) } }; turn.intValue++; settle() }
        fun click(id: Int) { rule.onAllNodes(hasText(words(id)) and hasClickAction()).onFirst().performSemanticsAction(SemanticsActions.OnClick); settle() }

        kotlinx.coroutines.runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val s = RenderHarness.DUBAI
        val days = DayCache(app.container.timetables)
        val now = RenderHarness.DEFAULT_NOW
        val place = PrayerProvider.place(s)!!
        val profile = PrayerProvider.profile(s, place)
        val today = TodayUi(s, place, profile, PrayerProvider.authority(s, place), now, Schedule.state(now, place.zone) { days.get(s, place, profile, it) },
            now.atZone(place.zone).toLocalDate(), refreshing = false, lastRefresh = null)
        val pages: List<Pair<String, () -> Unit>> = listOf(
            "home" to { open { pad -> com.noor.app.ui.today.TodayContent(today, pad, { d: LocalDate -> days.resolved(s, place, profile, d) }, {}, {}, {}) } },
            "timetable" to { open { pad -> com.noor.app.ui.timetable.TimetableScreen(pad, com.noor.app.ui.timetable.TableMonth.parse("2026-12"), onBack = {}) } },
            "dua" to { open { pad -> DuaScreen(pad, onBack = {}) } },
            "moon" to { open { pad -> com.noor.app.ui.moon.MoonScreen(pad, onBack = {}) } },
            "qibla" to { open { pad -> com.noor.app.ui.qibla.QiblaScreen(pad, {}) } },
            "adhan" to { open { pad -> com.noor.app.ui.adhan.AdhanScreen(pad, {}, {}, {}, only = 0) } },
            "adhan devices" to { open { pad -> com.noor.app.ui.adhan.AdhanScreen(pad, {}, {}, {}, only = 0) }; click(R.string.a026_devices) },
            "alarms" to { open { pad -> com.noor.app.ui.adhan.AdhanScreen(pad, {}, {}, {}, only = 1) } },
            "prayer alert" to { open { pad -> com.noor.app.ui.adhan.PrayerAlertScreen(pad, Prayer.FAJR, {}, {}) } },
            "alarm editor" to { open { pad -> com.noor.app.ui.adhan.AlarmScreen(pad, 0, {}) } },
            "voices" to { open { pad -> com.noor.app.ui.adhan.VoiceScreen(pad, null, {}) } },
            "library" to { open { pad -> com.noor.app.ui.adhan.SoundLibraryScreen(pad, {}) } },
            "my sounds" to { open { pad -> com.noor.app.ui.adhan.MySoundsScreen(pad, {}) } },
            "history" to { open { pad -> com.noor.app.ui.adhan.AlertHistoryScreen(pad, {}) } },
            "settings" to { open { pad -> com.noor.app.ui.settings.SettingsScreen(pad, {}) } },
            "settings times" to { open { pad -> com.noor.app.ui.settings.SettingsScreen(pad, {}) }; click(R.string.settings_calculation) },
            "settings countdown" to { open { pad -> com.noor.app.ui.settings.SettingsScreen(pad, {}) }; click(R.string.status_setting) },
            "settings language" to { open { pad -> com.noor.app.ui.settings.SettingsScreen(pad, {}) }; click(R.string.settings_language) },
            "settings about" to { open { pad -> com.noor.app.ui.settings.SettingsScreen(pad, {}) }; click(R.string.about_title) },
            "home screen page" to { open { pad -> com.noor.app.ui.settings.SceneryScreen(pad, {}) } },
            "widgets" to { open { pad -> com.noor.app.ui.settings.WidgetsScreen(pad, {}) } },
            "feedback" to { open { pad -> com.noor.app.ui.feedback.FeedbackScreen(pad, {}) } },
            "watch" to { open { pad -> com.noor.app.ui.watch.WatchScreen(pad, onBack = {}) } },
            "watch guide" to { open { pad -> com.noor.app.ui.watch.WatchGuideScreen(pad, {}) } },
            "location" to { open { pad -> com.noor.app.ui.location.LocationScreen(pad, {}) } },
            "welcome" to { open { pad -> com.noor.app.ui.onboarding.OnboardingScreen(pad, {}, {}) } },
            "welcome place" to { open { pad -> com.noor.app.ui.onboarding.OnboardingScreen(pad, {}, {}) }; click(R.string.welcome_continue) },
        )
        val began = System.currentTimeMillis()
        val failed = mutableSetOf<String>()
        for ((scale, langs) in listOf(1f to listOf("de", "ru", "bn", "es", "fr", "in", "ms", "tr", "ur", "ar"), 1.3f to listOf("de", "ru"))) for (l in langs) {
            h.language = l; h.fontScale = scale
            for ((name, go) in pages) {
                if (name in failed || System.currentTimeMillis() - began > 8 * 60_000L) continue
                val n = out.size
                runCatching { go(); look(rule, "$l ${(scale * 100).toInt()} $name", l, names = l == "de" && scale == 1f) }.onFailure { failed += name; out += "$l $name: PAGE FAILED: " + it.toString().take(300) }
                if (out.size > n) file.appendText(out.drop(n).joinToString("\n", postfix = "\n"))
            }
        }
        file.appendText("done in ${(System.currentTimeMillis() - began) / 1000} s\n")
        println("CUT WORDS" + System.lineSeparator() + file.readText())
    }

    private fun look(rule: ComposeTestRule, name: String, lang: String, names: Boolean) {
        val texts = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()
        rule.runOnUiThread {
            for (n in texts) {
                val t = n.config[SemanticsProperties.Text].joinToString(" ") { it.text }
                if ((lang == "ar" || lang == "ur") && t.any { it in 'a'..'z' || it in 'A'..'Z' }) out += "$name: Latin letters: \"$t\""
                val layouts = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                val l = layouts.firstOrNull() ?: continue
                if ((0 until l.lineCount).any { l.isLineEllipsized(it) }) out += "$name: cut: \"$t\""
                else if (l.multiParagraph.didExceedMaxLines) out += "$name: lines dropped: \"$t\""
                val s = l.layoutInput.text.text
                if ((0 until l.lineCount - 1).any { i -> l.getLineEnd(i).let { e -> e in 1 until s.length && s[e - 1].isLetter() && s[e].isLetter() } }) out += "$name: broken inside a word: \"$t\""
            }
        }
        if (names) for (n in rule.onAllNodes(hasClickAction()).fetchSemanticsNodes()) {
            val said = n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString("") { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().joinToString("")
            if (said.isBlank() && n.config.getOrNull(SemanticsActions.SetText) == null) out += "$name: a button with no name at ${n.positionInRoot} ${n.size}"
        }
    }
}
