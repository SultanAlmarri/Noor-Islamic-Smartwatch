package com.noor.app.ui.qibla

import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.hasTestTag
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import com.noor.app.data.AppSettings
import com.noor.app.data.LocationMode
import com.noor.app.data.PrayerProvider
import com.noor.app.ui.theme.NoorTheme
import com.noor.prayer.qibla.CompassAssessor
import com.noor.prayer.qibla.Qibla
import com.noor.shared.compass.CompassReading
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * (0.33) The Qibla page with the compass's readings read where they are shown: the page's words take what they show
 * from [QiblaShown] (equal for readings that show the same, so nothing is composed again for them), and the dial reads
 * the fine heading where it draws. Checked here: readings a fraction of a degree apart give the same words; a run of
 * live readings ends on exactly the pixels of the page drawn afresh for the last one (the dial is never left behind);
 * and the dial does move with a reading that changes no word. Software renders, not a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class QiblaLiveDialTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    private fun reading(heading: Double, accuracy: Double = 6.0) = CompassReading(
        trueHeadingDeg = heading, declinationDeg = 1.95, headingAccuracyDeg = accuracy, magnetometerStatus = 3,
        fieldMicroTesla = 44.0, expectedFieldMicroTesla = 44.0, tiltDeg = 2.0,
        assessment = CompassAssessor.assess(accuracy, 3, 44.0, 44.0, 2.0), source = CompassReading.Source.ROTATION_VECTOR,
    )

    /** The pixels of the node tagged [tag], from the window drawn into a bitmap (captureToImage waits for a redraw Robolectric does not give). */
    private fun px(tag: String): IntArray {
        rule.waitForIdle()
        val b = rule.onNode(androidx.compose.ui.test.hasTestTag(tag), useUnmergedTree = true).fetchSemanticsNode().boundsInWindow
        val root = rule.activity.window.decorView
        val bmp = android.graphics.Bitmap.createBitmap(root.width, root.height, android.graphics.Bitmap.Config.ARGB_8888)
        root.draw(android.graphics.Canvas(bmp))
        val x = b.left.toInt(); val y = b.top.toInt(); val w = b.width.toInt(); val h = b.height.toInt()
        return IntArray(w * h).also { bmp.getPixels(it, 0, w, x, y, w, h) }
    }

    @Test fun theDialFollowsAndTheWordsStayPut() {
        val s = AppSettings(onboardingDone = true, locationMode = LocationMode.MANUAL, manualCityId = "dxb")
        val place = PrayerProvider.place(s)!!
        val q = Qibla.from(place.point)
        // Readings that show the same words: equal; one whole degree further: not.
        assertEquals(QiblaShown.of(reading(174.10), q), QiblaShown.of(reading(174.32), q))
        assertEquals(QiblaShown.of(reading(174.10), q), QiblaShown.of(reading(174.10, accuracy = 7.0), q))
        assertNotEquals(QiblaShown.of(reading(174.10), q), QiblaShown.of(reading(175.10), q))
        // Facing the Qibla is decided on the fine heading, as before.
        assertEquals(true, QiblaShown.of(reading(q.bearingDeg - 2.9), q).aligned)
        assertEquals(false, QiblaShown.of(reading(q.bearingDeg - 3.1), q).aligned)

        var live by mutableStateOf<CompassReading?>(reading(120.0))
        var fresh by mutableIntStateOf(0)
        var direct by mutableStateOf(false)
        rule.setContent {
            NoorTheme(com.noor.app.data.ThemeMode.DARK) {
                key(fresh) {
                    val qp = QiblaPlace(s, place, q)
                    if (direct) QiblaContent(PaddingValues(), qp, live, false, {})
                    else QiblaContent(PaddingValues(), qp, { live }, false, {})
                }
            }
        }
        fun dial() = px("qiblaDial")
        rule.waitForIdle()
        for (h in listOf(121.4, 150.0, 150.2, 150.35, q.bearingDeg - 1.0, 174.32)) { rule.runOnIdle { live = reading(h) }; rule.waitForIdle() }
        val afterRun = dial()
        // A fraction of a degree further: the words are the same, the dial is not.
        rule.runOnIdle { live = reading(174.32 + 0.4) }; rule.waitForIdle()
        assertNotEquals("the dial did not follow a reading that changes no word", afterRun.toList(), dial().toList())
        rule.runOnIdle { live = reading(174.32) }; rule.waitForIdle()
        // The same reading, the page drawn afresh from it by value: the same pixels.
        rule.runOnIdle { direct = true; fresh++ }; rule.waitForIdle()
        assertEquals("the live dial differs from the page drawn afresh", afterRun.toList(), dial().toList())
    }
}
