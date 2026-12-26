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
 * (26 December 2026) In every shape of every prayer widget, in every language and before every prayer, no text stands in another. Before
 * sunrise in Urdu the vowel sign under "طلوعِ" stood in the countdown's digits (Next and Sky compact, Today's full shape, the ring) or in
 * the time (the banners, Next tall). One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetHeadClearOfCountdownTest {
    @Test fun noTextOfAPrayerWidgetStandsInAnother() = runBlocking {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setLocationMode(LocationMode.MANUAL); repo.setManualCity("dxb")
        // A Saturday before each of its prayers and sunrise, and a Friday before noon.
        val moments = listOf(26 to 3, 26 to 6, 26 to 9, 26 to 14, 26 to 16, 26 to 18, 25 to 9)
            .map { (d, h) -> ZonedDateTime.of(2026, 12, d, h, 12, 0, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        // Every shape at the size it is designed for; Today's full shape at a few more.
        val shapes = WidgetKind.entries.filter { it.prayers }.flatMap { k -> k.layouts.map { Triple(k, it, it.baseW to it.baseH) } } +
            listOf(176 to 372, 250 to 232, 250 to 250, 303 to 272).map { Triple(WidgetKind.TODAY, WidgetLayout.FULL, it) }
        val problems = ArrayList<String>(); var drawn = 0
        for (l in Langs.shipped) {
            repo.setLanguage(Language.entries.first { it.lang == l })
            for ((kind, layout, size) in shapes) for (at in moments) {
                val (w, h) = size
                var b: Built? = null
                Widgets.previewBuilt(app, kind, kind.defaults.copy(layout = layout), w, h, at) { b = it }
                val g = b!!.design; drawn++
                val case = "${l.tag} $kind $layout ${w}x$h"
                if (g.drawn.isEmpty()) problems += "$case: says nothing"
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
        // The heading's short name is for the eye: a screen reader says the whole one, as before.
        repo.setLanguage(Language.URDU)
        var head: Built? = null
        val views = Widgets.previewBuilt(app, WidgetKind.TODAY, WidgetKind.TODAY.defaults.copy(layout = WidgetLayout.FULL), 303, 272, moments[1]) { head = it }!!
        val said = views.apply(app, android.widget.FrameLayout(app)).findViewById<android.view.View>(android.R.id.background).contentDescription?.toString() ?: ""
        val name = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale("ur")) }).getString(R.string.w033_shuruq)
        if (name !in said) problems += "a screen reader says \"$said\" without \"$name\""
        if (head!!.design.drawn.none { it.role == "name" && it.text.startsWith(name.substringBefore('\u0650')) }) problems += "the heading does not name the sunrise: ${head!!.design.drawn.map { it.text }}"
        assertTrue("$drawn drawn, ${problems.size} problems:\n" + problems.joinToString("\n"), problems.isEmpty())
    }
}
