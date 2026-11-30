package com.noor.app

import android.graphics.RectF
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import com.noor.app.data.Language
import com.noor.app.ui.theme.DayColors
import com.noor.app.ui.theme.NightColors
import com.noor.app.ui.theme.Sky
import com.noor.app.widget.Built
import com.noor.app.widget.CountStyle
import com.noor.app.widget.IconStyle
import com.noor.app.widget.MainNumber
import com.noor.app.widget.TextColor
import com.noor.app.widget.WidgetAccent
import com.noor.app.widget.WidgetBackground
import com.noor.app.widget.WidgetControl
import com.noor.app.widget.WidgetKind
import com.noor.app.widget.WidgetLayout
import com.noor.app.widget.WidgetOptions
import com.noor.app.widget.Widgets
import com.noor.app.widget.editor.EditorMap
import com.noor.app.widget.editor.EditorModel
import com.noor.app.widget.editor.EditorPart
import com.noor.app.widget.editor.EditorTab
import com.noor.app.widget.editor.EditorToggles
import com.noor.app.widget.editor.PartSpots
import com.noor.app.widget.editor.WidgetStyles
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.ZoneId
import java.time.ZonedDateTime

/**
 * (0.33) What the widget editor rests on, without its page: where every choice lives ([EditorMap]); Undo and Redo; the
 * ready-made looks; the widget's parts found under a finger ([PartSpots]) on every layout as really drawn, in English
 * and Arabic; and the colours of the editor's own marks. One test method (DataStore: one per process).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "w411dp-h891dp-xxhdpi")
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetEditorModelTest {
    @Test fun theModel() = runBlocking {
        everyChoiceHasAHome()
        undoAndRedo()
        theLooks()
        theSwitches()
        thePartsUnderAFinger()
        theMarksRead()
    }

    private fun everyChoiceHasAHome() {
        // (ORDER, the Arabic "row order", is leaving in 0.33: a row reads as its language does.)
        for (c in WidgetControl.entries.filter { it.name != "ORDER" }) {
            val (tabs, parts) = EditorMap.homes(c)
            assertTrue("${c.name} has no place in the editor", tabs.isNotEmpty() || parts.isNotEmpty())
        }
        // A part's switch is the first thing in its panel, and has its row in Show; a switch is a switch.
        for (p in EditorPart.entries) p.master?.let { master ->
            assertEquals("${p.name}'s panel opens on its switch", master, EditorMap.parts.getValue(p).first())
            assertTrue("${p.name}'s switch has a row in Show", master in EditorMap.tabs.getValue(EditorTab.SHOW))
            assertTrue("${p.name}'s switch is a switch", EditorToggles.of(master) != null)
        }
        for (c in EditorMap.tabs.getValue(EditorTab.SHOW)) assertTrue("${c.name} in Show is a switch", EditorToggles.of(c) != null)
        // What only a panel holds is reached from a row of Show (not only by touching the widget, which a screen reader cannot).
        for (c in WidgetControl.entries.filter { it.name != "ORDER" }) {
            val (tabs, parts) = EditorMap.homes(c)
            if (tabs.isEmpty()) assertTrue("${c.name} is only in panels no row leads to: $parts", parts.any { it.master != null || it in EditorMap.plainRows })
        }
    }

    private fun undoAndRedo() {
        val start = WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.WIDE)
        val saved = ArrayList<WidgetOptions>()
        val m = EditorModel(WidgetKind.NEXT, true, 360 to 176, start).also { it.onChange = { o -> saved += o } }
        assertFalse(m.canUndo); assertFalse(m.canRedo)
        m.set(start)                                                   // nothing changed: nothing to undo, nothing saved
        assertFalse(m.canUndo); assertTrue(saved.isEmpty())
        m.set(m.o.copy(hijri = true)); m.set(m.o.copy(background = WidgetBackground.DARK))
        assertEquals(2, m.past.size); assertEquals(2, saved.size)
        m.undo(); assertEquals(start.copy(hijri = true), m.o); assertEquals(m.o, saved.last())
        m.undo(); assertEquals(start, m.o); assertFalse(m.canUndo); assertTrue(m.canRedo)
        m.redo(); m.redo(); assertEquals(start.copy(hijri = true, background = WidgetBackground.DARK), m.o); assertFalse(m.canRedo)
        // A new change after an Undo: what was undone can no longer be done again.
        m.undo(); m.set(m.o.copy(gregorian = true)); assertFalse(m.canRedo)
        // A slider: its steps within a moment are one step back; after a pause, another.
        val before = m.o; val n = m.past.size
        m.set(m.o.copy(textScale = 105), "text", now = 1_000); m.set(m.o.copy(textScale = 110), "text", now = 1_200); m.set(m.o.copy(textScale = 115), "text", now = 1_500)
        assertEquals(n + 1, m.past.size)
        m.set(m.o.copy(textScale = 120), "text", now = 5_000)
        assertEquals(n + 2, m.past.size)
        m.undo(); assertEquals(115, m.o.textScale); m.undo(); assertEquals(before, m.o)
        // Another choice between two touches of a slider keeps them apart.
        m.set(m.o.copy(opacity = 80), "opacity", now = 9_000); m.set(m.o.copy(textScale = 90), "text", now = 9_100); m.set(m.o.copy(opacity = 70), "opacity", now = 9_200)
        m.undo(); assertEquals(80, m.o.opacity); assertEquals(90, m.o.textScale)
        // The original look: the kind's own, in the layout for the widget's size; and it can be undone.
        val mine = m.o
        m.reset(); assertEquals(WidgetKind.NEXT.defaults.copy(layout = WidgetLayout.WIDE), m.o)
        m.undo(); assertEquals(mine, m.o)
        // The steps kept do not grow without end.
        repeat(100) { i -> m.set(m.o.copy(textScale = 80 + i % 50)) }
        assertTrue(m.past.size <= 40)
        // What is kept survives being written down and read (the page's state across a turn of the phone).
        val again = EditorModel(WidgetKind.NEXT, true, 360 to 176, m.o, past = m.past.toList(), ahead = m.ahead.toList(), tab = EditorTab.MORE, part = EditorPart.COUNT)
        val was = m.o
        m.undo(); again.undo(); assertEquals(m.o, again.o); assertTrue(was != again.o)
        assertEquals(EditorTab.MORE, again.tab); assertEquals(EditorPart.COUNT, again.part)
        // A part chosen shows under Show; closed, Show stays.
        again.choose(EditorPart.ICON); assertEquals(EditorTab.SHOW, again.tab); again.choose(null); assertEquals(EditorTab.SHOW, again.tab)
    }

    private fun theLooks() {
        assertTrue("five to seven looks", WidgetStyles.all.size in 5..7)
        assertEquals("their names differ", WidgetStyles.all.size, WidgetStyles.all.map { it.name }.toSet().size)
        val starts = listOf(
            WidgetKind.NEXT.defaults, WidgetKind.STRIP.defaults,
            WidgetOptions(background = WidgetBackground.GRADIENT, opacity = 60, textColor = TextColor.CUSTOM, textCustom = 0xFF00FF00.toInt(), accent = WidgetAccent.ROSE, icons = IconStyle.MONO,
                hijri = true, showBar = false, layout = WidgetLayout.TALL, textScale = 120, main = MainNumber.ADHAN, countStyle = CountStyle.WORDS, seconds = false),
            // A widget of 0.24 with "Icons: Off".
            WidgetOptions(icons = IconStyle.OFF),
        )
        for (o in starts) for (s in WidgetStyles.all) {
            val worn = s.applyTo(o)
            assertTrue("${s.id} is worn after it is put on", s.matches(worn))
            assertEquals("${s.id} put on twice is put on once", worn, s.applyTo(worn))
            assertEquals("only ${s.id} is worn", listOf(s.id), WidgetStyles.all.filter { it.matches(worn) }.map { it.id })
            // What the widget shows, its shape and its text's size stay the person's own.
            assertEquals(o.layout, worn.layout); assertEquals(o.textScale, worn.textScale); assertEquals(o.hijri, worn.hijri); assertEquals(o.showBar, worn.showBar)
            assertEquals(o.main, worn.main); assertEquals(o.countStyle, worn.countStyle); assertEquals(o.seconds, worn.seconds); assertEquals(o.showName, worn.showName)
            assertEquals("signs hidden stay hidden", com.noor.app.widget.WidgetOffers.iconsShown(o), com.noor.app.widget.WidgetOffers.iconsShown(worn))
            // Whatever the widget wore before, the look is the same look.
            assertEquals(s.applyTo(WidgetOptions()).background, worn.background); assertEquals(s.applyTo(WidgetOptions()).accent, worn.accent)
            assertEquals(100, worn.opacity); assertEquals(TextColor.AUTO, worn.textColor)
            // Kept and read back as any options are.
            assertEquals(worn, WidgetOptions.decode(worn.encode(), WidgetOptions()))
        }
        // The kinds' own defaults wear a look (the first tile is ticked when the page opens on a new widget).
        for (k in WidgetKind.entries) assertTrue("${k.name}'s own look is one of the ready-made", WidgetStyles.all.any { it.matches(k.defaults) })
    }

    private fun theSwitches() {
        for (t in EditorToggles.all) for (o in listOf(WidgetOptions(), WidgetOptions(icons = IconStyle.OFF, shuruq = false, place = false), WidgetKind.STRIP.defaults)) {
            assertTrue("${t.c.name} on is on", t.get(t.put(o, true)))
            assertFalse("${t.c.name} off is off", t.get(t.put(o, false)))
            assertEquals("${t.c.name} set as it is changes nothing seen", t.get(o), t.get(t.put(o, t.get(o))))
        }
        // The place turned off and on again keeps "Area only".
        val place = EditorToggles.of(WidgetControl.PLACE)!!
        val area = WidgetOptions(placeMode = com.noor.app.widget.PlaceMode.AREA)
        assertEquals(com.noor.app.widget.PlaceMode.AREA, place.put(place.put(area, false), true).placeShown)
    }

    /** Every layout as really drawn, in English and Arabic: its parts are where a finger finds them. */
    private suspend fun thePartsUnderAFinger() {
        val app = RuntimeEnvironment.getApplication() as NoorApplication
        val repo = app.container.settings
        repo.setOnboardingDone(); repo.setManualCity("dxb")
        val at = ZonedDateTime.of(2026, 11, 4, 14, 10, 0, 0, ZoneId.of("Asia/Dubai")).toInstant()
        var found = 0
        for (lang in listOf(Language.ENGLISH, Language.ARABIC)) {
            repo.setLanguage(lang)
            for (kind in WidgetKind.entries) for (layout in kind.layouts) {
                val o = kind.defaults.copy(layout = layout, hijri = true)
                var built: Built? = null
                Widgets.previewBuilt(app, kind, o, layout.baseW, layout.baseH, at) { built = it }
                val spots = PartSpots.of(kind, built!!.design)
                val tag = "$lang ${kind.name} ${layout.name}"
                if (!kind.prayers) { assertTrue("$tag: the date widget has no parts", spots.isEmpty()); continue }
                val m = EditorModel(kind, true, layout.baseW to layout.baseH, o).also { it.drawn = built!!.design.facts }
                val parts = spots.map { it.part }.toSet()
                // Every part found is a part this layout has; and its heart is found again under a finger.
                for (p in parts) assertTrue("$tag: ${p.name} is drawn but the layout is not offered it", m.partShown(p))
                for (s in spots) {
                    assertTrue("$tag: ${s.part} outside the widget ${s.box}", s.box.left >= -1f && s.box.top >= -1f && s.box.right <= layout.baseW + 1f && s.box.bottom <= layout.baseH + 1f)
                    val hit = PartSpots.hit(spots, s.box.centerX(), s.box.centerY())
                    // (The smallest thing under the finger: a name inside the ring is the name.)
                    assertTrue("$tag: a touch on ${s.part} finds $hit", hit == s.part || spots.any { it.part == hit && RectF.intersects(it.box, s.box) })
                    found++
                }
                // What a layout with a large number shows by default is found: the name, the countdown.
                if (com.noor.app.widget.WidgetOffers.Part.BIG in com.noor.app.widget.WidgetOffers.parts(kind, layout)) {
                    assertTrue("$tag: the countdown is found", EditorPart.COUNT in parts)
                    assertTrue("$tag: the name is found", EditorPart.NAME in parts)
                }
                if (com.noor.app.widget.WidgetOffers.Part.LIST in com.noor.app.widget.WidgetOffers.parts(kind, layout)) assertTrue("$tag: the list is found", EditorPart.LIST in parts)
                if (com.noor.app.widget.WidgetOffers.Part.BAR in com.noor.app.widget.WidgetOffers.parts(kind, layout)) assertTrue("$tag: the bar is found", EditorPart.BAR in parts)
                if (layout == WidgetLayout.RING) assertTrue("$tag: the ring is found", EditorPart.RING in parts)
                if (layout == WidgetLayout.ARC) assertTrue("$tag: the arc is found", EditorPart.ARC in parts)
                // (Beside the place on its line where they fit there: then the place's line is what is touched.)
                assertTrue("$tag: the dates are found", EditorPart.DATES in parts || EditorPart.PLACE in parts)
                // The outline of each part lies inside the widget, and holds the part.
                for (p in parts) for (r in PartSpots.outlines(spots, p, layout.baseW.toFloat(), layout.baseH.toFloat())) {
                    assertTrue("$tag: ${p.name}'s outline $r", r.left >= 0f && r.top >= 0f && r.right <= layout.baseW && r.bottom <= layout.baseH && r.width() > 4f && r.height() > 4f)
                }
                // Far from everything (the very corner): nothing, which is the background.
                assertEquals("$tag: the corner is the background", null, PartSpots.hit(spots, 1f, 1f, reach = 0f))
            }
        }
        assertTrue("parts found: $found", found > 150)
    }

    /** The editor's own marks read: the outline of a chosen part on any widget, the tabs' words, the hint. */
    private fun theMarksRead() {
        // The outline: a light line (#FFE9B8) over a dark one (black at 45 %): on any background one of the two stands
        // out at 3:1 at least.
        val light = Color(0xFFFFE9B8)
        for (r in 0..255 step 15) for (g in 0..255 step 15) for (b in 0..255 step 15) {
            val bg = Color(r, g, b)
            val dark = Color.Black.copy(alpha = 0.45f).compositeOver(bg)
            val best = maxOf(Sky.contrast(light, bg), Sky.contrast(dark, bg), Sky.contrast(light, dark))
            assertTrue("the outline on $r,$g,$b: $best", best >= 3.0)
        }
        // The tabs and the hint stand on the page's sky, at every height of the Sun, in both themes.
        for (c in listOf(NightColors, DayColors)) for (e in -90..90 step 3) for (evening in listOf(false, true)) {
            val sky = com.noor.app.ui.theme.Backdrop.of(e.toDouble(), evening, c.isDark)
            for (k in 0..10) {
                val page = sky.at(k / 10f)
                // (The tabs are the app's segmented control: the chosen one's name stands on gold, as ThemeContrastTest holds.)
                val track = com.noor.app.ui.adhan.SegmentedColors.track(c).compositeOver(page)
                val name = com.noor.app.ui.adhan.SegmentedColors.label(c)
                assertTrue("a tab's name, e=$e: ${Sky.contrast(name.compositeOver(track), track)}", Sky.contrast(name.compositeOver(track), track) >= 4.5)
                assertTrue("the chosen tab's name", Sky.contrast(com.noor.app.ui.adhan.SegmentedColors.selectedLabel(c), com.noor.app.ui.adhan.SegmentedColors.thumb(c)) >= 4.5)
                // Words on the page's sky itself (the hint, the groups' names, Done, the names under the pictures): their ink.
                for ((name, preferred) in listOf("the hint" to c.textSecondary, "a group's name" to c.textMuted, "Done" to c.goldText)) {
                    val ink = com.noor.app.widget.editor.inkOn(c, sky, preferred)
                    val r = Sky.contrast(ink.compositeOver(page), page)
                    assertTrue("$name, ${if (c.isDark) "dark" else "light"} e=$e evening=$evening at=${k / 10f}: $r", r >= 4.5)
                }
                assertTrue("Undo, ${c.isDark} e=$e at=${k / 10f}", Sky.contrast(c.textPrimary, page) >= 4.5)
            }
        }
    }
}
