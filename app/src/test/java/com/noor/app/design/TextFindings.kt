package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.Constraints
import java.io.File

/**
 * (25 December 2026) A text laid out as it is drawn, with the screen's direction. For every test of the ORDER of words, marks or
 * digits: the layout a Text hands to a test (SemanticsActions.GetTextLayoutResult) is made anew without the screen's
 * direction, by the text's own first letter. An English text on an Arabic screen is in perfect order there while the
 * screen shows its full stop before the last word: EnglishOnUrduSheetsTest was green on the fault it was written for.
 * (Its lines also stand across the greatest width, not the node's.) Good for what is cut or broken; never for order.
 */
internal fun SemanticsNode.drawnLayout(): TextLayoutResult? {
    val given = mutableListOf<TextLayoutResult>().also { config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }.firstOrNull() ?: return null
    val i = given.layoutInput
    return TextMeasurer(i.fontFamilyResolver, i.density, i.layoutDirection)
        .measure(i.text, i.style, overflow = i.overflow, softWrap = i.softWrap, maxLines = i.maxLines, constraints = Constraints(maxWidth = size.width))
}

/**
 * The first place on each line of this layout where a letter or mark does not stand after the one before it, as read from the left
 * ([fromLeft]) or from the right: "line: the two". Digits are not looked at in a text read from the right (a number runs from the left).
 */
internal fun TextLayoutResult.outOfOrder(fromLeft: Boolean): List<String> {
    val t = layoutInput.text.text
    return (0 until lineCount).mapNotNull { l ->
        val seen = (getLineStart(l) until getLineEnd(l, visibleEnd = true)).filter { !t[it].isWhitespace() && (fromLeft || !t[it].isDigit()) }
        val at = seen.zipWithNext().firstOrNull { (a, b) ->
            val step = getBoundingBox(b).center.x - getBoundingBox(a).center.x
            if (fromLeft) step < -0.5f else step > 0.5f
        } ?: return@mapNotNull null
        "\"${t.substring(getLineStart(l), getLineEnd(l)).trim()}\": \"${t[at.second]}\" on the wrong side of \"${t[at.first]}\""
    }
}

/**
 * (Polish hunt, 16 December 2026) What large text does to a page, read from its laid-out text (as LargeTextDesignTest):
 * text cut short with an ellipsis, text past the screen's edge, and two texts drawn over each other. Letters drawn a
 * little past their box are not listed: tall Arabic letters and trimmed line heights do that everywhere, unseen.
 */
internal object TextFindings {
    fun save(root: View, dir: String, name: String) {
        val bmp = Bitmap.createBitmap(root.width, root.height, Bitmap.Config.ARGB_8888)
        root.draw(Canvas(bmp))
        File(File(dir).apply { mkdirs() }, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** What the page's text shows wrong, each "name: what: text". [width]: the screen's width (px). */
    fun of(rule: ComposeTestRule, name: String, width: Float): List<String> {
        val out = mutableListOf<String>()
        val texts = rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true)
            .fetchSemanticsNodes().map { n ->
                val text = n.config[SemanticsProperties.Text].joinToString(" ") { it.text }
                val layouts = mutableListOf<TextLayoutResult>()
                n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(layouts)
                Triple(text, n.boundsInRoot, layouts.firstOrNull())
            }.filter { it.first.isNotBlank() && it.second.width > 0f && it.second.height > 0f }
        for ((t, b, layout) in texts) {
            if (layout != null && (0 until layout.lineCount).any { layout.isLineEllipsized(it) }) out += "$name: cut short with an ellipsis: \"$t\""
            // Cut without a sign: lines past its last dropped. (Not didOverflowWidth: Robolectric sets it on nearly every text.)
            else if (layout != null && layout.multiParagraph.didExceedMaxLines) out += "$name: cut short, lines dropped: \"$t\""
            // A word split over two lines with no hyphen ("Str/on/g", "Cal/m"): a column too narrow for its words.
            if (layout != null) {
                val s = layout.layoutInput.text.text
                if ((0 until layout.lineCount - 1).any { l -> layout.getLineEnd(l).let { e -> e in 1 until s.length && s[e - 1].isLetter() && s[e].isLetter() } })
                    out += "$name: broken inside a word: \"$t\""
            }
            if (b.left < -1f || b.right > width + 1f) out += "$name: past the screen's edge (${b.left.toInt()}..${b.right.toInt()} of ${width.toInt()}): \"$t\""
        }
        for (i in texts.indices) for (j in i + 1 until texts.size) {
            val (a, ab, _) = texts[i]; val (c, cb, _) = texts[j]
            val o: Rect = ab.intersect(cb)
            if (o.width > 3f && o.height > 3f && !(a == c && ab.contains(cb.center))) out += "$name: over each other: \"$a\" and \"$c\""
        }
        return out.distinct()
    }
}
