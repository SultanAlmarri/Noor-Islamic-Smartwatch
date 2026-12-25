package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import com.noor.app.NoorApplication
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.ui.moon.MoonScreen
import com.noor.app.ui.moon.TestCompass
import com.noor.app.ui.today.MoonFace
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (25 December 2026) The Moon page on screens 320, 360 and 411 dp wide, text at 1.0, 1.3 and 2.0, in the 11 languages: no word
 * is broken inside (in German "Mondaufgang" and "Monduntergang" were, at 1.3); every figure stands at its row's end, beside its
 * name, or under it only where the two do not fit on one line. One test method: DataStore is one per process.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h2400dp-xhdpi")
class MoonWordsWholeTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private val ROWS = listOf(R.string.moon_distance, R.string.moon_size, R.string.moon_rise, R.string.moon_set,
        R.string.moon_phase_new, R.string.moon_phase_first_quarter, R.string.moon_phase_full, R.string.moon_phase_last_quarter)
    private fun res(l: String, id: Int): String = RuntimeEnvironment.getApplication().let { a ->
        a.createConfigurationContext(android.content.res.Configuration(a.resources.configuration).apply { setLocale(java.util.Locale.forLanguageTag(l)) }).getString(id)
    }

    @Test fun noWordIsBroken() {
        MoonFace.load(RuntimeEnvironment.getApplication().assets)
        val repo = (RuntimeEnvironment.getApplication() as NoorApplication).container.settings
        kotlinx.coroutines.runBlocking { repo.setManualCity("dxb"); repo.setOnboardingDone() }
        val h = RenderHarness(rule).apply { theme = ThemeMode.DARK; clock = ZonedDateTime.of(2026, 12, 11, 18, 5, 0, 0, ZoneId.of("Asia/Dubai")).toInstant() }
        var width = 411
        val turn = mutableIntStateOf(0)
        h.screen = { pad -> key(turn.intValue) { Box(Modifier.width(width.dp).testTag("phone")) { MoonScreen(pad, onBack = {}, at = h.clock, compass = TestCompass(heading = null)) } } }
        h.start()
        val wrong = mutableListOf<String>()
        for (l in listOf("de", "en", "ar", "bn", "es", "fr", "in", "ms", "ru", "tr", "ur")) for (scale in listOf(1f, 1.3f, 2f)) for (w in listOf(320, 360, 411)) {
            width = w; h.language = l; h.fontScale = scale; turn.intValue++
            repeat(4) { org.robolectric.Shadows.shadowOf(android.os.Looper.getMainLooper()).idle(); rule.waitForIdle(); Thread.sleep(8) }
            if (l in listOf("de", "ru", "ar")) h.shot("moon_words_${l}_${w}_${(scale * 100).toInt()}")
            var seen = 0
            val name = "$l ${(scale * 100).toInt()} $w"
            val phone = rule.onNodeWithTag("phone").fetchSemanticsNode().boundsInRoot; val dp = rule.density.density
            val names = ROWS.map { res(l, it) }; var figure: Pair<String, androidx.compose.ui.geometry.Rect>? = null; var nameLine = 0f; var rows = 0
            for (n in rule.onAllNodes(SemanticsMatcher("text") { it.config.getOrNull(SemanticsProperties.Text) != null }, useUnmergedTree = true).fetchSemanticsNodes()) {
                val laid = mutableListOf<TextLayoutResult>()
                rule.runOnUiThread { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(laid) }
                val r = laid.firstOrNull() ?: continue
                val s = r.layoutInput.text.text; seen++
                if ((0 until r.lineCount - 1).any { i -> r.getLineEnd(i).let { e -> e in 1 until s.length && !s[e - 1].isWhitespace() && s[e - 1] !in "\u200B–-/" } }) wrong += "$name: broken: \"$s\""
                // The rows: a name, and the text after it is its figure.
                val box = androidx.compose.ui.geometry.Rect(n.positionInRoot, androidx.compose.ui.geometry.Size(n.size.width.toFloat(), n.size.height.toFloat()))
                val line = r.multiParagraph.intrinsics.maxIntrinsicWidth
                figure?.let { (label, b) ->
                    figure = null; rows++
                    val rtl = l == "ar" || l == "ur"
                    val start = if (rtl) phone.right - b.right else b.left - phone.left
                    val end = if (rtl) box.left - phone.left else phone.right - box.right
                    if (kotlin.math.abs(start - end) > 1.5f) wrong += "$name: \"$s\" of \"$label\" ends ${(end / dp).toInt()} dp from the screen's edge, the name begins ${(start / dp).toInt()} dp from it"
                    val room = phone.width - 2 * start
                    if (box.top >= b.bottom - 1f) { if (nameLine + 12 * dp + line < room - 2f) wrong += "$name: \"$s\" under \"$label\", though both fit on one line" }
                    else if (r.lineCount > 1 || (if (rtl) b.left - box.right else box.left - b.right) < 11 * dp) wrong += "$name: \"$label\" and \"$s\" crowd each other"
                }
                if (s.replace("\u200B", "") in names && box.left - phone.left < 40 * dp || s.replace("\u200B", "") in names && (l == "ar" || l == "ur") && phone.right - box.right < 40 * dp) { figure = s to box; nameLine = line }
            }
            assertTrue("$name: the page's rows are there ($seen texts, $rows rows)", seen >= 20 && rows == 8)
        }
        assertEquals("wrong on the Moon page (${wrong.size}):\n" + wrong.take(80).joinToString("\n"), 0, wrong.size)
    }
}
