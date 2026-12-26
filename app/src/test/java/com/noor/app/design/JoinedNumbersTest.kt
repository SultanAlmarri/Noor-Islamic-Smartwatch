package com.noor.app.design

import android.graphics.Bitmap
import android.graphics.Canvas
import android.text.Layout
import android.text.StaticLayout
import android.text.TextDirectionHeuristics
import android.text.TextPaint
import androidx.core.content.res.ResourcesCompat
import com.noor.app.R
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.util.Formatter
import com.noor.prayer.HijriDate
import com.noor.prayer.text.Digits
import com.noor.prayer.text.Joined
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.ZoneOffset
import kotlin.math.abs
import kotlin.math.ceil

private const val SHEET = 1400

/**
 * (26 December 2026) "آج 5:14 صبح پر" stood on two lines with room for one, on Android 15 only: its line breaker takes a word
 * for wider than it is drawn where a number stands against letters that read the other way ([Joined] says more).
 * What the app says with a number in it, in all eleven languages and every kind of digits, in both text directions, as
 * [Joined] draws it: on one line in exactly the room it asks for, not a hair wider than before, and the same picture to the pixel.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class JoinedNumbers(private val version: String) {
    private val app = RuntimeEnvironment.getApplication()

    private fun texts(lang: com.noor.prayer.text.Lang, hours: TimeFormat): List<String> {
        val res = CoreWords.localized(app, lang).resources
        val f = Formatter(lang == Langs.AR, Numerals.WESTERN, hours, if (lang == Langs.AR || lang == Langs.EN) null else CoreWords.of(app, lang))
        fun one(s: String) = s.replace(' ', '\u00A0')
        return buildList {
            for (minute in listOf(30, 314, 719, 720, 1385)) {
                val t = one(f.timeAt(Instant.ofEpochSecond(minute * 60L), ZoneOffset.UTC))
                add(t)
                for (id in listOf(R.string.alarm_rings_today, R.string.alarm_rings_tomorrow, R.string.a026_today_at, R.string.alarm_rings_again, R.string.alarm_rings_again_today, R.string.alarm_rings_again_tomorrow)) add(res.getString(id, t))
                add(res.getString(R.string.adhan_hero_next_at, f.prayerName(com.noor.prayer.Prayer.FAJR), t))
            }
            for (month in 1..12) for (day in listOf(1, 24)) f.hijri(HijriDate(day, month, 1448)).let { add(it); add(CoreWords.eraKept(it)); add(one(it)) }
            for (n in listOf(1, 2, 3, 11)) { add(res.getQuantityString(R.plurals.adhan_fix_count, n, f.number(n))); add(res.getQuantityString(R.plurals.history_late, n, f.number(n))) }
        }
    }

    @Test fun onOneLineInTheRoomItAsksForAndNothingMoves() {
        val wrong = mutableListOf<String>(); val before = mutableListOf<String>(); var n = 0; var marked = 0
        for (font in listOf(R.font.plex_arabic_regular, R.font.plex_arabic_medium)) {
            val p = TextPaint(TextPaint.ANTI_ALIAS_FLAG).apply { typeface = ResourcesCompat.getFont(app, font); textSize = 42f; isSubpixelText = true; hinting = 0; isLinearText = true }
            fun wide(s: String) = Layout.getDesiredWidth(s, 0, s.length, p)
            for (rtl in listOf(false, true)) {
                val dir = if (rtl) TextDirectionHeuristics.RTL else TextDirectionHeuristics.LTR
                fun lay(s: String, width: Int) = StaticLayout.Builder.obtain(s, 0, s.length, p, width).setTextDirection(dir).setIncludePad(false).build()
                /** What is seen of it, on one long line. */
                fun seen(s: String): IntArray {
                    val l = lay(s, SHEET); val b = Bitmap.createBitmap(SHEET, 90, Bitmap.Config.ARGB_8888); l.draw(Canvas(b))
                    return IntArray(SHEET * 90).also { b.getPixels(it, 0, SHEET, 0, 0, SHEET, 90); b.recycle() }
                }
                for (lang in Langs.shipped) for (hours in TimeFormat.entries) for (raw in texts(lang, hours).distinct()) for (digits in Digits.entries) {
                    val s = digits.write(raw); val drawn = Joined.of(s); val tag = "${lang.tag} $digits ${if (rtl) "rtl" else "ltr"} \"$s\""; n++
                    if (drawn != s) marked++
                    assertEquals("only marks are added: $tag", s.filter { it !in "\u200E\u200F" }, drawn.filter { it !in "\u200E\u200F" })
                    val room = ceil(wide(s)).toInt()
                    if (lay(s, room).lineCount > 1) before += tag
                    // The app draws a language in its own direction; turned the other way a line must only be no worse than it was.
                    val lines = lay(drawn, room).lineCount
                    if (lines > (if (rtl == lang.rtl) 1 else lay(s, room).lineCount)) wrong += "$lines lines: $tag"
                    if (abs(wide(drawn) - wide(s)) > 0.01f) wrong += "another width, ${wide(s)} then ${wide(drawn)}: $tag"
                    if (drawn != s && !seen(s).contentEquals(seen(drawn))) wrong += "looks different: $tag"
                }
            }
        }
        val said = "Android $version: $n lines measured, $marked with a mark; on two lines without it: ${before.size}; wrong with it: ${wrong.size}\n"
        File("build/design/joined_$version.txt").apply { parentFile!!.mkdirs() }.writeText(said + "\nwrong:\n" + wrong.joinToString("\n") + "\n\nwithout the mark:\n" + before.joinToString("\n"))
        println(said)
        assertTrue(said + wrong.take(40).joinToString("\n"), wrong.isEmpty())
    }
}

@Config(sdk = [35], qualifiers = "w360dp-h800dp-xxhdpi")
class JoinedNumbersTest : JoinedNumbers("15")

@Config(sdk = [34], qualifiers = "w360dp-h800dp-xxhdpi")
class JoinedNumbersOn14Test : JoinedNumbers("14")
