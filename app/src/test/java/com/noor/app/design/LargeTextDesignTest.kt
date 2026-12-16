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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import kotlinx.coroutines.runBlocking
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
 * (Polish hunt, 16 December 2026) The Qibla, Watch and Settings pages with large text (the phone's font size at 1.3 and
 * 2.0) in English, Arabic and Urdu, on a common small phone's width (360 dp; tall, to see each page whole). Renders to
 * build/design/largetext, and a list of what it finds in the page's text to build/design/largetext/findings.txt: text
 * cut short (an ellipsis, or letters past its box), text past the screen's edge, and two texts drawn over each other.
 * A software render for reading, not a device test; it fails only if what was mended is cut short again.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h2400dp-hdpi")
class LargeTextDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var lang by mutableStateOf("en")
    private var fontScale by mutableStateOf(1f)
    private var page by mutableStateOf<(@Composable (PaddingValues) -> Unit)?>(null)
    private var fresh by mutableIntStateOf(0)
    private val findings = mutableListOf<String>()

    @Test fun largeText() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        com.noor.app.ui.today.SkyCompute.synchronous = true
        rule.setContent {
            val base = LocalContext.current
            val locale = Locale.forLanguageTag(lang)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); this.fontScale = this@LargeTextDesignTest.fontScale; setLayoutDirection(locale) }
            CompositionLocalProvider(
                LocalAmbientMotion provides false,
                LocalContext provides base.createConfigurationContext(config),
                LocalConfiguration provides config,
                LocalLayoutDirection provides if (lang == "en") LayoutDirection.Ltr else LayoutDirection.Rtl,
                LocalActivityResultRegistryOwner provides rule.activity,
                LocalDensity provides Density(LocalDensity.current.density, fontScale),
            ) {
                NoorTheme(ThemeMode.DARK) {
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
        fun open(p: @Composable (PaddingValues) -> Unit) { page = p; fresh++; settle() }
        fun string(id: Int) = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang)) }).getString(id)
        fun click(id: Int) { rule.onAllNodes(hasText(string(id))).onFirst().performClick(); settle() }

        for (l in listOf("en", "ar", "ur")) for (scale in listOf(1.3f, 2f)) {
            lang = l; fontScale = scale
            val tag = "${l}_${(scale * 100).toInt()}"
            open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; look("settings_$tag")
            open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; click(R.string.settings_language); look("settings_language_$tag")
            open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; click(R.string.settings_calculation); look("settings_prayer_times_$tag")
            open { com.noor.app.ui.settings.SettingsScreen(it, {}) }; click(R.string.status_setting); look("settings_countdown_$tag")
            open { com.noor.app.ui.qibla.QiblaScreen(it, {}) }; look("qibla_$tag")
            open { com.noor.app.ui.watch.WatchScreen(it, onBack = {}) }; look("watch_$tag")
        }
        val out = File("build/design/largetext").apply { mkdirs() }
        File(out, "findings.txt").writeText(findings.joinToString("\n"))
        println("Large text, what was found (${findings.size}):\n" + findings.joinToString("\n"))
        // What was found and mended: the notification's preview cut its prayer's and its date's lines ("Dhuhr · 12:17 …"
        // at 1.3), and the place card's label ("PRAYER TIMES ARE …" at 2.0). The page titles cut at 2.0 are listed only.
        val mended = findings.filter { "cut short" in it && ("PRAYER TIMES ARE FOR" in it || (it.startsWith("settings_countdown") && Regex("[·•]") in it)) }
        org.junit.Assert.assertTrue("cut short again:\n" + mended.joinToString("\n"), mended.isEmpty())
    }

    /** Saves the page and lists what its text shows wrong. */
    private fun look(name: String) {
        rule.waitForIdle()
        val root = rule.activity.window.decorView
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(File("build/design/largetext").apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val width = root.width.toFloat()
        val texts = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().map { n ->
                val text = n.config[SemanticsProperties.Text].joinToString(" ") { it.text }
                val layouts = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                Triple(text, n.boundsInRoot, layouts.firstOrNull())
            }.filter { it.first.isNotBlank() && it.second.width > 0f && it.second.height > 0f }
        for ((t, b, layout) in texts) {
            if (layout != null) {
                val cut = (0 until layout.lineCount).any { layout.isLineEllipsized(it) }
                if (cut) findings += "$name: cut short with an ellipsis: \"$t\""
                else if (layout.hasVisualOverflow) findings += "$name: letters past its box: \"$t\""
            }
            if (b.left < -1f || b.right > width + 1f) findings += "$name: past the screen's edge (${b.left.toInt()}..${b.right.toInt()} of ${width.toInt()}): \"$t\""
        }
        for (i in texts.indices) for (j in i + 1 until texts.size) {
            val (a, ab, _) = texts[i]; val (c, cb, _) = texts[j]
            val o: Rect = ab.intersect(cb)
            if (o.width > 3f && o.height > 3f && !(ab.contains(cb.center) && a == c)) findings += "$name: over each other: \"$a\" and \"$c\""
        }
    }
}
