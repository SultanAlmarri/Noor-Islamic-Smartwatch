package com.noor.app.ui.watch

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import com.noor.app.ui.components.LocalAmbientMotion
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.studio.StudioStage
import com.noor.prayer.face.FaceDesign
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Slot
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/** 0.37, the watch bug hunt: the watch one edits on in the Studio keeps finding the place under the finger. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xhdpi")
class StudioStageTouchTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private var side by mutableStateOf(300.dp)
    private var editing by mutableStateOf(true)
    private var design by mutableStateOf<FaceDesign>(FaceTemplates.HORIZON)
    private val taps = mutableListOf<Slot?>()

    private fun show() = rule.setContent {
        CompositionLocalProvider(LocalAmbientMotion provides false) {
            NoorTheme(com.noor.app.data.ThemeMode.DARK) {
                Box(Modifier.size(side).testTag("stage")) {
                    StudioStage(design, null, ambient = !editing, selected = null, editing = editing, onTap = { taps += it },
                        onMove = { a, b -> design = design.move(a, b) },
                        clock = ZonedDateTime.of(2026, 11, 29, 19, 3, 20, 0, ZoneId.of("Asia/Dubai")))
                }
            }
        }
    }

    /** The middle of a place, on a picture [w] px wide. */
    private fun at(s: Slot, w: Int) = FaceGeometry.box(s, design).let { Offset(w / 2f * (1f + it.cx), w / 2f * (1f + it.cy)) }

    private fun touchEach(): Map<Slot, Slot?> = Slot.entries.filter { design.at(it) != null }.associateWith { s ->
        taps.clear()
        rule.onNodeWithTag("stage").performTouchInput { click(at(s, width)) }
        rule.waitForIdle()
        taps.singleOrNull()
    }

    /** The activity turns with the phone without starting again (its configChanges): the picture of the watch only changes size. */
    @Test fun aTouchFindsThePlaceAfterThePhoneIsTurned() {
        show()
        for (s in listOf(300.dp, 256.dp, 300.dp)) {
            side = s; rule.waitForIdle()
            val found = touchEach()
            assertEquals("the watch at $s", found.keys.associateWith { it }, found)
        }
    }
}
