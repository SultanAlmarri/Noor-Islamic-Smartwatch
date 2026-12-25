package com.noor.app.ui.watch

import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsFocused
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.unit.dp
import androidx.core.graphics.Insets
import androidx.core.view.ViewCompat
import androidx.core.view.WindowInsetsCompat
import com.noor.app.data.ThemeMode
import com.noor.app.ui.theme.NoorTheme
import com.noor.app.ui.watch.studio.PlaceSheet
import com.noor.app.ui.watch.studio.StudioActions
import com.noor.prayer.face.Element
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Placement
import com.noor.prayer.face.Slot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (Journeys, 25 December 2026) Minhad Studio, a place that shows one's own words: the keyboard stood over the field they are
 * written in (emulator, Android 14). The same cause as KeyboardRoomTest's: the place's sheet makes the room itself.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w411dp-h914dp-xhdpi")
class StudioWordsFieldTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun theWordsAreSeenWhileTheyAreWritten() {
        val design = FaceTemplates.HORIZON.with(Slot.TOP, Placement(Element.LABEL, text = "Peace"))
        val now = ZonedDateTime.of(2026, 12, 25, 10, 0, 0, 0, ZoneId.of("Asia/Dubai"))
        rule.setContent {
            NoorTheme(ThemeMode.LIGHT) {
                Box(Modifier.fillMaxSize().padding(top = 350.dp), contentAlignment = Alignment.BottomCenter) {
                    PlaceSheet(Slot.TOP, design, null, now, false, StudioActions(), {}, Modifier.fillMaxHeight())
                }
            }
        }
        val field = rule.onNode(hasSetTextAction())
        field.performScrollTo(); field.performClick(); field.assertIsFocused()
        val foot = rule.onRoot().getUnclippedBoundsInRoot().bottom
        rule.runOnUiThread {
            val px = (336 * rule.activity.resources.displayMetrics.density).toInt()
            ViewCompat.dispatchApplyWindowInsets(rule.activity.findViewById<ViewGroup>(android.R.id.content).getChildAt(0), WindowInsetsCompat.Builder()
                .setInsets(WindowInsetsCompat.Type.ime(), Insets.of(0, 0, 0, px)).setVisible(WindowInsetsCompat.Type.ime(), true).build())
        }
        rule.waitForIdle()
        val at = field.getUnclippedBoundsInRoot()
        assertTrue("the field stands from ${at.top} to ${at.bottom}, the keyboard begins at ${foot - 336.dp}", at.bottom <= foot - 336.dp && at.top >= 350.dp)
    }
}
