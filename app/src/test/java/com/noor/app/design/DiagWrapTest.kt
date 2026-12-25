package com.noor.app.design

import android.graphics.text.MeasuredText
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

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class DiagWrap(private val v: String) {
    @Test fun widths() {
        val out = StringBuilder("Android $v\n")
        val app = RuntimeEnvironment.getApplication()
        val plex = ResourcesCompat.getFont(app, R.font.plex_arabic_regular)
        for ((t, sp) in listOf("آج 5:14 صبح پر" to 14f, "آج ٥:١٤ صبح پر" to 14f, "اليوم 5:14 ص" to 14f, "আজ ٥:١٤ ভোর-এ" to 14f, "আজ ٥:١٤\u00a0ভোর-এ" to 14f, "আজ 5:14\u00a0ভোর-এ" to 14f, "آج 5:14\u00a0صبح پر" to 14f, "آج ٥:١٤\u00a0صبح پر" to 14f, "اليوم 5:14\u00a0ص" to 14f, "٢٤ মহররম\u00a0١٤٤٨ হিজরি" to 13f, "٢٤\u00a0মহররম ١٤٤٨ হিজরি" to 13f, "٢٤ মহররম ١٤٤٨\u00a0হিজরি" to 13f, "٢٤ মহররম ١٤٤٨ হিজরি" to 13f, "24 মহররম 1448 হিজরি" to 13f, "٣টি বিষয় ঠিক করতে হবে" to 13f, "Today at 5:14 AM" to 14f, "3 چیزیں درست کرنی ہیں" to 13f)) {
            for (hint in listOf(false, true)) for (sub in listOf(true, false)) {
                val p = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = plex; textSize = sp * 3; isSubpixelText = sub; hinting = if (hint) 1 else 0; isLinearText = sub }
                val want = Layout.getDesiredWidth(t, 0, t.length, p)
                fun lines(w: Int, dir: android.text.TextDirectionHeuristic, strat: Int) = StaticLayout.Builder.obtain(t, 0, t.length, p, w).setTextDirection(dir).setBreakStrategy(strat).setIncludePad(false).build()
                val need = listOf("ltr" to TextDirectionHeuristics.LTR, "rtl" to TextDirectionHeuristics.RTL, "first" to TextDirectionHeuristics.FIRSTSTRONG_LTR).joinToString { (n, d) ->
                    val w0 = ceil(want).toInt(); val w = (w0 - 3..w0 + 60).firstOrNull { lines(it, d, 0).lineCount == 1 }; "$n $w (at ${w0}: ${lines(w0, d, 0).let { l -> (0 until l.lineCount).joinToString("/") { "%.2f".format(l.getLineWidth(it)) } }})" }
                val words = t.split(" ")
                out.append("\"$t\" sub=$sub hint=$hint wants ${"%.3f".format(want)} run ${"%.3f".format(p.measureText(t))}; one line from: $need; words ${words.joinToString { "%.3f".format(p.measureText(it)) }}; with space ${words.dropLast(1).joinToString { "%.3f".format(p.measureText("$it ")) }}; space ${"%.3f".format(p.measureText(" "))}\n")
                if (sub && !hint) for (rtl in listOf(false, true)) {
                    val m = MeasuredText.Builder(t.toCharArray()).appendStyleRun(p, t.length, rtl).setComputeLayout(true).build()
                    out.append("   measured rtl=$rtl whole ${"%.3f".format(m.getWidth(0, t.length))}; chars ${t.indices.joinToString(" ") { "%.2f".format(m.getCharWidthAt(it)) }}\n")
                }
            }
        }
        File("build/design/wrap_$v.txt").apply { parentFile!!.mkdirs() }.writeText(out.toString())
    }
}
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi") class DiagWrap15Test : DiagWrap("15")
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi") class DiagWrap14Test : DiagWrap("14")
