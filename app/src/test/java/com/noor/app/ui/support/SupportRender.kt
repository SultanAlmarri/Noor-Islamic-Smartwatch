package com.noor.app.ui.support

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
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.AndroidComposeTestRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.rules.ActivityScenarioRule
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import java.io.File
import java.util.Locale

/**
 * Draws the Support page (or any page) in the app's frame for the renders of 0.34: the sky of a chosen moment behind it
 * ([sun]: the Sun's height in degrees, and whether it is after noon), the theme, the language, the text size, the
 * floating tab bar. Pictures go to build/design/support. Software renders, not photos of a phone.
 */
class SupportRender(private val rule: AndroidComposeTestRule<ActivityScenarioRule<ComponentActivity>, ComponentActivity>) {
    var theme by mutableStateOf(ThemeMode.DARK)
    var arabic by mutableStateOf(false)
    var fontScale by mutableStateOf(1f)
    var sun by mutableStateOf<Pair<Double, Boolean>?>(38.0 to true)
    var ambient by mutableStateOf(false)
    var tabBar by mutableStateOf(true)
    var page by mutableStateOf<(@Composable (PaddingValues) -> Unit)?>(null)
    /** Counts up to compose the page afresh (its own remembered state, as when it is opened). */
    var fresh by mutableIntStateOf(0)

    fun start() {
        File("build/design/support").mkdirs()
        rule.setContent {
            val base = LocalContext.current
            val locale = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); this.fontScale = this@SupportRender.fontScale; setLayoutDirection(locale) }
            CompositionLocalProvider(
                LocalAmbientMotion provides ambient,
                LocalContext provides base.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr,
                LocalActivityResultRegistryOwner provides rule.activity,
                // (The page's context here is one made for the language; the activity is given by name, as the app's own is found.)
                androidx.activity.compose.LocalActivity provides rule.activity,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                NoorTheme(theme, sun) {
                    NoorBackground {
                        key(fresh) { Box(Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) { page?.invoke(PaddingValues(top = 28.dp, bottom = if (tabBar) 112.dp else 16.dp)) } }
                        if (tabBar) Box(Modifier.fillMaxSize(), contentAlignment = Alignment.BottomCenter) { com.noor.app.NoorTabBar("settings", {}, fade = true) }
                    }
                }
            }
        }
    }

    fun settle() {
        for (i in 0 until 6) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle() }
        rule.mainClock.advanceTimeBy(1500); rule.waitForIdle()
    }

    fun open(p: @Composable (PaddingValues) -> Unit) { page = p; fresh++; settle() }

    fun save(name: String) {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File("build/design/support/$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Everything that is read on the screen or said by TalkBack. */
    fun words(): List<String> {
        val any = SemanticsMatcher("anything") { true }
        return (rule.onAllNodes(any, useUnmergedTree = true).fetchSemanticsNodes()).flatMap { n: SemanticsNode ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }.filter { it.isNotBlank() }
    }

    val problems = mutableListOf<String>()

    /** As ScreenshotTest: an English screen shows no Arabic letters, an Arabic one no Latin, apart from names that are not language. */
    fun checkLanguage(name: String) {
        val arabicLetters = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")
        val latinLetters = Regex("[A-Za-z]")
        // In Arabic: the store's own name, and the version number's "v"-less digits. In English: nothing Arabic at all
        // but Minhad's name where the app writes it so.
        val allowedInArabic = listOf(Regex("Google Play"), Regex("Galaxy Watch"))
        val allowedInEnglish = listOf(Regex("منهاد"), Regex("[٠-٩]+"))
        for (w in words()) {
            var rest = w
            for (a in if (arabic) allowedInArabic else allowedInEnglish) rest = rest.replace(a, "")
            if ((if (arabic) latinLetters else arabicLetters).containsMatchIn(rest)) problems += "$name: \"$w\""
        }
    }
}
