package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import android.view.View
import android.widget.FrameLayout
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.Numerals
import com.noor.app.weather.Forecast
import com.noor.app.widget.Built
import com.noor.app.widget.WeatherWidgets
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetInk
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetRender
import com.noor.app.widget.Widgets
import kotlinx.coroutines.runBlocking
import org.junit.After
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
 * (0.36 glance) The Weather widget drawn with a real Dubai forecast (fetched 9 December 2026 07:07; drawn at 2:10 PM), in
 * English with Western digits and Arabic with Arabic-Indic digits, in each of its layouts over the sky, dark and light,
 * at the home screen's usual sizes. The generic widget tests (WidgetFillTest, WidgetScaleTest, WidgetEveryOptionTest ...)
 * draw it with Real weather off, as it is by default; this test draws the weather itself and its other states:
 * - nothing outside the widget, no two texts over each other, every text at least 11 dp where its layout reads
 *   ([WidgetRender.legibleFrom]), and readable against what is drawn under it ([WidgetChecks]);
 * - the same texts at every size of a layout (a widget resized is the same widget);
 * - it fills the widget: no empty band at both sides of a pair (as WidgetFillTest);
 * - a tap opens the weather page, or with Real weather off its switch;
 * - the widget picker's picture (build/weather036/widget_preview_weather.png; tools/widget/previews.py makes the webp).
 * Software renders (Robolectric), not a launcher on a phone. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WeatherWidgetRenderTest {
    private val out = File("build/weather036").apply { mkdirs() }
    private fun cells(c: Int, r: Int) = (90 * c + 8 * (c - 1)) to (110 * r + 8 * (r - 1))

    @After fun restore() { WeatherWidgets.source = null; WidgetInk.hideText = false }

    @Test fun theWeatherWidgetReads() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val dxb = com.noor.prayer.Places.byId("dxb")!!
        repo.setManualPlace(com.noor.app.data.KnownLocation(dxb.point, dxb.zoneId, "Madinat Al Mataar", dxb.countryCode, dxb.region, 0L,
            "مدينة المطار", "Dubai, United Arab Emirates", "دبي، الإمارات العربية المتحدة", precise = true))
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        WeatherWidgets.source = { fc }
        repo.setRealWeather(true)
        val at = ZonedDateTime.of(2026, 12, 9, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        val d = app.resources.displayMetrics.density
        val problems = ArrayList<String>()
        val report = StringBuilder()
        val kind = WidgetKind.WEATHER
        val named = listOf("2x1" to cells(2, 1), "2x2" to cells(2, 2), "3x2" to cells(3, 2), "4x1" to cells(4, 1), "4x2" to cells(4, 2),
            "4x3" to cells(4, 3), "4x4" to cells(4, 4), "5x2" to cells(5, 2), "base" to (0 to 0))

        suspend fun check(name: String, o: com.noor.app.widget.WidgetOptions, w: Int, h: Int, layout: WidgetLayout): Set<String> {
            var built: Built? = null
            val views = Widgets.previewBuilt(app, kind, o, w, h, at) { built = it }!!
            val g = built!!.design
            if (g.layout != layout) problems += "$name: drawn as ${g.layout}"
            val s = minOf(w.toFloat() / layout.baseW, h.toFloat() / layout.baseH)
            for (x in g.drawn) if (x.ink.left < -0.5f || x.ink.top < -0.5f || x.ink.right > w + 0.5f || x.ink.bottom > h + 0.5f) problems += "$name: ${x.role} \"${x.text}\" outside the widget"
            for (i in g.drawn.indices) for (j in i + 1 until g.drawn.size) {
                val a = RectF(g.drawn[i].ink).apply { inset(0.75f, 0.75f) }; val c = RectF(g.drawn[j].ink).apply { inset(0.75f, 0.75f) }
                if (!a.isEmpty && !c.isEmpty && RectF.intersects(a, c)) problems += "$name: ${g.drawn[i].role} over ${g.drawn[j].role}"
            }
            if (s >= WidgetRender.legibleFrom(kind, layout) - 0.001f) for (x in g.drawn) if (x.size < 10.95f) problems += "$name: ${x.role} \"${x.text}\" under 11 dp (%.1f)".format(x.size)
            // Filled: what is drawn reaches near one side of each pair (where the layout follows the widget's proportions).
            val ink = RectF(); g.blocks.forEach { ink.union(it.rect) }
            val band = maxOf(26f * s, 20f)
            val gx = w / s / layout.baseW; val gy = h / s / layout.baseH
            if (gx <= WidgetRender.STRETCH && minOf(ink.left, w - ink.right) > band) problems += "$name: empty bands at both sides"
            if (gy <= WidgetRender.STRETCH && minOf(ink.top, h - ink.bottom) > band) problems += "$name: empty bands at top and bottom"
            report.append("%s %dx%d: scale %.2f, smallest %.1f dp, %d pictures, texts %s\n".format(name, w, h, s, g.drawn.minOfOrNull { it.size } ?: 0f,
                g.blocks.size, g.drawn.joinToString(" | ") { it.text }))
            // Readable against what is under each text (drawn again without its text).
            WidgetInk.hideText = true
            var bare: Built? = null
            val bareViews = try { Widgets.previewBuilt(app, kind, o, w, h, at) { bare = it }!! } finally { WidgetInk.hideText = false }
            val pw = (w * d).toInt(); val ph = (h * d).toInt()
            val sky = o.background == WidgetBackground.SKY || o.background == WidgetBackground.CLEAR
            for (low in WidgetChecks.lowContrast(bare!!, WidgetChecks.lay(app, bareViews, pw, ph), pw, ph, sky)) problems += "$name: $low"
            save("$name.png", views, w, h, d)
            return g.drawn.map { it.role + "|" + it.text }.toSet()
        }

        for ((lang, digits) in listOf("en" to Numerals.WESTERN, "ar" to Numerals.ARABIC_INDIC)) {
            repo.setLanguage(if (lang == "en") Language.ENGLISH else Language.ARABIC); repo.setNumerals(digits)
            for (layout in kind.layouts) for (bg in listOf(WidgetBackground.SKY, WidgetBackground.DARK, WidgetBackground.LIGHT)) {
                val o = kind.defaults.copy(layout = layout, background = bg, opacity = 100)
                val sets = HashMap<String, Set<String>>()
                for ((sizeName, size) in named) {
                    val (w, h) = if (sizeName == "base") layout.baseW to layout.baseH else size
                    sets[sizeName] = check("${layout.name.lowercase()}_${lang}_${bg.name.lowercase()}_$sizeName", o, w, h, layout)
                }
                val base = sets["base"]!!
                for ((n, set) in sets) if (set != base) problems += "${layout.name} $lang $bg: at $n other texts (${set - base} / ${base - set})"
                // (16 December 2026) With Arabic-Indic digits the figure and its sign are held in left-to-right marks ("٢٢°"
                // on screen, f682a78d): the temperature still ends with its degree sign once those marks are set aside.
                if (base.none { it.startsWith("wx_temp|") && it.trimEnd('\u200E', '\u200F').endsWith("°") && it.any(Char::isDigit) }) problems += "${layout.name} $lang: no temperature"
                if (base.none { it.startsWith("wx_condition|") }) problems += "${layout.name} $lang: no condition"
            }
        }

        // The tap: the weather page.
        repo.setLanguage(Language.ENGLISH); repo.setNumerals(Numerals.WESTERN)
        fun tapOpens(): String? {
            val views = runBlocking { Widgets.previewBuilt(app, kind, kind.defaults, 176, 176, at)!! }
            val frame = FrameLayout(app)
            val v = views.apply(app, frame)
            frame.addView(v)
            v.findViewById<View>(android.R.id.background).performClick()
            return shadowOf(app).nextStartedActivity?.getStringExtra(Widgets.EXTRA_OPEN)
        }
        tapOpens().let { if (it != "WEATHER") problems += "a tap with the weather opens $it" }

        // The picker's picture: the 2×2 over the sky, by day.
        run {
            val views = Widgets.preview(app, kind, kind.defaults, 176, 176, at)!!
            val pw = (176 * d).toInt(); val ph = (176 * d).toInt()
            val frame = WidgetChecks.lay(app, views, pw, ph)
            val alone = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
            val c = Canvas(alone)
            c.clipPath(android.graphics.Path().apply { addRoundRect(RectF(0f, 0f, pw.toFloat(), ph.toFloat()), 24f * d, 24f * d, android.graphics.Path.Direction.CW) })
            frame.draw(c)
            File(out, "widget_preview_weather.png").outputStream().use { alone.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // As tools/widget/previews.py makes them (two thirds of the 3x render, WebP), for res/drawable-nodpi.
            val small = Bitmap.createScaledBitmap(alone, pw * 2 / 3, ph * 2 / 3, true)
            File(out, "widget_preview_weather.webp").outputStream().use { small.compress(Bitmap.CompressFormat.WEBP_LOSSY, 88, it) }
        }

        // The other states, in both languages: the forecast of another place (waiting), an old one, the switch off.
        for ((state, set) in listOf<Pair<String, suspend () -> Unit>>(
            "waiting" to { WeatherWidgets.source = { null } },
            "old" to { WeatherWidgets.source = { Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L - 86_400L * 3) } },
            "off" to { repo.setRealWeather(false) })) {
            set()
            for ((lang, digits) in listOf("en" to Numerals.WESTERN, "ar" to Numerals.ARABIC_INDIC)) {
                repo.setLanguage(if (lang == "en") Language.ENGLISH else Language.ARABIC); repo.setNumerals(digits)
                for (layout in kind.layouts) for (bg in listOf(WidgetBackground.SKY, WidgetBackground.LIGHT)) {
                    val o = kind.defaults.copy(layout = layout, background = bg, opacity = 100)
                    val sets = named.map { (n, size) ->
                        val (w, h) = if (n == "base") layout.baseW to layout.baseH else size
                        n to check("${state}_${layout.name.lowercase()}_${lang}_${bg.name.lowercase()}_$n", o, w, h, layout)
                    }
                    val base = sets.last().second
                    for ((n, s) in sets) if (s != base) problems += "$state ${layout.name} $lang $bg: at $n other texts (${s - base} / ${base - s})"
                    if (base.none { it.startsWith("wx_title|") }) problems += "$state ${layout.name} $lang: says nothing"
                }
            }
        }
        repo.setLanguage(Language.ENGLISH); repo.setNumerals(Numerals.WESTERN)
        tapOpens().let { if (it != "WEATHER_SETTINGS") problems += "a tap with Real weather off opens $it" }

        File(out, "report.txt").writeText(report.toString() + "\n" + problems.joinToString("\n"))
        assertTrue("${problems.size} problems:\n" + problems.take(60).joinToString("\n"), problems.isEmpty())
    }

    private fun save(file: String, views: android.widget.RemoteViews, w: Int, h: Int, d: Float) {
        val app = RuntimeEnvironment.getApplication()
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        val root = WidgetChecks.lay(app, views, pw, ph)
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp)
        c.drawColor(WidgetChecks.WALLPAPER)
        c.clipPath(android.graphics.Path().apply { addRoundRect(RectF(0f, 0f, pw.toFloat(), ph.toFloat()), 24f * d, 24f * d, android.graphics.Path.Direction.CW) })
        root.draw(c)
        val half = Bitmap.createScaledBitmap(bmp, pw / 2, ph / 2, true)
        File(out, file).outputStream().use { half.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle(); half.recycle()
    }
}
