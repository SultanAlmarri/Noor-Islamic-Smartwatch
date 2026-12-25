package com.noor.app

import androidx.activity.ComponentActivity
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.noor.app.data.Language
import com.noor.app.design.RenderHarness
import com.noor.app.design.WidgetEditorRig
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.editor.EditorModel
import com.noor.app.widget.editor.EditorTab
import com.noor.app.widget.editor.WidgetEditor
import com.noor.prayer.text.Langs
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (Night hunt, 25 December 2026) The widget editor's language: "as the app" and the app's eleven, each by its own name
 * as in Settings ("Türkçe", "اردو"), whole on a small phone in English and Arabic; a touch chooses it, for this widget.
 * Pictures in build/design/widget_language. One test method (DataStore allows one instance per process).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h800dp-xhdpi")
class WidgetOwnLanguagePageTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyLanguageOfTheAppIsOffered() {
        val rig = WidgetEditorRig(rule)
        rig.start()
        for (ar in listOf(false, true)) {
            rig.language(ar); rig.w = 320; rig.h = 640
            var m: EditorModel? = null
            var saved = WidgetOptions()
            rig.show { WidgetEditor(WidgetKind.NEXT, WidgetKind.NEXT.defaults, 176 to 176, { saved = it }, {}, own = true, at = RenderHarness.at(14, 10), model = { m = it }) }
            rig.onMain { m!!.tab = EditorTab.MORE }
            val row = hasAnyAncestor(hasTestTag("wc:LANGUAGE"))
            rule.onAllNodes(row and hasClickAction(), useUnmergedTree = true).onFirst().performClick()
            rig.settle()
            val chips = rule.onAllNodes(row and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected)).fetchSemanticsNodes()
                .map { n -> n.config.getOrNull(SemanticsProperties.Text).orEmpty().joinToString { it.text } }
            assertEquals("the names, in the order of Settings", Langs.shipped.map { it.autonym }, chips.drop(1))
            for (l in Langs.shipped) {
                val chip = rule.onNode(row and hasText(l.autonym) and SemanticsMatcher.keyIsDefined(SemanticsProperties.Selected))
                chip.performScrollTo().performClick()
                rig.settle()
                chip.assertIsSelected()
                assertEquals(Language.entries.first { it.lang == l }.name, saved.language.name)
            }
            rig.shot("build/design/widget_language", if (ar) "more_ar" else "more_en")
        }
    }
}
