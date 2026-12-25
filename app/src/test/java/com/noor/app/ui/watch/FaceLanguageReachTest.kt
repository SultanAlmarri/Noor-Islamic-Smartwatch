package com.noor.app.ui.watch

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import com.noor.app.R
import com.noor.app.design.SheetSizes
import com.noor.app.design.textOf
import com.noor.app.ui.watch.studio.LanguageSheet
import com.noor.app.ui.watch.studio.StudioActions
import com.noor.prayer.face.FaceDesign
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** (25 December 2026) The studio's sheet for the face's language, digits and clock, on low screens with large text: its Done is whole. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-w360dp-h640dp-xhdpi")
class FaceLanguageReachTest {
    @get:Rule val rule = createEmptyComposeRule()

    @Test fun doneIsWhole() {
        val s = SheetSizes(rule); val done = textOf(R.string.studio_done)
        var open by mutableStateOf(true)
        s.each({ if (open) LanguageSheet(FaceDesign(), StudioActions()) { open = false } }) {
            s.whole("Done", done, 48)
            rule.onAllNodes(done).onFirst().performClick(); s.settle()
            if (open) s.wrong("Done, touched, does not close it")
            open = true; s.settle()
            s.dragCloses("its title", textOf(R.string.studio_sec_lang)); open = true
        }
        assertEquals(s.wrong.joinToString("\n"), 0, s.wrong.size)
    }
}
