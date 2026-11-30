package com.noor.app.design

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import com.noor.app.ui.watch.StudioBench
import com.noor.app.ui.watch.studio.StudioPerf
import com.noor.app.ui.watch.studio.StudioState
import com.noor.prayer.face.Element
import com.noor.prayer.face.FaceGeometry
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Slot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Minhad Studio's motion (0.33), as stills at several moments (build/design/studio033/motion_*, and the sheets
 * `sheet_motion_mode`, `sheet_motion_places`, `sheet_motion_drag`): the change from choosing to customising (the watch
 * itself moves up; the rest cross-fades), the places showing themselves and fading, and a drag (lifted, on its way, over
 * its place, settling, done). And what motion must not cost: while the mode changes and while a piece is dragged, the
 * page is not composed again frame after frame (the watch moves in a layer). Software renders with the test's own clock.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class StudioMotionTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun motion() {
        val b = StudioBench(rule)
        b.motion = true
        b.start()
        b.open(StudioState(FaceTemplates.HORIZON))
        rule.mainClock.autoAdvance = false
        fun step(ms: Long) { rule.mainClock.advanceTimeBy(ms); rule.waitForIdle() }

        // ---- Choose -> Customise ----
        val mode = mutableListOf<Pair<String, Bitmap>>()
        mode += "0 ms" to b.save("motion_mode_0")
        rule.onAllNodes(hasText("Customise")).onFirst().performClick()
        step(32)
        val homeBefore = StudioPerf.home
        var at = 32L
        for (t in listOf(80L, 160L, 260L, 400L, 700L)) { step(t - at); at = t; mode += "$t ms" to b.save("motion_mode_$t") }
        // (A handful of compositions for the whole change, which lasts some forty frames: the tools and the tabs coming
        // in, the gallery's words going out. Not one for every frame.)
        val composed = StudioPerf.home - homeBefore
        println("StudioMotionTest: the page was composed $composed times during the change of mode")
        assertTrue("the page was composed $composed times while the mode changed", composed <= 6)
        StudioBench.sheet("sheet_motion_mode", mode, height = 900)

        // ---- The places show themselves, then fade ----
        val places = mutableListOf<Pair<String, Bitmap>>()
        places += "entered" to b.save("motion_places_shown")
        step(1500); places += "+1.5 s" to b.save("motion_places_fading_start")
        step(450); places += "+1.95 s" to b.save("motion_places_fading")
        step(900); places += "+2.85 s" to b.save("motion_places_gone")
        StudioBench.sheet("sheet_motion_places", places, height = 900)

        // ---- A drag: the Hijri date (upper) to where the next prayer is (lower) ----
        val stage = rule.onNodeWithContentDescription("Your watch face. The list under it changes each place.")
        // (The watch as it is seen: scaled by a layer while customising. A touch is placed in what is seen.)
        val size = stage.fetchSemanticsNode().boundsInRoot.size
        fun at(s: Slot): Offset = FaceGeometry.box(s, b.s.design).let { Offset(size.width / 2f * (1f + it.cx), size.height / 2f * (1f + it.cy)) }
        val from = at(Slot.TOP); val to = at(Slot.BOTTOM)
        val drag = mutableListOf<Pair<String, Bitmap>>()
        stage.performTouchInput { down(from) }
        step(100); drag += "touched" to b.save("motion_drag_0_touched")
        stage.performTouchInput { moveBy(Offset(0f, 40f)) }
        step(60); drag += "lifting" to b.save("motion_drag_1_lifting")
        step(240); drag += "lifted" to b.save("motion_drag_2_lifted")
        val stageBefore = StudioPerf.stage; val homeDrag = StudioPerf.home
        for (i in 1..8) { stage.performTouchInput { moveTo(Offset(from.x + (to.x - from.x) * i / 16f, from.y + 40f + (to.y - from.y - 40f) * i / 16f)) }; step(16) }
        drag += "on its way" to b.save("motion_drag_3_way")
        for (i in 9..16) { stage.performTouchInput { moveTo(Offset(from.x + (to.x - from.x) * i / 16f, from.y + 40f + (to.y - from.y - 40f) * i / 16f)) }; step(16) }
        drag += "over its place" to b.save("motion_drag_4_over")
        assertEquals("the page is not composed again while a piece is dragged", homeDrag, StudioPerf.home)
        // (The watch composes when the place under the finger changes, not for every move.)
        assertTrue("the watch was composed ${StudioPerf.stage - stageBefore} times in 16 moves", StudioPerf.stage - stageBefore <= 8)
        stage.performTouchInput { up() }
        step(48); drag += "let go" to b.save("motion_drag_5_settling")
        step(700); drag += "done" to b.save("motion_drag_6_done")
        assertEquals(Element.HIJRI, b.s.design.at(Slot.BOTTOM)!!.element); assertEquals(Element.NEXT_PRAYER, b.s.design.at(Slot.TOP)!!.element)
        StudioBench.sheet("sheet_motion_drag", drag, height = 900, perRow = 7)

        // ---- A place opened: the sheet rises under the watch ----
        val sheet = mutableListOf<Pair<String, Bitmap>>()
        stage.performTouchInput { down(at(Slot.CENTER)); up() }
        step(16)
        for (t in listOf(60L, 140L, 260L, 600L)) { step(if (t == 60L) 44 else t - sheet.size.let { listOf(60L, 140L, 260L)[it - 1] }); sheet += "$t ms" to b.save("motion_sheet_$t") }
        assertEquals(Slot.CENTER, b.s.selected)
        StudioBench.sheet("sheet_motion_sheet", sheet, height = 900)
        rule.mainClock.autoAdvance = true
    }
}
