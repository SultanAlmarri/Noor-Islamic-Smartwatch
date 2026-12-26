package com.noor.app.design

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

/** Diagnosis only. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class DiagWrap(private val v: String) {
    private fun isRtl(c: Char) = Character.getDirectionality(c).let { it == Character.DIRECTIONALITY_RIGHT_TO_LEFT || it == Character.DIRECTIONALITY_RIGHT_TO_LEFT_ARABIC }
    private fun isLtr(c: Char) = Character.getDirectionality(c) == Character.DIRECTIONALITY_LEFT_TO_RIGHT
    private val glue = "\u00a0\u202f\u2007"
    /** after: a number, glue, a letter; before: a letter, glue, a number. all: also where number and letters both read from the right. */
    private fun marked(t: String, after: Boolean, before: Boolean, all: Boolean): String {
        val o = StringBuilder(); var i = 0
        while (i < t.length) {
            val c = t[i]
            if (i > 0) {
                var j = i - 1; while (j >= 0 && t[j] in glue) j--
                if (j >= 0) {
                    val p = t[j]
                    fun differ(d: Char, l: Char) = if (isRtl(l)) (all || d in '0'..'9' || d in '۰'..'۹') else isLtr(l) && d in '٠'..'٩'
                    if (after && p.isDigit() && (isRtl(c) || isLtr(c)) && differ(p, c)) o.append(if (isRtl(c)) '\u200f' else '\u200e')
                    if (before && c.isDigit() && (isRtl(p) || isLtr(p)) && differ(c, p)) o.append(if (isRtl(p)) '\u200f' else '\u200e')
                }
            }
            o.append(c); i++
        }
        return o.toString()
    }
    @Test fun widths() {
        val out = StringBuilder("Android $v; needs px more than it is wide: ltr/rtl for raw | after | after+before | after all | after+before all\n")
        val texts = mutableListOf<String>()
        fun d(s: String, k: Int) = when (k) { 0 -> s; 1 -> s.map { if (it in '0'..'9') '٠' + (it - '0') else it }.joinToString(""); else -> s.map { if (it in '0'..'9') '۰' + (it - '0') else it }.joinToString("") }
        for (k in 0..2) for (s in listOf(
            "اليوم 5:14~ص", "اليوم في 5:14~صباحًا بعد", "الفجر 5:14~ص غدًا", "الجمعة~5:14~ص", "الفجر~5:14", "24 محرم 1448~هـ", "24~محرم 1448~هـ", "1448~هـ يوم", "15~د قبل", "15د قبل", "بعد 15~دقيقة من", "و15 دقيقة", "ربيع~1 يوم",
            "آج 5:14~صبح پر", "آج 5:14~شام پر", "کل 11:59~رات کو", "جمعہ~5:14~صبح پر", "فجر~5:14~صبح", "24 محرم 1448~ہجری", "15~منٹ پہلے", "15منٹ پہلے", "3 چیزیں",
            "আজ 5:14~ভোর-এ", "কাল 11:59~রাত-এ", "শুক্রবার~5:14~ভোর", "24 মহররম 1448~হিজরি", "3টি বিষয় ঠিক করতে হবে", "15~মিনিট আগে", "ফজর~5:14",
            "Heute um 5:14~Uhr da", "Fajr~5:14~AM today", "5:14AM today", "24 Muharram 1448~AH", "сегодня в 5:14~ч да", "через 15~мин да", "x15 y", "3x mal",
            "أكثر من 5:14~AM ثم", "في 15~km من هنا", "আজ 15~km দূরে",
        )) texts += d(s.replace('~', '\u00a0'), k)
        for (font in listOf(R.font.plex_arabic_regular, R.font.plex_arabic_medium)) {
            out.append("font ${RuntimeEnvironment.getApplication().resources.getResourceEntryName(font)}\n")
            val p = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(RuntimeEnvironment.getApplication(), font); textSize = 42f; isSubpixelText = true; hinting = 0; isLinearText = true }
            fun more(t: String): String {
                val want = ceil(Layout.getDesiredWidth(t, 0, t.length, p)).toInt()
                return listOf(TextDirectionHeuristics.LTR, TextDirectionHeuristics.RTL).joinToString("/") { dir -> (0..90).firstOrNull { StaticLayout.Builder.obtain(t, 0, t.length, p, want + it).setTextDirection(dir).setIncludePad(false).build().lineCount == 1 }.toString() }
            }
            for (t in texts) {
                val r = listOf(t, marked(t, true, false, false), marked(t, true, true, false), marked(t, true, false, true), marked(t, true, true, true)).map(::more)
                if (r.any { it != "0/0" }) out.append("${t.replace('\u00a0', '~')}: ${r.joinToString(" | ")}\n")
            }
        }
        out.append("${texts.size} texts\n")
        File("build/design/wrap_$v.txt").apply { parentFile!!.mkdirs() }.writeText(out.toString())
    }
}
@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi") class DiagWrap15Test : DiagWrap("15")
@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi") class DiagWrap14Test : DiagWrap("14")
