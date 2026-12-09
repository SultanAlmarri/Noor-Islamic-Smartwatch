package com.noor.app

import android.content.res.Configuration
import android.graphics.Paint
import android.view.View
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
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import java.time.Instant
import java.time.LocalDate

/**
 * (Round 11) The owner, 9 December 2026: "Sometimes of the day it works just fine, the exact layout I want. Other times of
 * the day, when the countdown timer is a bit bigger or something, or the prayer time is a longer name, it changes the
 * layout ... I really want you to focus on fixing it this time."
 *
 * Until now the notification was laid out for each period on its own (the prayer counted to, the longest its countdown
 * read in that period), so it held still within a period (StatusSteadyTest) but changed from one prayer to the next: a
 * longer name ("Maghrib", «المغرب») or a longer countdown (the night's −10:..:..) took another form of the Live Update's
 * first line (the AM/PM dropped, or the time moved to the second line), another form of its second line (the place
 * shortened, the date without its year), or other sizes in Minhad's own notification.
 *
 * Here, through whole days (every ten minutes, and a second either side of every prayer's time and of the countdown's
 * turns at ten hours and one hour), in Dubai in winter and summer and in London in winter (its long night), in English
 * and Arabic, both digit sets, both shade directions, on One UI at 360, 384 and 411 dp: the Live Update's first line
 * keeps one form, its second line one form (all but the countdown in it the same), and Minhad's own notification,
 * collapsed and expanded, its prayer line and its countdown at one size and in one place. What may change: the words and
 * digits themselves.
 *
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@org.robolectric.annotation.GraphicsMode(org.robolectric.annotation.GraphicsMode.Mode.NATIVE)
abstract class StatusDayTest(part: Int) {
    /**
     * (Round 11) Its days dealt among [DAY_PARTS] processes side by side ([com.noor.app.Part]): a place and day in one
     * language and digit set per case (all screens and both directions in it), so every comparison of forms through one
     * day stays within one part.
     */
    private val share = com.noor.app.Part(part, DAY_PARTS)

    private fun lay(v: View, w: Int) = repeat(2) {
        v.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
        v.layout(0, 0, w, v.measuredHeight)
    }

    @Test fun theLayoutIsTheSameAllDay() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        Paint()
        val d = app.resources.displayMetrics
        val samsung = CountdownFit.samsung
        val shade = StatusNotification.shadeRtl
        val parent = FrameLayout(app)
        try {
            CountdownFit.samsung = { true }
            val cases = listOf("dxb" to LocalDate.of(2026, 12, 9), "dxb" to LocalDate.of(2026, 6, 19), "lon" to LocalDate.of(2026, 12, 18))
            var checked = 0
            val report = StringBuilder()
            for ((city, day) in cases) {
                val base = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = city)
                val config = WearSync.configFor(base, 0L, app.container.timetables)!!
                val start = day.atStartOfDay(config.zone).toInstant()
                // Every ten minutes from 00:05 to 23:55 (the Hijri date, which may change the second line, changes at midnight),
                // and a second either side of each turn.
                val moments = sortedSetOf<Instant>()
                for (k in 0 until 143) moments += start.plusSeconds(300L + 600L * k)
                for (e in config.events(start, 1)) for (turn in listOf(0L, 3600L, 10 * 3600L)) for (dt in listOf(-1L, 1L)) {
                    val t = e.at.minusSeconds(turn).plusSeconds(dt)
                    if (t.isAfter(start.plusSeconds(300)) && t.isBefore(start.plusSeconds(86_100))) moments += t
                }
                for (arabic in listOf(true, false)) for (numerals in listOf(Numerals.WESTERN, Numerals.ARABIC_INDIC)) {
                    if (!share.mine()) continue
                    val s = base.copy(numerals = numerals, timeFormat = TimeFormat.H12)
                    val f = Formatter(arabic, numerals, TimeFormat.H12)
                    val ctx = app.createConfigurationContext(Configuration(app.resources.configuration).apply { if (arabic) setLocale(java.util.Locale("ar")) })
                    for (screen in listOf(360, 384, 411)) for (rtl in listOf(true, false)) {
                        StatusNotification.shadeRtl = { rtl }
                        val label = "$city $day ${if (arabic) "ar" else "en"} $numerals $screen dp ${if (rtl) "rtl" else "ltr"}"
                        val px = (screen * d.density).toInt()
                        val titleFits = StatusNotification.titleFits(ctx, px, true)
                        val lineFits = StatusNotification.lineFits(ctx, px, true)
                        val room = CountdownFit.roomFor(screen.toFloat(), d.density, true)
                        val firstForms = HashMap<Int, String>(); val secondForms = HashMap<String, String>(); val customs = HashMap<String, String>()
                        for (now in moments) {
                            val c = StatusNotification.content(config, s, now, arabic)
                            val at = "${c.countdown(now, f)} ${c.prayer}"
                            // The Live Update: its first line's form, and its second line less the countdown.
                            val (_, form) = StatusNotification.liveTitle(ctx, c, titleFits)
                            firstForms.putIfAbsent(form, at)
                            val moved = if (form >= StatusNotification.TITLE_NAME_ONLY) "<time>" else null
                            val count = StatusNotification.countText(c, now, f, true)
                            val second = StatusNotification.secondLine(count, moved?.let { c.time }, c.place, c.place?.let(StatusNotification::shortPlace), c.hijri, lineFits,
                                sizing = CountdownFit.widest(StatusNotification.longestText(c, now, f, true), StatusNotification.linePaint(ctx)))
                            val rest = second.substringAfter(StatusNotification.ltr(count)).replace(c.time, "<time>")
                            secondForms.putIfAbsent(rest, at)
                            // Minhad's own notification: the prayer line and the countdown, their sizes and places.
                            if (screen != 384) {
                                val n = StatusNotification.build(ctx, app, c, now, f, room = room)
                                for ((kind, rv, w) in listOf(Triple("collapsed", n.contentView, room.collapsedPx), Triple("expanded", n.bigContentView, room.expandedPx))) {
                                    val v = rv.apply(ctx, parent)
                                    v.layoutDirection = if (rtl) View.LAYOUT_DIRECTION_RTL else View.LAYOUT_DIRECTION_LTR
                                    lay(v, w.toInt())
                                    val prayer = v.findViewById<TextView>(R.id.status_prayer)
                                    val cd = v.findViewById<TextView>(R.id.status_countdown_text)
                                    assertEquals("$label $kind: the prayer line as seen", "${c.prayer} ${c.time}", seen(prayer.text))
                                    assertEquals("$label $kind: one line", 1, prayer.layout.lineCount)
                                    val loc = IntArray(2)
                                    fun where(t: TextView) = run { t.getLocationInWindow(loc); "${loc[0]},${loc[1]} ${t.width}x${t.height}" }
                                    val key = "$kind prayer ${"%.2f".format(prayer.textSize)} @ ${where(prayer)} | countdown ${"%.2f".format(cd.textSize)} @ ${where(cd)}"
                                    customs.putIfAbsent(key, "$kind $at")
                                }
                            }
                            checked++
                        }
                        report.append("$label: first line ${firstForms.keys}, second line ${secondForms.size}, own ${customs.size / 2}\n")
                        assertEquals("$label: the Live Update's first line took more than one form: $firstForms", 1, firstForms.size)
                        assertEquals("$label: the Live Update's second line took more than one form: $secondForms", 1, secondForms.size)
                        if (screen != 384) assertEquals("$label: Minhad's own notification changed: ${customs.entries.joinToString("\n  ")}", 2, customs.size)
                    }
                }
            }
            println(report)
            println("moments checked: $checked")
            // (Each part checks a third of the moments: 4 of the 12 cases, each at least 143 moments × 6.)
            assertTrue(checked > 10_000 / DAY_PARTS)
        } finally {
            CountdownFit.samsung = samsung
            StatusNotification.shadeRtl = shade
        }
    }
}

private const val DAY_PARTS = 3
class StatusDayTest1 : StatusDayTest(0)
class StatusDayTest2 : StatusDayTest(1)
class StatusDayTest3 : StatusDayTest(2)
