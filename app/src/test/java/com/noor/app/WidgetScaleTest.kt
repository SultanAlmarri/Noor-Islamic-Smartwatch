package com.noor.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.widget.Built
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetRender
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.xmlpull.v1.XmlPullParser
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.27) The owner (28 November 2026): "when I resize the widget on my home screen a lot ... it starts changing. I don't
 * like it. I want consistency. No matter how I resize it ... it should remain the same." Every layout of every kind,
 * built at a grid of sizes from one launcher cell to five by five, wide and tall, in English and Arabic, light and dark:
 * - it shows the same things (each text's role and words) at every size as at its own base size;
 * - (0.35) it fills the widget: until 0.34 every text stood where the base size put it, scaled and centred, so a widget
 *   of other proportions than its layout's had empty bands at two sides (the owner, 7 December 2026: "so much empty
 *   space on the right and left ... use all the screen real estate"). Now, up to [WidgetRender.STRETCH] times the
 *   layout's base size in either direction, what is drawn reaches to within [BAND] of both edges of the widget in at
 *   least one of each pair (left or right, top or bottom), and the narrower of the two gaps is no wider than [BAND]:
 *   no empty band on both sides. (That check replaces 0.27's "in the same place, scaled", which is what made the bands.)
 * - nothing outside the widget;
 * - at each kind's smallest size (the minResizeWidth × minResizeHeight its res/xml allows) the layout it takes there
 *   reads: nothing under 11 dp, the countdown and the marked time 12 dp;
 * - a widget with no layout chosen takes the one for the size it is placed at, and keeps it when resized.
 * Renders in build/widgets027 (software renders, not a launcher). One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
abstract class WidgetScaleTest(part: Int) {
    /**
     * (Round 11) Each kind's layouts in each language over each background (with all their sizes, compared with the
     * layout at its own base size), then each kind at its smallest sizes in each language, dealt among [PARTS] processes
     * side by side ([com.noor.app.Part]); the first part also checks the widget placed with no layout chosen. Each part
     * writes its own report (report1.txt ...).
     */
    private val cases = com.noor.app.Part(part, PARTS)
    private val out = File("build/widgets027").apply { mkdirs() }

    /** (0.35) The widest empty band allowed at two opposite sides together, in dp of the layout's base size (scaled). */
    private val BAND = 26f

    /** A launcher cell taken as 90×110 dp with 8 dp between cells (as tools/widgethost does). */
    private fun cells(c: Int, r: Int) = (90 * c + 8 * (c - 1)) to (110 * r + 8 * (r - 1))

    @Test fun everyLayoutIsTheSameAtEverySize() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val dxb = com.noor.prayer.Places.byId("dxb")!!
        repo.setManualPlace(com.noor.app.data.KnownLocation(dxb.point, dxb.zoneId, "Umm Suqeim Second", dxb.countryCode, dxb.region, 0L,
            "أم سقيم الثانية", "Dubai, United Arab Emirates", "دبي، الإمارات العربية المتحدة", precise = true))
        val at = ZonedDateTime.of(2026, 11, 4, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val d = app.resources.displayMetrics.density
        val problems = ArrayList<String>()
        // Every size from 1×1 to 5×5 cells, and a few a launcher gives that are not whole cells.
        val grid = (1..5).flatMap { c -> (1..5).map { r -> cells(c, r) } } + listOf(176 to 84, 360 to 84, 176 to 176, 360 to 176, 360 to 372, 411 to 120, 150 to 460)
        val report = StringBuilder()

        for ((lang, digits) in listOf("en" to Numerals.WESTERN, "ar" to Numerals.WESTERN)) {
            repo.setLanguage(if (lang == "en") Language.ENGLISH else Language.ARABIC); repo.setNumerals(digits)
            for (kind in WidgetKind.entries) for (layout in kind.layouts) for (bg in listOf(WidgetBackground.SKY, WidgetBackground.LIGHT)) {
                if (!cases.mine()) continue
                val o =kind.defaults.copy(layout = layout, background = bg, opacity = 100)
                var base: Built? = null
                Widgets.previewBuilt(app, kind, o, layout.baseW, layout.baseH, at) { base = it }
                val b = base!!.design
                val what = b.drawn.map { it.role + "|" + it.text }.sorted()
                // (0.35) The layout's own margins at its own size (the band check allows those, scaled).
                val baseInk = RectF(); b.blocks.forEach { baseInk.union(it.rect) }
                b.count?.let { c -> baseInk.union(RectF(c.left, c.top, c.left + c.width, c.top + c.height)) }
                val ownX = minOf(baseInk.left, layout.baseW - baseInk.right); val ownY = minOf(baseInk.top, layout.baseH - baseInk.bottom)
                val tag = "${kind.name.lowercase()}_${layout.name.lowercase()}_${lang}_${bg.name.lowercase()}"
                if (bg == WidgetBackground.SKY) report.append("%s: smallest text %.1f dp at its base size %dx%d\n".format(tag, b.drawn.minOf { it.size }, layout.baseW, layout.baseH))
                for ((w, h) in grid) {
                    var built: Built? = null
                    val views = Widgets.previewBuilt(app, kind, o, w, h, at) { built = it }!!
                    val g = built!!.design
                    val name = "${tag}_${w}x$h"
                    if (g.layout != layout) problems += "$name: drawn as ${g.layout}"
                    val now = g.drawn.map { it.role + "|" + it.text }.sorted()
                    if (now != what) problems += "$name: shows ${now - what.toSet()} / lacks ${what - now.toSet()}"
                    for (t in g.drawn) {
                        if (t.ink.left < -0.5f || t.ink.top < -0.5f || t.ink.right > w + 0.5f || t.ink.bottom > h + 0.5f) problems += "$name: ${t.role} outside the widget"
                    }
                    // (0.35) No empty band at two opposite sides, where the layout follows the widget's proportions.
                    val s = minOf(w.toFloat() / layout.baseW, h.toFloat() / layout.baseH)
                    val ink = RectF(); g.blocks.forEach { ink.union(it.rect) }
                    g.count?.let { c -> ink.union(RectF(c.left, c.top, c.left + c.width, c.top + c.height)) }
                    val (l, r) = ink.left to w - ink.right; val (t, bt) = ink.top to h - ink.bottom
                    // (As WidgetFillTest: past the stretch, and a round shape between square and where its words move
                    // beside or under it, are centred across; a margin under 20 dp is a margin, and so is one no wider
                    // than the layout's own at its own size, scaled.)
                    val gx = w / s / layout.baseW; val gy = h / s / layout.baseH
                    val round = layout == WidgetLayout.RING || layout == WidgetLayout.DIAL
                    val band = maxOf(BAND * s, 20f)
                    if (gx <= WidgetRender.STRETCH + 0.003f && (!round || gx >= 1.6f) && minOf(l, r) > maxOf(band, ownX * s + 4f)) problems += "$name: empty bands at both sides (%.0f and %.0f dp)".format(l, r)
                    if (gy <= WidgetRender.STRETCH + 0.003f && (!round || gy >= 1.12f) && minOf(t, bt) > maxOf(band, ownY * s + 4f)) problems += "$name: empty bands at top and bottom (%.0f and %.0f dp)".format(t, bt)
                    report.append("%s: bands %.0f %.0f %.0f %.0f dp\n".format(name, l, r, t, bt))
                    // The renders to look at: the usual layout of each kind over the sky, every size; the others at a few.
                    val few = (w to h) in listOf(cells(1, 1), cells(2, 1), cells(2, 2), cells(4, 1), cells(4, 2), cells(4, 4), cells(5, 5), cells(5, 1), cells(2, 5))
                    if (bg == WidgetBackground.SKY && (layout == kind.layouts.first() || few)) save(app, name, views, w, h, d)
                }
            }
        }
        // Each kind at its smallest size reads (the launcher allows nothing smaller: res/xml/widget_*_info.xml).
        repo.setLanguage(Language.ENGLISH); repo.setNumerals(Numerals.WESTERN)
        for (lang in listOf("en", "ar")) {
            repo.setLanguage(if (lang == "en") Language.ENGLISH else Language.ARABIC)
            for (kind in WidgetKind.entries) {
                if (!cases.mine()) continue
                val (mw, mh) = minResize(app, kind)
                for ((w, h) in listOf(mw to mh, mw to cells(1, 1).second.coerceAtLeast(mh), cells(2, 2).first.coerceAtLeast(mw) to mh)) {
                    var built: Built? = null
                    val views = Widgets.previewBuilt(app, kind, kind.defaults, w, h, at) { built = it }!!
                    val g = built!!.design
                    val name = "min_${kind.name.lowercase()}_${g.layout.name.lowercase()}_${lang}_${w}x$h"
                    report.append("%s: smallest text %.1f dp\n".format(name, g.drawn.minOf { it.size }))
                    for (t in g.drawn) {
                        val floor = if (t.role == "countdown" || t.role.endsWith("time_marked")) 12f else 11f
                        if (t.size < floor - 0.05f) problems += "$name: ${t.role} \"${t.text}\" under the floor (%.1f < %.0f dp)".format(t.size, floor)
                    }
                    save(app, name, views, w, h, d)
                }
            }
        }
        // No layout chosen: the one for the size it is placed at, saved, and kept when the widget is resized (the first part).
        if (cases.part == 0) run {
            val shadow = org.robolectric.Shadows.shadowOf(android.appwidget.AppWidgetManager.getInstance(app))
            val id = shadow.createWidget(com.noor.app.widget.TodayWidget::class.java, R.layout.widget_v3)
            val manager = android.appwidget.AppWidgetManager.getInstance(app)
            fun size(w: Int, h: Int) = android.os.Bundle().apply {
                putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH, w); putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_WIDTH, w)
                putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MIN_HEIGHT, h); putInt(android.appwidget.AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT, h)
            }
            manager.updateAppWidgetOptions(id, size(360, 176))
            val first = Widgets.withLayout(app, manager, id, WidgetKind.TODAY, com.noor.app.widget.WidgetOptionsStore.load(app, id, WidgetKind.TODAY))
            if (first.layout != WidgetLayout.COLUMNS) problems += "a Today widget placed at 4×2 took ${first.layout}"
            manager.updateAppWidgetOptions(id, size(360, 372))
            val later = Widgets.withLayout(app, manager, id, WidgetKind.TODAY, com.noor.app.widget.WidgetOptionsStore.load(app, id, WidgetKind.TODAY))
            if (later.layout != WidgetLayout.COLUMNS) problems += "resized to 4×4 it changed to ${later.layout}"
            if (WidgetRender.autoLayout(WidgetKind.TODAY, 360, 372) != WidgetLayout.FULL) problems += "a Today widget placed at 4×4 would not take the full layout"
        }
        File(out, "report${cases.part + 1}.txt").writeText(report.toString() + "\nproblems: ${problems.size}\n" + problems.joinToString("\n"))
        println(report)
        problems.take(80).forEach { println("  $it") }
        assertTrue("every layout the same at every size (${problems.size}):\n" + problems.take(80).joinToString("\n"), problems.isEmpty())
    }

    /** The smallest size the kind's res/xml lets a launcher make it (minResizeWidth × minResizeHeight, dp). */
    private fun minResize(app: Context, kind: WidgetKind): Pair<Int, Int> {
        val res = when (kind) {
            WidgetKind.NEXT -> R.xml.widget_next_info; WidgetKind.TODAY -> R.xml.widget_today_info; WidgetKind.SKY -> R.xml.widget_sky_info
            WidgetKind.RING -> R.xml.widget_ring_info; WidgetKind.STRIP -> R.xml.widget_strip_info; WidgetKind.DATE -> R.xml.widget_date_info
            WidgetKind.QIBLA -> R.xml.widget_qibla_info
            WidgetKind.WEATHER -> R.xml.widget_weather_info // (0.36 glance)
        }
        val p = app.resources.getXml(res)
        var w = 0; var h = 0
        while (p.next() != XmlPullParser.END_DOCUMENT) {
            if (p.eventType != XmlPullParser.START_TAG || p.name != "appwidget-provider") continue
            for (i in 0 until p.attributeCount) {
                val n = p.getAttributeName(i)
                if (n != "minResizeWidth" && n != "minResizeHeight") continue
                val dp = Regex("[0-9]+(\\.[0-9]+)?").find(p.getAttributeValue(i))?.value?.toFloat()?.toInt() ?: continue
                if (n == "minResizeWidth") w = dp else h = dp
            }
        }
        return w to h
    }

    private fun save(app: Context, name: String, views: android.widget.RemoteViews, w: Int, h: Int, d: Float) {
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        val frame = FrameLayout(app)
        frame.addView(views.apply(app, frame), ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT))
        frame.measure(View.MeasureSpec.makeMeasureSpec(pw, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(ph, View.MeasureSpec.EXACTLY))
        frame.layout(0, 0, pw, ph)
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.clipPath(android.graphics.Path().apply { addRoundRect(RectF(0f, 0f, pw.toFloat(), ph.toFloat()), 24f * d, 24f * d, android.graphics.Path.Direction.CW) })
        frame.draw(c)
        File(out, "$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }
}

private const val PARTS = 3
class WidgetScaleTest1 : WidgetScaleTest(0)
class WidgetScaleTest2 : WidgetScaleTest(1)
class WidgetScaleTest3 : WidgetScaleTest(2)
