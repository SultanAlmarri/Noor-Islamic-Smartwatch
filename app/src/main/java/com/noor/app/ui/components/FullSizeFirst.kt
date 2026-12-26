package com.noor.app.ui.components

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.TextUnit
import kotlin.math.floor

/**
 * (26 December 2026) `TextAutoSize.StepBased`, asked in the other order: the largest of its steps first, and only where that does not
 * fit does it search. The size it finds is the same one in every case (FullSizeFirstTest). Compose's own search begins in the
 * middle and lays the text out four or five times even where the full size fits, as it nearly always does: at a cold
 * start that was 13 to 18 of the main thread's 200 ms before the first picture (emulator, three starts), for eight short lines.
 */
internal data class FullSizeFirst(val least: TextUnit, val most: TextUnit, val step: TextUnit) : TextAutoSize {
    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        val lo = least.toPx(); val hi = most.toPx(); val by = step.toPx()
        if (hi > lo && by > 0f) {
            // (The largest step as Compose reckons it, to the last bit: its own search with every answer "it fits".)
            var min = lo; var mid = (lo + hi) / 2
            while (hi - min >= by && mid > min) { min = mid; mid = (min + hi) / 2 }
            var top = floor((min - lo) / by) * by + lo
            if (top + by <= hi) top += by
            val whole = performLayout(constraints, text, top.toSp())
            if (!whole.hasVisualOverflow && (0 until whole.lineCount).none { whole.isLineEllipsized(it) }) return top.toSp()
        }
        return with(TextAutoSize.StepBased(least, most, step)) { getFontSize(constraints, text) }
    }
}
