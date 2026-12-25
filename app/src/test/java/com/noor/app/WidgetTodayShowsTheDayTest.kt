package com.noor.app

import android.appwidget.AppWidgetManager
import android.graphics.Bitmap
import android.graphics.Canvas
import android.os.Bundle
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.widget.*
import com.noor.app.widget.editor.EditorModel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (25 December 2026) Today's prayers shows the day's times wherever one of its arrangements that do is legible. Placed at 4×2 on a
 * home screen of five columns (303×272 dp) it took Compact, the next prayer alone. At every size from 180×60 to 420×400 dp, against
 * the rule as released before (226441f4, copied here): nothing else changes, for no other widget. Drawn in the eleven languages.
 * A widget saved before is healed once, one the user chose never; who chose is kept, and the released version reads the text.
 * One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetTodayShowsTheDayTest {
    private val out = File("build/widgets/today").apply { mkdirs() }
    private val app get() = RuntimeEnvironment.getApplication() as NoorApplication
    private val problems = ArrayList<String>()
    private fun day(kind: WidgetKind) = if (kind == WidgetKind.TODAY) kind.layouts - WidgetLayout.COMPACT else kind.layouts
    private fun legible(kind: WidgetKind, l: WidgetLayout, w: Int, h: Int) = minOf(w.toFloat() / l.baseW, h.toFloat() / l.baseH) >= WidgetRender.legibleFrom(kind, l)

    @Test fun theDayIsShownWhereItReads() = runBlocking {
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        theRule()
        theOptions()
        thePlaced()
        theEditor()
        // Drawn: the size it was found at, the smallest and the largest that changed, and a row.
        val at = ZonedDateTime.of(2026, 12, 25, 11, 50, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val report = StringBuilder()
        for (lang in Language.entries.filter { it != Language.SYSTEM }) {
            repo.setLanguage(lang)
            // (And between them: where the list stands in two columns, "Sonnenaufgang" made it all 10.1 dp at 250×134.)
            val between = listOf(180, 201, 215, 250, 280, 316).flatMap { w -> listOf(134, 145, 165, 185, 205, 232).map { h -> w to h } }.filter { (w, h) -> ruleOf226441f4(WidgetKind.TODAY, w, h) != WidgetRender.autoLayout(WidgetKind.TODAY, w, h) }
            for ((w, h) in (listOf(303 to 272, 180 to 134, 180 to 161, 250 to 134, 309 to 287, 330 to 150) + between).distinct()) {
                var b: Built? = null
                val views = Widgets.previewBuilt(app, WidgetKind.TODAY, WidgetKind.TODAY.defaults, w, h, at) { b = it }!!
                val g = b!!.design; val case = "${w}x$h ${lang.name.lowercase()}"
                val times = g.drawn.count { it.role.startsWith("row_time") || it.role.startsWith("col_time") }
                report.append("$case: ${g.layout}, $times times, smallest %.2f dp\n".format(g.drawn.minOf { it.size }))
                if (g.layout == WidgetLayout.COMPACT || times < 5) problems += "$case: ${g.layout} with $times of the day's times"
                for (t in g.drawn) {
                    if (t.size < 10.95f) problems += "$case: ${t.role} \"${t.text}\" at %.1f dp".format(t.size)
                    if (t.ink.left < -0.5f || t.ink.top < -0.5f || t.ink.right > w + 0.5f || t.ink.bottom > h + 0.5f) problems += "$case: ${t.role} \"${t.text}\" outside the widget"
                }
                if (lang in listOf(Language.ENGLISH, Language.ARABIC, Language.GERMAN) && (w == 303 || h == 134)) {
                    save("after_${w}x${h}_${lang.tag}", views, w, h)
                    save("before_${w}x${h}_${lang.tag}", Widgets.previewBuilt(app, WidgetKind.TODAY, WidgetKind.TODAY.defaults.copy(layout = ruleOf226441f4(WidgetKind.TODAY, w, h)), w, h, at)!!, w, h)
                }
            }
        }
        File(out, "drawn.txt").writeText(report.toString())
        assertTrue("${problems.size} problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    /** Every size: the day shown where it reads, and what changed against the rule as released. */
    private fun theRule() {
        val changed = java.util.TreeMap<String, java.util.TreeMap<Int, MutableList<Int>>>()
        var hidden = 0; var n = 0
        for (kind in WidgetKind.entries) for (w in 180..420) for (h in 60..400) {
            val was = ruleOf226441f4(kind, w, h); val now = WidgetRender.autoLayout(kind, w, h)
            if ((kind == WidgetKind.TODAY || kind == WidgetKind.STRIP) && now !in day(kind) && day(kind).any { legible(kind, it, w, h) }) { if (hidden++ < 5) problems += "$kind ${w}x$h: $now, though the day would read" }
            if (now != was) {
                n++
                changed.getOrPut("$kind $was to $now") { java.util.TreeMap() }.getOrPut(w) { ArrayList() } += h
                if (kind != WidgetKind.TODAY || was != WidgetLayout.COMPACT || !legible(kind, now, w, h)) problems += "$kind ${w}x$h: $was became $now"
            }
        }
        if (hidden > 0) problems += "$hidden sizes hide the day"
        File(out, "changes.txt").writeText("$n of ${WidgetKind.entries.size * 241 * 341} sizes and kinds choose another arrangement\n" + changed.entries.joinToString("\n") { (k, m) ->
            "$k, ${m.values.sumOf { it.size }} sizes:\n" + m.entries.joinToString("\n") { (w, hs) -> "  $w wide: ${hs.min()} to ${hs.max()} high" + if (hs.size == hs.max() - hs.min() + 1) "" else " (with gaps, ${hs.size})" } })
        if (WidgetRender.autoLayout(WidgetKind.TODAY, 303, 272) != WidgetLayout.LIST) problems += "303x272: ${WidgetRender.autoLayout(WidgetKind.TODAY, 303, 272)}"
    }

    /** The word of who chose: read back, absent from an old text, and passed over by the released version's parser. */
    private fun theOptions() {
        val base = WidgetKind.TODAY.defaults
        for (by in LayoutBy.entries) {
            val o = base.copy(layout = WidgetLayout.LIST, layoutBy = by, opacity = 40, language = LanguageChoice.URDU)
            if (WidgetOptions.decode(o.encode(), base) != o) problems += "$by is not read back: ${o.encode()}"
            val old = parserOf226441f4(o.encode(), base)
            if (old != o.copy(layoutBy = LayoutBy.UNSAID)) problems += "the released version reads $by as $old"
            if (("lw=" in o.encode()) != (by != LayoutBy.UNSAID)) problems += "$by writes ${o.encode()}"
        }
        // An old text, over new widgets' defaults whose shape the user chose: nothing is said of its own.
        val old = base.copy(layout = WidgetLayout.COMPACT).encode()
        if (WidgetOptions.decode(old, base.copy(layout = WidgetLayout.LIST, layoutBy = LayoutBy.USER)).layoutBy != LayoutBy.UNSAID) problems += "an old text is given the defaults' word"
    }

    /** Widgets on a home screen, through the look every redraw takes ([Widgets.withLayout]). */
    private fun thePlaced() {
        val manager = AppWidgetManager.getInstance(app)
        fun placed(p: Class<out android.appwidget.AppWidgetProvider>) = shadowOf(manager).createWidget(p, R.layout.widget_v3)
        fun size(id: Int, w: Int, h: Int) = manager.updateAppWidgetOptions(id, Bundle().apply {
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
            putInt(AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h); putInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h) })
        fun redraw(id: Int, kind: WidgetKind = WidgetKind.TODAY) = Widgets.withLayout(app, manager, id, kind, WidgetOptionsStore.load(app, id, kind))
        fun expect(what: String, o: WidgetOptions, l: WidgetLayout, by: LayoutBy) { if (o.layout != l || o.layoutBy != by) problems += "$what: ${o.layout} by ${o.layoutBy}, not $l by $by" }
        val base = WidgetKind.TODAY.defaults; val old = base.copy(layout = WidgetLayout.COMPACT, opacity = 55)

        var id = placed(TodayWidget::class.java); size(id, 303, 272)
        expect("a new one", redraw(id), WidgetLayout.LIST, LayoutBy.RULE)
        size(id, 384, 228); expect("the new one resized", redraw(id), WidgetLayout.LIST, LayoutBy.RULE)

        id = placed(TodayWidget::class.java); WidgetOptionsStore.save(app, id, old)
        expect("one saved before, its size not yet said", redraw(id), WidgetLayout.COMPACT, LayoutBy.UNSAID)
        size(id, 303, 272); val healed = redraw(id)
        expect("one saved before", healed, WidgetLayout.LIST, LayoutBy.RULE)
        if (healed.opacity != 55 || WidgetOptionsStore.load(app, id, WidgetKind.TODAY) != healed) problems += "healed, it lost its look or was not kept"
        // Compact chosen after that, by hand: it stays, whatever the size.
        WidgetOptionsStore.save(app, id, healed.copy(layout = WidgetLayout.COMPACT, layoutBy = LayoutBy.USER))
        expect("Compact chosen by hand", redraw(id), WidgetLayout.COMPACT, LayoutBy.USER)
        size(id, 300, 250); expect("Compact chosen by hand, resized", redraw(id), WidgetLayout.COMPACT, LayoutBy.USER)

        // Compact at a size where the rule never gave it: the user's; looked at once, and not taken for the rule's after a resize.
        id = placed(TodayWidget::class.java); WidgetOptionsStore.save(app, id, old); size(id, 384, 228)
        expect("Compact where the rule gave the columns", redraw(id), WidgetLayout.COMPACT, LayoutBy.KEPT)
        size(id, 303, 272); expect("the same, resized", redraw(id), WidgetLayout.COMPACT, LayoutBy.KEPT)

        // Another arrangement stays; another kind is not touched at all.
        id = placed(TodayWidget::class.java); WidgetOptionsStore.save(app, id, base.copy(layout = WidgetLayout.ROW)); size(id, 303, 272)
        expect("a row saved before", redraw(id), WidgetLayout.ROW, LayoutBy.KEPT)
        id = placed(NextPrayerWidget::class.java); WidgetOptionsStore.save(app, id, WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.COMPACT)); size(id, 303, 272)
        expect("a Next prayer widget", redraw(id, WidgetKind.NEXT), WidgetLayout.COMPACT, LayoutBy.UNSAID)

        // Compact chosen as the shape of new widgets: theirs, whether the text is their own or not.
        WidgetOptionsStore.saveDefaults(app, WidgetKind.TODAY, base.copy(layout = WidgetLayout.COMPACT))
        id = placed(TodayWidget::class.java); size(id, 303, 272)
        expect("one that reads the defaults", redraw(id), WidgetLayout.COMPACT, LayoutBy.UNSAID)
        if (WidgetOptionsStore.has(app, id)) problems += "one that reads the defaults was given a text of its own"
        WidgetOptionsStore.save(app, id, old); expect("one with the defaults' shape", redraw(id), WidgetLayout.COMPACT, LayoutBy.KEPT)
        WidgetOptionsStore.resetDefaults(app, WidgetKind.TODAY)

        // "Apply to all": each keeps its own shape, and who chose it.
        val ids = listOf(LayoutBy.USER to WidgetLayout.COMPACT, LayoutBy.RULE to WidgetLayout.LIST).map { (by, l) ->
            placed(TodayWidget::class.java).also { WidgetOptionsStore.save(app, it, base.copy(layout = l, layoutBy = by)) } }
        WidgetConfigActivity.applyToAll(app, base.copy(opacity = 20, layout = WidgetLayout.ROW, layoutBy = LayoutBy.RULE))
        val (a, b) = ids.map { WidgetOptionsStore.load(app, it, WidgetKind.TODAY) }
        if (a.opacity != 20 || b.opacity != 20) problems += "apply to all: ${a.opacity}, ${b.opacity}"
        expect("applied to all, chosen by hand", a, WidgetLayout.COMPACT, LayoutBy.USER); expect("applied to all, by the rule", b, WidgetLayout.LIST, LayoutBy.RULE)
    }

    /** The editor: a reset is the rule's; the shape it has already, chosen, is the user's, with nothing to undo. */
    private fun theEditor() {
        var kept: WidgetOptions? = null
        val m = EditorModel(WidgetKind.TODAY, true, 303 to 272, WidgetKind.TODAY.defaults.copy(layout = WidgetLayout.COMPACT, layoutBy = LayoutBy.USER, opacity = 30)).apply { onChange = { kept = it } }
        m.reset(); if (kept?.layout != WidgetLayout.LIST || kept?.layoutBy != LayoutBy.RULE) problems += "reset: ${kept?.layout} by ${kept?.layoutBy}"
        m.undo(); if (kept?.layout != WidgetLayout.COMPACT || kept?.layoutBy != LayoutBy.USER) problems += "undone: ${kept?.layout} by ${kept?.layoutBy}"
        m.redo(); val steps = m.past.size
        m.set(m.o.copy(layoutBy = LayoutBy.USER)); if (kept?.layoutBy != LayoutBy.USER || m.past.size != steps) problems += "the same shape chosen: by ${kept?.layoutBy}, ${m.past.size - steps} steps to undo"
    }

    private fun save(name: String, views: android.widget.RemoteViews, w: Int, h: Int) {
        val d = app.resources.displayMetrics.density; val pw = (w * d).toInt(); val ph = (h * d).toInt()
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(WidgetChecks.WALLPAPER)
        WidgetChecks.lay(app, views, pw, ph).draw(c)
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }

    // ---- As released (226441f4), word for word ----

    private fun ruleOf226441f4(kind: WidgetKind, wDp: Int, hDp: Int): WidgetLayout {
        val wide = wDp >= 250
        val baseW = if (wide) 360f else 176f
        fun scale(baseH: Float) = minOf(wDp / baseW, hDp / baseH)
        val rows = when {
            scale(176f) < 0.9f * scale(84f) -> 1
            scale(372f) < 0.9f * scale(176f) -> 2
            else -> 4
        }
        val usual = when (kind) {
            // A 1-row widget under 300 dp wide reads best as the 2×1 than as a squeezed 4×1.
            WidgetKind.NEXT -> when (rows) { 1 -> if (wDp >= 300) WidgetLayout.BANNER else WidgetLayout.COMPACT; 2 -> if (wide) WidgetLayout.WIDE else WidgetLayout.SQUARE
                else -> if (wide) WidgetLayout.TALL else WidgetLayout.SQUARE }
            WidgetKind.TODAY -> when (rows) { 1 -> if (wide) WidgetLayout.ROW else WidgetLayout.COMPACT; 2 -> if (wide) WidgetLayout.COLUMNS else WidgetLayout.LIST
                else -> if (wide) WidgetLayout.FULL else WidgetLayout.LIST }
            WidgetKind.STRIP -> if (rows == 1 || wide) WidgetLayout.ROW else WidgetLayout.LIST
            WidgetKind.RING -> WidgetLayout.RING
            WidgetKind.SKY -> if (wide && rows >= 2) WidgetLayout.ARC else if (rows == 1) (if (wide) WidgetLayout.BANNER else WidgetLayout.COMPACT) else WidgetLayout.SQUARE
            WidgetKind.DATE -> when { rows == 1 -> if (wide) WidgetLayout.BANNER else WidgetLayout.COMPACT; wide && rows == 2 -> WidgetLayout.BANNER; else -> WidgetLayout.SQUARE }
            WidgetKind.QIBLA -> if (rows == 1 && wide) WidgetLayout.BANNER else WidgetLayout.DIAL
            // (0.36 glance) The Weather widget.
            WidgetKind.WEATHER -> if (rows == 1) (if (wDp >= 300) WidgetLayout.BANNER else WidgetLayout.COMPACT) else if (wide) WidgetLayout.WIDE else WidgetLayout.SQUARE
        }
        // Where that one would be scaled so small that its text would not read, the one that reads largest.
        fun s(l: WidgetLayout) = minOf(wDp.toFloat() / l.baseW, hDp.toFloat() / l.baseH)
        if (s(usual) >= WidgetRender.legibleFrom(kind, usual)) return usual
        return kind.layouts.filter { s(it) >= WidgetRender.legibleFrom(kind, it) }.maxByOrNull { s(it) }
            ?: kind.layouts.maxByOrNull { s(it) / WidgetRender.legibleFrom(kind, it) }!!
    }

    private fun parserOf226441f4(text: String?, base: WidgetOptions): WidgetOptions {
        // (0.33, the owner: "display ظهر as جمعة on Fridays ... goes without saying ... don't add these weird options")
        // The 0.23-0.32 option "ju" (Friday's Dhuhr as Jumu'ah) is gone: a saved "ju=false" is read and ignored, and
        // every widget names Friday's Dhuhr Jumu'ah, as the app does. So is the 0.24-0.32 option "ro" (an Arabic row of
        // prayers with Fajr on the left): a saved "ro=FAJR_LEFT" is read and ignored, and an Arabic row always reads
        // right to left, Fajr first on the right, as the app's.
        if (text.isNullOrBlank()) return base
        val m = text.split(';').mapNotNull { kv -> kv.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }.toMap()
        fun bool(k: String, d: Boolean) = m[k]?.toBooleanStrictOrNull() ?: d
        fun int(k: String, d: Int) = m[k]?.toIntOrNull() ?: d
        fun color(k: String, d: Int) = m[k]?.toLongOrNull(16)?.toInt() ?: d
        fun <E : Enum<E>> enum(k: String, values: Array<E>, d: E) = m[k]?.let { v -> values.firstOrNull { it.name == v } } ?: d
        return WidgetOptions(
            background = enum("bg", WidgetBackground.values(), base.background),
            opacity = int("op", base.opacity).coerceIn(0, 100),
            accent = enum("ac", WidgetAccent.values(), base.accent),
            textSize = enum("ts", WidgetTextSize.values(), base.textSize),
            seconds = bool("sec", base.seconds), countdown = bool("cd", base.countdown), shuruq = bool("sh", base.shuruq),
            place = bool("pl", base.place), hijri = bool("hi", base.hijri),
            tap = enum("tap", WidgetTap.values(), base.tap),
            skyLight = enum("sl", SkyLight.values(), base.skyLight),
            color1 = color("c1", base.color1), color2 = color("c2", base.color2),
            textColor = enum("tc", TextColor.values(), base.textColor), textCustom = color("tx", base.textCustom),
            accentCustom = color("ax", base.accentCustom), icons = enum("ic", IconStyle.values(), base.icons),
            textScale = int("tsp", base.textScale).let { if (it == 0 || it in 80..130) it else base.textScale },
            align = enum("al", WidgetAlign.values(), base.align), main = enum("mn", MainNumber.values(), base.main),
            showIcon = bool("si", base.showIcon), showName = bool("sn", base.showName), showTime = bool("st", base.showTime),
            showBar = bool("sb", base.showBar), placeMode = enum("pm", PlaceMode.values(), base.placeMode), gregorian = bool("gr", base.gregorian),
            showLater = bool("sl2", base.showLater), countStyle = enum("cs", CountStyle.values(), base.countStyle),
            timeFormat = enum("tf", TimeChoice.values(), base.timeFormat), ampm = bool("ap", base.ampm),
            digits = enum("dg", DigitChoice.values(), base.digits), language = enum("lg", LanguageChoice.values(), base.language),
            past = enum("pa", PastStyle.values(), base.past), highlight = enum("hl", HighlightStyle.values(), base.highlight),
            after = enum("af", AfterAdhan.values(), base.after),
            shuruqChoice = enum("sc", ShuruqChoice.values(), base.shuruqChoice),
            layout = enum("ly", WidgetLayout.values(), base.layout),
        )
    }
}
