package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.runtime.Composable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasAnyDescendant
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import com.noor.app.data.ThemeMode
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import org.robolectric.RuntimeEnvironment

/**
 * (25 December 2026) A sheet in its real window on two small phones, a usual one and a wide low window (a split screen, a
 * tablet's half), with text from 1.0 to 2.0: whether what stands last in it can be reached, and whether a drag closes it.
 */
internal class SheetSizes(private val rule: ComposeTestRule) {
    val wrong = ArrayList<String>()
    private var where = ""
    private var h = 0

    /** [content] opened anew for every size and text scale, and [then] with it on the screen. */
    fun each(content: @Composable () -> Unit, then: () -> Unit) {
        for ((w, high) in listOf(320 to 568, 360 to 640, 411 to 915, 891 to 411)) for (scale in listOf(1f, 1.3f, 2f)) {
            RuntimeEnvironment.setQualifiers("en-w${w}dp-h${high}dp-${if (w > high) "land" else "port"}-xhdpi"); RuntimeEnvironment.setFontScale(scale)
            where = "$w x $high dp, text $scale"; h = high
            ActivityScenario.launch(ComponentActivity::class.java).use { s ->
                s.onActivity { a -> a.setContent { NoorTheme(ThemeMode.DARK) { NoorBackground { content() } } } }
                settle(); then()
            }
        }
    }

    fun settle() { rule.mainClock.advanceTimeBy(1500); rule.waitForIdle() }
    fun wrong(what: String) { wrong += "$where: $what" }
    fun there(m: SemanticsMatcher) = rule.onAllNodes(m).fetchSemanticsNodes().isNotEmpty()
    fun dp(px: Float) = px / rule.density.density

    /** How far the page around [m] can scroll, and where it is (px); null where nothing scrolls. */
    fun scroll(m: SemanticsMatcher): Pair<Float, Float>? =
        rule.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsProperties.VerticalScrollAxisRange) and hasAnyDescendant(m)).fetchSemanticsNodes().firstOrNull()
            ?.config?.getOrNull(SemanticsProperties.VerticalScrollAxisRange)?.let { it.maxValue() to it.value() }

    /** [m], scrolled to if need be ([scrolled]), stands whole on the screen, at least [least] dp high, and its words are not cut. */
    fun whole(name: String, m: SemanticsMatcher, least: Int, scrolled: Boolean = true) {
        if (scrolled && scroll(m) != null) { rule.onAllNodes(m).onFirst().performScrollTo(); settle() }
        val n = rule.onAllNodes(m).fetchSemanticsNodes().firstOrNull() ?: return wrong("$name is not there")
        if (dp(n.size.height.toFloat()) < least || n.boundsInRoot.height < n.size.height - 1) wrong("$name: ${dp(n.boundsInRoot.height)} dp of it seen, it is ${dp(n.size.height.toFloat())} dp high")
        val laid = ArrayList<TextLayoutResult>().also { n.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(it) }
        if (laid.any { it.size.height < it.multiParagraph.height - 1 }) wrong("$name: its words are cut")
    }

    /** A drag down that begins on [m] closes the sheet: [m] is gone. */
    fun dragCloses(name: String, m: SemanticsMatcher) {
        rule.onAllNodes(m).onFirst().performTouchInput {
            down(center); repeat(16) { moveBy(Offset(0f, h * density / 20f)) }; up()
        }
        settle()
        if (there(m)) wrong("a drag down from $name does not close it")
    }
}

internal fun textOf(id: Int) = hasText(RuntimeEnvironment.getApplication().getString(id))
