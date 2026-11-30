package com.noor.app.design

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Redo
import androidx.compose.material.icons.automirrored.rounded.Undo
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.NavBar
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.components.NoorButton
import com.noor.app.ui.components.TonalColors
import com.noor.app.ui.settings.FootnoteStyle
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.StudioBench
import com.noor.app.ui.watch.WatchCase
import com.noor.app.ui.watch.studio.FaceCanvas
import com.noor.app.ui.watch.studio.LayoutPanel
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioTab
import com.noor.app.ui.watch.studio.StudioTabs
import com.noor.app.ui.watch.studio.templateName
import com.noor.prayer.face.FaceTemplates
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * The three ways Minhad Studio could have been made again in 0.33, side by side (build/design/studio033/concepts.png;
 * docs/STUDIO_033_NOTES.md says why A was chosen):
 * - **A, two modes round one watch** (built: the real page): a gallery to choose from, then the watch as the editor.
 * - **B, one page**: the watch held at the top, a strip of the designs under it, then the tabs: choosing and editing
 *   on one screen.
 * - **C, the watch alone**: the watch as large as the screen allows, one row of choices at a time under it, the kind
 *   of choice changed by swiping, as on the watch itself.
 * B and C are sketches made of the app's real parts (the face's renderer, the page's sky, its buttons), not working
 * editors. Software renders.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class StudioConceptsTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private var concept by mutableIntStateOf(0)

    @Test fun concepts() {
        // A: the real page.
        val b = StudioBench(rule)
        b.start()
        b.open(StudioState(FaceTemplates.HORIZON)); val a1 = b.picture()
        b.open(StudioState(FaceTemplates.HORIZON), customising = true); val a2 = b.picture()
        b.open(StudioState(FaceTemplates.HORIZON, selected = com.noor.prayer.face.Slot.TOP), customising = true); val a3 = b.picture()
        StudioBench.write(a1, "concept_a_choose"); StudioBench.write(a2, "concept_a_customise"); StudioBench.write(a3, "concept_a_place")
        // B and C: sketches.
        rule.activity.runOnUiThread {
            rule.activity.setContentView(androidx.compose.ui.platform.ComposeView(rule.activity).apply {
                setContent { NoorTheme(ThemeMode.DARK) { NoorBackground { if (concept == 0) ConceptB() else ConceptC() } } }
            })
        }
        rule.waitForIdle()
        val pb = shot(); StudioBench.write(pb, "concept_b_one_page")
        concept = 1; rule.waitForIdle()
        val pc = shot(); StudioBench.write(pc, "concept_c_watch_alone")
        StudioBench.sheet("concepts", listOf("A  choose" to a1, "A  customise" to a2, "A  a place opened" to a3, "B  one page" to pb, "C  the watch alone" to pc), height = 1100)
    }

    private fun shot(): Bitmap {
        val root = rule.activity.window.decorView
        return Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888).also { root.draw(android.graphics.Canvas(it)) }
    }

    @Composable
    private fun ConceptB() {
        val c = NoorTheme.colors
        val d = FaceTemplates.HORIZON
        Column(Modifier.fillMaxSize().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(horizontal = 16.dp)) { NavBar("Minhad Studio", {}) }
            WatchCase(diameter = 190.dp) { FaceCanvas(d, StudioBench.DUBAI, false, Modifier.fillMaxSize(), clock = StudioBench.MOMENT) }
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (t in FaceTemplates.all) Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    FaceCanvas(t, StudioBench.DUBAI, false, Modifier.size(64.dp), clock = StudioBench.MOMENT)
                    Text(templateName(t.id), style = MaterialTheme.typography.labelMedium, color = if (t.id == d.id) c.goldText else c.textSecondary, modifier = Modifier.padding(top = 4.dp))
                }
            }
            StudioTabs(StudioTab.LAYOUT, {}, Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            Column(Modifier.weight(1f).padding(horizontal = 16.dp)) { LayoutPanel(d, null, {}) { _, _ -> } }
            NoorButton("Set on my watch", {}, Modifier.fillMaxWidth().padding(16.dp))
        }
    }

    @Composable
    private fun ConceptC() {
        val c = NoorTheme.colors
        val d = FaceTemplates.HORIZON
        Column(Modifier.fillMaxSize().padding(top = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.padding(horizontal = 16.dp)) {
                NavBar("Horizon", {})
                Row(Modifier.align(Alignment.CenterEnd)) {
                    for (i in listOf(Icons.AutoMirrored.Rounded.Undo, Icons.AutoMirrored.Rounded.Redo)) Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) { Icon(i, null, tint = c.goldText) }
                }
            }
            Spacer(Modifier.height(24.dp))
            WatchCase(diameter = 340.dp) { FaceCanvas(d, StudioBench.DUBAI, false, Modifier.fillMaxSize(), clock = StudioBench.MOMENT) }
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
                for ((i, t) in listOf("LAYOUT", "COLOUR", "DIAL", "ALWAYS-ON").withIndex())
                    Text(t, style = MaterialTheme.typography.labelMedium.copy(letterSpacing = 1.sp, fontWeight = if (i == 1) FontWeight.SemiBold else FontWeight.Medium), color = if (i == 1) c.goldText else c.textMuted)
            }
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp)) { for (i in 0..3) Box(Modifier.size(5.dp).clip(CircleShape).background(if (i == 1) c.textPrimary else c.textMuted.copy(alpha = 0.4f))) }
            Spacer(Modifier.height(18.dp))
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                for (p in FaceTemplates.Palette.entries) Box(Modifier.size(52.dp).clip(CircleShape).background(if (p == FaceTemplates.Palette.GOLD) c.textPrimary else Color.Transparent).padding(4.dp).clip(CircleShape).background(Color(p.accent)))
            }
            Text("Gold", style = FootnoteStyle, color = c.textSecondary, modifier = Modifier.padding(top = 8.dp))
            Spacer(Modifier.weight(1f))
            Box(Modifier.padding(horizontal = 16.dp).fillMaxWidth().clip(RoundedCornerShape(50)).background(TonalColors.fill(c)).height(0.dp))
            NoorButton("Set on my watch", {}, Modifier.fillMaxWidth().padding(16.dp))
        }
    }
}
