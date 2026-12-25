package com.noor.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.text.Lang
import com.noor.prayer.text.Langs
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
 * (0.35 bug hunt, suspected: "tab labels may be shortened with '…' in German 'Einstellungen', French 'Aujourd’hui' and
 * Russian 'Настройки' on narrow phones or with large font") The tab bar in every language the app offers, on a narrow
 * phone (360 dp) at Android's text sizes 100 %, 130 % and 200 %: every tab's name is whole (never cut, never "…"),
 * read from the laid-out text itself. (Journeys, 25 December 2026) And at 320 dp, which is an ordinary phone at Android's
 * largest display size: "Einstellungen" read "Einstellun…" there. Pictures in build/screenshots-lang/tabs for looking at. Software renders, not a
 * phone. One test method (DataStore is one per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h740dp-xxhdpi")
class TabLabelsFitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyTabNameIsWholeOnANarrowPhone() {
        var lang by mutableStateOf<Lang>(Langs.EN)
        var scale by mutableFloatStateOf(1f)
        var width by mutableIntStateOf(360)
        rule.setContent {
            val base = LocalContext.current
            val locale = Locale.forLanguageTag(lang.tag)
            val config = Configuration(base.resources.configuration).apply { setLocale(locale); setLayoutDirection(locale); fontScale = scale }
            val ctx = base.createConfigurationContext(config)
            val d = LocalDensity.current
            CompositionLocalProvider(
                com.noor.app.ui.components.LocalAmbientMotion provides false,
                LocalContext provides ctx, LocalConfiguration provides config,
                LocalDensity provides Density(d.density, scale),
                LocalLayoutDirection provides if (lang.rtl) LayoutDirection.Rtl else LayoutDirection.Ltr,
            ) {
                NoorTheme(ThemeMode.DARK, sun = -30.0 to true) {
                    NoorBackground { Box(Modifier.width(width.dp).fillMaxHeight(), contentAlignment = Alignment.BottomCenter) { NoorTabBar(Routes.SETTINGS, {}, fade = false) } }
                }
            }
        }
        val problems = mutableListOf<String>()
        val out = File("build/screenshots-lang/tabs").apply { mkdirs() }
        for (w in listOf(360, 320)) for (l in Langs.shipped) for (s in listOf(1f, 1.3f, 2f)) {
            width = w; lang = l; scale = s
            rule.waitForIdle()
            val r = rule.activity.resources
            val ctx = rule.activity.createConfigurationContext(Configuration(r.configuration).apply { setLocale(Locale.forLanguageTag(l.tag)) })
            val names = listOf(R.string.tab_today, R.string.tab_qibla, R.string.tab_adhan, R.string.alarms_title, R.string.tab_settings).map { ctx.getString(it) }
            for (name in names) {
                val nodes = rule.onAllNodesWithText(name, useUnmergedTree = true).fetchSemanticsNodes()
                if (nodes.isEmpty()) { problems += "$w dp ${l.tag} ${(s * 100).toInt()}%: \"$name\" not on the bar"; continue }
                val layouts = mutableListOf<TextLayoutResult>()
                nodes.first().config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                val t = layouts.firstOrNull() ?: run { problems += "${l.tag}: no layout for \"$name\""; null } ?: continue
                // (Cut across: "…", or wider than its room. Its height is the line's, which Robolectric's fonts can make
                // overflow by a pixel without anything being cut.)
                val whole = t.multiParagraph.intrinsics.maxIntrinsicWidth
                if (t.lineCount != 1 || t.isLineEllipsized(0) || whole > t.layoutInput.constraints.maxWidth + 0.5f || t.didOverflowHeight)
                    problems += "$w dp ${l.tag} ${(s * 100).toInt()}%: \"$name\" cut (lines ${t.lineCount}, ellipsized ${t.isLineEllipsized(0)}, taller than its room ${t.didOverflowHeight}, " +
                        "needs ${whole.toInt()} px of ${t.layoutInput.constraints.maxWidth}, font ${t.layoutInput.style.fontSize}, height ${t.multiParagraph.height} of ${t.layoutInput.constraints.maxHeight}, box ${t.size})"
            }
            val root = rule.activity.window.decorView
            val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            // The bar only: the foot of the screen.
            val bar = Bitmap.createBitmap(bmp, 0, (bmp.height - (110 * r.displayMetrics.density * s.coerceAtMost(1.4f)).toInt()).coerceAtLeast(0), bmp.width,
                minOf(bmp.height, (110 * r.displayMetrics.density * s.coerceAtMost(1.4f)).toInt()))
            File(out, "tabs_${if (w == 360) "" else "${w}_"}${l.tag}_${(s * 100).toInt()}.png").outputStream().use { bar.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        assertTrue("Tab names cut on a narrow phone:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
