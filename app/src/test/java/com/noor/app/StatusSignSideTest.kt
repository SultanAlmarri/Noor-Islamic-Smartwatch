package com.noor.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.text.Spannable
import android.text.SpannableStringBuilder
import android.text.style.ForegroundColorSpan
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.WearSync
import com.noor.app.notify.CountdownFit
import com.noor.app.notify.StatusNotification
import com.noor.app.util.Formatter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * (25 December 2026) The countdown's sign stands on the figure's left in Minhad's own notification too, as in the Live Update and on
 * Home: "−٢٠:٤٢" before a prayer, "+٢٠:٤٢" after it, never "٢٠:٤٢−" (seen on the emulator on 25 December 2026, Minhad's
 * digits ٠١٢٣ in an English shade). Measured where the sign and the digits are drawn: folded and open, in a shade laid out
 * left to right and right to left, with both sets of digits, with fonts whose digits are one width and are not, where
 * Minhad writes the countdown and where Android's Chronometer counts. The lock screen shows the same views.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
class StatusSignSideTest {

    private fun lay(v: View, w: Int) = repeat(2) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
    }

    private fun shadeFont(v: View, font: Typeface?) {
        if (font == null) return
        if (v is TextView) v.typeface = font
        if (v is ViewGroup) for (i in 0 until v.childCount) shadeFont(v.getChildAt(i), font)
    }

    /** Where [cd]'s sign and its digits are drawn, in pixels from its left: the sign made red, the digits seen blue. */
    private fun drawn(root: View, cd: TextView, w: Int): Pair<IntRange, IntRange> {
        val text = SpannableStringBuilder(cd.text)
        val hidden = BooleanArray(text.length)
        for (s in text.getSpans(0, text.length, ForegroundColorSpan::class.java)) if (s.foregroundColor == 0)
            for (i in text.getSpanStart(s) until text.getSpanEnd(s)) hidden[i] = true
        for (i in text.indices) if (!hidden[i]) {
            val colour = when { text[i] in SIGNS -> 0xFFFF0000.toInt(); text[i].isDigit() -> 0xFF0000FF.toInt(); else -> continue }
            text.setSpan(ForegroundColorSpan(colour), i, i + 1, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE)
        }
        cd.setText(text, TextView.BufferType.SPANNABLE)
        lay(root, w)
        val bmp = Bitmap.createBitmap(cd.width, cd.height, Bitmap.Config.ARGB_8888)
        Canvas(bmp).also { it.drawColor(0xFFFFFFFF.toInt()); cd.draw(it) }
        val red = ArrayList<Int>(); val blue = ArrayList<Int>()
        for (x in 0 until bmp.width) for (y in 0 until bmp.height) {
            val p = bmp.getPixel(x, y); val r = p shr 16 and 0xFF; val g = p shr 8 and 0xFF; val b = p and 0xFF
            if (r > g + 100 && r > b + 100) red += x
            if (b > g + 100 && b > r + 100) blue += x
        }
        assertTrue("the sign and the digits drawn: '${cd.text}'", red.isNotEmpty() && blue.isNotEmpty())
        return red.min()..red.max() to blue.min()..blue.max()
    }

    @Test fun theSignStandsOnTheFiguresLeft() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        Paint() // native graphics up
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val config = WearSync.configFor(s, 0L, app.container.timetables)!!
        val start = ZonedDateTime.of(2026, 12, 25, 0, 5, 7, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val western = Formatter(false, Numerals.WESTERN, s.timeFormat)
        fun first(what: String, wanted: (StatusNotification.Content, String) -> Boolean): Pair<String, Instant> =
            what to generateSequence(start) { it.plusSeconds(300) }.take(288).first { t ->
                StatusNotification.content(config, s, t, false).let { wanted(it, it.countdown(t, western)) }
            }
        val moments = listOf(
            first("before") { c, cd -> !c.elapsed && cd.length <= 6 },
            first("hours before") { c, cd -> !c.elapsed && cd.length == 8 },
            first("ten hours before") { c, cd -> !c.elapsed && cd.length == 9 },
            first("after") { c, _ -> c.elapsed },
        )
        val density = app.resources.displayMetrics.density
        val room = CountdownFit.roomFor(411f, density, true)
        val samsung = CountdownFit.samsung; val shade = StatusNotification.shadeRtl; val font = CountdownFit.font; val language = Locale.getDefault()
        val problems = ArrayList<String>()
        var looked = 0
        try {
            CountdownFit.samsung = { true }
            for ((fontName, face) in listOf("system" to null, "reem_kufi" to app.resources.getFont(R.font.reem_kufi), "plex" to app.resources.getFont(R.font.plex_arabic_regular))) {
                CountdownFit.font = face
                for (lang in listOf("en", "ar", "ur")) for (rtl in listOf(false, true)) for (numerals in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) {
                    StatusNotification.shadeRtl = { rtl }
                    // (Android's Chronometer writes in the phone's language: Egypt's Arabic has ٠١٢٣.)
                    Locale.setDefault(if (numerals == Numerals.ARABIC_INDIC) Locale("ar", "EG") else Locale.US)
                    val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale(lang)) })
                    val f = Formatter(lang == "ar", numerals, s.timeFormat)
                    for ((what, now) in moments) for (byMinhad in listOf(true, false)) {
                        val c = StatusNotification.content(config, s, now, lang == "ar")
                        val n = StatusNotification.build(ctx, app, c, now, if (byMinhad) f else null, room = room)
                        assertEquals("the lock screen shows it", android.app.Notification.VISIBILITY_PUBLIC, n.visibility)
                        assertNull("and nothing else in its stead", n.publicVersion)
                        for ((kind, rv, width) in listOf(Triple("folded", n.contentView, room.collapsedPx), Triple("open", n.bigContentView, room.expandedPx))) {
                            val v = rv.apply(ctx, FrameLayout(app))
                            v.layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                            shadeFont(v, face)
                            val cd = v.findViewById<TextView>(if (byMinhad) R.id.status_countdown_text else R.id.status_countdown)
                            assertEquals("the countdown is shown", View.VISIBLE, cd.visibility)
                            val says = seen(cd.text)
                            val label = "$fontName $lang ${if (rtl) "rtl" else "ltr"} shade, $numerals, $what, $kind, by ${if (byMinhad) "Minhad" else "Android"}: $says"
                            assertTrue("$label: begins with its sign", says.first() == if (c.elapsed) '+' else '\u2212')
                            assertTrue("$label: in its digits", says.any { it in if (numerals == Numerals.ARABIC_INDIC) '\u0660'..'\u0669' else '0'..'9' })
                            val (sign, digits) = drawn(v, cd, width.toInt())
                            looked++
                            if (sign.last >= digits.first) problems += "$label: the sign at $sign, the digits at $digits"
                        }
                    }
                }
            }
        } finally {
            CountdownFit.samsung = samsung; StatusNotification.shadeRtl = shade; CountdownFit.font = font; Locale.setDefault(language)
        }
        println("the sign's side: $looked countdowns looked at, ${problems.size} wrong")
        assertTrue("the sign not on the figure's left in ${problems.size} of $looked:\n${problems.joinToString("\n")}", problems.isEmpty())
    }

    private companion object { const val SIGNS = "\u2212+" }
}
