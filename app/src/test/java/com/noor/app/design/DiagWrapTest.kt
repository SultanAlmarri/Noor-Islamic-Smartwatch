package com.noor.app.design

import android.graphics.text.LineBreakConfig
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.noor.app.R
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import kotlin.math.ceil

/** Diagnosis only: which ways of writing "5:14 (no break) word" are measured right by each line breaker. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class DiagWrap(private val v: String) {
    @Test fun widths() {
        val out = StringBuilder("Android $v\n")
        val plex = ResourcesCompat.getFont(RuntimeEnvironment.getApplication(), R.font.plex_arabic_regular)
        val nb = "\u00a0"
        val glue = linkedMapOf("nbsp" to nb, "space" to " ", "nbsp+rlm" to "$nb\u200f", "rlm+nbsp" to "\u200f$nb", "nbsp+alm" to "$nb\u061c", "space+wj" to " \u2060", "nnbsp" to "\u202f", "nbsp+zwnj" to "$nb\u200c", "nbsp+lrm" to "$nb\u200e", "lrm+nbsp" to "\u200e$nb")
        val texts = listOf<Pair<String, (String) -> String>>("ur" to { g -> "آج 5:14${g}صبح پر" }, "ur_i" to { g -> "آج ٥:١٤${g}صبح پر" }, "bn" to { g -> "আজ ٥:١٤${g}ভোর-এ" }, "bn_w" to { g -> "আজ 5:14${g}ভোর-এ" }, "bn_h" to { g -> "٢٤ মহররম ١٤٤٨${g}হিজরি" }, "bn_n" to { g -> "٣টি বিষয় ঠিক করতে হবে" }, "bn_n_lrm" to { g -> "٣\u200eটি বিষয় ঠিক করতে হবে" }, "bn_n_wj" to { g -> "٣\u2060টি বিষয় ঠিক করতে হবে" }, "bn_n_isolate" to { g -> "\u2068٣\u2069টি বিষয় ঠিক করতে হবে" }, "ar" to { g -> "اليوم 5:14${g}صباحًا" }, "ur_isolate" to { g -> "آج \u20685:14\u2069${g}صبح پر" })
        for ((name, make) in texts) for ((g, s) in glue) {
            if (name.startsWith("bn_n") && g != "nbsp") continue
            val t = make(s)
            val p = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = plex; textSize = 42f; isSubpixelText = true; hinting = 0; isLinearText = true }
            val want = ceil(Layout.getDesiredWidth(t, 0, t.length, p)).toInt()
            out.append("$name $g wants $want;")
            for ((dn, d) in listOf("ltr" to TextDirectionHeuristics.LTR, "rtl" to TextDirectionHeuristics.RTL)) for ((sn, st) in listOf("simple" to 0, "best" to 1, "balanced" to 2)) for (ph in listOf(false, true)) {
                fun lay(w: Int) = StaticLayout.Builder.obtain(t, 0, t.length, p, w).setTextDirection(d).setBreakStrategy(st).setIncludePad(false)
                    .setLineBreakConfig(LineBreakConfig.Builder().setLineBreakStyle(if (ph) LineBreakConfig.LINE_BREAK_STYLE_LOOSE else LineBreakConfig.LINE_BREAK_STYLE_NONE).setLineBreakWordStyle(if (ph) LineBreakConfig.LINE_BREAK_WORD_STYLE_PHRASE else LineBreakConfig.LINE_BREAK_WORD_STYLE_NONE).build()).build()
                val from = (want - 2..want + 70).firstOrNull { lay(it).lineCount == 1 }
                if (ph && from == (want - 2..want + 70).firstOrNull { w -> StaticLayout.Builder.obtain(t, 0, t.length, p, w).setTextDirection(d).setBreakStrategy(st).setIncludePad(false).build().lineCount == 1 }) continue
                out.append(" $dn/$sn${if (ph) "/phrase" else ""} ${from?.minus(want)}")
            }
            // Where the glued pair is split when there is really no room (it must not be between the time and its word).
            val narrow = StaticLayout.Builder.obtain(t, 0, t.length, p, want - 6).setTextDirection(TextDirectionHeuristics.RTL).build()
            out.append("; narrow: ${(0 until narrow.lineCount).joinToString(" / ") { t.substring(narrow.getLineStart(it), narrow.getLineEnd(it)).replace(nb, "~").replace("\u202f", "~") }}\n")
        }
        File("build/design/wrap_$v.txt").apply { parentFile!!.mkdirs() }.writeText(out.toString())
    }
}
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi") class DiagWrap15Test : DiagWrap("15")
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi") class DiagWrap14Test : DiagWrap("14")
