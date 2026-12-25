package com.noor.app.ui.adhan

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.test.core.app.ActivityScenario
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.components.NoorSheet
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.studio.*
import com.noor.app.util.Formatter
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/** Throwaway: how much of each sheet's last button is seen. */
@OptIn(ExperimentalMaterial3Api::class)
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h640dp-xhdpi")
class ThrowSheetsTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun measure() {
        com.noor.app.sky.RealSky.forceOff = true
        val out = StringBuilder()
        val app = RuntimeEnvironment.getApplication()
        val f = Formatter(false, com.noor.app.design.RenderHarness.DUBAI.numerals, com.noor.app.design.RenderHarness.DUBAI.timeFormat)
        fun s(id: Int) = app.getString(id)
        val sheets = listOf<Triple<String, String, @Composable () -> Unit>>(
            Triple("stop after, own length", s(R.string.a027_done)) { StopAfterSheet(90, f, {}, {}) },
            Triple("four things to fix", s(R.string.adhan_action_volume)) {
                val go = {}
                NoorSheet({}, rememberModalBottomSheetState(skipPartiallyExpanded = true)) {
                    FixList(listOf(Issue(s(R.string.adhan_warn_notifications), s(R.string.adhan_action_notifications), go), Issue(s(R.string.adhan_warn_fullscreen), s(R.string.adhan_action_allow), go),
                        Issue(s(R.string.adhan_warn_exact), s(R.string.adhan_action_exact), go), Issue(s(R.string.adhan_warn_volume), s(R.string.adhan_action_volume), go)), "4 things to fix")
                }
            },
            Triple("a colour", s(R.string.studio_done)) { ColourSheet(0xFFD4AF37.toInt(), {}, {}) },
            Triple("the face's language", s(R.string.studio_done)) { LanguageSheet(com.noor.prayer.face.FaceDesign(), StudioActions(), {}) },
        )
        for ((w, h) in listOf(320 to 568, 360 to 640, 411 to 915, 891 to 411)) for (scale in listOf(1f, 1.3f)) for ((name, last, content) in sheets) {
            RuntimeEnvironment.setQualifiers("en-w${w}dp-h${h}dp-${if (w > h) "land" else "port"}-xhdpi"); RuntimeEnvironment.setFontScale(scale)
            ActivityScenario.launch(ComponentActivity::class.java).use { sc ->
                sc.onActivity { a -> a.setContent { NoorTheme(ThemeMode.DARK) { NoorBackground { content() } } } }
                rule.mainClock.advanceTimeBy(2000); rule.waitForIdle()
                val n = rule.onAllNodes(hasText(last)).fetchSemanticsNodes().lastOrNull()
                val scrolls = rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange)).fetchSemanticsNodes().map { it.config.getOrNull(SemanticsProperties.VerticalScrollAxisRange)!!.maxValue() / it.layoutInfo.density.density }
                val px = n?.layoutInfo?.density?.density ?: 1f
                out.appendLine("sheet $w x $h, text $scale, $name: last button \"$last\" ${n?.size?.height?.div(px)} dp high, seen ${n?.boundsInRoot?.height?.div(px)} dp; scrolls $scrolls")
            }
        }
        println(out)
        File("build/screenshots").apply { mkdirs() }.let { File(it, "throw_sheets.txt.png").writeText(out.toString()) }
    }
}
