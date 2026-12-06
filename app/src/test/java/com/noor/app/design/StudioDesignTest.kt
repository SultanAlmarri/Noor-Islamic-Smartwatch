package com.noor.app.design

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import com.noor.app.data.ThemeMode
import com.noor.app.ui.watch.StudioBench
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioStatus
import com.noor.app.ui.watch.studio.StudioTab
import com.noor.app.ui.watch.studio.WatchLink
import com.noor.prayer.face.Ambient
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

/**
 * Minhad Studio (0.33), every mode, tab and state, in English and Arabic, by night and by day: the pictures the design
 * was judged by (build/design/studio033: each alone, and the sheets `sheet_en`, `sheet_ar`, `sheet_states`,
 * `sheet_light`). The owner's phone: 412 by 915 dp. Software renders, not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class StudioDesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun everyState() {
        val b = StudioBench(rule)
        b.start()
        val greenHorizon = FaceTemplates.HORIZON.copy(theme = FaceTemplates.Palette.EMERALD.apply(FaceTemplates.HORIZON.theme))
        val mine = FaceTemplates.CLASSIC.copy(id = "my_1", name = "Friday", theme = FaceTemplates.Palette.OCEAN.apply(FaceTemplates.CLASSIC.theme))
        for (ar in listOf(false, true)) {
            b.arabic = ar
            val tag = if (ar) "ar" else "en"
            val shots = mutableListOf<Pair<String, Bitmap>>()
            fun shot(name: String) { b.settle(); shots += name to b.save("${name}_$tag") }
            val saved = listOf(mine.copy(name = if (ar) "الجمعة" else "Friday"))

            // Choose: each of the five, one's own, an edited one, the one on the watch.
            b.status = StudioStatus.NONE; b.link = WatchLink(true, "Galaxy Watch5 Pro")
            for (t in FaceTemplates.all) { b.open(StudioState(t, saved = saved)); shot("choose_" + t.id.removePrefix("tpl_")) }
            b.open(StudioState(saved[0], saved = saved)); shot("choose_mine")
            b.open(StudioState(greenHorizon)); shot("choose_edited")
            b.status = StudioStatus.SHOWING; b.open(StudioState(FaceTemplates.HORIZON, sentAt = 1L)); shot("choose_on_watch")
            b.status = StudioStatus.NONE

            // Customise: the four tabs, and a place opened three ways.
            b.open(StudioState(FaceTemplates.HORIZON), customising = true); shot("edit_layout")
            b.open(StudioState(FaceTemplates.HORIZON, selected = Slot.TOP), customising = true); shot("edit_place")
            b.open(StudioState(FaceTemplates.SPORT, selected = Slot.CENTER), customising = true); shot("edit_place_time")
            b.open(StudioState(FaceTemplates.MINIMAL, selected = Slot.BOTTOM), customising = true); shot("edit_place_empty")
            b.open(StudioState(FaceTemplates.MINIMAL.with(Slot.BOTTOM, Placement(Element.LABEL)), selected = Slot.BOTTOM), customising = true); shot("edit_place_words")
            b.open(StudioState(FaceTemplates.HORIZON), customising = true, tab = StudioTab.COLOURS); shot("edit_colours")
            b.open(StudioState(FaceTemplates.CLASSIC), customising = true, tab = StudioTab.DIAL); shot("edit_dial")
            b.open(StudioState(FaceTemplates.HORIZON), customising = true, tab = StudioTab.DIAL); shot("edit_dial_digital")
            b.open(StudioState(FaceTemplates.CLASSIC, selected = Slot.TOP), customising = true); shot("edit_place_analogue")
            b.open(StudioState(FaceTemplates.HORIZON), customising = true, tab = StudioTab.AOD); shot("edit_aod")
            b.open(StudioState(FaceTemplates.TIMETABLE.copy(ambient = Ambient.CUSTOM).with(Slot.LOWER, Placement(Element.HIJRI))), customising = true, tab = StudioTab.AOD); shot("edit_aod_custom")
            b.open(StudioState(FaceTemplates.SPORT), customising = true); shot("edit_sport")
            // The two questions: naming a design ("Save as my design", under a changed face in the gallery), and Reset
            // (on a changed preset).
            fun press(t: String) { rule.onAllNodes(hasText(t)).onFirst().performClick(); b.settle() }
            b.open(StudioState(greenHorizon)); press(if (ar) "حفظ في تصاميمي" else "Save as my design"); shot("edit_save"); press(if (ar) "إلغاء" else "Cancel")
            b.open(StudioState(greenHorizon), customising = true); press(if (ar) "الأصل" else "Reset"); shot("edit_reset"); press(if (ar) "إلغاء" else "Cancel")
            BenchSheets.sheet("sheet_$tag", shots, perRow = 9)
        }

        // The watch's answer, each state (English and Arabic).
        val states = mutableListOf<Pair<String, Bitmap>>()
        for (ar in listOf(false, true)) {
            b.arabic = ar
            val tag = if (ar) "ar" else "en"
            fun state(name: String, status: StudioStatus, link: WatchLink = WatchLink(true, "Galaxy Watch5 Pro"), change: (StudioState) -> StudioState = { it }, customising: Boolean = true) {
                b.status = status; b.link = link
                b.open(change(StudioState(FaceTemplates.HORIZON, sentAt = 1L)), customising = customising)
                b.settle(); states += "${name}_$tag" to b.save("state_${name}_$tag")
            }
            state("ready", StudioStatus.NONE, change = { it.copy(sentAt = null) })
            state("no_watch", StudioStatus.NONE, WatchLink(false), { it.copy(sentAt = null) })
            state("sending", StudioStatus.NONE, change = { it.copy(sending = true) })
            state("sent", StudioStatus.SENT)
            state("pick", StudioStatus.PICK)
            state("showing", StudioStatus.SHOWING)
            state("changed", StudioStatus.SHOWING, change = { it.copy(sentDesign = FaceTemplates.SPORT) })
            state("update", StudioStatus.UPDATE)
            state("health", StudioStatus.ALLOW_HEALTH, change = { it.copy(design = FaceTemplates.SPORT) })
            state("unsupported", StudioStatus.UNSUPPORTED)
            state("failed", StudioStatus.FAILED)
            state("gallery_pick", StudioStatus.PICK, customising = false)
        }
        BenchSheets.sheet("sheet_states", states, perRow = 12)

        // By day.
        b.arabic = false; b.theme = ThemeMode.LIGHT; b.status = StudioStatus.NONE; b.link = WatchLink(true, "Galaxy Watch5 Pro")
        val light = mutableListOf<Pair<String, Bitmap>>()
        fun day(name: String) { b.settle(); light += name to b.save("light_$name") }
        b.open(StudioState(FaceTemplates.HORIZON)); day("choose")
        b.open(StudioState(FaceTemplates.HORIZON), customising = true); day("edit_layout")
        b.open(StudioState(FaceTemplates.HORIZON, selected = Slot.TOP), customising = true); day("edit_place")
        b.open(StudioState(FaceTemplates.HORIZON), customising = true, tab = StudioTab.COLOURS); day("edit_colours")
        b.open(StudioState(FaceTemplates.CLASSIC), customising = true, tab = StudioTab.DIAL); day("edit_dial")
        b.open(StudioState(FaceTemplates.HORIZON), customising = true, tab = StudioTab.AOD); day("edit_aod")
        BenchSheets.sheet("sheet_light", light)
        b.theme = ThemeMode.DARK

        // The gallery really turns: three swipes from Horizon show Sport.
        b.open(StudioState(FaceTemplates.HORIZON))
        repeat(3) { rule.onRoot().performTouchInput { swipeLeft(startX = right * 0.8f, endX = right * 0.2f) }; b.settle() }
        assertTrue(rule.onAllNodes(hasText("Sport")).fetchSemanticsNodes().isNotEmpty())
    }
}

/** (The bench's sheets, under a name of this package.) */
internal object BenchSheets {
    fun sheet(name: String, pictures: List<Pair<String, Bitmap>>, perRow: Int = 6) = StudioBench.sheet(name, pictures, height = 900, perRow = perRow)
}
