package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.RectF
import android.util.SizeF
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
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
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.35) The owner (7 December 2026): "Today's Prayers ... Full ... so much empty space on the right and left. When I
 * click on row, there's so much empty space on top and bottom. Same thing when I click on list ... I want you to fix
 * every single widget to make sure it will use all the screen real estate for every type I choose."
 *
 * Every kind, every layout it has, at the home screen's usual sizes (2×1, 2×2, 3×2, 4×1, 4×2, 4×3, 4×4 and 5×2 cells,
 * and Samsung's a little shorter), in English and Arabic, over the sky, dark and light:
 * - it fills the widget: where the layout follows the widget's proportions (up to [WidgetRender.STRETCH] times its base
 *   size), what is drawn reaches to within [BAND] dp (of the layout's base size, scaled) of one edge of each pair, and
 *   no empty band stands at both sides of a pair;
 * - nothing is drawn outside the widget, and no two texts overlap;
 * - where it is shown at a scale its layout reads at ([WidgetRender.legibleFrom]): nothing under 11 dp, the countdown
 *   and the marked time 12 dp;
 * - a home screen that draws the widget 2 dp narrower and shorter than it reported (Samsung's heights, bug hunt C2 and
 *   suspicion a) shows the same pictures at the same size, centred, not a smaller layout or pictures shrunk each on
 *   its own.
 * Renders in build/widgets035 (`python3 tools/widget/sheet.py app/build/widgets035 <out>` lays them out on sheets).
 * Software renders (Robolectric), not a launcher on a phone. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetFillTest {
    private val out = File("build/widgets035").apply { deleteRecursively(); mkdirs() }

    /** The widest empty band allowed at two opposite sides together, in dp of the layout's base size (scaled). */
    private val BAND = 26f

    /** A launcher cell taken as 90×110 dp with 8 dp between cells (as tools/widgethost does). */
    private fun cells(c: Int, r: Int) = (90 * c + 8 * (c - 1)) to (110 * r + 8 * (r - 1))

    @Test fun everyWidgetFillsItsWidget() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val dxb = com.noor.prayer.Places.byId("dxb")!!
        repo.setManualPlace(com.noor.app.data.KnownLocation(dxb.point, dxb.zoneId, "Madinat Al Mataar", dxb.countryCode, dxb.region, 0L,
            "مدينة المطار", "Dubai, United Arab Emirates", "دبي، الإمارات العربية المتحدة", precise = true))
        val at = ZonedDateTime.of(2026, 12, 7, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val d = app.resources.displayMetrics.density
        val problems = ArrayList<String>()
        val report = StringBuilder()
        val named = listOf("2x1" to cells(2, 1), "2x2" to cells(2, 2), "3x2" to cells(3, 2), "4x1" to cells(4, 1), "4x2" to cells(4, 2),
            "4x3" to cells(4, 3), "4x4" to cells(4, 4), "5x2" to cells(5, 2))
        // Samsung's cells are a little shorter for their width than the grid above (a One UI 4×2 is about 4 % shorter).
        val sizes = named + named.filter { it.first in listOf("2x2", "4x2", "4x4") }.map { (n, s) -> "${n}s" to (s.first to (s.second * 0.9f).toInt()) }
        var renders = 0

        for ((lang, digits) in listOf("en" to Numerals.WESTERN, "ar" to Numerals.ARABIC_INDIC)) {
            repo.setLanguage(if (lang == "en") Language.ENGLISH else Language.ARABIC); repo.setNumerals(digits)
            for (kind in WidgetKind.entries) for (layout in kind.layouts) for (bg in listOf(WidgetBackground.SKY, WidgetBackground.DARK, WidgetBackground.LIGHT)) {
                val o = kind.defaults.copy(layout = layout, background = bg, opacity = 100)
                for ((sizeName, size) in sizes) {
                    val (w, h) = size
                    var built: Built? = null
                    val views = Widgets.previewBuilt(app, kind, o, w, h, at) { built = it }!!
                    renders++
                    val g = built!!.design
                    val name = "${kind.name.lowercase()}_${layout.name.lowercase()}_${lang}_${bg.name.lowercase()}_${sizeName}"
                    if (g.layout != layout) problems += "$name: drawn as ${g.layout}"
                    // Filled.
                    val s = minOf(w.toFloat() / layout.baseW, h.toFloat() / layout.baseH)
                    val ink = RectF(); g.blocks.forEach { ink.union(it.rect) }
                    g.count?.let { c -> ink.union(RectF(c.left, c.top, c.left + c.width, c.top + c.height)) }
                    val l = ink.left; val r = w - ink.right; val t = ink.top; val b = h - ink.bottom
                    val followsW = w / s <= layout.baseW * WidgetRender.STRETCH + 0.5f
                    val followsH = h / s <= layout.baseH * WidgetRender.STRETCH + 0.5f
                    if (followsW && minOf(l, r) > BAND * s) problems += "$name ${w}x$h: empty bands at both sides (%.0f and %.0f dp)".format(l, r)
                    if (followsH && minOf(t, b) > BAND * s) problems += "$name ${w}x$h: empty bands at top and bottom (%.0f and %.0f dp)".format(t, b)
                    report.append("%s %dx%d: scale %.2f, bands L %.0f R %.0f T %.0f B %.0f dp%s\n".format(name, w, h, s, l, r, t, b,
                        if (followsW && followsH) "" else " (past the stretch: centred)"))
                    // Inside, and no two texts over each other.
                    for (x in g.drawn) if (x.ink.left < -0.5f || x.ink.top < -0.5f || x.ink.right > w + 0.5f || x.ink.bottom > h + 0.5f) problems += "$name: ${x.role} outside the widget"
                    for (i in g.drawn.indices) for (j in i + 1 until g.drawn.size) {
                        val a = RectF(g.drawn[i].ink).apply { inset(0.75f, 0.75f) }; val c = RectF(g.drawn[j].ink).apply { inset(0.75f, 0.75f) }
                        if (!a.isEmpty && !c.isEmpty && RectF.intersects(a, c)) problems += "$name: ${g.drawn[i].role} over ${g.drawn[j].role}"
                    }
                    g.count?.let { c ->
                        val cr = RectF(c.left, c.top, c.left + c.width, c.top + c.height).apply { inset(0.75f, 0.75f) }
                        for (x in g.drawn) if (RectF.intersects(cr, RectF(x.ink).apply { inset(0.75f, 0.75f) })) problems += "$name: ${x.role} over the countdown"
                    }
                    // Legible where its layout reads at this scale.
                    if (s >= WidgetRender.legibleFrom(kind, layout) - 0.001f) for (x in g.drawn) {
                        val floor = if (x.role == "countdown" || x.role.endsWith("time_marked")) 12f else 11f
                        if (x.size < floor - 0.05f) problems += "$name: ${x.role} \"${x.text}\" under the floor (%.1f < %.0f dp)".format(x.size, floor)
                    }
                    save(app, "$name.png", views, w, h, d)
                }
            }
        }

        // A home screen 2 dp narrower and shorter than it said: the same pictures, the same size, centred.
        repo.setLanguage(Language.ENGLISH); repo.setNumerals(Numerals.WESTERN)
        for (kind in WidgetKind.entries) for (layout in kind.layouts) for ((sizeName, size) in listOf("4x2" to cells(4, 2), "2x2" to cells(2, 2), "4x4" to cells(4, 4))) {
            val (w, h) = size
            val o = kind.defaults.copy(layout = layout)
            val views = Widgets.previewSized(app, kind, o, listOf(w to h), at)!!
            fun scales(pw: Int, ph: Int, sz: SizeF): List<Float> {
                val root = WidgetChecks.lay(app, views, pw, ph, sz)
                val vs = FloatArray(9)
                return (0 until 14).mapNotNull { i ->
                    val id = app.resources.getIdentifier("widget_block_$i", "id", app.packageName)
                    (root.findViewById<View>(id) as? ImageView)?.takeIf { it.visibility == View.VISIBLE && it.drawable != null }?.let { iv -> Matrix(iv.imageMatrix).getValues(vs); vs[Matrix.MSCALE_X] }
                }
            }
            val full = scales((w * d).toInt(), (h * d).toInt(), SizeF(w.toFloat(), h.toFloat()))
            val short = scales(((w - 2) * d).toInt(), ((h - 2) * d).toInt(), SizeF(w - 2f, h - 2f))
            val name = "${kind.name.lowercase()}_${layout.name.lowercase()}_$sizeName"
            report.append("%s: 2 dp smaller, picture scales %s (as reported %s)\n".format(name, short.joinToString { "%.3f".format(it) }, full.joinToString { "%.3f".format(it) }))
            if (full.size != short.size || full.zip(short).any { (a, b) -> Math.abs(a - b) > 0.01f }) problems += "$name: 2 dp smaller, the pictures change size ($full → $short)"
            val root = WidgetChecks.lay(app, views, ((w - 2) * d).toInt(), ((h - 2) * d).toInt(), SizeF(w - 2f, h - 2f))
            val bmp = Bitmap.createBitmap(((w - 2) * d).toInt(), ((h - 2) * d).toInt(), Bitmap.Config.ARGB_8888)
            root.draw(Canvas(bmp))
            File(out, "short_$name.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        File(out, "report.txt").writeText("renders: $renders\n" + report.toString() + "\nproblems: ${problems.size}\n" + problems.joinToString("\n"))
        problems.take(120).forEach { println("  $it") }
        assertTrue("every widget fills its widget (${problems.size}):\n" + problems.take(120).joinToString("\n"), problems.isEmpty())
    }

    private fun save(app: android.content.Context, file: String, views: android.widget.RemoteViews, w: Int, h: Int, d: Float) {
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        val root = WidgetChecks.lay(app, views, pw, ph)
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(WidgetChecks.WALLPAPER)
        c.clipPath(android.graphics.Path().apply { addRoundRect(RectF(0f, 0f, pw.toFloat(), ph.toFloat()), 24f * d, 24f * d, android.graphics.Path.Direction.CW) })
        root.draw(c)
        // Half size: the sheets hold hundreds.
        val half = Bitmap.createScaledBitmap(bmp, pw / 2, ph / 2, true)
        File(out, file).outputStream().use { half.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle(); half.recycle()
    }
}
