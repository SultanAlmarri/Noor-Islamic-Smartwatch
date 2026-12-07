package com.noor.app.ui.watch

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.util.Locale

/**
 * (0.32, the owner: "I don't want any button in my app to take you to an outside link ... GitHub is private") How to
 * put Minhad on the watch is a page of the app: rendered in English and Arabic (build/screenshots, software renders),
 * every step there, no web address anywhere on it, its Done button goes back, and the language rule holds (an Arabic
 * page may name products and show the computer's commands, which are typed as they are; nothing else in Latin letters).
 * (`NoWebLinksTest`: no web address in the sources of these pages.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class WatchGuideTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theGuideIsAPageOfTheApp() {
        var arabic by mutableStateOf(false)
        var backs = 0
        rule.setContent {
            val base = LocalContext.current
            val conf = Configuration(base.resources.configuration).apply {
                val l = if (arabic) Locale.forLanguageTag("ar") else Locale.ENGLISH
                setLocale(l); setLayoutDirection(l)
            }
            val ctx = base.createConfigurationContext(conf)
            CompositionLocalProvider(LocalContext provides ctx, LocalConfiguration provides conf,
                LocalLayoutDirection provides if (arabic) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) {
                    NoorBackground { WatchGuideScreen(PaddingValues(top = 24.dp, bottom = 24.dp)) { backs++ } }
                }
            }
        }
        val problems = mutableListOf<String>()
        fun texts() = rule.onAllNodes(SemanticsMatcher("any node") { true }, useUnmergedTree = true).fetchSemanticsNodes().flatMap { n ->
            n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty()
        }.distinct()
        fun shot(name: String) {
            rule.mainClock.advanceTimeBy(800); rule.waitForIdle()
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            File(File("build/screenshots").apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        val allowed = listOf("Galaxy Wearable", "Galaxy Watch", "Pixel Watch", "Wear OS", "Noor-watch.apk", "SDK Platform-Tools", "platform-tools", "Google", "Android", "Wi-Fi", "ADB", "Play")
        for (ar in listOf(false, true)) {
            arabic = ar; rule.waitForIdle()
            val lang = if (ar) "ar" else "en"
            rule.waitUntil(10_000) { texts().any { it.contains(if (ar) "منهاد على ساعتك" else "Minhad on your watch") } }
            shot("102_watch_guide_top_$lang")
            rule.onAllNodes(hasText(if (ar) "أرسل منهاد إلى الساعة" else "Send Minhad to the watch")).onFirst().performScrollTo(); shot("103_watch_guide_commands_$lang")
            val all = texts()
            // Six steps, each said.
            for (k in 1..6) assertTrue("$lang: step $k missing", all.any { t -> t.map { ch -> if (ch in '٠'..'٩') '0' + (ch - '٠') else ch }.joinToString("") == (if (ar) "الخطوة $k" else "Step $k") })
            for (t in all) {
                if (Regex("https?://|www\\.|github", RegexOption.IGNORE_CASE).containsMatchIn(t)) problems += "$lang: a web address in \"$t\""
                if (t.startsWith("adb ")) continue // the commands, typed as they are
                var rest = t; for (a in allowed) rest = rest.replace(a, "")
                if (ar && Regex("[A-Za-z]").containsMatchIn(rest)) problems += "ar: Latin in \"$t\""
                if (!ar && Regex("[\\u0600-\\u06FF]").containsMatchIn(t)) problems += "en: Arabic in \"$t\""
            }
        }
        // Done goes back.
        rule.onAllNodes(hasText("تم")).onFirst().performScrollTo().performClick(); rule.waitForIdle()
        assertEquals(1, backs)
        assertTrue("Problems on the guide:\n" + problems.distinct().joinToString("\n"), problems.isEmpty())
    }
}
