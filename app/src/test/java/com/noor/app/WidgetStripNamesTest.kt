package com.noor.app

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
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (Night hunt, 25 December 2026) The strip with sunrise shown has six columns, and in every language its names read: none
 * under 11 dp, none over its neighbour, none past its column. It wrote the long names ("طلوعِ آفتاب", "Sonnenaufgang"), which the
 * other rows of prayers never do; the longest made all six small, or ran into the next.
 * Still open ([open]), as it was before: a short name that has no shorter form ("Chourouq", "Jumu'ah") on a narrow strip, 9.5 to
 * 10.5 dp.
 * One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetStripNamesTest {
    /** Six columns too narrow for the longest of the language's short names at 11 dp. */
    private fun open(l: com.noor.prayer.text.Lang, w: Int, friday: Boolean) = l.tag == "fr" && w <= 340 || l.tag == "en" && friday && w <= 312

    @Test fun theNamesReadInEveryLanguageWithSunriseShown() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        // A Wednesday, and a Friday (Dhuhr is Jumu'ah).
        val moments = listOf(4, 6).map { ZonedDateTime.of(2026, 11, it, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        val problems = ArrayList<String>(); var drawn = 0
        for (l in Langs.shipped) {
            repo.setLanguage(Language.entries.first { it.lang == l })
            for ((w, h) in listOf(312 to 74, 340 to 80, 360 to 84, 390 to 100)) for (hijri in listOf(false, true)) for (at in moments) {
                val o = WidgetKind.STRIP.defaults.copy(shuruq = true, shuruqChoice = ShuruqChoice.SHOW, hijri = hijri)
                var b: Built? = null
                Widgets.previewBuilt(app, WidgetKind.STRIP, o, w, h, at) { b = it }
                drawn++
                val case = "${l.tag} ${w}x$h${if (hijri) " with the date" else ""}${if (at == moments[1]) " on Friday" else ""}"
                val names = b!!.design.drawn.filter { it.role.startsWith("col_name") }
                for (n in names) {
                    if (n.size < (if (open(l, w, at == moments[1])) 9.45f else 10.95f)) problems += "$case: \"${n.text}\" at %.1f dp".format(n.size)
                    if (n.ink.left < n.box.left - 0.5f || n.ink.right > n.box.right + 0.5f) problems += "$case: \"${n.text}\" is %.0f dp wide in a column of %.0f".format(n.ink.width(), n.box.width())
                }
                for (i in names.indices) for (j in i + 1 until names.size)
                    if (RectF.intersects(RectF(names[i].ink).apply { inset(0.5f, 0.5f) }, names[j].ink)) problems += "$case: \"${names[i].text}\" over \"${names[j].text}\""
            }
        }
        assertTrue("$drawn strips, ${problems.size} problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
