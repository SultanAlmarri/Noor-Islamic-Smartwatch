package com.noor.app.design

import android.graphics.Bitmap
import androidx.activity.ComponentActivity
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import com.noor.app.data.ThemeMode
import com.noor.app.ui.watch.StudioBench
import com.noor.app.ui.watch.studio.StudioState
import com.noor.app.ui.watch.studio.StudioStatus
import com.noor.app.ui.watch.studio.StudioTab
import com.noor.app.ui.watch.studio.WatchLink
import com.noor.prayer.face.FaceTemplates
import com.noor.prayer.face.Slot
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/**
 * Minhad Studio 0.35 (the owner, 7 December 2026: "the editor ... can definitely be improved ... adding more options ...
 * And the presets"): every preset in the gallery, the new options (the Moon, the starry and geometric grounds, bars and
 * quarters, four more colour sets) in the editor's tabs, and the gallery's grid of every face, in English and Arabic, by
 * night and by day (build/design/studio035, and the sheets `sheet_presets_en|ar|light`, `sheet_options_en|ar|light`).
 * Software renders, not photos of a phone.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "w412dp-h915dp-xxhdpi")
class Studio035DesignTest {
    @get:Rule val rule = createAndroidComposeRule<ComponentActivity>()

    @Test fun presetsAndOptions() {
        val b = StudioBench(rule)
        b.start()
        b.status = StudioStatus.NONE; b.link = WatchLink(true, "Galaxy Watch5 Pro")
        fun seen(t: String) = rule.onAllNodes(hasText(t)).fetchSemanticsNodes().isNotEmpty()
        for ((ar, theme) in listOf(false to ThemeMode.DARK, true to ThemeMode.DARK, false to ThemeMode.LIGHT, true to ThemeMode.LIGHT)) {
            b.arabic = ar; b.theme = theme
            val tag = (if (ar) "ar" else "en") + if (theme == ThemeMode.LIGHT) "_light" else ""
            val presets = mutableListOf<Pair<String, Bitmap>>()
            val options = mutableListOf<Pair<String, Bitmap>>()
            fun shot(into: MutableList<Pair<String, Bitmap>>, name: String) { b.settle(); into += name to b.save("${name}_$tag", DIR) }

            // The gallery: each of the nine, by its name.
            for (t in FaceTemplates.all) {
                b.open(StudioState(t)); shot(presets, "choose_" + t.id.removePrefix("tpl_"))
            }
            val names = if (ar) listOf("الليل", "فسيفساء", "النهار", "طيّار") else listOf("Night", "Mosaic", "Daylight", "Pilot")
            // (The last one shown is Pilot: its name is on the page.)
            assertTrue("$tag: Pilot's name not shown", seen(names[3]))

            // The grid of every face, from the gallery's bar.
            b.open(StudioState(FaceTemplates.NIGHT))
            rule.onAllNodes(hasContentDescription(if (ar) "كل الواجهات" else "All faces")).onFirst().performClick(); b.settle()
            for (n in names) assertTrue("$tag: \"$n\" not in the grid", seen(n))
            shot(presets, "grid")

            // The options: colours (fifteen sets), the dial's grounds and marks, the Moon in a place.
            b.open(StudioState(FaceTemplates.NIGHT), customising = true, tab = StudioTab.COLOURS); shot(options, "colours_night")
            b.open(StudioState(FaceTemplates.MOSAIC), customising = true, tab = StudioTab.DIAL); shot(options, "dial_mosaic")
            // (The new grounds and marks are the tabs' second rows: scrolled to.)
            fun scrollTo(t: String) { rule.onAllNodes(hasText(t)).onFirst().performScrollTo(); b.settle() }
            scrollTo(if (ar) "الأرباع" else "Quarters"); shot(options, "dial_mosaic_marks")
            b.open(StudioState(FaceTemplates.MOSAIC), customising = true, tab = StudioTab.COLOURS)
            scrollTo(if (ar) "زخرفة" else "Geometric"); shot(options, "colours_mosaic_grounds")
            b.open(StudioState(FaceTemplates.PILOT), customising = true, tab = StudioTab.DIAL); shot(options, "dial_pilot")
            b.open(StudioState(FaceTemplates.NIGHT), customising = true, tab = StudioTab.DIAL); shot(options, "dial_night")
            b.open(StudioState(FaceTemplates.NIGHT, selected = Slot.TOP), customising = true); shot(options, "place_moon")
            b.open(StudioState(FaceTemplates.MOSAIC, selected = Slot.LEFT), customising = true); shot(options, "place_moon_left")
            b.open(StudioState(FaceTemplates.DAYLIGHT), customising = true); shot(options, "layout_daylight")
            b.open(StudioState(FaceTemplates.NIGHT), customising = true, tab = StudioTab.AOD); shot(options, "aod_night")
            // An older watch: the phone says it needs the update.
            b.status = StudioStatus.UPDATE_LEVEL; b.open(StudioState(FaceTemplates.MOSAIC, sentAt = 1L), customising = true); shot(options, "older_watch")
            // Live (the owner: "update on my watch in real time"): the watch has the latest change; a change on its way.
            b.status = StudioStatus.SHOWING
            b.open(StudioState(FaceTemplates.NIGHT, sentAt = 1L, sentDesign = FaceTemplates.NIGHT, live = true), customising = true, tab = StudioTab.COLOURS)
            assertTrue("$tag: the live line", seen(if (ar) "مباشر على ساعتك" else "Live on your watch"))
            shot(options, "live")
            b.open(StudioState(FaceTemplates.NIGHT, sentAt = 1L, sentDesign = FaceTemplates.NIGHT, live = true, liveSending = true), customising = true, tab = StudioTab.COLOURS); shot(options, "live_sending")
            b.status = StudioStatus.NONE

            StudioBench.sheet("sheet_presets_$tag", presets, height = 900, perRow = 10, dir = DIR)
            StudioBench.sheet("sheet_options_$tag", options, height = 900, perRow = 9, dir = DIR)
        }
        b.theme = ThemeMode.DARK
    }

    companion object { const val DIR = "build/design/studio035" }
}
