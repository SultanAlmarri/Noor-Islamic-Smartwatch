package com.noor.app.design

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.noor.app.R
import com.noor.app.data.ThemeMode
import com.noor.app.ui.adhan.Segmented
import com.noor.app.ui.components.DigitSamples
import com.noor.app.ui.components.Sign
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.editor.ChoiceGroup
import com.noor.app.widget.editor.ControlBlock
import com.noor.app.widget.editor.EditorChips
import com.noor.app.widget.editor.EditorModel
import com.noor.app.widget.editor.WidgetEditor
import com.noor.app.widget.WidgetControl
import com.noor.prayer.face.FaceDigits
import com.noor.testing.steadyComposeRule
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.35, the owner's "use icons where possible ... don't overdo it") The choices that became signs or samples and that
 * no other render shows open: the widget editor's text position, countdown, highlight, digits and tap, and Minhad
 * Studio's digits (its sheet is a window of its own, which a render of the page does not hold). Each is drawn as it
 * is now (the editor's own [ControlBlock], the real [Segmented]) beside the words it showed until 0.35 (the same
 * controls without their signs: [Icons035BeforeDesignTest]), in English and Arabic, by night and by day, into
 * build/design/icons035/. Software renders (Robolectric), not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w800dp-h800dp-xhdpi")
abstract class Icons035Drawings(private val before: Boolean) {
    @get:Rule val rule = steadyComposeRule<ComponentActivity>()
    private val out = "build/design/icons035"

    @Test fun signsInPlaceOfWords() {
        val rig = WidgetEditorRig(rule)
        rig.start()
        val at = RenderHarness.at(14, 10)
        var m: EditorModel? = null
        val wide = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.WIDE)
        val today = WidgetKind.TODAY.defaults.copy(layout = WidgetLayout.FULL)
        // (The small Next prayer: a shape that offers the text's position.)
        val columns = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.COMPACT)
        for (lang in listOf("en", "ar")) for (theme in listOf(ThemeMode.DARK, ThemeMode.LIGHT)) {
            rig.language(lang == "ar"); rig.theme = theme; rig.w = 360; rig.h = 760
            val tag = lang + if (theme == ThemeMode.LIGHT) "_day" else ""
            rig.show { WidgetEditor(WidgetKind.NEXT, wide, 360 to 176, {}, {}, onApplyAll = {}, own = true, onAdd = null, at = at, model = { m = it }) }
            val next = m!!
            rig.show { WidgetEditor(WidgetKind.TODAY, today, 360 to 176, {}, {}, onApplyAll = {}, own = true, onAdd = null, at = at, model = { m = it }) }
            val list = m!!
            rig.show { WidgetEditor(WidgetKind.NEXT, columns, 176 to 84, {}, {}, onApplyAll = {}, own = true, onAdd = null, at = at, model = { m = it }) }
            val cols = m!!
            if (before) { rig.show { Page { Before(next, list, cols) } }; rig.shot(out, "before_$tag") }
            else { rig.show { Page { Now(next, list, cols) } }; rig.shot(out, "after_$tag") }
        }
    }

    @Composable private fun Page(content: @Composable () -> Unit) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) { content() }
    }

    @Composable private fun Caption(text: String) =
        Text(text, style = MaterialTheme.typography.labelMedium, color = NoorTheme.colors.textMuted)

    /** As they are now. */
    @Composable private fun Now(next: EditorModel, list: EditorModel, cols: EditorModel) {
        Caption("Widget editor")
        ControlBlock(cols, WidgetControl.ALIGN)
        ControlBlock(next, WidgetControl.COUNT_STYLE)
        ControlBlock(list, WidgetControl.HIGHLIGHT)
        ControlBlock(next, WidgetControl.DIGITS)
        ControlBlock(next, WidgetControl.TAP)
        Caption("Minhad Studio")
        StudioDigits(true)
    }

    /** As they were until 0.35: the same controls, with their words. */
    @Composable private fun Before(next: EditorModel, list: EditorModel, cols: EditorModel) {
        Caption("Widget editor")
        ChoiceGroup(stringResource(R.string.w033_position), listOf(0 to stringResource(R.string.w033_position_side), 1 to stringResource(R.string.w033_position_middle)), cols.o.align.ordinal) {}
        ChoiceGroup(stringResource(R.string.w033_left_as), listOf(0 to stringResource(R.string.w033_left_clock), 1 to stringResource(R.string.w_count_words)), next.o.countStyle.ordinal) {}
        ChoiceGroup(stringResource(R.string.w033_mark), listOf(0 to stringResource(R.string.w_hl_filled), 1 to stringResource(R.string.w_hl_outline), 2 to stringResource(R.string.w_hl_color)), list.o.highlight.ordinal) {}
        Text(stringResource(R.string.w033_numbers), style = MaterialTheme.typography.bodyLarge, color = NoorTheme.colors.textPrimary)
        EditorChips(listOf(0 to stringResource(R.string.w_as_app), 1 to stringResource(R.string.w_digits_western), 2 to stringResource(R.string.w_digits_indic)), next.o.digits.ordinal) {}
        Text(stringResource(R.string.w033_tap), style = MaterialTheme.typography.bodyLarge, color = NoorTheme.colors.textPrimary)
        EditorChips(listOf(0 to stringResource(R.string.widget_tap_home), 1 to stringResource(R.string.widget_tap_qibla), 2 to stringResource(R.string.widget_tap_adhan)), next.o.tap.ordinal) {}
        Caption("Minhad Studio")
        StudioDigits(false)
    }

    /** Minhad Studio's digits, as its sheet draws them. */
    @Composable private fun StudioDigits(signs: Boolean) {
        val follow = stringResource(R.string.studio_follow_app)
        Text(stringResource(R.string.studio_digits), style = MaterialTheme.typography.bodyLarge, color = NoorTheme.colors.textPrimary)
        Segmented(listOf(FaceDigits.FOLLOW to follow, FaceDigits.WESTERN to stringResource(R.string.studio_digits_western), FaceDigits.ARABIC to stringResource(R.string.studio_digits_arabic)),
            FaceDigits.WESTERN, {}, signs = if (signs) listOf(null, Sign.Sample(DigitSamples.WESTERN), Sign.Sample(DigitSamples.ARABIC_INDIC)) else null)
    }
}

class Icons035DesignTest : Icons035Drawings(before = false)

/** The words until 0.35: only with -Pdrawings (app/test-drawings.txt). */
class Icons035BeforeDesignTest : Icons035Drawings(before = true)
