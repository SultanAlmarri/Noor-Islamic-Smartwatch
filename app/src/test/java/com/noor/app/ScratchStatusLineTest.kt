package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.view.View
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.TextView
import com.noor.app.data.*
import com.noor.app.notify.*
import com.noor.app.util.Formatter
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

@RunWith(RobolectricTestRunner::class) @GraphicsMode(GraphicsMode.Mode.NATIVE) @Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class ScratchStatusLineTest {
    private class Rule(val name: String, val floorPx: Float, val narrower: Boolean)
    /** [CountdownFit.line] as it was, as d259882b has it, and as it is now: its words and its share. */
    private fun planned(r: Rule, paint: android.text.TextPaint, sd: Float, hijri: String, place: String, name: String, roomPx: Float, prayerPx: Float): Pair<String, Float> {
        fun w(t: String, px: Float) = android.text.Layout.getDesiredWidth(t, paint.apply { textSize = px })
        val size = minOf(12.5f * sd, prayerPx * 0.85f); val small = minOf(size, 9.5f * sd); val room = roomPx * 0.9f
        fun fits(t: String, px: Float) = w(t, px) <= room && (!r.narrower || w(t, r.floorPx) * 1.01f <= roomPx * 0.8f)
        val day = CountdownFit.withoutYear(hijri); val date = if (!r.narrower || fits(hijri, small)) hijri else day
        val rtl = CountdownFit.rightToLeft(hijri)
        fun two(a: String, b: String) = CountdownFit.joined(listOf(a, b), " \u00B7 ", rtl)
        val text = when {
            fits(two(place, hijri), size) -> two(place, hijri)
            fits(two(name, hijri), small) -> two(name, hijri)
            day != hijri && fits(two(name, day), small) -> two(name, day)
            fits(name, small) -> name
            else -> date
        }
        return text to (maxOf(w(text, size), w(text, r.floorPx) / 0.8f) / roomPx * 1.01f).coerceAtMost(1f)
    }

    @Test fun count() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        android.graphics.Paint()
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val cfg = WearSync.configFor(s, 0L, app.container.timetables)!!
        val at = { d: Int, h: Int, m: Int, x: Int -> ZonedDateTime.of(2026, 11, d, h, m, x, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        val moments = listOf(at(4, 15, 58, 37) to 0L, at(4, 19, 30, 0) to 39599L, at(4, 18, 9, 59) to 0L)
        val en = listOf("Dubai", "Zaa\u2019beel First, Dubai", "Al Barsha South, Dubai", "Mohammed Bin Rashid Al Maktoum City, Dubai")
        val ar = listOf("\u062F\u0628\u064A", "\u0632\u0639\u0628\u064A\u0644 \u0627\u0644\u0623\u0648\u0644\u0649\u060C \u062F\u0628\u064A", "\u0627\u0644\u0628\u0631\u0634\u0627\u0621 \u062C\u0646\u0648\u0628\u060C \u062F\u0628\u064A", "\u0645\u062F\u064A\u0646\u0629 \u0645\u062D\u0645\u062F \u0628\u0646 \u0631\u0627\u0634\u062F \u0622\u0644 \u0645\u0643\u062A\u0648\u0645\u060C \u062F\u0628\u064A")
        val lost = java.util.TreeMap<String, IntArray>(); val other = ArrayList<String>(); val total = IntArray(13)
        for (arabic in listOf(false, true)) for (samsung in listOf(true, false)) for (screen in listOf(320f, 360f, 384f, 411f, 448f)) for (sc in listOf(0.85f, 1f, 1.15f, 1.3f, 1.5f, 2f)) {
            val ctx = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { fontScale = sc; if (arabic) setLocale(java.util.Locale("ar")) })
            val dm = ctx.resources.displayMetrics; val room = CountdownFit.roomFor(screen, dm.density, samsung).collapsedPx
            val tv = android.view.LayoutInflater.from(ctx).inflate(R.layout.notification_status, null).findViewById<TextView>(R.id.status_line)
            val paint = android.text.TextPaint(tv.paint)
            val rules = listOf(Rule("old", 7f * dm.scaledDensity, false), Rule("d259882b", 7f * dm.scaledDensity, true), Rule("new", 7f * dm.density, true))
            val f = Formatter(arabic, Numerals.WESTERN, s.timeFormat)
            for ((now, more) in moments) {
                val c = StatusNotification.content(cfg, s, now, arabic).let { if (more == 0L) it else it.copy(countAt = now.plusSeconds(more), refreshAt = now.plusSeconds(more)) }
                val titles = c.week.map { "${it.name} ${it.time}" } + "${c.prayer} ${c.time}"
                val prayerPx = CountdownFit.collapsed(ctx, c.countdown(now, f), CountdownFit.widestTitle(ctx, titles, expanded = false), room).prayerPx
                for (place in if (arabic) ar else en) for (m in 1..12) {
                    val name = place.substringBefore(',').substringBefore('\u060C'); val month = f.hijriMonth(m); val hijri = "24 $month 1448"
                    val key = "${if (arabic) "ar" else "en"} ${if (samsung) "Galaxy" else "Pixel"} ${screen.toInt()} dp ${sc}x"
                    val row = lost.getOrPut(key) { IntArray(13) }
                    val said = rules.map { planned(it, paint, dm.scaledDensity, hijri, place, name, room, prayerPx) }
                    val real = CountdownFit.line(ctx, hijri, place, name, room, prayerPx).text
                    if (real != said[2].first) other += "$key: $real / ${said[2].first}"
                    total[12]++; row[12]++
                    rules.forEachIndexed { i, r ->
                        val (text, share) = said[i]
                        fun cut(spread: Float) = android.text.Layout.getDesiredWidth(text, paint.apply { textSize = r.floorPx }) > share * room * spread + 1f
                        val d = month !in text; val n = name !in text
                        if (d) { row[i]++; total[i]++ }
                        if (cut(1f)) { row[3 + i]++; total[3 + i]++ }
                        if (cut(0.8f)) { row[6 + i]++; total[6 + i]++ }
                        if (n) { row[9 + i]++; total[9 + i]++ }
                    }
                    if (month in said[0].first && month !in said[2].first) println("COUNT lost by the new rule: $key $hijri $place: ${said[0].first} -> ${said[2].first}")
                }
            }
        }
        fun show(a: IntArray) = "of ${a[12]}: date gone ${a[0]} | ${a[1]} | ${a[2]}; cut in the normal shade ${a[3]} | ${a[4]} | ${a[5]}; cut in the narrow one ${a[6]} | ${a[7]} | ${a[8]}; place gone ${a[9]} | ${a[10]} | ${a[11]}"
        println("COUNT all " + show(total))
        lost.forEach { (k, a) -> if ((0..8).any { a[it] > 0 }) println("COUNT $k ${show(a)}") }
        println("COUNT the copy differs from the app in ${other.size}: ${other.take(3)}")
    }
}
