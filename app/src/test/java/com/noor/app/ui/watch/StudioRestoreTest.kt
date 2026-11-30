package com.noor.app.ui.watch

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.components.NoorBackground
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.studio.StudioActions
import com.noor.app.ui.watch.studio.StudioHome
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioStatus
import com.noor.app.ui.watch.studio.WatchLink
import com.noor.prayer.face.FaceTemplates
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Minhad Studio after Android rebuilds the screen (a rotation, the app put away and killed, then opened again): one is
 * still customising, on the same tab, and the name being typed for a design is still in its field (0.33). The design
 * itself is the view model's, kept as it is changed (StudioLogicTest).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class StudioRestoreTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun whereOneWasIsKept() {
        var s by mutableStateOf(StudioState(FaceTemplates.CLASSIC))
        var savedAs: String? = null
        val actions = StudioActions(ambient = { s = s.copy(ambient = it) }, select = { s = s.copy(selected = it) }, save = { savedAs = it })
        // (A phone is touched: in touch mode a tap does not hand the focus to what it touched, and a text field takes
        // it only when it is touched itself. Robolectric's window starts out of touch mode.)
        runCatching { androidx.test.platform.app.InstrumentationRegistry.getInstrumentation().setInTouchMode(true) }
        val tester = StateRestorationTester(rule)
        tester.setContent {
            CompositionLocalProvider(LocalAmbientMotion provides false) {
                NoorTheme(com.noor.app.data.ThemeMode.DARK) { NoorBackground { StudioHome(PaddingValues(top = 24.dp), s, StudioBench.DUBAI, StudioStatus.NONE, WatchLink(true, "Watch"), actions, {}, clock = StudioBench.MOMENT) } }
            }
        }
        fun tab(t: String) = rule.onNode(hasText(t) and SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.Tab))
        // The gallery opens on the design in use; swipe-free: Customise, the Dial tab, Save, a name half typed.
        rule.onAllNodes(hasText("Customise")).onFirst().performClick(); rule.waitForIdle()
        tab("Dial").performClick(); rule.waitForIdle()
        // (From here the test's clock moves only when told. A text field that holds the focus blinks its cursor for as
        // long as it is shown, and Robolectric's window is not in touch mode, so the dialog's field takes the focus as
        // it opens: a clock that runs by itself would never find the page at rest.)
        rule.mainClock.autoAdvance = false
        fun pump() = repeat(8) { rule.mainClock.advanceTimeByFrame(); rule.waitForIdle() }
        rule.onNode(hasContentDescription("Save as my design")).performClick()
        pump()
        println("StudioRestoreTest: after Save, fields ${rule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size}, title ${rule.onAllNodes(hasText("Name this design")).fetchSemanticsNodes().size}")
        rule.onNode(hasSetTextAction()).performTextReplacement("Friday dre"); pump()

        tester.emulateSavedInstanceStateRestore(); pump()

        rule.onAllNodes(hasText("Name this design")).onFirst().assertExists()
        rule.onNode(hasSetTextAction() and hasText("Friday dre")).assertExists()
        rule.onNode(hasText("Save") and !hasContentDescription("Save as my design")).performClick(); pump()
        assertEquals("Friday dre", savedAs)
        tab("Dial").assertIsSelected()
        rule.onAllNodes(hasText("HOUR MARKS")).onFirst().assertExists()
        rule.onAllNodes(hasText("Customise")).fetchSemanticsNodes().let { assertEquals("still customising, not back in the gallery", 0, it.size) }
    }
}
