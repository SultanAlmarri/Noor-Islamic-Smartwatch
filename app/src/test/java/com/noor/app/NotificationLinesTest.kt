package com.noor.app

import android.app.Notification
import android.content.Context
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.data.WearSync
import com.noor.app.notify.CountdownFit
import com.noor.app.notify.StatusNotification
import com.noor.app.util.Formatter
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
import java.time.LocalDate

/**
 * (26 December 2026) The lines of Minhad's notification, on Android 15 as on 14. Android 15's line breaker takes a word for wider
 * than it is drawn where a number stands against letters that read the other way ([com.noor.prayer.text.Joined] says more), and
 * a line can lose its end, its size or its place on one line to it. Every text of the notification, collapsed and expanded, and of
 * the Live Update in Android's own template, in all eleven languages with both kinds of digits, before and after each prayer of a
 * day, on a Galaxy and a Pixel of 360 and 411 dp and in a shade a tenth narrower, with the phone in the app's direction and in the
 * other: nothing is cut or on a second line that has its room on the first, and a text that sizes itself is as large as its row
 * lets it be.
 *
 * (The Live Update's first line is written for the card's own room, less six in a hundred ([StatusNotification.LIVE_MARGIN]), which
 * is more than the breaker is out by. In a card narrower than that by a twentieth, its expanded form has "Sonnenaufgang 6:25" on two
 * lines on Android 15; nothing is cut. Its words go to Android, and so to TalkBack: no marks are put into them for that.)
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class NotificationLines(private val version: String) {
    private fun lay(v: View, w: Int) = repeat(2) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
    }

    private fun texts(v: View): List<TextView> = when {
        v.visibility != View.VISIBLE -> emptyList()
        v is TextView -> listOf(v)
        v is ViewGroup -> (0 until v.childCount).flatMap { texts(v.getChildAt(it)) }
        else -> emptyList()
    }

    /** How many lines [t] needs at the least in [room]: as many words on each as fit it as they are drawn. */
    private fun needed(t: CharSequence, p: TextPaint, room: Float): Int {
        var n = 0
        for (part in lines(t)) {
            n++; var from = part.first; var at = part.first
            while (at < part.last) {
                var end = at; while (end < part.last && t[end] != ' ') end++
                if (at > from && Layout.getDesiredWidth(t, from, end, p) > room) { n++; from = at }
                at = minOf(end + 1, part.last)
            }
        }
        return n
    }
    private fun lines(t: CharSequence): List<IntRange> = buildList { var a = 0; for (i in 0..t.length) if (i == t.length || t[i] == '\n') { add(IntRange(a, i)); a = i + 1 } }

    /** What is wrong with the lines of [v]; null: nothing. [cutOnly]: a line more than it needs is allowed. */
    private fun wrong(v: TextView, cutOnly: Boolean = false): String? {
        val t = v.text; val l = v.layout ?: return "not laid out"
        if (t.isBlank()) return null
        val p = TextPaint(v.paint); val room = (v.width - v.totalPaddingLeft - v.totalPaddingRight).toFloat()
        val need = needed(t, p, room - 1f)
        val wide = (0 until l.lineCount).any { l.getEllipsisCount(it) > 0 } || l.getLineEnd(l.lineCount - 1) < t.length
        val seen = (0 until l.lineCount).joinToString(" / ") { t.substring(l.getLineStart(it), l.getLineEnd(it)) }
        if (wide && need <= (if (v.maxLines > 0) v.maxLines else 1) && Layout.getDesiredWidth(t, p) <= room * (if (v.maxLines > 0) v.maxLines else 1)) return "cut: seen \"$seen\"${(0 until l.lineCount).firstOrNull { l.getEllipsisCount(it) > 0 }?.let { ", dots after ${l.getEllipsisStart(it)} letters of ${t.length}" } ?: ""}, room $room, as drawn ${Layout.getDesiredWidth(t, p)}"
        if (!wide && l.lineCount > need && !cutOnly) return "${l.lineCount} lines, needs $need: \"$seen\""
        if (android.os.Build.VERSION.SDK_INT >= 26 && v.autoSizeTextType == TextView.AUTO_SIZE_TEXT_TYPE_UNIFORM) {
            val tall = v.height - v.totalPaddingTop - v.totalPaddingBottom
            val could = v.autoSizeTextAvailableSizes.filter { it > v.textSize + 0.01f }.sorted().takeWhile { px ->
                p.textSize = px.toFloat()
                Layout.getDesiredWidth(t, p) <= room - 1f && StaticLayout.Builder.obtain(t, 0, t.length, p, 100_000).setIncludePad(v.includeFontPadding).setUseLineSpacingFromFallbacks(v.isFallbackLineSpacing).build().height <= tall
            }.lastOrNull()
            if (could != null) return "drawn at ${v.textSize} px, could be $could px (room $room)"
        }
        return null
    }

    @Test fun everyLineHasTheRoomItNeeds() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        android.graphics.Paint()   // (native graphics up)
        val density = app.resources.displayMetrics.density
        val base = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb", statusNotification = true, timeFormat = TimeFormat.H12)
        val config = WearSync.configFor(base, 0L, app.container.timetables)!!
        val day = config.day(LocalDate.of(2026, 11, 4))
        val moments = com.noor.prayer.Prayer.entries.mapNotNull { p -> day.instant(p)?.let { p to it.minusSeconds(41 * 60 + 23) } } + listOf(com.noor.prayer.Prayer.ASR to day.instant(com.noor.prayer.Prayer.ASR)!!.plusSeconds(9 * 60 + 51))
        // (That this test can see the fault: the line it was found by, in just the room it takes.)
        val word = "آج 5:14\u00A0صبح پر".let { t -> TextView(app).apply { textSize = 14f; text = t; val w = Layout.getDesiredWidth(t, paint).toInt() + 3; lay(this, w) } }
        assertEquals("the breaker's fault, seen on Android $version", version == "15", wrong(word) != null)
        val wrong = LinkedHashMap<String, Int>(); var seen = 0
        // (Android's template reads its small icon from the app's files anew for every card (CachingIconView.setImageIcon), and one
        // of a few thousand such reads ended the whole test process in Robolectric's own decoder. No line of text depends on the
        // icon, whose place in the template has a fixed size: here it is a picture ready made.)
        val icon = android.graphics.drawable.Icon.createWithBitmap(android.graphics.Bitmap.createBitmap(24, 24, android.graphics.Bitmap.Config.ARGB_8888))
        val was = StatusNotification.shadeRtl
        try {
            for (lang in Langs.shipped) for (digits in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) {
                val s = base.copy(numerals = digits)
                val words = if (lang == Langs.AR || lang == Langs.EN) null else CoreWords.of(app, lang)
                val f = Formatter(lang == Langs.AR, digits, TimeFormat.H12, words)
                val ctx: Context = StatusNotification.inLanguage(app, lang.tag)
                for ((prayer, now) in moments) {
                    val c = StatusNotification.content(config, s, now, lang == Langs.AR, words)
                    for (rtl in listOf(lang.rtl, !lang.rtl)) {
                        StatusNotification.shadeRtl = { rtl }
                        // ([live]: Android's template, laid so that its first line has [w].)
                        fun look(what: String, rv: android.widget.RemoteViews, w: Float, live: Boolean = false) {
                            val host = FrameLayout(ctx).apply { layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR }
                            val v = rv.apply(ctx, host); host.addView(v)
                            for (k in listOf(1f, 0.9f)) {
                                lay(host, (w * k).toInt())
                                if (live) v.findViewById<TextView>(android.R.id.title)!!.let { t -> lay(host, 2 * (w * k).toInt() - (t.width - t.totalPaddingLeft - t.totalPaddingRight)) }
                                for (tv in texts(v)) {
                                    if (tv.text.isBlank()) continue
                                    seen++
                                    wrong(tv, cutOnly = live && k < 1f)?.let { m -> wrong.merge("${lang.tag} $digits ${if (rtl) "rtl" else "ltr"} shade, $what${if (k < 1f) ", narrower" else ""}, ${prayer.name}: \"${tv.text}\": $m", 1, Int::plus) }
                                }
                            }
                        }
                        for (samsung in listOf(true, false)) for (screen in listOf(360f, 411f)) {
                            val room = CountdownFit.roomFor(screen, density, samsung); val phone = "${if (samsung) "Galaxy" else "Pixel"} $screen dp"
                            val n = StatusNotification.build(ctx, app, c, now, f, true, room)
                            look("$phone, collapsed", n.contentView, room.collapsedPx); look("$phone, expanded", n.bigContentView, room.expandedPx)
                        }
                        for (locked in listOf(false, true)) {
                            val n = StatusNotification.buildLive(ctx, app, c, now, f, true, locked)
                            val b = Notification.Builder.recoverBuilder(ctx, n).setSmallIcon(icon); val w = (411 - 140) * density
                            look("Live Update${if (locked) " locked" else ""}, collapsed", b.createContentView(), w, live = true); look("Live Update${if (locked) " locked" else ""}, expanded", b.createBigContentView(), w, live = true)
                        }
                    }
                }
            }
        } finally { StatusNotification.shadeRtl = was }
        val said = "Android $version: $seen texts looked at, ${wrong.size} wrong\n"
        File("build/design/notification_lines_$version.txt").apply { parentFile!!.mkdirs() }.writeText(said + wrong.keys.joinToString("\n"))
        println(said)
        assertTrue("$seen texts", seen > 10_000)
        assertTrue(said + wrong.keys.take(60).joinToString("\n"), wrong.isEmpty())
    }
}

@Config(sdk = [35], qualifiers = "w411dp-h891dp-xxhdpi")
class NotificationLinesTest : NotificationLines("15")

@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
class NotificationLinesOn14Test : NotificationLines("14")
