package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.today.ComingContent
import com.noor.app.util.Formatter
import com.noor.prayer.calendar.IslamicCalendar
import com.noor.prayer.text.Langs
import com.noor.shared.CoreWords
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.LocalDate

/**
 * (25 December 2026) "Coming days" on narrow phones (320 and 360 dp), every language, text at 1.0 and 1.3: no word of a
 * feast's name is broken (Russian had "Курбан-байра / м", its place taken by "через 95 дней" beside it). Where one would
 * be, how soon stands under the dates, as with large text; in the whole list or nowhere, so that the page stays even.
 */
abstract class ComingNamesWhole {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    protected fun look(width: Int) {
        val app = RuntimeEnvironment.getApplication()
        val h = RenderHarness(rule)
        val today = LocalDate.of(2027, 2, 10)
        fun f() = Langs.byTag(h.language)!!.let { l -> Formatter(l == Langs.AR, h.settings.numerals, h.settings.timeFormat, CoreWords.of(app, l)) }
        h.language = "en"
        h.screen = {
            key(h.language, h.fontScale) {
                Box(Modifier.fillMaxSize().background(NoorTheme.colors.surface)) {
                    ComingContent(today, 0, f(), onOpen = {}, modifier = Modifier.verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, top = 40.dp, bottom = 28.dp))
                }
            }
        }
        h.start()
        val wrong = ArrayList<String>()
        for (scale in listOf(1f, 1.3f)) for (lang in Langs.all.filter { it.offered }) {
            h.fontScale = scale; h.language = lang.tag
            rule.mainClock.advanceTimeBy(600); rule.waitForIdle()
            val where = "$width dp x$scale ${lang.tag}"
            val res = app.createConfigurationContext(android.content.res.Configuration(app.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(lang.tag)) }).resources
            fun node(text: String) = rule.onAllNodes(hasText(text), useUnmergedTree = true).fetchSemanticsNodes().first()
            val under = IslamicCalendar.coming(today, 0).map { u ->
                val name = f().event(u.event)
                val n = node(name)
                val laid = ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)!!.action!!.invoke(it) }.single()
                val s = laid.layoutInput.text.text
                for (i in 0 until laid.lineCount - 1) laid.getLineEnd(i).let { e -> if (e in 1 until s.length && s[e - 1].isLetter() && !s[e].isWhitespace()) wrong += "$where: \"${s.substring(0, e)}\" / \"${s.substring(e)}\"" }
                val soon = node(res.getQuantityString(R.plurals.day030_in_days_mid, u.daysUntil.toInt(), f().number(u.daysUntil.toInt())))
                // (Under the dates it begins where the name begins; beside it, it does not, however high it stands. Where
                // it stands, not what is seen of it: on a short screen the last rows are below the edge.)
                val a = soon.positionInRoot.x; val b = n.positionInRoot.x
                if (lang.rtl) kotlin.math.abs(a + soon.size.width - b - n.size.width) < 2f else kotlin.math.abs(a - b) < 2f
            }
            println("coming days $where: ${if (under.all { it }) "under" else if (under.none { it }) "beside" else "mixed"}")
            if (under.distinct().size != 1) wrong += "$where: how soon stands beside some names and under others: $under"
            if (width == 360 && scale == 1f && lang == Langs.EN && under.any { it }) wrong += "$where: the page changed where every name fits"
            if (lang.tag in setOf("ru", "en", "de")) {
                h.shot("coming_names_${width}_${scale}_${lang.tag}")
                File("build/design/coming_names_${width}_${scale}_${lang.tag}.png").copyTo(File(File("build/screenshots").apply { mkdirs() }, "coming_names_${width}_${scale}_${lang.tag}.png"), overwrite = true)
            }
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h640dp-xhdpi")
class ComingNamesWhole320Test : ComingNamesWhole() { @Test fun narrow() = look(320) }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h780dp-xhdpi")
class ComingNamesWhole360Test : ComingNamesWhole() { @Test fun usual() = look(360) }
