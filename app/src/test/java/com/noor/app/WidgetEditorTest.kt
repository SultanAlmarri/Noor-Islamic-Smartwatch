package com.noor.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.click
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import com.noor.app.design.RenderHarness
import com.noor.app.design.WidgetEditorRig
import com.noor.app.widget.CountStyle
import com.noor.app.widget.IconStyle
import com.noor.app.widget.MainNumber
import com.noor.app.widget.ShuruqChoice
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetControl
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.editor.EditorModel
import com.noor.app.widget.editor.EditorPart
import com.noor.app.widget.editor.EditorTab
import com.noor.app.widget.editor.WidgetEditor
import com.noor.app.widget.editor.tabsOf
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

/**
 * (0.33) The redesigned widget editor, held to what the old one did and to what it promises (the page itself, driven as
 * a hand would; Robolectric, not a phone):
 *
 *  1. **Every option is still there, and nothing else.** For every kind and every layout, in English and Arabic (and
 *     with the choices that others wait for made), the choices the page really shows, walking its tabs and every panel
 *     its rows lead to, are exactly those [com.noor.app.widget.WidgetOffers.offer] offers for that widget (shown, or
 *     shown waiting). (`WidgetEveryOptionTest` proves that an offered choice changes the widget and no other does.)
 *  2. **The tasks a person would try**, each done with the touches counted in docs/WEDIT_033_NOTES.md, and the widget's
 *     options checked after: show the Hijri date; make it darker; make the text bigger; the wide shape; put it back
 *     (Undo, and the original look); show Shuruq; touch the countdown on the widget and hide its seconds.
 *  3. **Words**: no Arabic on the English page and no English on the Arabic one; everything that can be touched says
 *     what it is to a screen reader, and is 48 dp to touch at least one way and 44 the other.
 *  4. **Room**: on a small phone (320×568 dp) and a common one, in both languages, with the text at 100 % and 130 %,
 *     no words are cut; at 200 % none of the tabs', rows' or panels' own words are.
 *
 * A report in build/widgets033/editor.txt. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h800dp-xhdpi")
class WidgetEditorTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val rig by lazy { WidgetEditorRig(rule) }
    private var m: EditorModel? = null
    private var saved: WidgetOptions? = null
    private val at = RenderHarness.at(14, 10)
    private val report = StringBuilder()
    private val problems = ArrayList<String>()

    private fun open(kind: WidgetKind, o: WidgetOptions, size: Pair<Int, Int>, own: Boolean = true) {
        saved = o
        rig.show { WidgetEditor(kind, o, size, { saved = it }, {}, onApplyAll = if (own) ({}) else null, own = own, onAdd = if (own) null else ({}), at = at, model = { m = it }) }
    }
    private fun tab(t: EditorTab) = rig.onMain { m!!.part = null; m!!.tab = t }

    private fun nodes(): List<SemanticsNode> = rule.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
    private fun tags(prefix: String): List<String> = nodes().mapNotNull { it.config.getOrNull(SemanticsProperties.TestTag) }.filter { it.startsWith(prefix) }.map { it.removePrefix(prefix) }

    /** A touch on what says [text] (a tab, a row, a tile), brought into view first where it can scroll. */
    private fun touch(text: String) {
        val node = rule.onAllNodes(androidx.compose.ui.test.hasText(text) and androidx.compose.ui.test.hasClickAction()).onFirst()
        runCatching { node.performScrollTo() }
        node.performClick()
        rig.settle()
    }

    @Test fun theEditor() {
        rig.start()
        everyOptionIsThereAndNothingElse()
        theTasks()
        wordsAndTouch()
        room()
        File("build/widgets033").apply { mkdirs() }.resolve("editor.txt").writeText(report.toString() + "\nPROBLEMS (${problems.size}):\n" + problems.joinToString("\n"))
        assertTrue("The editor:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    // ---- 1 ----

    /** The choices the page shows for the widget open, walking the tabs and every panel a row leads to. */
    private fun shownChoices(kind: WidgetKind): Set<String> {
        val seen = HashSet<String>()
        for (t in tabsOf(kind)) { tab(t); seen += tags("wc:") }
        if (EditorTab.SHOW in tabsOf(kind)) {
            tab(EditorTab.SHOW)
            for (p in tags("part:").filter { it.isNotEmpty() }) {
                tab(EditorTab.SHOW)
                val row = rule.onAllNodes(hasTestTag("part:$p"), useUnmergedTree = true).onFirst()
                runCatching { row.performScrollTo() }
                row.performClick(); rig.settle()
                if (m!!.part?.name != p) problems += "${kind.name}: the row of $p does not open its panel (${m!!.part})"
                seen += tags("wc:")
            }
        }
        return seen
    }

    private fun everyOptionIsThereAndNothingElse() {
        // Its dependants: the choices others wait for, made.
        val bases: List<Pair<String, (WidgetOptions) -> WidgetOptions>> = listOf(
            "as it is" to { o -> o },
            "no countdown, no icon, no next prayers" to { o -> o.copy(countdown = false, showIcon = false, showLater = false) },
            "the Adhan time large, in words, icons in one colour, a colour of one's own" to { o -> o.copy(main = MainNumber.ADHAN, countStyle = CountStyle.WORDS, icons = IconStyle.MONO, background = WidgetBackground.GRADIENT) },
        )
        var cases = 0
        for (lang in listOf("en", "ar")) {
            rig.language(lang == "ar")
            for (kind in WidgetKind.entries) for (layout in kind.layouts) for ((bn, base) in if (lang == "en") bases else bases.take(1)) {
                val o = base(kind.defaults.copy(layout = layout))
                open(kind, o, layout.baseW to layout.baseH)
                val offered = WidgetControl.entries.filter { m!!.offer(it).shown && it.name != "ORDER" }.map { it.name }.toSet()
                val shown = shownChoices(kind)
                cases++
                report.append("$lang ${kind.name} ${layout.name} ($bn): ${shown.sorted().joinToString(" ")}\n")
                if (shown != offered) problems += "$lang ${kind.name} ${layout.name} ($bn): offered but not on the page ${(offered - shown).sorted()}, on the page but not offered ${(shown - offered).sorted()}"
            }
            // The defaults for new widgets, no shape chosen: what any of the kind's layouts would show.
            for (kind in WidgetKind.entries) {
                open(kind, kind.defaults, kind.previewDp, own = false)
                val offered = WidgetControl.entries.filter { m!!.offer(it).shown && it.name != "ORDER" }.map { it.name }.toSet()
                val shown = shownChoices(kind)
                cases++
                if (shown != offered) problems += "$lang defaults ${kind.name}: offered but not on the page ${(offered - shown).sorted()}, on the page but not offered ${(shown - offered).sorted()}"
            }
        }
        report.append("1. every option: $cases widgets walked\n")
        assertTrue("walked", cases > 40)
    }

    // ---- 2 ----

    private fun theTasks() {
        rig.language(false)
        val wide = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.WIDE)
        fun task(name: String, touches: Int, ok: Boolean) {
            report.append("2. task \"$name\": $touches ${if (touches == 1) "touch" else "touches"} ${if (ok) "done" else "NOT DONE"}\n")
            if (!ok) problems += "task \"$name\" did not do it: ${saved?.encode()}"
        }
        open(WidgetKind.NEXT, wide, 360 to 176)
        // "Make it darker": the page opens on the ready-made looks.
        touch("Dark")
        task("make it darker", 1, saved!!.background == WidgetBackground.DARK)
        // "Make it show the Hijri date."
        touch("Show"); touch("Hijri date")
        task("show the Hijri date", 2, saved!!.hijri)
        // "Put it back how it was": Undo, once for each change.
        rule.onNode(hasContentDescription("Undo")).performClick(); rig.settle()
        rule.onNode(hasContentDescription("Undo")).performClick(); rig.settle()
        task("put it back how it was (Undo, a touch a change)", 2, saved == wide)
        rule.onNode(hasContentDescription("Redo")).performClick(); rig.settle()
        if (saved!!.background != WidgetBackground.DARK || saved!!.hijri) problems += "Redo: ${saved!!.encode()}"
        // ... or everything at once: More, Back to the original look (which Undo takes back in turn).
        touch("More"); touch("Back to the original look")
        task("put it back how it was (the original look)", 2, saved == wide)
        rule.onNode(hasContentDescription("Undo")).performClick(); rig.settle()
        if (saved!!.background != WidgetBackground.DARK) problems += "the original look cannot be undone: ${saved!!.encode()}"
        // "Make the text bigger": Style, the slider.
        touch("Style")
        val slider = rule.onNode(SemanticsMatcher("the text size slider") { it.config.contains(SemanticsActions.SetProgress) })
        runCatching { slider.performScrollTo() }
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(1.2f) }; rig.settle()
        task("make the text bigger", 1, saved!!.textScale > 100)
        // "Switch to the wide shape", from the small one.
        open(WidgetKind.NEXT, WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.COMPACT), 176 to 84)
        touch("Wide")
        task("switch to the wide shape", 1, saved!!.layout == WidgetLayout.WIDE)
        // "Show Shuruq" on the strip (which starts without it).
        open(WidgetKind.STRIP, WidgetKind.STRIP.defaults.copy(layout = WidgetLayout.ROW), 360 to 84)
        touch("Show"); touch("Shuruq")
        task("show Shuruq", 2, saved!!.shuruqShown == ShuruqChoice.SHOW && saved!!.shuruq)
        // Pointing: a touch on the countdown on the widget itself, then its seconds off.
        open(WidgetKind.NEXT, wide, 360 to 176)
        val spot = m!!.spots.first { it.part == EditorPart.COUNT }.box
        val stage = rule.onNode(hasContentDescription("Your widget", substring = true))
        val bounds = stage.fetchSemanticsNode().size
        stage.performTouchInput { click(Offset(spot.centerX() / 360f * bounds.width, spot.centerY() / 176f * bounds.height)) }; rig.settle()
        if (m!!.part != EditorPart.COUNT) problems += "a touch on the countdown chose ${m!!.part}"
        touch("Seconds")
        task("touch the countdown, hide its seconds", 2, !saved!!.seconds)
        // A touch on the widget's empty background leads to Colours.
        rig.onMain { m!!.choose(null); m!!.tab = EditorTab.STYLE }
        stage.performTouchInput { click(Offset(bounds.width - 3f, 3f)) }; rig.settle()
        if (m!!.tab != EditorTab.COLOURS || m!!.part != null) problems += "a touch on the background: ${m!!.tab} ${m!!.part}"
    }

    // ---- 3 ----

    private val arabicLetters = Regex("[\\u0600-\\u06FF\\u0750-\\u077F\\u08A0-\\u08FF\\uFB50-\\uFDFF\\uFE70-\\uFEFF]")
    private val latinLetters = Regex("[A-Za-z]")

    /** Every page of the editor for the widget open: its tabs, and each panel. [look] is called on each. */
    private fun everyPage(kind: WidgetKind, look: (String) -> Unit) {
        for (t in tabsOf(kind)) { tab(t); look(t.name) }
        for (p in EditorPart.entries) if (m!!.partShown(p)) { rig.onMain { m!!.choose(p) }; look("part ${p.name}") }
        // The More tab's lines opened.
        tab(EditorTab.MORE)
        for (c in listOf("LANGUAGE", "DIGITS", "TIME_FORMAT", "AFTER", "TAP")) {
            val line = rule.onAllNodes(hasTestTag("wc:$c"), useUnmergedTree = true).fetchSemanticsNodes()
            if (line.isEmpty()) continue
            rule.onAllNodes(androidx.compose.ui.test.hasAnyAncestor(hasTestTag("wc:$c")) and androidx.compose.ui.test.hasClickAction(), useUnmergedTree = true).onFirst().performClick()
            rig.settle(); look("More $c")
        }
    }

    private fun wordsAndTouch() {
        val d = rule.activity.resources.displayMetrics.density
        for (lang in listOf("en", "ar")) {
            rig.language(lang == "ar")
            for ((kind, o) in listOf(WidgetKind.NEXT to WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.TALL, hijri = true, background = WidgetBackground.GRADIENT),
                WidgetKind.TODAY to WidgetKind.TODAY.defaults.copy(layout = WidgetLayout.FULL), WidgetKind.DATE to WidgetKind.DATE.defaults.copy(layout = WidgetLayout.SQUARE))) {
                open(kind, o, o.layout.baseW to o.layout.baseH)
                everyPage(kind) { page ->
                    val all = nodes()
                    for (n in all) {
                        val texts = n.config.getOrNull(SemanticsProperties.Text).orEmpty().map { it.text } + n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty() +
                            listOfNotNull(n.config.getOrNull(SemanticsProperties.StateDescription))
                        for (t in texts) {
                            // (The language's own name is written in it, the digits' in themselves.)
                            if (lang == "en" && arabicLetters.containsMatchIn(t.replace("العربية", "").replace("١٢٣", ""))) problems += "$lang ${kind.name} $page: Arabic on the English page: \"$t\""
                            if (lang == "ar" && latinLetters.containsMatchIn(t.replace("English", ""))) problems += "$lang ${kind.name} $page: English on the Arabic page: \"$t\""
                        }
                    }
                    // What can be touched: named, and large enough.
                    val merged = rule.onAllNodes(SemanticsMatcher("touchable") { it.config.contains(SemanticsActions.OnClick) }).fetchSemanticsNodes()
                    for (n in merged) {
                        val named = n.config.getOrNull(SemanticsProperties.Text).orEmpty().any { it.text.isNotBlank() } || n.config.getOrNull(SemanticsProperties.ContentDescription).orEmpty().any { it.isNotBlank() }
                        if (!named) problems += "$lang ${kind.name} $page: something to touch has no name (at ${n.boundsInRoot})"
                        val w = n.size.width / d; val h = n.size.height / d
                        if (maxOf(w, h) < 47.5f || minOf(w, h) < 43.5f) problems += "$lang ${kind.name} $page: too small to touch (${w.toInt()}×${h.toInt()} dp): ${n.config.getOrNull(SemanticsProperties.Text)} ${n.config.getOrNull(SemanticsProperties.ContentDescription)}"
                    }
                }
            }
        }
        report.append("3. words and touch: every tab and panel of three widgets, in English and Arabic\n")
    }

    // ---- 4 ----

    private fun room() {
        val wide = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.WIDE, hijri = true)
        var looked = 0
        for (lang in listOf("en", "ar")) for ((w, h) in listOf(320 to 568, 360 to 760)) for (font in listOf(1f, 1.3f, 2f)) {
            rig.language(lang == "ar"); rig.w = w; rig.h = h; rig.fontScale = font
            open(WidgetKind.NEXT, wide, 360 to 176)
            everyPage(WidgetKind.NEXT) { page ->
                looked++
                for (n in nodes()) {
                    val text = n.config.getOrNull(SemanticsProperties.Text)?.firstOrNull()?.text ?: continue
                    val layouts = ArrayList<TextLayoutResult>()
                    n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                    val l = layouts.firstOrNull() ?: continue
                    if (!l.hasVisualOverflow) continue
                    // At 200 % the names under the small pictures and the bar's title may end in "…" (they are made to); nothing else, ever.
                    val small = l.layoutInput.maxLines == 1 && l.layoutInput.overflow == androidx.compose.ui.text.style.TextOverflow.Ellipsis && font > 1.5f
                    if (!small) problems += "$lang ${w}×$h font ${font} $page: cut: \"$text\""
                    else report.append("   ($lang ${w}×$h font $font $page: shortened: \"$text\")\n")
                }
            }
        }
        rig.w = 360; rig.h = 760; rig.fontScale = 1f
        report.append("4. room: $looked pages looked at\n")
    }
}
