package com.noor.app.ui.settings

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasClickAction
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
 * (Journeys, 25 December 2026) "weather" typed into Settings' search said "No setting matches", and so did "stars",
 * "seasons" and "Sun's path": what stands only on the page Home screen, or on another page Settings opens, was not known to
 * it. In every language, by the words those pages show, each is found, and a touch leads to its page.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class SettingsSearchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    /** Reminder, before, notify, rain, temperature: as a person says them. */
    private val everyday = mapOf(
        "en" to listOf("reminder", "before", "notify", "rain", "temperature"), "ar" to listOf("تذكير", "قبل", "إشعارات", "مطر", "درجة الحرارة"),
        "bn" to listOf("রিমাইন্ডার", "আগে", "জানান", "বৃষ্টি", "তাপমাত্রা"), "de" to listOf("Erinnerung", "vorher", "benachrichtigen", "Regen", "Temperatur"),
        "es" to listOf("recordatorio", "antes", "avisar", "lluvia", "temperatura"), "fr" to listOf("rappel", "avant", "notifier", "pluie", "température"),
        "in" to listOf("pengingat", "sebelum", "beri tahu", "hujan", "suhu"), "ms" to listOf("peringatan", "sebelum", "maklumkan", "hujan", "suhu"),
        "ru" to listOf("напоминание", "перед", "уведомить", "дождь", "температура"), "tr" to listOf("hatırlatıcı", "önce", "bildir", "yağmur", "sıcaklık"),
        "ur" to listOf("یاد دہانی", "پہلے", "اطلاع", "بارش", "درجہ حرارت"),
    )

    @Test fun whatStandsOnTheOtherPagesIsFound() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val opened = mutableListOf<String>()
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val h = RenderHarness(rule).apply { theme = ThemeMode.LIGHT }
        h.screen = { pad -> key(h.language) { SettingsScreen(pad, {}) { opened += it } } }
        h.start()
        val field = hasSetTextAction()
        val wrong = mutableListOf<String>()
        fun settle() { repeat(6) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) } }

        for (tag in listOf("en", "ar", "bn", "de", "es", "fr", "in", "ms", "ru", "tr", "ur")) {
            h.language = tag
            val c = rule.activity.createConfigurationContext(Configuration(rule.activity.resources.configuration).apply { setLocale(Locale.forLanguageTag(tag)) })
            for (weather in listOf(false, true)) {
                runBlocking { app.container.settings.setRealWeather(weather) }
                for (i in 0 until 200) { settle(); if (rule.onAllNodes(field).fetchSemanticsNodes().isNotEmpty()) break }
                fun look(query: String, title: Int, route: String) {
                    rule.onAllNodes(field).onFirst().performTextReplacement(query); settle()
                    val name = "$tag${if (weather) ", weather on" else ""}: \"$query\""
                    val rows = rule.onAllNodes(hasText(c.getString(title)) and hasClickAction() and !field).fetchSemanticsNodes()
                    if (rows.isEmpty()) { wrong += "$name does not find \"${c.getString(title)}\""; return }
                    opened.clear()
                    rule.runOnUiThread { rows.first().config[SemanticsActions.OnClick].action!!() }; settle()
                    if (opened != listOf(route)) wrong += "$name opens $opened, not $route"
                }
                val home = "scenery"; val weatherPage = com.noor.app.Routes.SCENERY_WEATHER   // (0.37: the same page, at the weather)
                look(c.getString(R.string.wx_switch), R.string.wx_switch, weatherPage)
                // (The degrees and the alerts stand on their page only while the weather is on: until then its switch is found.)
                look(c.getString(R.string.wx_units), if (weather) R.string.wx_units else R.string.wx_switch, weatherPage)
                look(c.getString(R.string.wx_celsius), if (weather) R.string.wx_units else R.string.wx_switch, weatherPage)
                look(c.getString(R.string.wxa_switch), if (weather) R.string.wxa_switch else R.string.wx_switch, weatherPage)
                look(c.getString(R.string.wxa_kind_fog), if (weather) R.string.wxa_switch else R.string.wx_switch, weatherPage)
                if (weather) continue
                // (0.37) Everyday words for what is there: a first-time user's "reminder" found nothing.
                val said = everyday.getValue(tag)
                look(said[0], R.string.alarms_title, com.noor.app.Routes.ALARMS); look(said[1], R.string.alarms_title, com.noor.app.Routes.ALARMS)
                look(said[2], R.string.adhan_title, "adhan")
                look(said[3], R.string.wx_switch, weatherPage); look(said[4], R.string.wx_switch, weatherPage)
                look(c.getString(R.string.sky_graphics_title), R.string.sky_graphics_title, home)
                look(c.getString(R.string.scenery_seasons_title), R.string.scenery_seasons_title, home)
                look(c.getString(R.string.scenery_stars_title), R.string.scenery_stars_title, home)
                look(c.getString(R.string.sun_path_switch), R.string.sun_path_switch, home)
                look(c.getString(R.string.studio_title), R.string.studio_title, "watch")
                look(c.getString(R.string.a026_devices), R.string.a026_devices, "adhan/devices")
                look(c.getString(R.string.adhan_my_sounds), R.string.adhan_my_sounds, "adhan/sounds")
                if (tag == "en") {
                    look("weather", R.string.wx_switch, weatherPage); h.shot("settings_search_weather_en")
                    look("stars", R.string.scenery_stars_title, home); look("season", R.string.scenery_seasons_title, home)
                }
                if (tag == "ar") { look("طقس", R.string.wx_switch, weatherPage); h.shot("settings_search_weather_ar") }
            }
        }
        assertEquals("the search in Settings (${wrong.size}):\n" + wrong.joinToString("\n"), 0, wrong.size)
    }
}
