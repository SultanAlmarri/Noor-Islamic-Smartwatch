package com.noor.app

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.RectF
import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.widget.Built
import com.noor.app.widget.ShuruqChoice
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.Widgets
import com.noor.prayer.text.Langs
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
 * (Night hunt, 25 December 2026) The strip with sunrise shown has six columns, and in every language its names read: none
 * under 11 dp, none over its neighbour, none past its column. It wrote the long names ("طلوعِ آفتاب", "Sonnenaufgang"), which the
 * other rows of prayers never do; the longest made all six small, or ran into the next.
 * Also a short name that has no shorter form on a narrow strip ("Chourouq", "Jumu'ah", 9.5 to 10.5 dp until the same day), and the
 * marked one stands clear of its plate's sides; no column is much wider than another.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetStripNamesTest {
    @Test fun theNamesReadInEveryLanguageWithSunriseShown() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        // A Wednesday, and a Friday (Dhuhr is Jumu'ah): Asr marked; sunrise; the noon prayer.
        val moments = listOf(4 to 14, 6 to 14, 4 to 6, 6 to 10).map { (d, h) -> ZonedDateTime.of(2026, 11, d, h, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        val marks = HashSet<String>(); val report = StringBuilder()
        val problems = ArrayList<String>(); var drawn = 0
        for (l in Langs.shipped) {
            repo.setLanguage(Language.entries.first { it.lang == l })
            for ((w, h) in listOf(312 to 74, 340 to 80, 360 to 84, 390 to 100)) for (hijri in listOf(false, true)) for (at in moments) {
                val o = WidgetKind.STRIP.defaults.copy(shuruq = true, shuruqChoice = ShuruqChoice.SHOW, hijri = hijri)
                var b: Built? = null
                val views = Widgets.previewBuilt(app, WidgetKind.STRIP, o, w, h, at) { b = it }!!
                drawn++
                val case = "${l.tag} ${w}x$h${if (hijri) " with the date" else ""}${if (at == moments[1] || at == moments[3]) " on Friday" else ""}${if (at == moments[2]) " at 6:10" else if (at == moments[3]) " at 10:10" else ""}"
                val names = b!!.design.drawn.filter { it.role.startsWith("col_name") }
                for (n in names) {
                    if (n.size < 10.95f) problems += "$case: \"${n.text}\" at %.1f dp".format(n.size)
                    if (n.ink.left < n.box.left - 0.5f || n.ink.right > n.box.right + 0.5f) problems += "$case: \"${n.text}\" is %.0f dp wide in a column of %.0f".format(n.ink.width(), n.box.width())
                }
                names.firstOrNull { it.role == "col_name_marked" }?.let { m ->
                    marks += m.text
                    // 2 of air at each side; the ink is measured rounded outwards, by as much as 1.
                    if (minOf(m.ink.left - m.box.left, m.box.right - m.ink.right) < 0.8f) problems += "$case: \"${m.text}\" touches the side of its plate"
                }
                if (names.isNotEmpty() && names.maxOf { it.box.width() } > names.minOf { it.box.width() } * 1.25f) problems += "$case: one column far wider than another"
                report.append(case + ": " + names.joinToString(" | ") { "%s %.2f dp [%.1f %.1f]".format(it.text, it.size, it.box.left, it.box.right) } + "\n")
                if (!hijri && w <= 340 && l.tag in listOf("fr", "en") && (at == moments[1] || at == moments[2] || at == moments[3])) save(case, views, w, h)
                for (i in names.indices) for (j in i + 1 until names.size)
                    if (RectF.intersects(RectF(names[i].ink).apply { inset(0.5f, 0.5f) }, names[j].ink)) problems += "$case: \"${names[i].text}\" over \"${names[j].text}\""
            }
        }
        File(out, "report.txt").writeText(report.toString())
        if ("Chourouq" !in marks || "Jumu\u02BBah" !in marks && marks.none { it.startsWith("Jumu") }) problems += "sunrise or Jumu'ah was never the marked one: $marks"
        assertTrue("$drawn strips, ${problems.size} problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }

    private val out = File("build/widgets/strip").apply { mkdirs() }

    private fun save(case: String, views: android.widget.RemoteViews, w: Int, h: Int) {
        val app = RuntimeEnvironment.getApplication(); val d = app.resources.displayMetrics.density
        val pw = (w * d).toInt(); val ph = (h * d).toInt()
        val bmp = Bitmap.createBitmap(pw, ph, Bitmap.Config.ARGB_8888)
        val c = Canvas(bmp); c.drawColor(WidgetChecks.WALLPAPER)
        WidgetChecks.lay(app, views, pw, ph).draw(c)
        File(out, case.replace(' ', '_').replace(":", "") + ".png").outputStream().use { bmp.compress(Bitmap.CompressFormat.PNG, 100, it) }
        bmp.recycle()
    }
}
