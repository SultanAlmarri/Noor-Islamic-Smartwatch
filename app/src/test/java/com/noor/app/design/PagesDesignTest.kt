package com.noor.app.design

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.activity.compose.LocalActivityResultRegistryOwner
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.data.KnownLocation
import com.noor.app.data.SkyGraphics
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.GeoPoint
import com.noor.prayer.Prayer
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * (0.21) Every page of the app whole, top to foot, on a phone of the owner's width (a Samsung's 360 dp), in English, in
 * Arabic, and in English with the largest common text size (1.5), in a window tall enough to hold the page, so that
 * what lies below the first screen is seen too (the screenshots show one screen of each page). Pages and states the
 * other renders never showed are here: the scenery page at each graphics level, the alarms, a prayer's page with its
 * alert on, Minhad Studio, the tester's page, a long place name. Fails if a page shows text in the other language.
 * Software renders (build/design/pages), not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h2400dp-hdpi")
class PagesDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var theme by mutableStateOf(ThemeMode.DARK)
    private var arabic by mutableStateOf(false)
    private var fontScale by mutableStateOf(1f)
    private var page by mutableStateOf<(@Composable (PaddingValues) -> Unit)?>(null)
    /** Counts up to compose a page afresh (its own remembered state, as when it is opened). */
    private var fresh by mutableIntStateOf(0)

    @Test fun pages() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        runBlocking {
            repo.setManualCity("dxb"); repo.setOnboardingDone()
            repo.updateAlerts { it.copy(enabled = true, device = com.noor.prayer.alerts.AlertDevice.PHONE)
                .withAlarm(com.noor.prayer.alerts.PrayerAlarm(0, Prayer.DHUHR, 10, after = true, days = 0b0011111, snoozeMinutes = 5, label = "Leave the office for the mosque"))
                .withAlarm(com.noor.prayer.alerts.PrayerAlarm(0, Prayer.FAJR, 25, after = false)) }
        }
        val fajrAlarm = runBlocking { repo.current().alerts.alarms.first { it.prayer == Prayer.FAJR }.id }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); this.fontScale = this@PagesDesignTest.fontScale; setLayoutDirection(locale) }
            CompositionLocalProvider(
                LocalAmbientMotion provides false,
                LocalContext provides base.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalActivityResultRegistryOwner provides rule.activity,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                NoorTheme(theme) {
                    NoorBackground {
                        key(fresh) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { page?.invoke(PaddingValues(top = 28.dp, bottom = 112.dp)) } }
                    }
                }
            }
        }

        fun settle() {
            for (i in 0 until 20) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(10) }
            rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
        }
        fun click(en: String, ar: String) { rule.onAllNodes(hasText(if (arabic) ar else en)).onFirst().performClick(); settle() }
        fun open(p: @Composable (PaddingValues) -> Unit) { page = p; fresh++; settle() }
        val variants = listOf(Triple("en", false, 1f), Triple("ar", true, 1f), Triple("en_150", false, 1.5f))
        for ((tag, ar, scale) in variants) {
            arabic = ar; fontScale = scale
            fun shot(name: String) { save("${name}_$tag"); if (scale == 1f) checkLanguage("${name}_$tag") }

            open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; shot("settings")
            click("Prayer times", "أوقات الصلاة"); shot("settings_times")
            // (0.27) The calculation methods' page, with its search field.
            click("Calculation method", "طريقة الحساب"); shot("settings_method")
            open { com.noor.app.ui.settings.SettingsScreen(it, {}) }
            click("Language & numerals", "اللغة والأرقام"); shot("settings_language")
            open { com.noor.app.ui.settings.SettingsScreen(it, {}) }
            click("About Minhad", "عن منهاد"); shot("settings_about")
            click("Acknowledgements", "شكر وإسناد"); shot("settings_credits")
            open { com.noor.app.ui.settings.PrivacyScreen(it, {}) }; shot("privacy")
            // (0.35) Send feedback. (Not language-checked: the details it shows are the e-mail's own, in English for the owner.)
            open { com.noor.app.ui.feedback.FeedbackScreen(it, {}) }; save("feedback_$tag")
            for (g in SkyGraphics.entries) {
                runBlocking { repo.setSkyGraphics(g) }
                open { com.noor.app.ui.settings.SceneryScreen(it, {}) }; shot("scenery_${g.name.lowercase()}")
            }
            runBlocking { repo.setSkyGraphics(SkyGraphics.AUTO) }
            open { com.noor.app.ui.watch.WatchScreen(it, onBack = {}) }; shot("watch")
            open { com.noor.app.ui.watch.studio.StudioScreen(it, {}) }; shot("studio")
            open { com.noor.app.ui.adhan.AdhanScreen(it, {}, {}, {}) }; shot("adhan")
            click("Devices and silent mode", "الأجهزة والوضع الصامت"); shot("adhan_more")
            open { com.noor.app.ui.adhan.AdhanScreen(it, {}, {}, {}) }
            click("Alarms", "المنبهات"); shot("adhan_alarms")
            open { com.noor.app.ui.adhan.PrayerAlertScreen(it, Prayer.FAJR, {}, {}) }; shot("prayer_fajr")
            open { com.noor.app.ui.adhan.PrayerAlertScreen(it, Prayer.SHURUQ, {}, {}) }; shot("prayer_shuruq")
            open { com.noor.app.ui.adhan.VoiceScreen(it, Prayer.MAGHRIB, {}) }; shot("voice_maghrib")
            open { com.noor.app.ui.adhan.AlarmScreen(it, 0, {}) }; shot("alarm_new")
            open { com.noor.app.ui.adhan.AlarmScreen(it, fajrAlarm, {}) }; shot("alarm_edit")
            open { com.noor.app.ui.adhan.SoundLibraryScreen(it, {}) }; shot("library")
            open { com.noor.app.ui.adhan.MySoundsScreen(it, {}) }; shot("my_sounds")
            open { com.noor.app.ui.adhan.AlertHistoryScreen(it, {}) }; shot("history_empty")
            open { com.noor.app.ui.location.LocationScreen(it, {}) }; shot("location")
            open { com.noor.app.ui.onboarding.OnboardingScreen(it, {}, {}) }; shot("onboarding")
            open { com.noor.app.ui.qibla.QiblaScreen(it, {}) }; shot("qibla_no_compass")
            // A long place name, where the place is named (Settings' card, the location page, the Qibla page).
            runBlocking { repo.setManualPlace(KnownLocation(GeoPoint(25.0732, 55.2297), "Asia/Dubai", "Mohammed Bin Rashid Al Maktoum City", "AE", null, 0L,
                "مدينة محمد بن راشد آل مكتوم", placeContext = "Dubai", placeContextAr = "دبي")) }
            open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; shot("settings_long_place")
            open { com.noor.app.ui.location.LocationScreen(it, {}) }; shot("location_long_place")
            open { com.noor.app.ui.qibla.QiblaScreen(it, {}) }; shot("qibla_long_place")
            open { com.noor.app.ui.adhan.AdhanScreen(it, {}, {}, {}) }; shot("adhan_long_place")
            runBlocking { repo.setManualCity("dxb") }
        }
        arabic = false; fontScale = 1f; theme = ThemeMode.LIGHT
        open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; save("settings_light_en")
        open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; click("Language & numerals", "اللغة والأرقام"); save("settings_language_light_en")
        fontScale = 1.3f; open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; save("settings_130_light_en"); fontScale = 1f
        open { com.noor.app.ui.adhan.AdhanScreen(it, {}, {}, {}) }; save("adhan_light_en")
        open { com.noor.app.ui.adhan.AlarmScreen(it, fajrAlarm, {}) }; save("alarm_edit_light_en")
        open { com.noor.app.ui.settings.SceneryScreen(it, {}) }; save("scenery_light_en")
        open { com.noor.app.ui.watch.WatchScreen(it, onBack = {}) }; save("watch_light_en")
        theme = ThemeMode.DARK
        assertTrue("Text in the wrong language:\n" + languageProblems.joinToString("\n"), languageProblems.isEmpty())
    }

    private fun save(name: String) {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(File("build/design/pages").apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    // The language check of ScreenshotTest, for the pages it does not see.
    private val languageProblems = mutableListOf<String>()
    private val arabicLetters = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")
    private val latinLetters = Regex("[A-Za-z]")
    // (0.27: "العربية", the name the language picker gives Arabic, in Arabic, as phones list languages.)
    private val allowedInEnglish = listOf(Regex("منهاد"), Regex("[٠-٩]+"), Regex("العربية"))
    private val allowedInArabic = listOf(
        // (0.27) The acknowledgements, as ScreenshotTest allows them: the names of those credited and of their licences,
        // and the two notices to be shown word for word. (First: they hold shorter names the rules below would take out.)
        Regex("IBM Plex Sans Arabic|IBM Corp\\.|Reem Kufi|The Reem Kufi Project Authors|SIL Open Font License 1\\.1|Esri|Photon|photon\\.komoot\\.io|Google"),
        Regex("minhad\\.app@gmail\\.com|Singapore Open Data Licence|Solar Position Algorithm|I\\.[ \u00A0]Reda|A\\.[ \u00A0]Andreas|NREL|Poly Haven|ambientCG|USGS 3DEP|CGHEVEN"),
        Regex("NASA/Goddard Space Flight Center Scientific Visualization Studio|Material Symbols|Android Jetpack|Kotlin|Apache License 2\\.0"),
        Regex("Contains data from Kartverket \\(the Norwegian Mapping Authority\\), Nasjonal høydemodell, CC BY 4\\.0\\."),
        Regex("Contains modified Copernicus DEM data: © DLR e\\.V\\. 2010-2014 and © Airbus Defence and Space GmbH 2014-2018, provided under COPERNICUS by the European Union and ESA; all rights reserved\\."),
        Regex("(Galaxy|Pixel) Watch\\S*( Pro| Classic)?( \\([0-9A-F]{4}\\))?"), Regex("Wear OS"), Regex("Galaxy Wearable"), Regex("WGS-84"),
        Regex("\\b(MP3|M4A|AAC|WAV|OGG|Opus|FLAC)\\b"), Regex("CC0|CC[ \u00A0]BY(-SA)?[ \u00A0]\\d\\.\\d"),
        Regex("\\b[a-z0-9-]+(\\.[a-z0-9-]+)*\\.(ae|sg|org|com|gov|int|ca|de|sa|kw|qa|bh|om|jo|us|eu|no)\\b"), Regex("GeoNames"), Regex("timezone-boundary-builder|OpenStreetMap|ODbL"),
        Regex("English"), Regex("Leave the office for the mosque"), // the language picker names English in English; a name the user gave an alarm
        // (0.36) The weather's sources, as they write themselves: the forecast, the air and the map.
        Regex("Open-Meteo|Copernicus|\\bCAMS\\b|OpenFreeMap|OpenMapTiles|Natural Earth|ECMWF|\\bNOAA\\b|EUMETSAT|Deutscher Wetterdienst|\\bDWD\\b|MOSMIX|aviationweather\\.gov|\\bMETAR\\b|\\bWMO\\b|\\bWWIS\\b"),
        // (0.27) The services the privacy policy speaks of, as they write themselves.
        Regex("ArcGIS Online|Esri|Geocoder|HTTPS|\\bIP\\b|Photon|\\bkomoot\\b|\\bMUIS\\b|Google Play|Google|\\bPlay\\b"),
        // (0.35) The watch install: the file's own name, and the credits of the adb pairing it follows, as they write themselves.
        Regex("Noor-watch\\.apk|Minhad-watch\\.apk|The Android Open Source Project|The BoringSSL Authors|BoringSSL|SPAKE2|RikkaW and RikkaApps|Shizuku|Apache 2\\.0|\\badb\\b"),
    ) + Regex("\"author\":\\s*\"([^\"]+)\"").findAll(File("src/main/assets/sounds/library.json").readText()).map { Regex(Regex.escape(it.groupValues[1])) }.toList()

    private fun checkLanguage(name: String) {
        val texts = rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                listOfNotNull(n.config.getOrNull(SemanticsProperties.EditableText)?.text)
        }.distinct()
        // (25 December 2026) HadeethEnc's terms ask for its name as it writes it: on the acknowledgements alone, and this word alone.
        val source = if ("settings_credits" in name) "HadeethEnc.com" else null
        texts.forEach { shown ->
            val t = if (source != null) shown.replace(source, "") else shown
            if (arabic) { if (latinLetters.containsMatchIn(allowedInArabic.fold(t) { a, r -> a.replace(r, "") })) languageProblems += "$name (Arabic): \"$shown\"" }
            else if (arabicLetters.containsMatchIn(allowedInEnglish.fold(t) { a, r -> a.replace(r, "") })) languageProblems += "$name (English): \"$t\""
        }
    }
}
