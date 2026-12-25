package com.noor.wear

import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Column
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.sp
import com.noor.wear.ui.NoorWearTheme
import com.noor.wear.ui.Numeral
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File

abstract class DiagNumeral(private val sdk: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()
    @Test fun look() {
        val out = StringBuilder("SDK $sdk (${android.os.Build.VERSION.SDK_INT})\n")
        val face = androidx.core.content.res.ResourcesCompat.getFont(rule.activity, com.noor.wear.R.font.plex_arabic_semibold)
        for (ls in listOf(0f, -0.02f, -0.05f, 0.02f)) for (s in listOf("١", "١٥", "٩٩", "١٠٠", "٩٩٩", "15", "١٠:٣١:٥١", "العصر")) {
            val p = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { textSize = 152f; letterSpacing = ls; typeface = face; fontFeatureSettings = "tnum" }
            val desired = Layout.getDesiredWidth(s, p); val measured = p.measureText(s)
            fun ends(w: Int) = StaticLayout.Builder.obtain(s, 0, s.length, p, w).build().let { l -> (0 until l.lineCount).joinToString("|") { "${l.getLineEnd(it)}:${"%.1f".format(l.getLineWidth(it))}" } }
            var need = 1; while (StaticLayout.Builder.obtain(s, 0, s.length, p, need).build().lineCount > 1 && need < 2000) need++
            val boring = android.text.BoringLayout.isBoring(s, p) != null
            out.append("ls=$ls '$s' boring=$boring desired=${"%.2f".format(desired)} measure=${"%.2f".format(measured)} one line from=$need at desired+0.5: ${ends(kotlin.math.ceil(desired + 0.5f).toInt())} em=${"%.2f".format(ls * 152)}\n")
        }
        val seen = mutableMapOf<String, androidx.compose.ui.text.TextLayoutResult>()
        val texts = listOf("١", "٩", "١٥", "٩٩", "١٠٠", "٩٩٩", "١٠٠٠", "١٢٣٤٥", "٢٥٨°", "15", "999", "258°")
        rule.setContent { NoorWearTheme(TestConfigs.dubai("ar", arabicDigits = true)) { _ -> Column { texts.forEach { s -> Numeral(s, 22.sp, onTextLayout = { seen["$s 22"] = it }); Numeral(s, 46.sp, onTextLayout = { seen["$s 46"] = it }); Numeral(s, 76.sp, onTextLayout = { seen["$s 76"] = it }) } } } }
        rule.waitForIdle()
        seen.forEach { (k, r) -> out.append("Numeral $k: lines=${r.lineCount} end=${r.getLineEnd(0)} of ${r.layoutInput.text.length} width=${r.size.width} max=${"%.2f".format(r.multiParagraph.intrinsics.maxIntrinsicWidth)}\n") }
        File("build/screenshots").mkdirs(); File("build/screenshots/diag_numeral_$sdk.txt").writeText(out.toString())
    }
}
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w225dp-h225dp-round-watch-xhdpi") class DiagNumeral34Test : DiagNumeral(34)
@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [35], qualifiers = "w225dp-h225dp-round-watch-xhdpi") class DiagNumeral35Test : DiagNumeral(35)
