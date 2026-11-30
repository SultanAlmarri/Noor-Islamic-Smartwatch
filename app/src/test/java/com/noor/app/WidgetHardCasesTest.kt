package com.noor.app

import android.graphics.RectF
import com.noor.app.data.KnownLocation
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.widget.Built
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.WidgetRender
import com.noor.app.widget.Widgets
import com.noor.prayer.GeoPoint
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Instant
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33 bug hunt) The widgets where things are hardest: before a place is chosen (the invitation, at every kind's own
 * and smallest size, in English and Arabic); far north, on a day without some of the times (Tromsø at midsummer and in
 * the polar night); a place with a very long name; the phone's largest and smallest font sizes; 24 hours and
 * Arabic-Indic digits at each layout's smallest size; midnight itself; Friday in Ramadan. Each widget is built as the
 * home screen gets it and its model checked as the gallery checks one: every text inside the widget and inside its own
 * picture, none over another, none under 11 dp (the invitation 10). Software (Robolectric), not a phone. One test method
 * (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetHardCasesTest {
    private val problems = ArrayList<String>()
    private val report = StringBuilder()
    private var drawn = 0

    private fun check(name: String, b: Built?, views: android.widget.RemoteViews?, w: Int, h: Int, floor: Float = 11f): Built? {
        drawn++
        if (views == null) { problems += "$name: nothing built"; return null }
        val g = b?.design ?: return null
        if (g.drawn.isEmpty()) problems += "$name: says nothing"
        for (t in g.drawn) {
            val i = t.ink
            if (i.left < -0.5f || i.top < -0.5f || i.right > w + 0.5f || i.bottom > h + 0.5f) problems += "$name: ${t.role} \"${t.text}\" outside the widget ($i in ${w}x$h)"
            if (t.block >= 0) g.blocks[t.block].rect.let { r -> if (i.left < r.left - 0.5f || i.top < r.top - 0.5f || i.right > r.right + 0.5f || i.bottom > r.bottom + 0.5f) problems += "$name: ${t.role} \"${t.text}\" cut by its picture" }
            val least = if (t.role == "countdown" || t.role.endsWith("time_marked")) maxOf(floor, 12f) else floor
            if (t.size < least - 0.05f) problems += "$name: ${t.role} \"${t.text}\" under the floor (%.1f dp)".format(t.size)
        }
        for (a in g.drawn.indices) for (c in a + 1 until g.drawn.size) {
            val x = RectF(g.drawn[a].ink).apply { inset(0.5f, 0.5f) }
            if (RectF.intersects(x, g.drawn[c].ink)) problems += "$name: ${g.drawn[a].role} \"${g.drawn[a].text}\" over ${g.drawn[c].role} \"${g.drawn[c].text}\""
        }
        return b
    }

    @Test fun theHardestCasesStillFitAndRead() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        val d = app.resources.displayMetrics.density
        suspend fun build(name: String, kind: WidgetKind, o: WidgetOptions, w: Int, h: Int, at: Instant, floor: Float = 11f): Built? {
            var built: Built? = null
            val views = runCatching { Widgets.previewBuilt(app, kind, o, w, h, at) { built = it } }.onFailure { problems += "$name: ${it.javaClass.simpleName} ${it.message}" }.getOrNull()
            return check(name, built, views, w, h, floor)
        }
        fun smallest(kind: WidgetKind, layout: com.noor.app.widget.WidgetLayout) = WidgetRender.legibleFrom(kind, layout).let { s -> ((layout.baseW * s).toInt() + 1) to ((layout.baseH * s).toInt() + 1) }

        // ---- Before a place is chosen: the invitation, whole, at every prayer widget's own and smallest size ----
        val anyTime = ZonedDateTime.of(2027, 3, 12, 11, 0, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        for (lang in listOf(Language.ENGLISH, Language.ARABIC)) {
            repo.setLanguage(lang)
            for (kind in WidgetKind.entries.filter { it.prayers }) for ((w, h) in listOf(kind.previewDp, 116 to 56, 176 to 84, 176 to 176, 250 to 110, 312 to 74, 140 to 140, 360 to 372)) {
                val name = "no place ${kind.name} ${w}x$h ${lang.name}"
                var built: Built? = null
                val views = Widgets.previewBuilt(app, kind, kind.defaults, w, h, anyTime) { built = it }
                if (built == null) problems += "$name: no model of the invitation"
                // (Whole: every line of it inside the widget, at 10 dp or more.)
                check(name, built, views, w, h, floor = 10f)
                val said = views?.let { v -> v.apply(app, android.widget.FrameLayout(app)).findViewById<android.view.View>(android.R.id.background).contentDescription?.toString() } ?: ""
                if (said.isBlank()) problems += "$name: a screen reader has nothing to say"
                report.append("$name: ${built?.design?.drawn?.joinToString(" / ") { "%s (%.1f dp)".format(it.text, it.size) }}; said \"$said\"\n")
            }
        }
        repo.setLanguage(Language.ENGLISH)

        // ---- Far north: Tromsø at midsummer (the Sun does not set) and in the polar night (it does not rise) ----
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL)
        repo.setManualPlace(KnownLocation(GeoPoint(69.6492, 18.9553, 10.0), "Europe/Oslo", "Tromsø", "NO", null, 0L, "ترومسو", "Troms, Norway", "ترومس، النرويج", precise = true))
        val oslo = ZoneId.of("Europe/Oslo")
        for ((season, at) in listOf("midsummer noon" to ZonedDateTime.of(2027, 6, 21, 12, 0, 0, 0, oslo).toInstant(), "midsummer midnight" to ZonedDateTime.of(2027, 6, 21, 0, 0, 0, 0, oslo).toInstant(),
                "polar night noon" to ZonedDateTime.of(2027, 12, 21, 12, 0, 0, 0, oslo).toInstant(), "polar night evening" to ZonedDateTime.of(2027, 12, 21, 18, 30, 0, 0, oslo).toInstant())) {
            val cfg = com.noor.app.data.WearSync.configFor(repo.current(), at.toEpochMilli(), app.container.timetables)
            val day = cfg?.day(at.atZone(oslo).toLocalDate())
            report.append("Tromsø $season: ${com.noor.prayer.Prayer.entries.joinToString { p -> "${p.name} ${day?.minutes?.get(p)?.let { "%d:%02d".format(it / 60, it % 60) } ?: "none"}" }}\n")
            for (lang in listOf(Language.ENGLISH, Language.ARABIC)) {
                repo.setLanguage(lang)
                for (kind in WidgetKind.entries) for (layout in kind.layouts) {
                    val o = kind.defaults.copy(layout = layout, hijri = kind.prayers, gregorian = kind.prayers)
                    val b = build("Tromsø $season ${kind.name}/${layout.name} ${lang.name}", kind, o, layout.baseW, layout.baseH, at)
                    if (kind.prayers && b != null) report.append("  ${kind.name}/${layout.name} ${lang.name}: ${b.design.drawn.joinToString(" | ") { it.text }.take(160)}\n")
                }
            }
        }
        repo.setLanguage(Language.ENGLISH)

        // ---- A very long place name, in both languages; then the font size at its ends; 24 hours and Arabic-Indic digits ----
        repo.setManualPlace(KnownLocation(GeoPoint(25.2048, 55.2708, 5.0), "Asia/Dubai", "Llanfairpwllgwyngyllgogerychwyrndrobwllllantysiliogogogoch-upon-the-Creek", "AE", null, 0L,
            "مدينة الشيخ محمد بن راشد آل مكتوم للطاقة الشمسية والمناطق المجاورة لها", "Dubai and the Northern Emirates, United Arab Emirates", "دبي والإمارات الشمالية، الإمارات العربية المتحدة", precise = true))
        val dubai = ZoneId.of("Asia/Dubai")
        // Friday 12 February 2027, in Ramadan 1448 (it begins about the 8th): before Jumu'ah; and midnight itself, as the day turns.
        val friday = ZonedDateTime.of(2027, 2, 12, 11, 0, 0, 0, dubai).toInstant()
        val midnight = ZonedDateTime.of(2027, 2, 13, 0, 0, 0, 0, dubai).toInstant()
        for ((scale, digits, format) in listOf(Triple(1f, Numerals.WESTERN, TimeFormat.H12), Triple(1.3f, Numerals.WESTERN, TimeFormat.H12), Triple(0.85f, Numerals.ARABIC_INDIC, TimeFormat.H24), Triple(2f, Numerals.ARABIC_INDIC, TimeFormat.H12))) {
            RuntimeEnvironment.setFontScale(scale)
            repo.setNumerals(digits); repo.setTimeFormat(format)
            for (lang in listOf(Language.ENGLISH, Language.ARABIC)) {
                repo.setLanguage(lang)
                for (kind in WidgetKind.entries) for (layout in kind.layouts) for ((moment, at) in listOf("friday" to friday, "midnight" to midnight)) {
                    val o = kind.defaults.copy(layout = layout, hijri = kind.prayers, gregorian = kind.prayers, background = WidgetBackground.SKY)
                    val (sw, sh) = smallest(kind, layout)
                    for ((w, h) in listOf(layout.baseW to layout.baseH, sw to sh, layout.baseW * 3 / 2 to layout.baseH * 3 / 2)) {
                        val b = build("long name, font $scale $digits $format ${kind.name}/${layout.name} ${w}x$h ${lang.name} $moment", kind, o, w, h, at)
                        // On a Friday before noon every widget that names the prayer counted says Jumu'ah.
                        if (b != null && moment == "friday" && kind.prayers) b.design.drawn.firstOrNull { it.role == "name" }?.let { n ->
                            if (!n.text.contains(if (lang == Language.ENGLISH) "Jumu" else "الجمعة")) problems += "Friday ${kind.name}/${layout.name} ${lang.name}: counted \"${n.text}\""
                        }
                    }
                }
            }
        }
        RuntimeEnvironment.setFontScale(1f)
        repo.setLanguage(Language.ENGLISH); repo.setNumerals(Numerals.WESTERN); repo.setTimeFormat(TimeFormat.H12)

        File("build/widgets033").mkdirs()
        File("build/widgets033/hard.txt").writeText("widgets built: $drawn; problems: ${problems.size}\n" + problems.joinToString("\n") + "\n\n" + report)
        println("hard cases: $drawn widgets, ${problems.size} problems")
        problems.take(60).forEach { println("  $it") }
        assertTrue("the hardest cases fit and read (${problems.size}):\n" + problems.take(60).joinToString("\n"), problems.isEmpty())
        assertTrue(d > 0)
    }

    @After fun restore() { RuntimeEnvironment.setFontScale(1f) }
}
