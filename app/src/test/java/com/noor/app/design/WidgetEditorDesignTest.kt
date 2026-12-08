package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.ThemeMode
import com.noor.app.widget.TextColor
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.editor.EditorModel
import com.noor.app.widget.editor.EditorPart
import com.noor.app.widget.editor.EditorTab
import com.noor.app.widget.editor.WidgetEditor
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33) The widget editor, every tab and state, in English and Arabic, on a common phone (360×760 dp), a small one
 * (320×568), on its side, with the largest text and in the light theme, into build/design/wedit/. The widget at the top
 * is the real one (the home screen's own views) at 14:10 on 4 November 2026 in Dubai. Software renders, not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h800dp-xhdpi")
class WidgetEditorDesignTest {
    // (0.35 release) The page's own work comes back to the main thread, as on a phone. By default the test's dispatcher
    // is "unconfined": after a withContext(Dispatchers.Default) the editor carried on on the background thread (400 of
    // 420 times here), set its state and applied the widget's views there while the main thread laid the page out, and
    // now and then the two met ("performMeasureAndLayout called during measure layout": GitHub's run of 0.35).
    @OptIn(androidx.compose.ui.test.ExperimentalTestApi::class)
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>(kotlinx.coroutines.test.StandardTestDispatcher())
    private val out = "build/design/wedit"

    @Test fun everyTabAndState() {
        val rig = WidgetEditorRig(rule)
        rig.start()
        val at = RenderHarness.at(14, 10)
        var m: EditorModel? = null
        fun open(kind: WidgetKind, o: WidgetOptions, size: Pair<Int, Int>, own: Boolean = true, wall: List<Color>? = null, glow: Float? = null) =
            rig.show { WidgetEditor(kind, o, size, {}, {}, onApplyAll = if (own) ({}) else null, own = own, onAdd = if (own) null else ({}), at = at, wall = wall, model = { m = it }, glow = glow) }
        fun tab(t: EditorTab) = rig.onMain { m!!.part = null; m!!.tab = t }
        fun part(p: EditorPart) = rig.onMain { m!!.choose(p) }
        val next = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.COMPACT)
        val wide = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.WIDE)
        val today = WidgetKind.TODAY.defaults.copy(layout = WidgetLayout.COLUMNS)

        for (lang in listOf("en", "ar")) {
            rig.language(lang == "ar"); rig.w = 360; rig.h = 760; rig.fontScale = 1f; rig.theme = ThemeMode.DARK
            // The page's first moment: every part that can be touched glows once and fades (held here at its middle and its height).
            open(WidgetKind.NEXT, wide, 360 to 176, glow = 0.5f); rig.shot(out, "next_wide_open_glow50_$lang")
            open(WidgetKind.NEXT, wide, 360 to 176, glow = 1f); rig.shot(out, "next_wide_open_glow100_$lang")
            open(WidgetKind.TODAY, today, 360 to 176, glow = 1f); rig.shot(out, "today_open_glow100_$lang")
            // Next prayer, wide: the four tabs, and the parts touched.
            open(WidgetKind.NEXT, wide, 360 to 176)
            rig.shot(out, "next_wide_style_$lang")
            tab(EditorTab.COLOURS); rig.shot(out, "next_wide_colours_$lang")
            tab(EditorTab.SHOW); rig.shot(out, "next_wide_show_$lang")
            tab(EditorTab.MORE); rig.shot(out, "next_wide_more_$lang")
            part(EditorPart.COUNT); rig.shot(out, "next_wide_part_countdown_$lang")
            part(EditorPart.ICON); rig.shot(out, "next_wide_part_icon_$lang")
            part(EditorPart.PLACE); rig.shot(out, "next_wide_part_place_$lang")
            part(EditorPart.LATER); rig.shot(out, "next_wide_part_later_$lang")
            // A change made: Undo wakes; the dates on, and their part.
            rig.onMain { m!!.set(m!!.o.copy(hijri = true, gregorian = true)); m!!.choose(EditorPart.PLACE) }
            rig.shot(out, "next_wide_part_place_dates_$lang")
            // Today's prayers: its list.
            open(WidgetKind.TODAY, today, 360 to 176)
            rig.shot(out, "today_style_$lang")
            tab(EditorTab.SHOW); rig.shot(out, "today_show_$lang")
            part(EditorPart.LIST); rig.shot(out, "today_part_list_$lang")
            // The small widget.
            open(WidgetKind.NEXT, next, 176 to 84)
            rig.shot(out, "next_compact_style_$lang")
            tab(EditorTab.SHOW); rig.shot(out, "next_compact_show_$lang")
            // A small phone.
            rig.w = 320; rig.h = 568
            open(WidgetKind.NEXT, wide, 360 to 176)
            rig.shot(out, "small_next_wide_style_$lang")
            tab(EditorTab.SHOW); rig.shot(out, "small_next_wide_show_$lang")
            tab(EditorTab.COLOURS); rig.shot(out, "small_next_wide_colours_$lang")
            // The largest text.
            rig.w = 360; rig.h = 760; rig.fontScale = 2f
            open(WidgetKind.NEXT, wide, 360 to 176)
            rig.shot(out, "font200_next_wide_style_$lang")
            tab(EditorTab.SHOW); rig.shot(out, "font200_next_wide_show_$lang")
            tab(EditorTab.MORE); rig.shot(out, "font200_next_wide_more_$lang")
            part(EditorPart.COUNT); rig.shot(out, "font200_next_wide_part_countdown_$lang")
            // (0.33's review round: the smallest phone at the largest text, where the tabs show their signs alone.)
            rig.w = 320; rig.h = 568
            open(WidgetKind.NEXT, wide, 360 to 176)
            rig.shot(out, "small200_next_wide_style_$lang")
            tab(EditorTab.SHOW); rig.shot(out, "small200_next_wide_show_$lang")
            rig.w = 360; rig.h = 760
            rig.fontScale = 1f
        }
        rig.language(false)
        // The other kinds.
        open(WidgetKind.NEXT, WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.TALL), 360 to 372); rig.shot(out, "next_tall_style_en")
        tab(EditorTab.SHOW); rig.shot(out, "next_tall_show_en")
        open(WidgetKind.SKY, WidgetKind.SKY.defaults.copy(layout = WidgetLayout.ARC), 360 to 176); rig.shot(out, "sky_style_en")
        part(EditorPart.ARC); rig.shot(out, "sky_part_arc_en")
        open(WidgetKind.NEXT, WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.TALL), 360 to 372, glow = 1f); rig.shot(out, "next_tall_open_glow100_en")
        open(WidgetKind.RING, WidgetKind.RING.defaults.copy(layout = WidgetLayout.RING), 176 to 176); rig.shot(out, "ring_style_en")
        part(EditorPart.RING); rig.shot(out, "ring_part_ring_en")
        open(WidgetKind.STRIP, WidgetKind.STRIP.defaults.copy(layout = WidgetLayout.ROW), 360 to 84); rig.shot(out, "strip_style_en")
        tab(EditorTab.SHOW); rig.shot(out, "strip_show_en")
        open(WidgetKind.DATE, WidgetKind.DATE.defaults.copy(layout = WidgetLayout.SQUARE), 176 to 176); rig.shot(out, "date_style_en")
        tab(EditorTab.COLOURS); rig.shot(out, "date_colours_en")
        // The defaults for new widgets (Settings → Widgets): no shape chosen.
        open(WidgetKind.TODAY, WidgetKind.TODAY.defaults, 360 to 176, own = false); rig.shot(out, "defaults_today_style_en")
        tab(EditorTab.MORE); rig.shot(out, "defaults_today_more_en")
        // Colours: a colour of one's own, a colour that would not read (the page says so), two colours.
        open(WidgetKind.TODAY, today.copy(background = WidgetBackground.DARK, textColor = TextColor.CUSTOM, textCustom = 0xFFE5484D.toInt()), 360 to 176)
        tab(EditorTab.COLOURS); rig.shot(out, "today_colours_warning_en")
        open(WidgetKind.NEXT, wide.copy(background = WidgetBackground.GRADIENT), 360 to 176)
        tab(EditorTab.COLOURS); rig.shot(out, "next_wide_colours_gradient_en")
        open(WidgetKind.NEXT, wide.copy(background = WidgetBackground.GLASS, opacity = 60), 360 to 176, wall = listOf(Color(0xFFDCE6F2), Color(0xFFBFD0E6), Color(0xFFF2E3D0)))
        tab(EditorTab.COLOURS); rig.shot(out, "next_wide_colours_glass_lightwall_en")
        // The light theme.
        rig.theme = ThemeMode.LIGHT
        open(WidgetKind.NEXT, wide, 360 to 176); rig.shot(out, "light_next_wide_style_en")
        tab(EditorTab.SHOW); rig.shot(out, "light_next_wide_show_en")
        tab(EditorTab.COLOURS); rig.shot(out, "light_next_wide_colours_en")
        open(WidgetKind.TODAY, today.copy(background = WidgetBackground.DARK, textColor = TextColor.CUSTOM, textCustom = 0xFFE5484D.toInt()), 360 to 176)
        tab(EditorTab.COLOURS); rig.shot(out, "light_today_colours_custom_en")
        open(WidgetKind.NEXT, wide, 360 to 176); part(EditorPart.COUNT); rig.shot(out, "light_next_wide_part_countdown_en")
        rig.theme = ThemeMode.DARK
        // A phone on its side, and a foldable's inner screen.
        rig.w = 760; rig.h = 360
        open(WidgetKind.NEXT, wide, 360 to 176); rig.shot(out, "side_next_wide_style_en")
        tab(EditorTab.SHOW); rig.shot(out, "side_next_wide_show_en")
        rig.w = 700; rig.h = 780
        open(WidgetKind.TODAY, today, 360 to 176); rig.shot(out, "fold_today_style_en")
    }
}
