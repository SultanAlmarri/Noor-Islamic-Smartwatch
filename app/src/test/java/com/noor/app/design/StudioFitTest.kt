package com.noor.app.design

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.noor.app.ui.watch.StudioBench
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioTab
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Slot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Minhad Studio fits (0.33): on a small phone (320 by 568 dp), the owner's width on a short screen (360 by 740), his
 * phone (412 by 915), a tablet upright (600 by 960), a foldable's inner screen (673 by 841), a phone on its side
 * (915 by 412, and 740 by 360), with text at 1.0, 1.3 and 2.0, in English and Arabic, choosing and customising (each
 * tab, and a place opened). For each: nothing that is shown runs off the screen's sides or over another part of the
 * page (the watch, its tools, the tabs, the bar at the foot, the title); everything that can be touched is at least
 * 48 dp wide and 42 dp high (the app's own segmented control is 42 dp high); no word is cut (a line ended in "…", lines
 * hidden), the title included, at every text size, 200 % too (0.33's review: "Minhad S…", "Drag to move it. Dr…",
 * "Always-…" at 200 %), except a name the user gave a design, which may be longer than any line; and no two lines of
 * words lie over each other anywhere on the page (the review: the description over "Galaxy Watch5 Pro is connected"
 * and over "Customise" at 200 %).
 * The pictures are in build/design/studio033 (`fit_*`, sheets `sheet_fit_*`). Software renders, not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w960dp-h960dp-xhdpi")
class StudioFitTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    private val problems = mutableListOf<String>()

    @Test fun everySize() {
        val b = StudioBench(rule)
        b.frame = DpSize(412.dp, 915.dp)
        b.start()
        val sizes = listOf(
            Triple("small", DpSize(320.dp, 568.dp), 1f), Triple("short", DpSize(360.dp, 740.dp), 1f), Triple("short_130", DpSize(360.dp, 740.dp), 1.3f),
            Triple("phone", DpSize(412.dp, 915.dp), 1f), Triple("phone_200", DpSize(412.dp, 915.dp), 2f), Triple("small_200", DpSize(320.dp, 568.dp), 2f),
            Triple("tablet", DpSize(600.dp, 960.dp), 1f), Triple("fold", DpSize(673.dp, 841.dp), 1f),
            Triple("side", DpSize(915.dp, 412.dp), 1f), Triple("side_small", DpSize(740.dp, 360.dp), 1f),
        )
        for ((name, size, scale) in sizes) {
            val shots = mutableListOf<Pair<String, Bitmap>>()
            for (ar in listOf(false, true)) {
                b.frame = size; b.fontScale = scale; b.arabic = ar
                val tag = "${name}_${if (ar) "ar" else "en"}"
                fun look(what: String, state: StudioState, customising: Boolean, tab: StudioTab = StudioTab.LAYOUT) {
                    b.open(state, customising, tab)
                    shots += "$what ${if (ar) "ar" else "en"}" to b.save("fit_${tag}_$what")
                    check("$tag $what", size, scale, customising, state.selected != null)
                }
                look("choose", StudioState(FaceTemplates.SPORT, saved = listOf(FaceTemplates.CLASSIC.copy(id = "my_1", name = if (ar) "الجمعة" else "Friday"))), false)
                look("mine", StudioState(FaceTemplates.CLASSIC.copy(id = "my_1", name = if (ar) "واجهة يوم الجمعة الطويلة" else "My long Friday face name"),
                    saved = listOf(FaceTemplates.CLASSIC.copy(id = "my_1", name = if (ar) "واجهة يوم الجمعة الطويلة" else "My long Friday face name"))), false)
                look("layout", StudioState(FaceTemplates.HORIZON), true)
                look("place", StudioState(FaceTemplates.HORIZON, selected = Slot.CENTER), true)
                look("colours", StudioState(FaceTemplates.HORIZON), true, StudioTab.COLOURS)
                look("dial", StudioState(FaceTemplates.CLASSIC), true, StudioTab.DIAL)
                look("aod", StudioState(FaceTemplates.SPORT), true, StudioTab.AOD)
            }
            StudioBench.sheet("sheet_fit_$name", shots, height = 800, perRow = 7)
        }
        assertTrue("Minhad Studio does not fit:\n" + problems.distinct().joinToString("\n"), problems.isEmpty())
    }

    private fun check(name: String, size: DpSize, scale: Float, customising: Boolean, sheet: Boolean) {
        val d = rule.density.density
        val w = size.width.value * d; val h = size.height.value * d
        val nodes = rule.onAllNodes(SemanticsMatcher("any") { true }, useUnmergedTree = true).fetchSemanticsNodes()
        fun shown(n: SemanticsNode): Rect? = n.boundsInRoot.takeIf { it.width > 0f && it.height > 0f }
        fun text(n: SemanticsNode) = n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text } ?: n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString()

        // 1. Nothing shown runs off the sides of the screen. (boundsInRoot is what is seen: clipped by what scrolls.)
        for (n in nodes) {
            val r = shown(n) ?: continue
            if (r.left < -1f || r.right > w + 1f || r.bottom > h + 1f) problems += "$name: \"${text(n)}\" runs off the screen: $r of ${w}x$h"
        }
        // 2. Everything that can be touched is large enough.
        for (n in rule.onAllNodes(SemanticsMatcher("clickable") { it.config.contains(SemanticsActions.OnClick) }).fetchSemanticsNodes()) {
            val full = n.layoutInfo.width to n.layoutInfo.height
            if (shown(n) == null) continue
            // (The pager's neighbours, scaled, are a way to their page, not a control of their own.)
            if (n.config.getOrNull(SemanticsProperties.Role) == Role.Button && full.first > 120 * d && full.second > 120 * d) continue
            if (full.first < 48 * d - 1 || full.second < 42 * d - 1) problems += "$name: \"${text(n)}\" is ${full.first / d} x ${full.second / d} dp to touch"
        }
        // 3. No word is cut, at any text size.
        for (n in nodes) {
            if (shown(n) == null || !n.config.contains(SemanticsActions.GetTextLayoutResult)) continue
            val results = mutableListOf<TextLayoutResult>()
            n.config[SemanticsActions.GetTextLayoutResult].action?.invoke(results)
            val t = results.firstOrNull() ?: continue
            // (A design's own name may be longer than any line; it ends in an ellipsis by design.)
            // (Cut: a line ended in an ellipsis, more lines than allowed, or lines below the text's own height. Not
            // hasVisualOverflow: the result a test reads is made again from the paragraph laid out at the width it was
            // offered, so a short word in a wide place reads as "overflowing" the width it did not fill.)
            val cut = t.multiParagraph.didExceedMaxLines || (0 until t.lineCount).any { t.isLineEllipsized(it) } || t.multiParagraph.height > t.size.height + 1f
            if (cut && "Friday" !in t.layoutInput.text.text && "الجمعة" !in t.layoutInput.text.text) problems += "$name: \"${t.layoutInput.text.text}\" is cut"
            // (A word broken across two lines: a name of one word on more than one line.)
            val words = t.layoutInput.text.text.trim()
            if (' ' !in words && words.isNotEmpty() && t.lineCount > 1) problems += "$name: \"$words\" breaks inside the word"
        }
        // 3a. Every tab is named (by its word, or, where the words do not fit and the tabs show their signs alone, for TalkBack).
        for (n in rule.onAllNodes(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab)).fetchSemanticsNodes()) {
            val said = (n.config.getOrNull(SemanticsProperties.Text)?.joinToString { it.text }.orEmpty() + n.config.getOrNull(SemanticsProperties.ContentDescription)?.joinToString().orEmpty())
            if (said.isBlank()) problems += "$name: a tab has no name"
        }
        // 3b. No two lines of words lie over each other (each as it is seen: clipped by what scrolls). Words the page
        // has hidden from TalkBack because something lies over them (the page under a place's sheet, the gallery's words
        // as they leave) are not seen either: the sheet covers them.
        fun covered(n: SemanticsNode): Boolean { var p: SemanticsNode? = n; while (p != null) { if (p.config.isClearingSemantics) return true; p = p.parent }; return false }
        val words = nodes.filter { it.config.contains(SemanticsProperties.Text) && shown(it) != null && !covered(it) }
        for (i in words.indices) for (j in i + 1 until words.size) {
            val a = shown(words[i])!!; val b = shown(words[j])!!
            val over = a.intersect(b)
            if (over.width > 2f && over.height > 2f) problems += "$name: \"${text(words[i])}\" ($a) lies over \"${text(words[j])}\" ($b)"
        }
        // 4. The parts of the page do not lie over each other.
        fun byText(vararg options: String) = nodes.firstOrNull { n -> n.config.getOrNull(SemanticsProperties.Text)?.any { it.text in options } == true }?.let(::shown)
        val send = byText("Set on my watch", "ضعها على ساعتي", "On your watch", "على ساعتك")
        val upright = size.height > size.width || size.height >= 560.dp
        if (customising && !sheet) {
            val stage = nodes.firstOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { c -> c.startsWith("Your watch face") || c.startsWith("واجهة ساعتك") } == true }?.let(::shown)
            val tabs = nodes.filter { it.config.getOrNull(SemanticsProperties.Role) == Role.Tab }.mapNotNull(::shown)
            // (Undo is a sign in the bar since 0.33's review round, named for TalkBack; Reset stays beside the watch.)
            val undo = nodes.firstOrNull { it.config.getOrNull(SemanticsProperties.ContentDescription)?.any { c -> c == "Undo" || c == "تراجع" } == true }?.let(::shown)
            val reset = byText("Reset", "الأصل")
            if (stage == null || tabs.size != 4 || send == null || undo == null || reset == null) { problems += "$name: a part of the editor is missing (watch $stage, tabs ${tabs.size}, button $send, undo $undo, reset $reset)"; return }
            val tabsTop = tabs.minOf { it.top }; val tabsBottom = tabs.maxOf { it.bottom }
            if (tabsBottom > send.top + 1f) problems += "$name: the tabs (to $tabsBottom) lie under the button (from ${send.top})"
            if (upright) {
                if (stage.bottom > tabsTop + 1f) problems += "$name: the watch (to ${stage.bottom}) lies over the tabs (from $tabsTop)"
                for ((what, r) in listOf("Undo" to undo, "Reset" to reset)) if (r.overlaps(stage)) problems += "$name: $what ($r) lies over the watch ($stage)"
                if (undo.bottom > stage.top + 1f) problems += "$name: Undo ($undo) is not in the bar above the watch ($stage)"
                // (The watch is the hero: at least a quarter of the width, and never squeezed under 100 dp.)
                if (stage.width < 100 * d) problems += "$name: the watch is ${stage.width / d} dp"
            }
            if (send.top - tabsBottom < 60 * d && scale <= 1.3f && size.height >= 700.dp) problems += "$name: only ${(send.top - tabsBottom) / d} dp for the tab's screen"
        }
        if (!customising) {
            val custom = byText("Customise", "تخصيص")
            val heading = nodes.firstOrNull { it.config.contains(SemanticsProperties.Heading) && shown(it) != null && it.boundsInRoot.top > 60 * d }?.let(::shown)
            if (custom == null || send == null || heading == null) { problems += "$name: a part of the gallery is missing (customise $custom, button $send, name $heading)"; return }
            if (custom.bottom > send.top + 1f) problems += "$name: the two buttons overlap"
            if (upright && heading.bottom > custom.top + 1f && scale <= 1.3f) problems += "$name: the face's name (to ${heading.bottom}) lies under the buttons (from ${custom.top})"
        }
    }
}
