package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.data.TimeFormat
import com.noor.app.widget.*
import com.noor.prayer.text.Langs
import kotlinx.coroutines.runBlocking
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.ZoneId
import java.time.ZonedDateTime

/** Not for the app: do the shapes with the countdown read in every language, at the sizes where Automatic takes the list today? */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetAutoLangTest {
    private val out = File("build/widgets/auto").apply { mkdirs() }
    @Test fun pictures() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb"); repo.setTimeFormat(TimeFormat.H12)
        // A Saturday before Fajr, before Maghrib; a Friday before sunrise, before the noon prayer, after Isha.
        val moments = listOf("before Fajr" to (26 to 3), "before Maghrib" to (26 to 16), "Friday before sunrise" to (25 to 6), "Friday morning" to (25 to 9), "Friday night" to (25 to 21))
            .map { (n, dh) -> n to ZonedDateTime.of(2026, 12, dh.first, dh.second, 12, 0, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        val d = app.resources.displayMetrics.density
        val say = StringBuilder()
        for (w in listOf(236, 250, 266, 280, 303, 316)) for (h in listOf(160, 176, 200, 216, 232, 250, 272, 300)) for (l in listOf(WidgetLayout.FULL, WidgetLayout.COLUMNS)) {
            say.append("${w}x$h $l (automatic now ${WidgetRender.autoLayout(WidgetKind.TODAY, w, h)}):")
            for (lang in Langs.shipped) {
                repo.setLanguage(Language.entries.first { it.lang == lang })
                var least = 99f; var which = ""; var bad = ""
                for ((name, at) in moments) {
                    var b: Built? = null
                    val v = Widgets.previewBuilt(app, WidgetKind.TODAY, WidgetKind.TODAY.defaults.copy(layout = l), w, h, at) { b = it } ?: continue
                    val g = b!!.design
                    g.drawn.minByOrNull { it.size }!!.let { if (it.size < least) { least = it.size; which = "${it.role} ${it.text}" } }
                    for (t in g.drawn) if (t.ink.left < -0.5f || t.ink.top < -0.5f || t.ink.right > w + 0.5f || t.ink.bottom > h + 0.5f) bad = "OUT ${t.text}"
                    for (i in g.drawn.indices) for (j in i + 1 until g.drawn.size) {
                        val x = g.drawn[i].ink; val y = g.drawn[j].ink
                        if (minOf(minOf(x.right, y.right) - maxOf(x.left, y.left), minOf(x.bottom, y.bottom) - maxOf(x.top, y.top)) > 0.5f + 2 * g.scale) bad = "OVER ${g.drawn[i].text} / ${g.drawn[j].text}"
                    }
                    if (name == "before Maghrib" && ((w == 250 && h == 232 && l == WidgetLayout.FULL) || (w == 303 && h == 200 && l == WidgetLayout.COLUMNS) || (w == 303 && h == 272 && l == WidgetLayout.FULL))) {
                        val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
                        WidgetChecks.lay(app, v, bmp.width, bmp.height).draw(Canvas(bmp))
                        File(out, "${w}x${h}_${lang.tag}.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
                    }
                }
                say.append(" %s %.1f%s".format(lang.tag, least, if (bad.isEmpty()) "" else "!($bad)"))
                if (least < 11f && (w == 250 && h == 232 || w == 303)) say.append("($which)")
            }
            say.append("\n")
        }
        File(out, "say.txt").writeText(say.toString())
    }
}
