package com.noor.app

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.noor.app.data.ThemeMode
import com.noor.app.design.TextFindings
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.editor.EditorFoot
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
 * (Night hunt J41, 25 December 2026) The foot of a new widget's page, "Add to home screen" and then "On your home screen": as
 * high after as before (nothing on the page moves), one of the two said and never both, no word broken or cut, in the eleven
 * languages, on 320, 360 and 411 dp, with the text at 1.0, 1.3 and 2.0; and nothing at all for a widget placed before.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class WidgetEditorFootTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theFootKeepsItsHeightAndItsWords() {
        data class Look(val tag: String, val w: Int, val scale: Float, val can: Boolean, val added: Boolean)
        fun config(l: Look) = Configuration(rule.activity.resources.configuration).apply { setLocale(Locale(l.tag)); fontScale = l.scale }
        var look by mutableStateOf(Look("en", 360, 1f, true, false))
        var high = -1
        rule.setContent {
            val conf = config(look)
            val ctx = rule.activity.createConfigurationContext(conf)
            val way = if (conf.layoutDirection == android.view.View.LAYOUT_DIRECTION_RTL) LayoutDirection.Rtl else LayoutDirection.Ltr
            // (The narrow page at the window's left whatever the language: its edges are measured from there.)
            CompositionLocalProvider(LocalAmbientMotion provides false, LocalConfiguration provides conf, LocalContext provides ctx, LocalDensity provides Density(ctx), LocalLayoutDirection provides LayoutDirection.Ltr) {
                NoorTheme(ThemeMode.DARK) {
                    NoorBackground {
                        Box(Modifier.fillMaxSize(), contentAlignment = AbsoluteAlignment.TopLeft) {
                            CompositionLocalProvider(LocalLayoutDirection provides way) {
                                key(look) { Box(Modifier.width(look.w.dp)) { Column(Modifier.onSizeChanged { high = it.height }) { EditorFoot(if (look.can) ({}) else null, look.added) } } }
                            }
                        }
                    }
                }
            }
        }
        fun height(l: Look): Int { high = 0; look = l; rule.waitForIdle(); return high }
        val wrong = ArrayList<String>()
        for (l in Langs.shipped) for (w in listOf(320, 360, 411)) for (scale in listOf(1f, 1.3f, 2f)) {
            val name = "${l.tag} $w ${(scale * 100).toInt()}"
            val words = rule.activity.createConfigurationContext(config(Look(l.tag, w, scale, true, false)))
            val add = hasText(words.getString(R.string.w_widgets_add)); val there = hasText(words.getString(R.string.w_widgets_placed))
            fun said() = rule.onAllNodes(add).fetchSemanticsNodes().size to rule.onAllNodes(there).fetchSemanticsNodes().size
            fun check(state: String, expected: Pair<Int, Int>) {
                if (said() != expected) wrong += "$name $state: said ${said()}, not $expected"
                wrong += TextFindings.of(rule, "$name $state", w * 2f).filter { "cut short" in it || "broken inside a word" in it || "past the screen" in it }
                if (l.tag == "de" || l.tag == "ar") TextFindings.save(rule.activity.window.decorView, "build/design/foot", "$name $state".replace(' ', '_'))
            }
            val before = height(Look(l.tag, w, scale, true, false)); check("new", 1 to 0)
            val after = height(Look(l.tag, w, scale, false, true)); check("placed", 0 to 1)
            if (before != after || before <= 0) wrong += "$name: $before px high before, $after after"
            if (height(Look(l.tag, w, scale, false, false)) != 0) wrong += "$name: a foot for a widget placed before"
        }
        assertTrue("${wrong.size} at the foot of the page:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }
}
