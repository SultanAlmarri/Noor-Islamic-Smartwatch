package com.noor.app.ui.weather

import android.app.Dialog
import android.app.Notification
import android.content.res.Configuration
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.TextView
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.unit.dp
import com.noor.app.data.Numerals
import com.noor.app.data.TimeFormat
import com.noor.app.design.RenderHarness
import com.noor.app.design.TextFindings
import com.noor.app.design.drawnLayout
import com.noor.app.design.outOfOrder
import com.noor.app.ui.components.uiWords
import com.noor.app.util.Formatter
import com.noor.app.weather.OfficialWarning
import com.noor.app.weather.OfficialWarnings
import com.noor.app.weather.WarningSeverity
import com.noor.app.weather.WarningsReport
import com.noor.app.weather.WeatherAlertNotifier
import com.noor.app.weather.WxFixture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import org.robolectric.shadows.ShadowDialog
import java.util.Locale

/** The warnings of the two tests below: invented texts in the agencies' manner (their marks are what is tested). */
private object Issued {
    private fun of(id: String, event: String, headline: String, area: String, details: String, todo: String, language: String?) =
        OfficialWarning(id, "us-nws", event, headline, details, todo, WarningSeverity.SEVERE, area, 5L, null, null, null, null, language, null)

    val english = of("en", "High Wind Warning (coast)", "High Wind Warning issued December 25 at 3:10 PM until 9:00 PM (local time).",
        "Coastal areas (north); Inland hills.",
        "* WHAT...West winds 35 to 45 mph (55 to 70 km/h).\n* WHERE...The coast (north), and the hills.\n* WHEN...Until 9 PM this evening.",
        "Stay indoors. Do not drive a high vehicle (truck, bus)!", "en-US")
    val arabic = of("ar", "تحذير من الرياح (الساحل)", "تحذير من رياح قوية على الساحل (الشمال) حتى المساء.",
        "المناطق الساحلية (الشمال)، والمرتفعات.",
        "رياح غربية قوية (من 55 إلى 70 كم في الساعة).\nيتوقع أن تهدأ الرياح مساءً.", "ابقَ في مكان آمن. لا تقد المركبات العالية (الحافلات)!", "ar")

    /** A feed that names its places in Arabic beside an English text: each part is read by its own language. */
    val both = of("both", "Dust storm (moderate)", "Blowing dust. Visibility below 1000 m!", "المناطق الساحلية (الشمال).",
        "Dust in the air (all day).", "ابقَ في الداخل (إن أمكن).", null)

    fun parts(w: OfficialWarning) = listOf(w.event, w.headline!!, w.areaDesc, w.description!!, w.instruction!!)
    fun fromLeft(text: String) = text.none { it in '\u0600'..'\u06FF' }
}

/**
 * (25 December 2026) An official warning is read in the order it was issued in, whatever the app's language: safety text. Each
 * of its parts (name, headline, area, details, what to do) is laid out by its own language, on the weather page's card and on
 * its sheet. An English warning on an Arabic or Urdu screen had its full stops and brackets on the wrong side of the words.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h900dp-xhdpi")
class OfficialWarningReadTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyPartIsReadFromItsLanguagesSide() {
        val x = WxFixture(); val now = x.today(20)
        val source = OfficialWarnings.SOURCES.first { it.id == "us-nws" }
        val h = RenderHarness(rule)
        var shown by mutableStateOf(Issued.english)
        var sheet by mutableStateOf(false)
        h.screen = { pad ->
            key(shown, sheet, h.language) {
                val units = WxUnits(Formatter(h.language == "ar", Numerals.WESTERN, TimeFormat.H12, uiWords()), false)
                if (sheet) WarningSheet(shown, source, units, x.zone, now.epochSecond, now.epochSecond) {}
                else Box(Modifier.padding(pad).padding(16.dp)) {
                    InForce(listOf(shown), source, WarningsReport(source.id, "k", now.epochSecond, listOf(shown)), units, x.zone, now.epochSecond) {}
                }
            }
        }
        h.language = "en"
        h.start()
        val wrong = mutableListOf<String>()
        var looked = 0
        for (lang in listOf("ar", "ur", "en")) for (w in listOf(Issued.english, Issued.arabic, Issued.both)) for (open in listOf(false, true)) {
            h.language = lang; shown = w; sheet = open
            val parts = if (open) Issued.parts(w) else Issued.parts(w).take(3)
            for (i in 0 until 100) {
                rule.mainClock.advanceTimeBy(100); rule.waitForIdle()
                if (parts.all { rule.onAllNodes(hasText(it), useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty() }) break
                Thread.sleep(20)
            }
            val where = "$lang, ${w.id}, ${if (open) "sheet" else "card"}"
            for (text in parts) {
                val node = rule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().single()
                val laid = node.drawnLayout()!!
                assertEquals("$where: laid out as it is drawn: $text", node.size.height, laid.size.height)
                looked++
                laid.outOfOrder(Issued.fromLeft(text)).forEach { wrong += "$where: $it" }
            }
            val name = "warning_${lang}_${w.id}_${if (open) "sheet" else "card"}"
            if (open) TextFindings.save((ShadowDialog.getLatestDialog() as Dialog).window!!.decorView, "build/design", name) else h.shot(name)
        }
        assertEquals("parts looked at", 3 * 3 * (3 + 5), looked)
        assertTrue("${wrong.size} lines out of order:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }
}

/** (25 December 2026) The same warning in Android's notification, folded and open, on a phone in Arabic, Urdu and English. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xhdpi")
class OfficialWarningNotificationReadTest {
    @Test fun theNotificationIsReadFromItsLanguagesSide() {
        val app = RuntimeEnvironment.getApplication()
        val now = WxFixture().today(20)
        val wrong = mutableListOf<String>()
        for (lang in listOf("ar", "ur", "en")) for (w in listOf(Issued.english, Issued.arabic)) {
            val config = Configuration(app.resources.configuration).apply { setLocale(Locale(lang)); setLayoutDirection(Locale(lang)) }
            val ctx = app.createConfigurationContext(config)
            val n = WeatherAlertNotifier.official(app, ctx, w, now, true)
            val b = Notification.Builder.recoverBuilder(ctx, n)
            for ((kind, views) in listOf("folded" to b.createContentView(), "open" to b.createBigContentView())) {
                val v = views.apply(ctx, FrameLayout(ctx))
                v.layoutDirection = config.layoutDirection
                val px = (380 * ctx.resources.displayMetrics.density).toInt()
                repeat(2) {
                    v.measure(View.MeasureSpec.makeMeasureSpec(px, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(0, View.MeasureSpec.UNSPECIFIED))
                    v.layout(0, 0, px, v.measuredHeight)
                }
                val texts = all(v).filter { t -> t.visibility == View.VISIBLE && t.text.length > 8 && (w.headline!!.startsWith(t.text.take(9)) || w.description!!.startsWith(t.text.take(9))) }
                assertTrue("$lang, ${w.id}, $kind: the headline and the details are there: ${all(v).map { it.text }}", texts.size >= 2)
                for (t in texts) for (l in 0 until t.layout.lineCount) {
                    // (The empty line between the details and what to do has no letters, so no side.)
                    if (t.layout.text.subSequence(t.layout.getLineStart(l), t.layout.getLineEnd(l)).isBlank()) continue
                    val dir = t.layout.getParagraphDirection(l)
                    val wanted = if (w.id == "ar") android.text.Layout.DIR_RIGHT_TO_LEFT else android.text.Layout.DIR_LEFT_TO_RIGHT
                    if (dir != wanted) wrong += "$lang, ${w.id}, $kind: \"${t.layout.text.substring(t.layout.getLineStart(l), t.layout.getLineEnd(l)).trim()}\""
                }
            }
        }
        assertTrue("${wrong.size} lines from the wrong side:\n" + wrong.joinToString("\n"), wrong.isEmpty())
    }

    private fun all(v: View): List<TextView> = when (v) {
        is TextView -> listOf(v)
        is ViewGroup -> (0 until v.childCount).flatMap { all(v.getChildAt(it)) }
        else -> emptyList()
    }
}
