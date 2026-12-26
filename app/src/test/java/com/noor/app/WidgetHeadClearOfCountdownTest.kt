package com.noor.app

import com.noor.app.data.Language
import com.noor.app.data.LocationMode
import com.noor.app.widget.Built
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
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
 * (26 December 2026) Today's full shape: its first line, the next prayer and its time, stands clear of the countdown under it, in every
 * language and before every prayer. Before sunrise in Urdu the vowel sign under "\u0637\u0644\u0648\u0639\u0650" stood in the countdown's digits. No other two
 * texts meet either, and none leaves the widget. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetHeadClearOfCountdownTest {
    @Test fun theFullShapesFirstLineStandsClearOfTheCountdown() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        // A Saturday before each of its prayers and sunrise, and a Friday before noon.
        val moments = listOf(26 to 3, 26 to 6, 26 to 9, 26 to 14, 26 to 16, 26 to 18, 25 to 9)
            .map { (d, h) -> ZonedDateTime.of(2026, 12, d, h, 12, 0, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        val o = WidgetKind.TODAY.defaults.copy(layout = WidgetLayout.FULL)
        val problems = ArrayList<String>(); var drawn = 0
        for (l in Langs.shipped) {
            repo.setLanguage(Language.entries.first { it.lang == l })
            for ((w, h) in listOf(176 to 372, 250 to 232, 250 to 250, 303 to 272, 360 to 372, 303 to 200)) for (at in moments) {
                var b: Built? = null
                Widgets.previewBuilt(app, WidgetKind.TODAY, o, w, h, at) { b = it }
                val g = b!!.design; drawn++
                val case = "${l.tag} ${w}x$h"
                if (g.drawn.none { it.role == "name" } || g.drawn.none { it.role == "countdown" }) problems += "$case: no first line or no countdown"
                for (i in g.drawn.indices) {
                    val x = g.drawn[i].ink
                    if (x.left < -0.5f || x.top < -0.5f || x.right > w + 0.5f || x.bottom > h + 0.5f) problems += "$case: \"${g.drawn[i].text}\" leaves the widget"
                    for (j in i + 1 until g.drawn.size) {
                        val y = g.drawn[j].ink
                        // (The ink is measured rounded outwards, by up to 2 at the design's size.)
                        val depth = minOf(minOf(x.right, y.right) - maxOf(x.left, y.left), minOf(x.bottom, y.bottom) - maxOf(x.top, y.top))
                        if (depth > 0.5f + 2 * g.scale) problems += "$case: \"${g.drawn[i].text}\" stands in \"${g.drawn[j].text}\" by %.1f dp".format(depth)
                    }
                }
            }
        }
        assertTrue("$drawn drawn, ${problems.size} problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
