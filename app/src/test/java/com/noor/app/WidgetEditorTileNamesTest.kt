package com.noor.app

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.design.TextFindings
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.editor.PictureTile
import com.noor.app.widget.editor.WidgetStyles
import com.noor.prayer.text.Langs
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale

/**
 * (Night hunt, 25 December 2026) The names under the widget editor's pictures (the ready-made looks, the shapes, the
 * backgrounds) are whole in the eleven languages, chosen or not, with the text at 1.0 and 1.3, on two lines at most and never
 * under 11 dp: German's "Automatisch" was broken under the first shape ("Automatis / ch").
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w1600dp-h800dp-xhdpi")
class WidgetEditorTileNamesTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun noNameUnderAPictureIsBroken() {
        val shapes = WidgetLayout.entries.map { it.nameRes to 56 }
        val looks = WidgetStyles.all.map { it.name to 60 }
        val grounds = listOf(R.string.widget_bg_sky, R.string.w033_style_dark, R.string.w033_style_light, R.string.w033_bg_phone, R.string.widget_bg_glass,
            R.string.w033_bg_none, R.string.w_bg_solid, R.string.w033_bg_two, R.string.w033_bg_wallpaper).map { it to 60 }
        val rows = listOf(shapes, looks, grounds).map { r -> r.distinct() }
        fun config(tag: String, scale: Float) = Configuration(rule.activity.resources.configuration).apply { setLocale(Locale(tag)); fontScale = scale }
        var look by mutableStateOf(Triple("en", 1f, false))
        rule.setContent {
            val conf = config(look.first, look.second)
            val ctx = rule.activity.createConfigurationContext(conf)
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalConfiguration provides conf, LocalContext provides ctx, LocalDensity provides Density(ctx),
                LocalLayoutDirection provides if (conf.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr) {
                NoorTheme(ThemeMode.DARK) {
                    key(look) { Column { for (r in rows) Row { for ((name, w) in r) PictureTile(stringResource(name), look.third, w.dp, 40.dp, {}) { Box(Modifier.size(20.dp)) } } } }
                }
            }
        }
        val wrong = ArrayList<String>(); var seen = 0; var least = 99f
        for (l in Langs.shipped) for (scale in listOf(1f, 1.3f)) for (chosen in listOf(false, true)) {
            look = Triple(l.tag, scale, chosen)
            rule.waitForIdle()
            val name = "${l.tag} ${(scale * 100).toInt()}${if (chosen) " chosen" else ""}"
            wrong += TextFindings.of(rule, name, 3200f).filter { "cut short" in it || "broken inside a word" in it }
            for (n in rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()) {
                val t = mutableListOf<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: continue
                val said = t.layoutInput.text.text
                val dp = with(t.layoutInput.density) { t.layoutInput.style.fontSize.toDp().value }
                seen++; least = minOf(least, dp)
                if (dp < 10.99f) wrong += "$name: \"$said\" at ${"%.1f".format(Locale.ROOT, dp)} dp"
                if (t.lineCount > 2) wrong += "$name: \"$said\" on ${t.lineCount} lines"
            }
            if (l.tag == "de" || l.tag == "ru") TextFindings.save(rule.activity.window.decorView, "build/design/tile_names", name.replace(' ', '_'))
        }
        println("names looked at: $seen, the smallest $least dp")
        assertTrue("the names were found ($seen)", seen > 11 * 4 * 20)
        assertTrue("${wrong.size} under the editor's pictures:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }
}
