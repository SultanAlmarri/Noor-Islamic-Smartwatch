package com.noor.app

import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Path
import android.graphics.Rect
import android.graphics.RectF
import android.util.TypedValue
import android.view.View
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.weather.Forecast
import com.noor.app.widget.Built
import com.noor.app.widget.WeatherWidgets
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import com.noor.prayer.Places
import com.noor.prayer.text.Langs
import com.noor.prayer.text.Script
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
import java.time.ZoneId
import java.time.ZonedDateTime
import java.util.Locale

/**
 * (25 December 2026) The pictures the phone's widget picker shows go out to everybody: the only place they may name is a
 * city, never a quarter or an area (the Minhad sky's and the Weather's named one until today). Each is the widget itself
 * for the city of Dubai chosen from the app's list, drawn by Minhad's own code as a new install would show it, at its
 * first size on a home screen, by day (build/widgets/picker; `tools/widget/previews.py` puts them into res). They are in
 * the phone's language, a set for each of the eleven (until then one for all, in English, also on an Arabic or Urdu
 * phone). Held here, in every language:
 * - every place drawn is the city's name and nothing more, and so are the sample texts in the resources;
 * - no Latin letters in Arabic's, Urdu's and Bengali's;
 * - a phone in the language is shown that language's set;
 * - the shipped pictures are these very drawings: one made with another place, or out of date, is named.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPickerPicturesTest {
    private val out = File("build/widgets/picker")

    @After fun restore() { WeatherWidgets.source = null }

    @Test fun thePickersPicturesAreInThePhonesLanguageAndNameACityAndNothingFiner() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        val city = Places.byId("dxb")!!
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity(city.id)
        fun text(name: String) = javaClass.getResource("/weather/$name")!!.readText()
        val fc = Forecast.parse(text("forecast.json"), text("air.json"), text("sea.json"), 1796785632L)
        WeatherWidgets.source = { fc }
        repo.setRealWeather(true)
        val dubai = ZoneId.of(city.zoneId)
        val day = ZonedDateTime.of(2026, 11, 4, 14, 10, 0, 0, dubai).toInstant()
        val weatherDay = ZonedDateTime.of(2026, 12, 9, 14, 10, 0, 0, dubai).toInstant()
        val d = app.resources.displayMetrics.density
        val problems = ArrayList<String>()
        val report = StringBuilder()
        for (l in Langs.shipped) {
            repo.setLanguage(Language.entries.first { it.lang == l })
            val named = if (l == Langs.EN) city.nameEn else if (l == Langs.AR) city.nameAr else city.names[l.tag] ?: city.nameEn
            val inLanguage = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale(l.tag)) })
            // The sample text of the older preview layouts.
            inLanguage.getString(R.string.widget_preview_place).let { if (it != named) problems += "widget_preview_place in ${l.tag}: \"$it\", the city is \"$named\"" }
            val folder = if (l == Langs.EN) "drawable-nodpi" else "drawable-${l.tag}-nodpi"
            val dir = File(out, folder).apply { mkdirs() }
            var bytes = 0L
            // All eight on one sheet, to look at (build/widgets/picker/sheet_<language>.png).
            val sheet = Bitmap.createBitmap(1472, 1472, Bitmap.Config.ARGB_8888)
            val onSheet = Canvas(sheet).apply { drawColor(WidgetChecks.WALLPAPER) }
            var x = 16; var y = 16; var row = 0
            for (kind in WidgetKind.entries) {
                val (w, h) = SIZES.getValue(kind)
                var built: Built? = null
                val views = Widgets.previewBuilt(app, kind, kind.defaults, w, h, if (kind == WidgetKind.WEATHER) weatherDay else day) { built = it }!!
                val pw = (w * d).toInt(); val ph = (h * d).toInt()
                val whole = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
                val c = Canvas(whole)
                c.clipPath(Path().apply { addRoundRect(RectF(0f, 0f, pw.toFloat(), ph.toFloat()), 24f * d, 24f * d, Path.Direction.CW) })
                val frame = WidgetChecks.lay(app, views, pw, ph)
                frame.draw(c)
                // About twice the size the picker shows (the drawing is at 3x).
                val made = Bitmap.createScaledBitmap(whole, pw * 2 / 3, ph * 2 / 3, true)
                val file = File(dir, "widget_preview_${kind.name.lowercase()}.webp")
                file.outputStream().use { made.compress(Bitmap.CompressFormat.WEBP_LOSSY, QUALITY, it) }
                bytes += file.length()
                val kept = BitmapFactory.decodeFile(file.path)
                if (x + kept.width > sheet.width) { x = 16; y += row + 16; row = 0 }
                onSheet.drawBitmap(kept, x.toFloat(), y.toFloat(), null); x += kept.width + 16; row = maxOf(row, kept.height)
                val name = "$folder/${file.name}"
                for (t in built!!.design.drawn) {
                    report.append("$name: ${t.role} \"${t.text}\"\n")
                    if ("place" in t.role && t.text != named) problems += "$name names the place \"${t.text}\": only \"$named\""
                    if ((l.script == Script.ARABIC || l.script == Script.BENGALI) && LATIN.containsMatchIn(t.text)) problems += "$name: Latin letters: ${t.role} \"${t.text}\""
                }
                // The countdown's seconds turn with this computer's own clock: whatever they show is not compared.
                val seconds = Rect()
                frame.findViewById<View>(R.id.widget_count_window)?.takeIf { it.width > 0 }?.let {
                    it.getDrawingRect(seconds); frame.offsetDescendantRectToMyCoords(it, seconds)
                    seconds.set(seconds.left * 2 / 3 - 1, seconds.top * 2 / 3 - 1, seconds.right * 2 / 3 + 2, seconds.bottom * 2 / 3 + 2)
                }
                // The shipped one, as a phone in this language finds it.
                val id = app.resources.getIdentifier(file.nameWithoutExtension, "drawable", app.packageName)
                val from = TypedValue().also { inLanguage.resources.getValue(id, it, true) }.string.toString()
                if ("/$folder/" !in from && "/$folder-v" !in from) { problems += "$name: a phone in ${l.tag} is shown $from"; continue }
                val far = difference(kept, BitmapFactory.decodeResource(inLanguage.resources, id, BitmapFactory.Options().apply { inScaled = false }), seconds)
                report.append("$name: ${file.length()} bytes, %.3f %% of it other than the shipped one\n".format(Locale.ROOT, far * 100))
                if (far > (if (l == Langs.EN) FAR_EN else FAR)) problems += "$name: the shipped picture is another than this drawing (%.2f %% of it differs)".format(Locale.ROOT, far * 100)
            }
            report.append("$folder: $bytes bytes in all\n")
            File(out, "sheet_${l.tag}.png").outputStream().use { sheet.compress(Bitmap.CompressFormat.PNG, 100, it) }
        }
        File(out, "report.txt").writeText(report.toString())
        assertTrue("${problems.size} pictures or texts of the widget picker (run this test, then tools/widget/previews.py, and look at them):\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private companion object {
        /** Each kind at its first size on a home screen. */
        val SIZES = mapOf(WidgetKind.NEXT to (176 to 84), WidgetKind.TODAY to (360 to 176), WidgetKind.SKY to (360 to 176), WidgetKind.RING to (176 to 176),
            WidgetKind.STRIP to (360 to 84), WidgetKind.DATE to (176 to 84), WidgetKind.QIBLA to (176 to 176), WidgetKind.WEATHER to (176 to 176))
        val LATIN = Regex("[A-Za-z]")
        const val QUALITY = 80
        const val FAR = 0.002f
        /** Six of the English ones were made smaller another way (0.30 % of a picture; another name of the place is 0.8 %). */
        const val FAR_EN = 0.004f
    }
}

/** The share of [a]'s pixels, outside [but], plainly another colour in [b] (over the smoothing of an edge and the file's rounding). */
internal fun difference(a: Bitmap, b: Bitmap?, but: Rect): Float {
    if (b == null || a.width != b.width || a.height != b.height) return 1f
    val n = a.width * a.height
    val p = IntArray(n).also { a.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
    val q = IntArray(n).also { b.getPixels(it, 0, a.width, 0, 0, a.width, a.height) }
    var far = 0
    for (i in 0 until n) if (!but.contains(i % a.width, i / a.width) && (0..24 step 8).maxOf { Math.abs((p[i] ushr it and 255) - (q[i] ushr it and 255)) } > 48) far++
    return far / n.toFloat()
}
