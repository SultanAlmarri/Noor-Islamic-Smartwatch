package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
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

/** Not for the app: every shape of every prayer widget, in every language, before every prayer: which texts meet? And pictures. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetMeetScanTest {
    private val out = File("build/widgets/auto").apply { mkdirs() }
    @Test fun scan() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        val moments = listOf("Fajr" to (26 to 3), "sunrise" to (26 to 6), "Dhuhr" to (26 to 9), "Asr" to (26 to 14), "Maghrib" to (26 to 16), "Isha" to (26 to 18), "Jumua" to (25 to 9))
            .map { (n, dh) -> n to ZonedDateTime.of(2026, 12, dh.first, dh.second, 12, 0, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        val d = app.resources.displayMetrics.density
        val found = LinkedHashMap<String, Pair<Float, ArrayList<String>>>(); var n = 0
        for (lang in Langs.shipped) {
            repo.setLanguage(Language.entries.first { it.lang == lang })
            for (kind in WidgetKind.entries.filter { it.prayers }) for (l in kind.layouts) {
                val f = WidgetRender.legibleFrom(kind, l)
                val sizes = listOf(l.baseW to l.baseH, (l.baseW * f).toInt() + 1 to (l.baseH * f).toInt() + 1, (l.baseW * 0.8f).toInt() to l.baseH, l.baseW to (l.baseH * 0.8f).toInt()).distinct()
                for ((w, h) in sizes) for ((name, at) in moments) {
                    var b: Built? = null
                    Widgets.previewBuilt(app, kind, kind.defaults.copy(layout = l), w, h, at) { b = it } ?: continue
                    val g = b!!.design; n++
                    for (i in g.drawn.indices) for (j in i + 1 until g.drawn.size) {
                        val x = g.drawn[i].ink; val y = g.drawn[j].ink
                        val depth = minOf(minOf(x.right, y.right) - maxOf(x.left, y.left), minOf(x.bottom, y.bottom) - maxOf(x.top, y.top))
                        if (depth > 0.5f + 2 * g.scale) found.getOrPut("$kind $l ${lang.tag} $name ${g.drawn[i].role}/${g.drawn[j].role} \"${g.drawn[i].text}\" in \"${g.drawn[j].text}\"") { depth to ArrayList() }.second += "${w}x$h %.1f".format(depth)
                    }
                }
            }
            if (lang.tag == "ur") for ((kind, l, size) in listOf(Triple(WidgetKind.TODAY, WidgetLayout.FULL, 303 to 272), Triple(WidgetKind.NEXT, WidgetLayout.TALL, 360 to 372),
                Triple(WidgetKind.NEXT, WidgetLayout.BANNER, 360 to 84), Triple(WidgetKind.NEXT, WidgetLayout.COMPACT, 176 to 84), Triple(WidgetKind.RING, WidgetLayout.RING, 176 to 176))) {
                val (w, h) = size
                val v = Widgets.previewBuilt(app, kind, kind.defaults.copy(layout = l), w, h, moments[1].second) { }!!
                val bmp = Bitmap.createBitmap((w * d).toInt(), (h * d).toInt(), Bitmap.Config.ARGB_8888)
                WidgetChecks.lay(app, v, bmp.width, bmp.height).draw(Canvas(bmp))
                File(out, "ur_${kind}_$l.png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
            }
        }
        File(out, "say.txt").writeText("$n drawn\n" + found.entries.joinToString("\n") { "${it.key}: ${it.value.second.joinToString(", ")}" } + "\n")
    }
}
