package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.activity.ComponentActivity
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.Page
import com.noor.app.widget.WidgetControl
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.editor.ColoursTab
import com.noor.app.widget.editor.ControlBlock
import com.noor.app.widget.editor.EditorBar
import com.noor.app.widget.editor.EditorChips
import com.noor.app.widget.editor.EditorHint
import com.noor.app.widget.editor.EditorModel
import com.noor.app.widget.editor.EditorPart
import com.noor.app.widget.editor.EditorSegments
import com.noor.app.widget.editor.EditorStage
import com.noor.app.widget.editor.EditorTab
import com.noor.app.widget.editor.LooksRow
import com.noor.app.widget.editor.MoreTab
import com.noor.app.widget.editor.PartPanel
import com.noor.app.widget.editor.ShapesRow
import com.noor.app.widget.editor.ShowTab
import com.noor.app.widget.editor.WidgetEditor
import com.noor.app.widget.editor.rememberEditorModel
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant

/**
 * (0.33) Three ways the widget editor could be laid out, drawn from the same real parts so they can be judged side by
 * side (docs/WEDIT_033_NOTES.md says which was chosen and why), into build/design/wedit/concepts/:
 *
 *  A. The widget pinned; four tabs, the first holding the ready-made looks and the shapes (the one built).
 *  B. The widget pinned; the ready-made looks always in view under it; then four tabs (Layout, Look, Show, More).
 *  C. The widget pinned; no tabs: one row naming the widget's parts, and the panel of the one chosen.
 *
 * Each at its opening state and with the countdown chosen. Software renders, not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h800dp-xhdpi")
class WidgetEditorConceptsDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val out = "build/design/wedit/concepts"

    @Test fun threeConcepts() {
        val rig = WidgetEditorRig(rule)
        rig.start()
        val at = RenderHarness.at(14, 10)
        val wide = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.WIDE)
        var m: EditorModel? = null
        val shots = ArrayList<Bitmap>()
        for (lang in listOf("en", "ar")) {
            rig.language(lang == "ar")
            val row = ArrayList<Bitmap>()
            rig.show { WidgetEditor(WidgetKind.NEXT, wide, 360 to 176, {}, {}, onApplyAll = {}, at = at, model = { m = it }) }
            row += rig.shot(out, "a_open_$lang")
            rig.onMain { m!!.choose(EditorPart.COUNT) }
            row += rig.shot(out, "a_countdown_$lang")
            rig.show { ConceptB(wide, at) { m = it } }
            row += rig.shot(out, "b_open_$lang")
            rig.onMain { m!!.choose(EditorPart.COUNT) }
            row += rig.shot(out, "b_countdown_$lang")
            rig.show { ConceptC(wide, at) { m = it } }
            row += rig.shot(out, "c_open_$lang")
            rig.onMain { m!!.choose(EditorPart.COUNT) }
            row += rig.shot(out, "c_countdown_$lang")
            // Side by side.
            val gap = 24
            val sheet = Bitmap.createBitmap(row.sumOf { it.width } + gap * (row.size + 1), row.maxOf { it.height } + 2 * gap, Bitmap.Config.ARGB_8888)
            val cv = Canvas(sheet); cv.drawColor(0xFF30343C.toInt())
            var x = gap
            for (b in row) { cv.drawBitmap(b, x.toFloat(), gap.toFloat(), null); x += b.width + gap }
            File(File(out).apply { mkdirs() }, "side_by_side_$lang.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
            shots += sheet
        }
    }

    /** B: the looks always in view under the widget, then Layout, Look, Show and More. */
    @Composable
    private fun ConceptB(o: WidgetOptions, at: Instant, model: (EditorModel) -> Unit) {
        val m = rememberEditorModel(WidgetKind.NEXT, true, 360 to 176, o)
        model(m)
        var tab by remember { mutableIntStateOf(0) }
        Column(Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues())) {
            EditorBar(m, stringResource(WidgetKind.NEXT.nameRes)) {}
            EditorStage(m, 228.dp, Modifier.padding(horizontal = Page.Margin), at)
            Column(Modifier.padding(horizontal = Page.Margin).padding(top = 12.dp, bottom = 12.dp)) { LooksRow(m, at) }
            EditorSegments(listOf("Layout", "Look", "Show", "More"), if (m.part != null) 2 else tab, { m.part = null; tab = it }, Modifier.padding(horizontal = Page.Margin))
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Page.Margin).padding(top = 14.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val part = m.part
                if (part != null) PartPanel(m, part) else when (tab) {
                    0 -> { ShapesRow(m, at); ControlBlock(m, WidgetControl.TEXT_SIZE); ControlBlock(m, WidgetControl.ALIGN) }
                    1 -> ColoursTab(m)
                    2 -> ShowTab(m)
                    else -> MoreTab(m, {}, null)
                }
            }
        }
    }

    /** C: no tabs. A row names the widget's parts (and "Looks", "Background", "More"); the panel of the one chosen under it. */
    @Composable
    private fun ConceptC(o: WidgetOptions, at: Instant, model: (EditorModel) -> Unit) {
        val m = rememberEditorModel(WidgetKind.NEXT, true, 360 to 176, o)
        model(m)
        var chip by remember { mutableIntStateOf(0) }
        val parts = EditorPart.entries.filter { m.partShown(it) }
        val names = listOf("Looks", "Background") + parts.map { stringResource(it.title) } + listOf("More")
        Column(Modifier.fillMaxSize().padding(WindowInsets.safeDrawing.asPaddingValues())) {
            EditorBar(m, stringResource(WidgetKind.NEXT.nameRes)) {}
            EditorStage(m, 228.dp, Modifier.padding(horizontal = Page.Margin), at)
            EditorHint(m)
            val chosen = m.part?.let { 2 + parts.indexOf(it) } ?: chip
            Column(Modifier.padding(horizontal = Page.Margin)) {
                EditorChips(names.mapIndexed { i, n -> i to n }, chosen) { i -> chip = i; m.part = parts.getOrNull(i - 2); if (m.part != null) m.tab = EditorTab.SHOW }
            }
            Column(Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = Page.Margin).padding(top = 14.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                val part = m.part
                when {
                    part != null -> PartPanel(m, part)
                    chosen == 0 -> { LooksRow(m, at); ShapesRow(m, at); ControlBlock(m, WidgetControl.TEXT_SIZE) }
                    chosen == 1 -> ColoursTab(m)
                    else -> MoreTab(m, {}, null)
                }
            }
        }
    }
}
