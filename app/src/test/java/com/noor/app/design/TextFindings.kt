package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.text.TextLayoutResult
import java.io.File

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
