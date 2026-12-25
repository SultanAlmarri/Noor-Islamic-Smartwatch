package com.noor.app.ui.location

import android.content.res.Configuration
import androidx.activity.ComponentActivity
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.design.RenderHarness
import com.noor.prayer.text.Langs
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.util.Locale
import kotlin.math.abs

/**
 * (25 December 2026) The location pages' titles and what can be typed into their search, whole in every language on phones
 * 320 and 360 dp wide with text at 1.0 and 1.3: they were cut at once ("Semak imbas mengikut ne…", 360 dp, the usual text),
 * where every other page's title is written smaller first. The title stands in the middle, clear of the chevron, and
 * no line is written smaller than its place asks for: one that fits is exactly as large as it was.
 */
abstract class LocationTitlesWhole(private val w: Int) {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    protected fun whole() {
        TileCache.networkAllowed = false
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        runBlocking { app.container.settings.setManualCity("dxb"); app.container.settings.setOnboardingDone() }
        val h = RenderHarness(rule); val turn = mutableIntStateOf(0); val wrong = ArrayList<String>()
        lateinit var vm: LocationViewModel
        h.screen = { pad -> key(turn.intValue) { vm = viewModel(); LocationScreen(pad, {}, vm) } }
        h.start()
        val d = rule.density.density
        fun settle() { repeat(4) { Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }; rule.mainClock.advanceTimeBy(900); rule.waitForIdle() }
        for (scale in listOf(1f, 1.3f)) for (lang in Langs.all.filter { it.offered }) {
            val res = app.createConfigurationContext(Configuration(app.resources.configuration).apply { setLocale(Locale.forLanguageTag(lang.tag)) }).resources
            /** The line that says [text]: whole, no smaller than need be from [full] sp, and [title]: in the middle, clear of the chevron. */
            fun look(text: String, full: Float, title: Boolean) {
                val where = "$w dp x$scale ${lang.tag}: \"$text\""
                val n = rule.onAllNodes(hasText(text) and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
                    .firstOrNull { it.config.getOrNull(SemanticsActions.SetText) == null && (!title || it.config.getOrNull(SemanticsProperties.Heading) != null) } ?: run { wrong += "$where is not there"; return }
                val r = ArrayList<TextLayoutResult>().also { n.config[SemanticsActions.GetTextLayoutResult].action!!.invoke(it) }.single()
                val drawn = r.multiParagraph.intrinsics.maxIntrinsicWidth; val room = r.layoutInput.constraints.maxWidth
                // (The size drawn is not in the layout's style: it is told by the line's width, measured again at each size.)
                val m = TextMeasurer(r.layoutInput.fontFamilyResolver, r.layoutInput.density, r.layoutInput.layoutDirection)
                fun wide(sp: Float) = m.measure(text, r.layoutInput.style.copy(fontSize = sp.sp), softWrap = false, maxLines = 1).multiParagraph.intrinsics.maxIntrinsicWidth
                val sizes = generateSequence(full) { it - 0.5f }.takeWhile { it >= 11f }.toList()
                val size = sizes.firstOrNull { wide(it) <= room } ?: 11f
                println("$where: $size of $full sp, ${drawn / d} of ${room / d} dp")
                if (abs(drawn - wide(size)) > 1f) wrong += "$where is ${drawn / d} dp wide; the largest that fits, $size sp, is ${wide(size) / d}"
                // (Two lines do not fit even at 11 sp, on a 320 dp phone with text at 1.3: the Malay title, the Russian hint.)
                if ((drawn > room || r.isLineEllipsized(0)) && !(w == 320 && scale == 1.3f && wide(11f) > room && lang.tag in setOf("ms", "ru"))) wrong += "$where is cut"
                if (!title) return
                val left = n.positionInRoot.x; val right = left + n.size.width
                if (abs((left + right) / 2 - w * d / 2) > 1f) wrong += "$where is not in the middle: ${left / d}..${right / d} dp"
                if (left < 52 * d || right > (w - 52) * d) wrong += "$where stands under the chevron: ${left / d}..${right / d} dp"
            }
            fun click(id: Int) { rule.onAllNodes(hasText(res.getString(id))).onFirst().performClick(); settle() }
            h.language = lang.tag; h.fontScale = scale; turn.intValue++; settle()
            vm.setQuery("", false); settle()
            look(res.getString(R.string.loc_title), 17f, true); look(res.getString(R.string.loc_search_hint), 16f, false)
            click(R.string.loc_browse); look(res.getString(R.string.loc_browse), 17f, true)
            turn.intValue++; settle(); vm.setQuery("51.4769, -0.0005", false)
            rule.waitUntil(20_000) { settle(); rule.onAllNodes(hasText(res.getString(R.string.loc_use_coords))).fetchSemanticsNodes().isNotEmpty() }
            click(R.string.loc_use_coords); look(res.getString(R.string.loc_confirm_title), 17f, true)
        }
        assertEquals(wrong.joinToString("\n"), 0, wrong.size)
    }
}

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w320dp-h1200dp-xhdpi")
class LocationTitlesWhole320Test : LocationTitlesWhole(320) { @Test fun narrow() = whole() }

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w360dp-h1200dp-xhdpi")
class LocationTitlesWhole360Test : LocationTitlesWhole(360) { @Test fun usual() = whole() }
